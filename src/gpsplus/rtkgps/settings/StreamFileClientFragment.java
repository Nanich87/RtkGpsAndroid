package gpsplus.rtkgps.settings;

import android.content.Context;
import android.content.SharedPreferences;

//import com.dropbox.sync.android.DbxAccountManager;

import gpsplus.rtkgps.MainActivity;
import gpsplus.rtklib.RtkServerSettings.TransportSettings;
import gpsplus.rtklib.constants.StreamType;

import java.io.File;

import javax.annotation.Nonnull;

public class StreamFileClientFragment {

    private static final String KEY_FILENAME = "stream_file_filename";
//    public static final String KEY_SYNCDROPBOX = "syncdropbox";
//    public static final String KEY_ZIPBEFORESYNCING = "zipbeforesync";
    public static final String KEY_ENABLE = "enable";

    public static final class Value implements TransportSettings {
        private String filename;

        public static final String DEFAULT_FILENAME = "stream.log";

        public Value() {
            filename = DEFAULT_FILENAME;
        }

        public Value setFilename(@Nonnull String filename) {
            if (filename == null) throw new NullPointerException();
            this.filename = filename;
            return this;
        }

        @Override
        public StreamType getType() {
            return StreamType.FILE;
        }

        @Override
        public String getPath() {
            return (new File(MainActivity.getFileStorageDirectory(), filename)).getAbsolutePath();
        }

        @Override
        public Value copy() {
            return new Value().setFilename(filename);
        }
    }

    public static void setDefaultValue(Context ctx, String sharedPrefsName, Value value) {
        final SharedPreferences prefs;
        prefs = ctx.getSharedPreferences(sharedPrefsName, Context.MODE_PRIVATE);
        prefs
            .edit()
            .putString(KEY_FILENAME, value.filename)
            .apply();
    }

    @Nonnull
    public static Value readSettings(SharedPreferences prefs) {
        final Value v = new Value();
        final String filename;

        filename = prefs.getString(KEY_FILENAME, null);
        if (filename == null)  throw new IllegalStateException("setDefaultValues() must be called");

        if (filename.length() != 0) v.setFilename(filename);
        return v;
    }

    public static String readSummary(SharedPreferences prefs) {
        return "file://" + readSettings(prefs).filename;
    }

}
