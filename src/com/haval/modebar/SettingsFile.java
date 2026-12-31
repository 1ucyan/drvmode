package com.haval.modebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * All settings in one JSON file in "Загрузки", to carry them over a reinstall or to another head unit.
 * Each value keeps its type: {"key": {"bool": true}}, {"int": 5}, {"text": "x"} or {"set": ["a", "b"]}.
 */
final class SettingsFile {
    static final String NAME = "OneTap-settings.json";
    /** Up to 2.26. */
    static final String OLD_NAME = "DrvMode-F7-settings.json";
    /** What the car told while driving belongs to this head unit, not to the settings. */
    private static final Set<String> SKIPPED = java.util.Collections.singleton(Prefs.LAST_MODE);

    private SettingsFile() {}

    static File folder() {
        return Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
    }

    static File file() {
        return new File(folder(), NAME);
    }

    /** The one to load: that of an older version while there is no other. */
    static File saved() {
        File old = new File(folder(), OLD_NAME);
        return !file().exists() && old.exists() ? old : file();
    }

    static String toJson(Context context, SharedPreferences prefs) throws JSONException {
        JSONObject values = new JSONObject();
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            Object value = entry.getValue();
            if (SKIPPED.contains(entry.getKey()) || value == null) {
                continue;
            }
            JSONObject typed = new JSONObject();
            if (value instanceof Boolean) {
                typed.put("bool", value);
            } else if (value instanceof Integer) {
                typed.put("int", value);
            } else if (value instanceof String) {
                typed.put("text", value);
            } else if (value instanceof Set) {
                JSONArray items = new JSONArray();
                for (Object item : new TreeSet<>((Set<?>) value)) {
                    items.put(item);
                }
                typed.put("set", items);
            } else {
                continue;
            }
            values.put(entry.getKey(), typed);
        }
        JSONObject root = new JSONObject();
        root.put("app", "OneTap");
        root.put("version", BuildInfo.version(context));
        root.put("settings", values);
        return root.toString(2);
    }

    /** Replaces every setting with the file's; returns how many were read. */
    static int fromJson(SharedPreferences prefs, String json) throws JSONException {
        JSONObject values = new JSONObject(json).getJSONObject("settings");
        String lastMode = prefs.getString(Prefs.LAST_MODE, null);
        SharedPreferences.Editor editor = prefs.edit().clear();
        int count = 0;
        for (Iterator<String> keys = values.keys(); keys.hasNext(); ) {
            String key = keys.next();
            JSONObject typed = values.getJSONObject(key);
            if (SKIPPED.contains(key)) {
                continue;
            }
            if (typed.has("bool")) {
                editor.putBoolean(key, typed.getBoolean("bool"));
            } else if (typed.has("int")) {
                editor.putInt(key, typed.getInt("int"));
            } else if (typed.has("text")) {
                editor.putString(key, typed.getString("text"));
            } else if (typed.has("set")) {
                Set<String> items = new TreeSet<>();
                JSONArray array = typed.getJSONArray("set");
                for (int i = 0; i < array.length(); i++) {
                    items.add(array.getString(i));
                }
                editor.putStringSet(key, items);
            } else {
                continue;
            }
            count++;
        }
        if (lastMode != null) {
            editor.putString(Prefs.LAST_MODE, lastMode);
        }
        // An empty list is still a list: without one the side menu would take over the system's rule.
        if (!values.has(Prefs.MENU_HIDDEN_IN)) {
            editor.putStringSet(Prefs.MENU_HIDDEN_IN, new TreeSet<>());
        }
        editor.apply();
        return count;
    }

    static File save(Context context, SharedPreferences prefs) throws IOException, JSONException {
        File file = file();
        folder().mkdirs();
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(toJson(context, prefs).getBytes(StandardCharsets.UTF_8));
        }
        return file;
    }

    static int load(SharedPreferences prefs) throws IOException, JSONException {
        return fromJson(prefs, new String(Files.readAllBytes(saved().toPath()), StandardCharsets.UTF_8));
    }

    /** As after installing: the side menu is shown everywhere, no rule is left in the system. */
    static void resetAll(Context context, SharedPreferences prefs) {
        String lastMode = prefs.getString(Prefs.LAST_MODE, null);
        SharedPreferences.Editor editor = prefs.edit().clear()
                .putStringSet(Prefs.MENU_HIDDEN_IN, new TreeSet<>())
                // Nothing is left of an older version, see BarPrefs.migrate.
                .putBoolean(Prefs.BAR_CLOSER, true);
        if (lastMode != null) {
            editor.putString(Prefs.LAST_MODE, lastMode);
        }
        editor.apply();
        SideMenu.showEverywhere(context, prefs);
        DiagLog.add("Все настройки сброшены");
    }
}
