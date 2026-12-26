package gpsplus.rtkgps.settings;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.Preference.OnPreferenceChangeListener;
import android.text.TextUtils;
import gpsplus.rtkgps.MainActivity;
import gpsplus.rtkgps.R;
import gpsplus.rtkgps.utils.Permissions;
import gpsplus.rtklib.RtkServerSettings.TransportSettings;
import gpsplus.rtklib.constants.StreamType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public class StreamBluetoothFragment {

    static final String KEY_DEVICE_ADDRESS = "stream_bluetooth_address";
    private static final String KEY_DEVICE_NAME = "stream_bluetooth_name";

    public static final class Value implements TransportSettings {

        public static final String ADDRESS_DEVICE_IS_NOT_SELECTED = "";

        private String address;
        private String name;
        private String mPath;

        public Value() {
            address = ADDRESS_DEVICE_IS_NOT_SELECTED;
            name = ADDRESS_DEVICE_IS_NOT_SELECTED;
        }

        Value(String address, String name) {
            this.address = address;
            this.name = name;
        }

        @Nonnull
        public static String bluetoothLocalSocketName(@Nonnull String address, String stream) {
            return "bt_" + stream; // + "_" + address.replaceAll("\\W", "_");
        }

        public Value setAddress(@Nonnull String address) {
            if (address == null) throw new NullPointerException();
            this.address = address.toUpperCase();
            this.name = address;
            this.mPath = null;
            return this;
        }

        @Override
        public StreamType getType() {
            return StreamType.BLUETOOTH;
        }

        public String getAddress() {
            return address.toUpperCase();
        }

        public String getName() {
            return name;
        }

        @Override
        public String getPath() {
            if (mPath == null)
                throw new IllegalStateException("Path not initialized. Call updatePath()");
            return mPath;
        }

        public void updatePath(Context context, String sharedPrefsName) {
            mPath =
                    MainActivity.getLocalSocketPath(
                                    context, bluetoothLocalSocketName(address, sharedPrefsName))
                            .getAbsolutePath();
        }

        @Override
        public Value copy() {
            Value v = new Value();
            v.address = address;
            v.name = name;
            v.mPath = mPath;
            return v;
        }
    }

    /** Saves the name together with the address */
    static void initDevicePreference(ListPreference pref) {
        pref.setOnPreferenceChangeListener(
                new OnPreferenceChangeListener() {
                    @Override
                    public boolean onPreferenceChange(Preference preference, Object newValue) {
                        String name =
                                BluetoothAdapter.getDefaultAdapter()
                                        .getRemoteDevice(newValue.toString())
                                        .getName();
                        if (name == null) name = newValue.toString();
                        preference
                                .getSharedPreferences()
                                .edit()
                                .putString(KEY_DEVICE_NAME, name)
                                .apply();
                        return true;
                    }
                });
    }

    public static void setDefaultValue(Context ctx, String sharedPrefsName, Value value) {
        final SharedPreferences prefs;
        prefs = ctx.getSharedPreferences(sharedPrefsName, Context.MODE_PRIVATE);
        prefs.edit()
                .putString(KEY_DEVICE_NAME, value.name)
                .putString(KEY_DEVICE_ADDRESS, value.address)
                .apply();
    }

    private static class BluetoothDeviceComparator implements Comparator<BluetoothDevice> {
        @Override
        public int compare(BluetoothDevice arg0, BluetoothDevice arg1) {
            String name0, name1;
            name0 = arg0.getName();
            name1 = arg1.getName();
            if (name0 == null) name0 = "";
            if (name1 == null) name1 = "";
            return name0.compareToIgnoreCase(name1);
        }
    }

    /** Fills in the paired devices */
    static void updateDevicePreference(ListPreference deviceSelectorPref) {
        final BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        final Set<BluetoothDevice> pairedDevicesSet;

        if (!Permissions.canUseBluetooth(deviceSelectorPref.getContext())) {
            deviceSelectorPref.setEnabled(false);
            deviceSelectorPref.setSummary(R.string.bluetooth_no_permission);
            return;
        }
        if (adapter == null || !adapter.isEnabled()) {
            pairedDevicesSet = null;
        } else {
            pairedDevicesSet = adapter.getBondedDevices();
        }

        if (pairedDevicesSet == null) {
            deviceSelectorPref.setEnabled(false);
            deviceSelectorPref.setSummary(R.string.bluetooth_disabled_summary);
            return;
        }

        final List<BluetoothDevice> pairedDevices;
        final String[] entries;
        final String[] values;

        pairedDevices = new ArrayList<BluetoothDevice>(pairedDevicesSet);
        Collections.sort(pairedDevices, new BluetoothDeviceComparator());

        entries = new String[pairedDevices.size()];
        values = new String[pairedDevices.size()];

        for (int i = 0; i < entries.length; ++i) {
            final BluetoothDevice dev = pairedDevices.get(i);
            entries[i] = dev.getName();
            values[i] = dev.getAddress();
        }

        deviceSelectorPref.setEnabled(true);
        deviceSelectorPref.setEntries(entries);
        deviceSelectorPref.setEntryValues(values);

        final CharSequence entry = deviceSelectorPref.getEntry();
        if (entry == null) {
            deviceSelectorPref.setSummary(R.string.bluetooth_device_not_selected);
        } else {
            deviceSelectorPref.setSummary(entry);
        }
    }

    @Nonnull
    public static Value readSettings(
            Context context, SharedPreferences prefs, String sharedPrefsName) {
        String address;

        address = prefs.getString(KEY_DEVICE_ADDRESS, null);
        if (address == null) throw new IllegalStateException("setDefaultValues() must be called");

        final Value v = new Value(address, prefs.getString(KEY_DEVICE_NAME, ""));
        v.updatePath(context, sharedPrefsName);

        return v;
    }

    private static String getSummary(Resources r, @Nullable CharSequence deviceName) {
        if (TextUtils.isEmpty(deviceName)) {
            deviceName = r.getString(R.string.bluetooth_device_not_selected);
        }
        return "Bluetooth: " + deviceName;
    }

    public static String readSummary(Resources r, SharedPreferences prefs) {
        String name = prefs.getString(KEY_DEVICE_NAME, "");
        return getSummary(r, name);
    }
}
