package gpsplus.rtkgps.settings;

import android.content.Context;

import gpsplus.rtkgps.R;
import gpsplus.rtkgps.settings.widget.SolutionFormatPreference;
import gpsplus.rtklib.RtkServerSettings.OutputStream;
import gpsplus.rtklib.SolutionOptions;
import gpsplus.rtklib.constants.SolutionFormat;
import gpsplus.rtklib.constants.StreamType;

import javax.annotation.Nonnull;

public class OutputSolution1Fragment extends StreamFragment {

    public static final String SHARED_PREFS_NAME = "OutputSolution1";

    protected static final String KEY_ENABLE = "enable";
    protected static final String KEY_FORMAT = "format";

    private final StreamType STREAM_TYPES[] = new StreamType[] {
        StreamType.TCPCLI,
        StreamType.NTRIPSVR,
        StreamType.FILE
    };

    static final StreamType DEFAULT_STREAM_TYPE = StreamType.FILE;

    private static final SolutionFormat SOLUTION_FORMATS[] = new SolutionFormat[] {
        SolutionFormat.LLH,
        SolutionFormat.XYZ,
        SolutionFormat.ENU,
        SolutionFormat.NMEA
    };

    private static final SolutionFormat DEFAULT_SOLUTION_FORMAT = SolutionFormat.LLH;

    private static final SettingsHelper.OutputStreamDefaults DEFAULTS = new SettingsHelper.OutputStreamDefaults();

    static {
        DEFAULTS.setFileClientDefaults(
                new StreamFileClientFragment.Value()
                    .setFilename("solution1_%Y%m%d%h%M%S.pos")
                );
    }

    @Override
    protected String getSharedPreferenceName() {
        return SHARED_PREFS_NAME;
    }

    @Override
    protected void initPreferenceScreen() {
        addPreferencesFromResource(R.xml.output_stream_settings);
        initType(STREAM_TYPES, DEFAULT_STREAM_TYPE);

        final SolutionFormatPreference formatPref = (SolutionFormatPreference)findPreference(KEY_FORMAT);
        formatPref.setValues(SOLUTION_FORMATS);
        formatPref.setDefaultValue(DEFAULT_SOLUTION_FORMAT);
    }

    @Override
    protected void refresh() {
        super.refresh();
        final SolutionFormatPreference formatPref = (SolutionFormatPreference)findPreference(KEY_FORMAT);
        formatPref.setSummary(getString(formatPref.getValueT().getNameResId()));
    }

    @Nonnull
    public static OutputStream readPrefs(Context ctx, @Nonnull SolutionOptions base) {
        return SettingsHelper.readOutputStreamPrefs(ctx, SHARED_PREFS_NAME, base);
    }

    public static void setDefaultValues(Context ctx, boolean force) {
        SettingsHelper.setOutputStreamDefaultValues(ctx, SHARED_PREFS_NAME, force, DEFAULTS);
    }
}
