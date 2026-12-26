package gpsplus.rtkgps.settings;

import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.preference.EditTextPreference;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceFragment;
import android.preference.PreferenceGroup;
import android.preference.PreferenceScreen;
import android.text.TextUtils;
import android.widget.Toast;
import gpsplus.rtkgps.MainActivity;
import gpsplus.rtkgps.R;
import gpsplus.rtkgps.settings.widget.StreamTypePreference;
import gpsplus.rtklib.constants.StreamType;
import java.util.ArrayList;
import java.util.List;

/** Common part of the stream settings, shows the fields of the selected connection type */
abstract class StreamFragment extends PreferenceFragment {

    static final String KEY_TYPE = "type";

    private static final String KEY_CONNECTION = "connection";
    private static final String KEY_FOLDER = "stream_file_folder";

    /** Order in the connection category, the format is after the fields of the type */
    private static final int ORDER_CONNECTION_FIELDS = 10;

    /** Fields of the selected connection type */
    private final List<Preference> mConnectionFields = new ArrayList<Preference>();

    private final SharedPreferences.OnSharedPreferenceChangeListener mPreferenceChangeListener =
            new SharedPreferences.OnSharedPreferenceChangeListener() {
                @Override
                public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
                    if (KEY_TYPE.equals(key)) showConnectionFields();
                    refresh();
                }
            };

    private final BroadcastReceiver mBluetoothChangeListener =
            new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    refresh();
                }
            };

    protected abstract String getSharedPreferenceName();

    /** Adds the preferences and sets up what is different for each stream */
    protected abstract void initPreferenceScreen();

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getPreferenceManager().setSharedPreferencesName(getSharedPreferenceName());
        initPreferenceScreen();
        if (findPreference(KEY_TYPE) != null) showConnectionFields();
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
        getPreferenceManager()
                .getSharedPreferences()
                .registerOnSharedPreferenceChangeListener(mPreferenceChangeListener);
        getActivity()
                .registerReceiver(
                        mBluetoothChangeListener,
                        new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED));
    }

    @Override
    public void onPause() {
        getActivity().unregisterReceiver(mBluetoothChangeListener);
        getPreferenceManager()
                .getSharedPreferences()
                .unregisterOnSharedPreferenceChangeListener(mPreferenceChangeListener);
        super.onPause();
    }

    protected final void initType(StreamType[] types, StreamType defaultType) {
        final StreamTypePreference typePref = (StreamTypePreference) findPreference(KEY_TYPE);
        typePref.setValues(types);
        typePref.setDefaultValue(defaultType);
    }

    private StreamType getType() {
        return ((StreamTypePreference) findPreference(KEY_TYPE)).getValueT();
    }

    /** Replaces the fields of the previous connection type */
    private void showConnectionFields() {
        final PreferenceGroup connection = (PreferenceGroup) findPreference(KEY_CONNECTION);
        final PreferenceScreen screen = getPreferenceScreen();

        for (Preference p : mConnectionFields) connection.removePreference(p);
        mConnectionFields.clear();

        // The fields are added to the end of the screen
        final List<Preference> old = new ArrayList<Preference>();
        for (int i = 0; i < screen.getPreferenceCount(); ++i) old.add(screen.getPreference(i));
        addPreferencesFromResource(getConnectionXml(getType()));
        for (int i = 0; i < screen.getPreferenceCount(); ++i) {
            if (!old.contains(screen.getPreference(i)))
                mConnectionFields.add(screen.getPreference(i));
        }

        int order = ORDER_CONNECTION_FIELDS;
        for (Preference p : mConnectionFields) {
            screen.removePreference(p);
            p.setOrder(order++);
            connection.addPreference(p);
            if (p.getKey().endsWith("_port"))
                p.setOnPreferenceChangeListener(
                        (pref, value) -> checkNumber(value, 1, 65535, true));
        }
        if (getType() == StreamType.BLUETOOTH) {
            StreamBluetoothFragment.initDevicePreference(
                    (ListPreference) findPreference(StreamBluetoothFragment.KEY_DEVICE_ADDRESS));
        }
    }

    private static int getConnectionXml(StreamType type) {
        switch (type) {
            case BLUETOOTH:
                return R.xml.stream_bluetooth_settings;
            case USB:
                return R.xml.stream_usb_settings;
            case MOBILEMAPPER:
                return R.xml.stream_mobilemapper_settings;
            case TCPCLI:
                return R.xml.stream_tcp_client_settings;
            case UDPCLI:
                return R.xml.stream_udp_client_settings;
            case NTRIPCLI:
                return R.xml.stream_ntrip_client_settings;
            case NTRIPSVR:
                return R.xml.stream_ntrip_server_settings;
            case FILE:
                return R.xml.stream_file_settings;
            default:
                throw new IllegalArgumentException("No settings for " + type);
        }
    }

    /** A wrong number would crash the application when the server starts */
    protected final boolean checkNumber(Object value, double min, double max, boolean integer) {
        try {
            final double d =
                    integer
                            ? Integer.parseInt(value.toString())
                            : Double.parseDouble(value.toString());
            if (d >= min && d <= max) return true;
        } catch (NumberFormatException e) {
            // Shown below
        }
        Toast.makeText(
                        getActivity(),
                        getString(
                                R.string.streams_wrong_number,
                                String.valueOf((int) min),
                                String.valueOf((int) max)),
                        Toast.LENGTH_LONG)
                .show();
        return false;
    }

    /** Shows the current values */
    protected void refresh() {
        final StreamTypePreference typePref = (StreamTypePreference) findPreference(KEY_TYPE);
        if (typePref != null) typePref.setSummary(getString(typePref.getValueT().getNameResId()));

        for (Preference p : mConnectionFields) {
            if (StreamBluetoothFragment.KEY_DEVICE_ADDRESS.equals(p.getKey())) {
                StreamBluetoothFragment.updateDevicePreference((ListPreference) p);
            } else if (KEY_FOLDER.equals(p.getKey())) {
                p.setSummary(MainActivity.getFileStorageDirectory().getAbsolutePath());
            } else if (p instanceof ListPreference) {
                p.setSummary(((ListPreference) p).getEntry());
            } else if (p instanceof EditTextPreference) {
                showText((EditTextPreference) p);
            }
        }
    }

    protected final void showText(EditTextPreference pref) {
        final String text = pref.getText();
        pref.setSummary(
                TextUtils.isEmpty(text)
                        ? getString(R.string.streams_not_set)
                        : pref.getKey().endsWith("_password")
                                ? "\u2022\u2022\u2022\u2022\u2022\u2022"
                                : text);
    }
}
