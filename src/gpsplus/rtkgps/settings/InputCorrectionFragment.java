package gpsplus.rtkgps.settings;

import android.content.Context;
import gpsplus.rtkgps.R;
import gpsplus.rtklib.RtkServerSettings.InputStream;
import gpsplus.rtklib.constants.StreamFormat;
import gpsplus.rtklib.constants.StreamType;
import javax.annotation.Nonnull;

public class InputCorrectionFragment extends InputRoverFragment {

    public static final String SHARED_PREFS_NAME = "InputCorrection";

    static final StreamType CORRECTION_STREAM_TYPES[] =
            new StreamType[] {StreamType.TCPCLI, StreamType.NTRIPCLI, StreamType.FILE};

    static final StreamType DEFAULT_STREAM_TYPE = StreamType.NTRIPCLI;

    private static final StreamFormat CORRECTION_STREAM_FORMATS[] =
            new StreamFormat[] {
                StreamFormat.RTCM2,
                StreamFormat.RTCM3,
                StreamFormat.OEM4,
                StreamFormat.UBX,
                StreamFormat.RT17,
                StreamFormat.SEPT,
                StreamFormat.UNICORE,
                StreamFormat.CRES,
                StreamFormat.STQ,
                StreamFormat.JAVAD,
                StreamFormat.NVS,
                StreamFormat.BINEX,
                StreamFormat.SP3
            };

    private static final SettingsHelper.InputStreamDefaults DEFAULTS =
            new SettingsHelper.InputStreamDefaults();

    static {
        DEFAULTS.setEnabled(false)
                .setFileClientDefaults(
                        new StreamFileClientFragment.Value().setFilename("input_correction.log"));
    }

    @Override
    protected String getSharedPreferenceName() {
        return SHARED_PREFS_NAME;
    }

    @Override
    protected void initPreferenceScreen() {
        initConnection(
                R.string.input_streams_corrections_enable,
                CORRECTION_STREAM_TYPES,
                DEFAULT_STREAM_TYPE,
                CORRECTION_STREAM_FORMATS);
        removePreference(KEY_POSITION_TO_BASE);
    }

    @Override
    protected boolean isCommandsMain() {
        return false;
    }

    @Override
    protected boolean hasStation() {
        return false;
    }

    @Nonnull
    public static InputStream readPrefs(Context ctx) {
        return SettingsHelper.readInputStreamPrefs(ctx, SHARED_PREFS_NAME);
    }

    public static void setDefaultValues(Context ctx, boolean force) {
        SettingsHelper.setInputStreamDefaultValues(ctx, SHARED_PREFS_NAME, force, DEFAULTS);
    }
}
