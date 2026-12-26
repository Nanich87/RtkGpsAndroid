package gpsplus.rtkgps.settings;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetManager;
import android.util.Log;
import gpsplus.rtkgps.R;
import gpsplus.rtklib.constants.StreamFormat;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;

/** Command file from the assets under a readable name */
class ReceiverCommands {

    private static final String TAG = ReceiverCommands.class.getSimpleName();

    private static final String EXTENSION = ".cmd";

    final String name;
    private final String mStartup, mShutdown;
    private final int mRate;

    private ReceiverCommands(Context ctx, String file) throws IOException {
        final StringBuilder startup = new StringBuilder(), shutdown = new StringBuilder();
        StringBuilder current = startup;
        try (BufferedReader reader =
                new BufferedReader(
                        new InputStreamReader(
                                ctx.getAssets()
                                        .open(
                                                StartupShutdownSettingsActivity.ASSETS_PATH_COMMANDS
                                                        + "/"
                                                        + file)))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.equals("@")) {
                    current = shutdown;
                } else {
                    current.append(line).append('\n');
                }
            }
        }
        mStartup = startup.toString();
        mShutdown = shutdown.toString();

        final String base = file.substring(0, file.length() - EXTENSION.length());
        name = getName(ctx, base);
        final String[] words = base.split("_");
        final String last = words[words.length - 1];
        mRate = last.matches("\\d+hz") ? Integer.parseInt(last.substring(0, last.length() - 2)) : 0;
    }

    private static String getName(Context ctx, String base) {
        switch (base) {
            case "ubx_c099_f9p_bt_gps_glo_gal_raw_1hz":
                return ctx.getString(R.string.commands_c099_gps_glo_gal);
            case "ubx_c099_f9p_bt_gps_glo_raw_1hz":
                return ctx.getString(R.string.commands_c099_gps_glo);
            case "ubx_c099_f9p_bt_raw_1hz":
                return ctx.getString(R.string.commands_c099_all);
        }
        final StringBuilder sb = new StringBuilder();
        for (String word : base.split("_")) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(getWord(word));
        }
        return sb.toString();
    }

    private static String getWord(String word) {
        switch (word) {
            case "ubx":
                return "u-blox";
            case "cres":
                return "Hemisphere";
            case "javad":
                return "Javad";
            case "skytraq":
                return "SkyTraq";
            case "oem4":
                return "NovAtel OEM4";
            case "oem6":
                return "NovAtel OEM6";
            case "glo":
                return "GLONASS";
            case "bds":
                return "BeiDou";
            case "rtcm2":
                return "RTCM 2";
            case "rtcm3":
                return "RTCM 3";
            case "raw":
                return "raw data,";
            case "setcom115200":
                return "COM port 115200 baud";
        }
        if (word.matches("\\d+hz")) return word.replace("hz", " Hz");
        return word.toUpperCase(Locale.US);
    }

    /** @return beginnings of the file names for receivers with this format */
    private static String[] getPrefixes(StreamFormat format) {
        switch (format) {
            case UBX:
                return new String[] {"ubx_c099_", "ubx_m8", "ubx_"};
            case OEM4:
                return new String[] {"oem4_", "oem6_"};
            case CRES:
                return new String[] {"cres_"};
            case STQ:
                return new String[] {"skytraq_"};
            case JAVAD:
                return new String[] {"javad_"};
            case NVS:
                return new String[] {"nvs_"};
            default:
                return new String[0];
        }
    }

    /** @return commands for receivers with this format, the most specific first */
    static List<ReceiverCommands> load(Context ctx, StreamFormat format) {
        final List<ReceiverCommands> res = new ArrayList<ReceiverCommands>();
        final List<String> added = new ArrayList<String>();
        final AssetManager assets = ctx.getAssets();
        try {
            final String[] files =
                    assets.list(StartupShutdownSettingsActivity.ASSETS_PATH_COMMANDS);
            for (String prefix : getPrefixes(format)) {
                final List<ReceiverCommands> group = new ArrayList<ReceiverCommands>();
                for (String file : files) {
                    if (!file.startsWith(prefix)
                            || !file.endsWith(EXTENSION)
                            || added.contains(file)) continue;
                    added.add(file);
                    group.add(new ReceiverCommands(ctx, file));
                }
                Collections.sort(
                        group,
                        (a, b) ->
                                a.mRate != b.mRate
                                        ? Integer.compare(a.mRate, b.mRate)
                                        : a.name.compareTo(b.name));
                res.addAll(group);
            }
        } catch (IOException e) {
            Log.e(TAG, "Can not read the commands", e);
        }
        return res;
    }

    /** @return true if nothing is sent to the receiver */
    static boolean isEmpty(SharedPreferences prefs) {
        return getActive(prefs, true).isEmpty() && getActive(prefs, false).isEmpty();
    }

    /** @return number of the commands in use or -1 */
    static int find(List<ReceiverCommands> list, SharedPreferences prefs) {
        final String startup = getActive(prefs, true), shutdown = getActive(prefs, false);
        for (int i = 0; i < list.size(); ++i) {
            if (list.get(i).mStartup.trim().equals(startup)
                    && list.get(i).mShutdown.trim().equals(shutdown)) return i;
        }
        return -1;
    }

    private static String getActive(SharedPreferences prefs, boolean startup) {
        final boolean send =
                prefs.getBoolean(
                        startup
                                ? StartupShutdownSettingsActivity
                                        .SHARED_PREFS_KEY_SEND_COMMANDS_AT_STARTUP
                                : StartupShutdownSettingsActivity
                                        .SHARED_PREFS_KEY_SEND_COMMANDS_AT_SHUTDOWN,
                        false);
        return !send
                ? ""
                : prefs.getString(
                                startup
                                        ? StartupShutdownSettingsActivity
                                                .SHARED_PREFS_KEY_COMMANDS_AT_STARTUP
                                        : StartupShutdownSettingsActivity
                                                .SHARED_PREFS_KEY_COMMANDS_AT_SHUTDOWN,
                                "")
                        .replace("\r", "")
                        .trim();
    }

    /** @param commands null to send nothing, the current text is kept */
    static void save(SharedPreferences prefs, @Nullable ReceiverCommands commands) {
        final SharedPreferences.Editor e = prefs.edit();
        e.putBoolean(
                StartupShutdownSettingsActivity.SHARED_PREFS_KEY_SEND_COMMANDS_AT_STARTUP,
                commands != null && !commands.mStartup.isEmpty());
        e.putBoolean(
                StartupShutdownSettingsActivity.SHARED_PREFS_KEY_SEND_COMMANDS_AT_SHUTDOWN,
                commands != null && !commands.mShutdown.isEmpty());
        if (commands != null) {
            e.putString(
                    StartupShutdownSettingsActivity.SHARED_PREFS_KEY_COMMANDS_AT_STARTUP,
                    commands.mStartup);
            e.putString(
                    StartupShutdownSettingsActivity.SHARED_PREFS_KEY_COMMANDS_AT_SHUTDOWN,
                    commands.mShutdown);
        }
        e.apply();
    }
}
