package gpsplus.rtkgps.utils;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class ZipHelper {
    private static final int BUFFER = 8192;

    public static void zip(String[] files, String zipFileName) throws IOException {
        final byte[] buffer = new byte[BUFFER];
        try (ZipOutputStream out =
                new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(zipFileName)))) {
            for (String file : files) {
                try (InputStream in = new FileInputStream(file)) {
                    out.putNextEntry(new ZipEntry(new File(file).getName()));
                    int count;
                    while ((count = in.read(buffer)) != -1) {
                        out.write(buffer, 0, count);
                    }
                }
            }
        }
    }

    /** Extracts all the files, or none if the archive is damaged or has unexpected paths */
    public static void unzip(String zipFileName, String destDir) throws IOException {
        final File dir = new File(destDir).getCanonicalFile();
        dir.mkdirs();
        if (readArchive(zipFileName, dir, false) == 0) {
            throw new IOException("No files in the archive");
        }
        readArchive(zipFileName, dir, true);
    }

    /**
     * @param extract false only checks the archive
     * @return number of files
     */
    private static int readArchive(String zipFileName, File dir, boolean extract)
            throws IOException {
        final byte[] buffer = new byte[BUFFER];
        int files = 0;
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(zipFileName))) {
            ZipEntry ze;
            while ((ze = zis.getNextEntry()) != null) {
                final File newFile = new File(dir, ze.getName()).getCanonicalFile();
                // zip() stores only plain file names, anything else would be written elsewhere
                if (!dir.equals(newFile.getParentFile())) {
                    throw new IOException("Unexpected path in the archive: " + ze.getName());
                }
                // Reading to the end also verifies the checksum
                try (OutputStream out = extract ? new FileOutputStream(newFile) : null) {
                    int len;
                    while ((len = zis.read(buffer)) > 0) {
                        if (out != null) out.write(buffer, 0, len);
                    }
                }
                ++files;
            }
        }
        return files;
    }
}
