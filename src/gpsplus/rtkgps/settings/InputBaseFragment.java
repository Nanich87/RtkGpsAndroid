package gpsplus.rtkgps.settings;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.preference.EditTextPreference;
import android.preference.ListPreference;
import android.preference.PreferenceGroup;
import android.text.TextUtils;
import gpsplus.rtkgps.R;
import gpsplus.rtklib.RtkCommon;
import gpsplus.rtklib.RtkServerSettings.InputStream;
import javax.annotation.Nonnull;

public class InputBaseFragment extends InputRoverFragment {

    public static final String SHARED_PREFS_NAME = "InputBase";

    protected static final String KEY_TRANSMIT_GPGGA_TO_BASE = "transmit_gpgga_to_base";
    protected static final String KEY_TRANSMIT_GPGGA_LAT = "transmit_gpgga_latitude";
    protected static final String KEY_TRANSMIT_GPGGA_LON = "transmit_gpgga_longitude";

    private static final SettingsHelper.InputStreamDefaults DEFAULTS =
            new SettingsHelper.InputStreamDefaults();

    static {
        DEFAULTS.setEnabled(false)
                .setFileClientDefaults(
                        new StreamFileClientFragment.Value().setFilename("input_base.rtcm3"));
    }

    private PreferenceGroup mPositionGroup;
    private EditTextPreference mLatPref, mLonPref;
    private boolean mPositionFieldsShown = true;

    @Override
    protected String getSharedPreferenceName() {
        return SHARED_PREFS_NAME;
    }

    @Override
    protected void initPreferenceScreen() {
        initConnection(R.string.input_streams_base_enable);

        mPositionFieldsShown = true;
        mPositionGroup = (PreferenceGroup) findPreference(KEY_POSITION_TO_BASE);
        mLatPref = (EditTextPreference) findPreference(KEY_TRANSMIT_GPGGA_LAT);
        mLonPref = (EditTextPreference) findPreference(KEY_TRANSMIT_GPGGA_LON);
        mLatPref.setOnPreferenceChangeListener((p, value) -> checkNumber(value, -90, 90, false));
        mLonPref.setOnPreferenceChangeListener((p, value) -> checkNumber(value, -180, 180, false));
    }

    @Override
    protected boolean isCommandsMain() {
        return false;
    }

    @Override
    protected void refresh() {
        super.refresh();
        final ListPreference transmitPref =
                (ListPreference) findPreference(KEY_TRANSMIT_GPGGA_TO_BASE);

        transmitPref.setSummary(transmitPref.getEntry());
        mLatPref.setSummary(mLatPref.getText());
        mLonPref.setSummary(mLonPref.getText());

        final boolean entered = TextUtils.equals("1", transmitPref.getValue());
        if (entered == mPositionFieldsShown) return;
        mPositionFieldsShown = entered;
        if (entered) {
            mPositionGroup.addPreference(mLatPref);
            mPositionGroup.addPreference(mLonPref);
        } else {
            mPositionGroup.removePreference(mLatPref);
            mPositionGroup.removePreference(mLonPref);
        }
    }

    @Override
    protected int stationPositionButtonDisabledCause() {
        if (mProcessingOptions.getPositioningMode().isRelative()) {
            return 0;
        } else {
            return R.string.station_position_for_relative_mode;
        }
    }

    @Override
    protected void stationPositionButtonClicked() {
        final Intent intent = new Intent(getActivity(), StationPositionActivity.class);
        intent.putExtra(StationPositionActivity.ARG_SHARED_PREFS_NAME, getSharedPreferenceName());
        intent.putExtra(StationPositionActivity.ARG_HIDE_USE_RTCM, false);
        startActivity(intent);
    }

    @Nonnull
    public static InputStream readPrefs(Context ctx) {
        final InputStream stream;
        final SharedPreferences prefs;
        int type;
        double lat, lon;

        stream = SettingsHelper.readInputStreamPrefs(ctx, SHARED_PREFS_NAME);
        prefs = ctx.getSharedPreferences(SHARED_PREFS_NAME, Context.MODE_PRIVATE);

        type = Integer.valueOf(prefs.getString(KEY_TRANSMIT_GPGGA_TO_BASE, "0"));
        lat = Double.valueOf(prefs.getString(KEY_TRANSMIT_GPGGA_LAT, "0"));
        lon = Double.valueOf(prefs.getString(KEY_TRANSMIT_GPGGA_LON, "0"));

        stream.setTransmitNmeaPosition(
                type, RtkCommon.pos2ecef(Math.toRadians(lat), Math.toRadians(lon), 0, null));

        return stream;
    }

    public static void setDefaultValues(Context ctx, boolean force) {
        final SharedPreferences prefs;

        SettingsHelper.setInputStreamDefaultValues(ctx, SHARED_PREFS_NAME, force, DEFAULTS);

        prefs = ctx.getSharedPreferences(SHARED_PREFS_NAME, Context.MODE_PRIVATE);

        final boolean needUpdate = force || !prefs.contains(KEY_TRANSMIT_GPGGA_TO_BASE);

        if (needUpdate) {
            SharedPreferences.Editor e = prefs.edit();
            e.putString(KEY_TRANSMIT_GPGGA_TO_BASE, "0")
                    .putString(KEY_TRANSMIT_GPGGA_LAT, "0.0")
                    .putString(KEY_TRANSMIT_GPGGA_LON, "0.0")
                    // Use the antenna type sent by the base
                    .putString(KEY_ANTENNA, "*");
            e.commit();
        }
    }
}
