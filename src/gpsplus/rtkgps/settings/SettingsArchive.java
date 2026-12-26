package gpsplus.rtkgps.settings;

import android.content.Context;
import android.content.SharedPreferences;
import gpsplus.rtkgps.utils.PreferencesXml;
import gpsplus.rtkgps.utils.ZipHelper;
import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Saves all the settings to a file and loads them. The file is in the shared storage,
 * where other applications can read it, so it has no passwords.
 */
public final class SettingsArchive {

    private static final String EXTENSION = ".xml";

    private SettingsArchive() {}

    public static void save(Context context, File archive) throws IOException {
        final File dir = new File(context.getApplicationInfo().dataDir, "shared_prefs");
        final String[] names = dir.list();
        if (names == null) throw new IOException("No settings");

        final Map<String, byte[]> files = new LinkedHashMap<>();
        for (String name : names) {
            if (!name.endsWith(EXTENSION)) continue;
            final Map<String, ?> values = getPreferences(context, name).getAll();
            files.put(name, PreferencesXml.write(PreferencesXml.withoutPasswords(values)));
        }
        ZipHelper.zip(files, archive.getPath());
    }

    /**
     * Replaces the settings with these in the archive. Passwords are kept if the server
     * and the user are the same. Nothing is changed if the archive is not valid.
     */
    public static void load(Context context, File archive) throws IOException {
        final Map<String, Map<String, Object>> loaded = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> file : ZipHelper.unzip(archive.getPath()).entrySet()) {
            if (!file.getKey().endsWith(EXTENSION)) {
                throw new IOException("Unexpected file " + file.getKey());
            }
            loaded.put(file.getKey(), PreferencesXml.read(file.getValue()));
        }

        for (Map.Entry<String, Map<String, Object>> file : loaded.entrySet()) {
            final SharedPreferences prefs = getPreferences(context, file.getKey());
            final Map<String, Object> values = file.getValue();
            PreferencesXml.keepPasswords(values, prefs.getAll());
            final SharedPreferences.Editor editor = prefs.edit().clear();
            for (Map.Entry<String, Object> entry : values.entrySet()) {
                put(editor, entry.getKey(), entry.getValue());
            }
            if (!editor.commit()) throw new IOException("Not written: " + file.getKey());
        }
    }

    private static SharedPreferences getPreferences(Context context, String fileName) {
        return context.getSharedPreferences(
                fileName.substring(0, fileName.length() - EXTENSION.length()),
                Context.MODE_PRIVATE);
    }

    @SuppressWarnings("unchecked")
    private static void put(SharedPreferences.Editor editor, String key, Object value) {
        if (value instanceof String) {
            editor.putString(key, (String) value);
        } else if (value instanceof Boolean) {
            editor.putBoolean(key, (Boolean) value);
        } else if (value instanceof Integer) {
            editor.putInt(key, (Integer) value);
        } else if (value instanceof Long) {
            editor.putLong(key, (Long) value);
        } else if (value instanceof Float) {
            editor.putFloat(key, (Float) value);
        } else {
            editor.putStringSet(key, (Set<String>) value);
        }
    }
}
