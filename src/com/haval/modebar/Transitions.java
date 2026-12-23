package com.haval.modebar;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

/**
 * Changes for a moment how fast the system shows and hides the windows of apps ("transition animation
 * scale"). Needs WRITE_SECURE_SETTINGS; without it nothing changes. The user's own value is written
 * down first, so that it comes back even if the app is stopped in between.
 */
final class Transitions {
    /** An opening window is as good as invisible for its first tenths of a second. */
    static final String SLOW = "10";
    static final String INSTANT = "0";

    private static final String KEY = Settings.Global.TRANSITION_ANIMATION_SCALE;
    private static final String CHANGED = "changed";
    private static final String WAS = "was";

    private final Context context;
    private final ContentResolver resolver;
    private final SharedPreferences store;

    Transitions(Context context) {
        this.context = context;
        resolver = context.getContentResolver();
        store = context.getSharedPreferences("transitions", Context.MODE_PRIVATE);
        restore();
    }

    void set(String scale) {
        if (!ServiceSwitch.isAllowed(context)) {
            return;
        }
        if (!store.getBoolean(CHANGED, false)) {
            // Must be on disk before the setting changes.
            boolean saved = store.edit().putBoolean(CHANGED, true)
                    .putString(WAS, Settings.Global.getString(resolver, KEY)).commit();
            if (!saved) {
                return;
            }
        }
        put(scale);
    }

    void restore() {
        if (store.getBoolean(CHANGED, false) && put(store.getString(WAS, null))) {
            store.edit().clear().apply();
        }
    }

    private boolean put(String scale) {
        try {
            return Settings.Global.putString(resolver, KEY, scale);
        } catch (SecurityException e) {
            DiagLog.add("Скорость анимации не изменилась: " + e);
            return false;
        }
    }
}
