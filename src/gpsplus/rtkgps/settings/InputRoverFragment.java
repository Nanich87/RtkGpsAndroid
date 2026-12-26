package gpsplus.rtkgps.settings;

import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DialogFragment;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.preference.EditTextPreference;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceGroup;
import android.text.TextUtils;
import gpsplus.rtkgps.R;
import gpsplus.rtkgps.settings.StationPositionActivity.Value;
import gpsplus.rtkgps.settings.widget.StreamFormatPreference;
import gpsplus.rtklib.ProcessingOptions;
import gpsplus.rtklib.RtkCommon;
import gpsplus.rtklib.RtkCommon.Position3d;
import gpsplus.rtklib.RtkServerSettings.InputStream;
import gpsplus.rtklib.constants.StationPositionType;
import gpsplus.rtklib.constants.StreamFormat;
import gpsplus.rtklib.constants.StreamType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.annotation.Nonnull;

public class InputRoverFragment extends StreamFragment {

    public static final String SHARED_PREFS_NAME = "InputRover";
    public static final String KEY_ENABLE = "enable";
    static final String KEY_FORMAT = "format";
    static final String KEY_POSITION_TO_BASE = "position_to_base";
    static final String KEY_STATION_POSITION_BUTTON = "station_position_button";
    static final String KEY_RECEIVER_OPTION = "receiver_option";
    static final String KEY_ANTENNA = "antenna";

    private static final StreamType INPUT_STREAM_TYPES[] =
            new StreamType[] {
                StreamType.BLUETOOTH,
                StreamType.USB,
                StreamType.MOBILEMAPPER,
                StreamType.TCPCLI,
                StreamType.UDPCLI,
                StreamType.NTRIPCLI,
                StreamType.FILE
            };

    static final StreamType DEFAULT_STREAM_TYPE = StreamType.BLUETOOTH;

    protected static final StreamFormat INPUT_STREAM_FORMATS[] =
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
                StreamFormat.BINEX
            };

    protected static final StreamFormat DEFAULT_STREAM_FORMAT = StreamFormat.RTCM3;

    private static final SettingsHelper.InputStreamDefaults DEFAULTS =
            new SettingsHelper.InputStreamDefaults();

    static {
        DEFAULTS.setFileClientDefaults(
                new StreamFileClientFragment.Value().setFilename("input_rover.rtcm3"));
        DEFAULTS.setPositionDefaults(
                new Value(StationPositionType.POS_IN_PRCOPT, new Position3d()));
    }

    private static final String KEY_ADVANCED = "advanced";
    private static final String KEY_ADVANCED_TOGGLE = "advanced_toggle";
    private static final String KEY_COMMANDS = "receiver_commands";
    private static final String KEY_COMMANDS_GROUP = "receiver_commands_group";
    private static final String STATE_ADVANCED = "advanced_expanded";

    ProcessingOptions mProcessingOptions;

    /** Shown when the advanced settings are expanded */
    private final List<Preference> mAdvanced = new ArrayList<Preference>();

    private boolean mAdvancedExpanded;

    private Preference mCommandsPref, mStationPositionPref;
    private EditTextPreference mReceiverOptionPref;
    private ListPreference mAntennaPref;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        mProcessingOptions = ProcessingOptions1Fragment.readPrefs(getActivity());
        mAdvancedExpanded =
                savedInstanceState != null && savedInstanceState.getBoolean(STATE_ADVANCED);
        super.onCreate(savedInstanceState);
        initAdvanced();
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_ADVANCED, mAdvancedExpanded);
    }

    @Override
    protected String getSharedPreferenceName() {
        return SHARED_PREFS_NAME;
    }

    @Override
    protected void initPreferenceScreen() {
        initConnection(R.string.input_streams_receiver_enable);
        removePreference(KEY_POSITION_TO_BASE);
    }

    protected final void initConnection(int enableTitle) {
        final ArrayList<StreamType> types =
                new ArrayList<StreamType>(Arrays.asList(INPUT_STREAM_TYPES));
        if (BluetoothAdapter.getDefaultAdapter() == null) types.remove(StreamType.BLUETOOTH);
        initConnection(
                enableTitle,
                types.toArray(new StreamType[types.size()]),
                DEFAULT_STREAM_TYPE,
                INPUT_STREAM_FORMATS);
    }

    protected final void initConnection(
            int enableTitle, StreamType[] types, StreamType defaultType, StreamFormat[] formats) {
        addPreferencesFromResource(R.xml.input_stream_settings);
        findPreference(KEY_ENABLE).setTitle(enableTitle);
        initType(types, defaultType);

        final StreamFormatPreference formatPref =
                (StreamFormatPreference) findPreference(KEY_FORMAT);
        formatPref.setValues(formats);
        formatPref.setDefaultValue(DEFAULT_STREAM_FORMAT);
    }

    protected final void removePreference(String key) {
        getPreferenceScreen().removePreference(findPreference(key));
    }

    /** @return true if the receiver commands are among the main settings */
    protected boolean isCommandsMain() {
        return true;
    }

    /** @return true if RTKLIB uses antenna and position of the receiver of this stream */
    protected boolean hasStation() {
        return true;
    }

    private void initAdvanced() {
        final PreferenceGroup advanced = (PreferenceGroup) findPreference(KEY_ADVANCED);

        mCommandsPref = findPreference(KEY_COMMANDS);
        mCommandsPref.setOnPreferenceClickListener(
                p -> {
                    new CommandsDialog().show(getChildFragmentManager(), "commands");
                    return true;
                });
        mAntennaPref = (ListPreference) findPreference(KEY_ANTENNA);
        mReceiverOptionPref = (EditTextPreference) findPreference(KEY_RECEIVER_OPTION);
        mStationPositionPref = findPreference(KEY_STATION_POSITION_BUTTON);
        mStationPositionPref.setEnabled(stationPositionButtonDisabledCause() == 0);
        mStationPositionPref.setOnPreferenceClickListener(
                p -> {
                    stationPositionButtonClicked();
                    return true;
                });

        if (!isCommandsMain()) {
            ((PreferenceGroup) findPreference(KEY_COMMANDS_GROUP)).removePreference(mCommandsPref);
            removePreference(KEY_COMMANDS_GROUP);
            mAdvanced.add(mCommandsPref);
        }
        mAdvanced.add(mReceiverOptionPref);
        if (hasStation()) {
            RtkCommon.getAntListAsListPreference(mAntennaPref);
            mAdvanced.add(mAntennaPref);
            mAdvanced.add(mStationPositionPref);
        }
        advanced.removePreference(mAntennaPref);
        advanced.removePreference(mReceiverOptionPref);
        advanced.removePreference(mStationPositionPref);

        findPreference(KEY_ADVANCED_TOGGLE)
                .setOnPreferenceClickListener(
                        p -> {
                            mAdvancedExpanded = !mAdvancedExpanded;
                            showAdvanced();
                            return true;
                        });
        showAdvanced();
    }

    private void showAdvanced() {
        final PreferenceGroup advanced = (PreferenceGroup) findPreference(KEY_ADVANCED);
        int order = 1;
        for (Preference p : mAdvanced) {
            if (mAdvancedExpanded) {
                p.setOrder(order++);
                advanced.addPreference(p);
            } else {
                advanced.removePreference(p);
            }
        }
        findPreference(KEY_ADVANCED_TOGGLE)
                .setTitle(
                        mAdvancedExpanded
                                ? R.string.input_streams_advanced_hide
                                : R.string.input_streams_advanced_show);
    }

    protected int stationPositionButtonDisabledCause() {
        return mProcessingOptions.getPositioningMode().isFixed()
                ? 0
                : R.string.station_position_for_fixed_mode;
    }

    protected void stationPositionButtonClicked() {
        final Intent intent = new Intent(getActivity(), StationPositionActivity.class);
        intent.putExtra(StationPositionActivity.ARG_SHARED_PREFS_NAME, getSharedPreferenceName());
        intent.putExtra(StationPositionActivity.ARG_HIDE_USE_RTCM, true);
        startActivity(intent);
    }

    @Override
    protected void refresh() {
        super.refresh();
        final SharedPreferences prefs = getPreferenceManager().getSharedPreferences();
        final StreamFormatPreference formatPref =
                (StreamFormatPreference) findPreference(KEY_FORMAT);

        formatPref.setSummary(getString(formatPref.getValueT().getNameResId()));
        refreshCommands(prefs, formatPref.getValueT());

        showText(mReceiverOptionPref);

        final String antenna = mAntennaPref.getValue();
        mAntennaPref.setSummary(
                TextUtils.isEmpty(antenna)
                        ? getString(R.string.streams_not_set)
                        : "*".equals(antenna)
                                ? getString(R.string.input_streams_antenna_from_base)
                                : antenna);

        final int disabledCause = stationPositionButtonDisabledCause();
        mStationPositionPref.setSummary(
                disabledCause != 0
                        ? getString(disabledCause)
                        : StationPositionActivity.readSummary(getResources(), prefs));
    }

    private void refreshCommands(SharedPreferences prefs, StreamFormat format) {
        if (ReceiverCommands.isEmpty(prefs)) {
            mCommandsPref.setSummary(R.string.commands_none);
            return;
        }
        final List<ReceiverCommands> list = ReceiverCommands.load(getActivity(), format);
        final int selected = ReceiverCommands.find(list, prefs);
        mCommandsPref.setSummary(
                selected < 0 ? getString(R.string.commands_custom) : list.get(selected).name);
    }

    /** Selects the commands by name, Edit shows their text */
    public static class CommandsDialog extends DialogFragment {
        @Override
        public Dialog onCreateDialog(Bundle savedInstanceState) {
            final InputRoverFragment parent = (InputRoverFragment) getParentFragment();
            final SharedPreferences prefs =
                    getActivity()
                            .getSharedPreferences(
                                    parent.getSharedPreferenceName(), Context.MODE_PRIVATE);
            final List<ReceiverCommands> list =
                    ReceiverCommands.load(
                            getActivity(),
                            StreamFormat.valueOf(
                                    prefs.getString(KEY_FORMAT, DEFAULT_STREAM_FORMAT.name())));

            final String[] names = new String[list.size() + 1];
            names[0] = getString(R.string.commands_none);
            for (int i = 0; i < list.size(); ++i) names[i + 1] = list.get(i).name;
            final int found = ReceiverCommands.find(list, prefs);
            final int selected = ReceiverCommands.isEmpty(prefs) ? 0 : found < 0 ? -1 : found + 1;

            return new AlertDialog.Builder(getActivity())
                    .setTitle(R.string.commands_title)
                    .setSingleChoiceItems(
                            names,
                            selected,
                            (dialog, which) -> {
                                ReceiverCommands.save(
                                        prefs, which == 0 ? null : list.get(which - 1));
                                dismiss();
                            })
                    .setNeutralButton(
                            R.string.commands_edit,
                            (dialog, which) ->
                                    startActivity(
                                            new Intent(
                                                            getActivity(),
                                                            StartupShutdownSettingsActivity.class)
                                                    .putExtra(
                                                            StartupShutdownSettingsActivity
                                                                    .ARG_SHARED_PREFS_NAME,
                                                            parent.getSharedPreferenceName())))
                    .setNegativeButton(android.R.string.cancel, null)
                    .create();
        }
    }

    public static void setDefaultValues(Context ctx, boolean force) {
        SettingsHelper.setInputStreamDefaultValues(ctx, SHARED_PREFS_NAME, force, DEFAULTS);
    }

    @Nonnull
    public static InputStream readPrefs(Context ctx) {
        return SettingsHelper.readInputStreamPrefs(ctx, SHARED_PREFS_NAME);
    }
}
