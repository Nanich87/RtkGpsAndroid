package gpsplus.rtkgps.settings;

import android.content.Context;

import gpsplus.rtkgps.R;
import gpsplus.rtklib.RtkServerSettings.LogStream;
import gpsplus.rtklib.constants.StreamType;

import javax.annotation.Nonnull;

public class LogRoverFragment extends StreamFragment {

    public static final String SHARED_PREFS_NAME = "LogRover";

    static final String KEY_ENABLE = "enable";

    static final StreamType STREAM_TYPES[] = new StreamType[] {
        StreamType.TCPCLI,
        StreamType.NTRIPSVR,
        StreamType.FILE
    };

    static final StreamType DEFAULT_STREAM_TYPE = StreamType.FILE;

    private static final SettingsHelper.LogStreamDefaults DEFAULTS = new SettingsHelper.LogStreamDefaults();

    static {
        DEFAULTS
            .setFileClientDefaults(
                new StreamFileClientFragment.Value()
                    .setFilename("rover_%Y%m%d%h%M%S.log")
                );
    }

    @Override
    protected String getSharedPreferenceName() {
        return SHARED_PREFS_NAME;
    }

    @Override
    protected void initPreferenceScreen() {
        addPreferencesFromResource(R.xml.log_stream_settings);
        initType(STREAM_TYPES, DEFAULT_STREAM_TYPE);
    }

    @Nonnull
    public static LogStream readPrefs(Context ctx) {
        return SettingsHelper.readLogStreamPrefs(ctx, SHARED_PREFS_NAME);
    }

    public static void setDefaultValues(Context ctx, boolean force) {
        SettingsHelper.setLogStreamDefaultValues(ctx, SHARED_PREFS_NAME, force, DEFAULTS);
    }

}
