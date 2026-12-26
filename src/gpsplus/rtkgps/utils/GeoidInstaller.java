package gpsplus.rtkgps.utils;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import gpsplus.rtkgps.R;
import gpsplus.rtklib.constants.GeoidModel;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Downloads a geoid of GeographicLib and stores it for RTKLIB. The instances
 * outlive the activity, so a download goes on when the screen is rotated.
 */
public enum GeoidInstaller {
    EGM96(
            GeoidModel.EGM96_M150,
            GeoidConverter.Format.EGM96_M150,
            "egm96-15",
            "c905dbac7dcf2715059afb64cf0865e1072b6640b2399c942ff681c556de5629",
            1937250,
            R.string.tools_geoid_egm96,
            R.string.tools_geoid_egm96_info),
    EGM2008(
            GeoidModel.EGM2008_M25,
            GeoidConverter.Format.EGM2008_M25,
            "egm2008-2_5",
            "ad5b8b2daffab7c71342518606f52bc9989ae8be1fd1b057eea3c634c1ac4d17",
            64075324,
            R.string.tools_geoid_egm2008,
            R.string.tools_geoid_egm2008_info);

    private static final String TAG = GeoidInstaller.class.getSimpleName();

    private static final String URL =
            "https://downloads.sourceforge.net/project/geographiclib/geoids-distrib/%s.zip";

    public final GeoidModel model;
    public final int nameResId, infoResId;
    public final long downloadSize;
    private final GeoidConverter.Format mFormat;
    private final String mName, mSha256;

    // Used on the main thread, except for the volatile ones
    private boolean mRunning;
    private int mErrorResId;
    private volatile long mDownloaded;
    private volatile boolean mCancelled;
    private volatile Call mCall;

    GeoidInstaller(
            GeoidModel model,
            GeoidConverter.Format format,
            String name,
            String sha256,
            long downloadSize,
            int nameResId,
            int infoResId) {
        this.model = model;
        this.mFormat = format;
        this.mName = name;
        this.mSha256 = sha256;
        this.downloadSize = downloadSize;
        this.nameResId = nameResId;
        this.infoResId = infoResId;
    }

    private File getFile() {
        return new File(GeoidModel.getGeoidFilename(model.getRtklibId()));
    }

    public long getInstalledSize() {
        return mFormat.getFileSize();
    }

    /** An incomplete file, for example of an older version, does not count */
    public boolean isInstalled() {
        return getFile().length() == mFormat.getFileSize();
    }

    public boolean isRunning() {
        return mRunning;
    }

    /** @return text of the last error or 0 */
    public int getErrorResId() {
        return mErrorResId;
    }

    public int getProgressPercent() {
        return (int) Math.min(100, mDownloaded * 100 / downloadSize);
    }

    public boolean delete() {
        mErrorResId = 0;
        return getFile().delete();
    }

    public void cancel() {
        mCancelled = true;
        final Call call = mCall;
        if (call != null) call.cancel();
    }

    public void start() {
        if (mRunning) return;
        mRunning = true;
        mCancelled = false;
        mErrorResId = 0;
        mDownloaded = 0;
        final Handler handler = new Handler(Looper.getMainLooper());
        new Thread(
                        () -> {
                            final int error = install();
                            handler.post(
                                    () -> {
                                        mErrorResId = error;
                                        mRunning = false;
                                    });
                        },
                        "geoid-" + mName)
                .start();
    }

    private int install() {
        final File file = getFile();
        final File part = new File(file.getPath() + ".part");

        final File dir = file.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) return R.string.tools_error_storage;
        if (dir.getUsableSpace() < mFormat.getFileSize() + 10_000_000L)
            return R.string.tools_error_space;

        try {
            download(part);
            if (mCancelled) return 0;
            if (part.length() != mFormat.getFileSize() || !part.renameTo(file)) {
                return R.string.tools_error_storage;
            }
            return 0;
        } catch (ChecksumException e) {
            Log.e(TAG, "Wrong checksum of " + mName);
            return R.string.tools_error_file;
        } catch (IOException | NoSuchAlgorithmException | RuntimeException e) {
            Log.e(TAG, "Cannot install " + mName, e);
            return mCancelled ? 0 : R.string.tools_error_download;
        } finally {
            mCall = null;
            if (part.exists() && !part.delete()) Log.e(TAG, "Cannot delete " + part);
        }
    }

    private void download(File part) throws IOException, NoSuchAlgorithmException {
        final MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
        final Call call =
                new OkHttpClient()
                        .newCall(new Request.Builder().url(String.format(URL, mName)).build());
        mCall = call;
        if (mCancelled) return;

        try (Response response = call.execute()) {
            if (!response.isSuccessful()) throw new IOException("HTTP " + response.code());
            final InputStream in =
                    new DigestInputStream(new ProgressStream(response.body().byteStream()), sha256);
            final ZipInputStream zip = new ZipInputStream(in);
            ZipEntry entry;
            do {
                entry = zip.getNextEntry();
                if (entry == null) throw new ChecksumException();
            } while (!entry.getName().endsWith(".pgm"));

            try (OutputStream out = new BufferedOutputStream(new FileOutputStream(part))) {
                GeoidConverter.convert(new BufferedInputStream(zip, 1 << 16), out, mFormat);
            }
            // The checksum is of the whole archive
            final byte[] buf = new byte[1 << 14];
            while (in.read(buf) >= 0) {}
        }
        if (!mSha256.equalsIgnoreCase(HexString.bytesToHex(sha256.digest()))) {
            throw new ChecksumException();
        }
    }

    private static class ChecksumException extends IOException {}

    private class ProgressStream extends FilterInputStream {
        ProgressStream(InputStream in) {
            super(in);
        }

        @Override
        public int read() throws IOException {
            final int c = super.read();
            if (c >= 0) ++mDownloaded;
            return c;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            final int n = super.read(b, off, len);
            if (n > 0) mDownloaded += n;
            return n;
        }
    }
}
