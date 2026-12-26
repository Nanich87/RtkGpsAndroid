package gpsplus.rtkgps.settings;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.EditTextPreference;
import android.text.TextUtils;
import gpsplus.rtkgps.R;
import javax.annotation.Nonnull;

public class OutputGPXTraceFragment extends StreamFragment {

    public static final String SHARED_PREFS_NAME = "OutputGPXTrace";
    public static final String KEY_ENABLE = "enable";
    private static final String KEY_FILENAME = "gpxtrace_file_filename";
    private static final String DEFAULT_FILENAME = "gpxtrace.gpx";

    @Override
    protected String getSharedPreferenceName() {
        return SHARED_PREFS_NAME;
    }

    @Override
    protected void initPreferenceScreen() {
        addPreferencesFromResource(R.xml.output_gpxtrace_settings);
    }

    @Override
    protected void refresh() {
        super.refresh();
        showText((EditTextPreference) findPreference(KEY_FILENAME));
    }

    public static void setDefaultValues(Context ctx, boolean force) {
        final SharedPreferences prefs =
                ctx.getSharedPreferences(SHARED_PREFS_NAME, Context.MODE_PRIVATE);
        if (force || !prefs.contains(KEY_FILENAME)) {
            prefs.edit().putString(KEY_FILENAME, DEFAULT_FILENAME).apply();
        }
    }

    @Nonnull
    public static String readFilename(SharedPreferences prefs) {
        final String name = prefs.getString(KEY_FILENAME, "").trim();
        return TextUtils.isEmpty(name) ? DEFAULT_FILENAME : name;
    }

    static String readSummary(SharedPreferences prefs) {
        return "file://" + readFilename(prefs);
    }
}
