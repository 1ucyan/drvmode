package com.haval.modebar;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;

/**
 * The side menu's own drawings (ic_dock_*), read from SystemUI on the head unit itself, so that the
 * right size for its screen comes with them and nothing of GWM's is copied into the app.
 */
final class SystemIcons {
    /** Every drawing of the menu that has a "normal" state, in the menu's order. */
    static final String[] NAMES = {
            "task", "carsetting", "unlink", "link_android", "link_carplay", "navigation", "media", "home",
            "360", "setting"};
    static final int[] TITLES = {
            R.string.sys_icon_task, R.string.sys_icon_carsetting, R.string.sys_icon_unlink,
            R.string.sys_icon_link_android, R.string.sys_icon_link_carplay, R.string.sys_icon_navigation,
            R.string.sys_icon_media, R.string.sys_icon_home, R.string.sys_icon_360, R.string.sys_icon_setting};

    /** For tests, where there is no SystemUI. */
    interface Source {
        Drawable get(String file);
    }

    static Source source;

    private SystemIcons() {}

    /** The drawing as the menu shows it, darker while pressed; null where SystemUI has none. */
    static Drawable get(Context context, String name) {
        Drawable normal = load(context, "ic_dock_" + name + "_normal");
        if (normal == null) {
            return null;
        }
        Drawable pressed = load(context, "ic_dock_" + name + "_pressed");
        if (pressed == null) {
            return normal;
        }
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_pressed}, pressed);
        states.addState(new int[0], normal);
        return states;
    }

    static int title(String name) {
        for (int i = 0; i < NAMES.length; i++) {
            if (NAMES[i].equals(name)) {
                return TITLES[i];
            }
        }
        return 0;
    }

    private static Drawable load(Context context, String file) {
        if (source != null) {
            return source.get(file);
        }
        try {
            Resources resources = context.getPackageManager()
                    .getResourcesForApplication(SideMenuButtons.SYSTEM_UI);
            int id = resources.getIdentifier(file, "drawable", SideMenuButtons.SYSTEM_UI);
            return id == 0 ? null : resources.getDrawable(id, null);
        } catch (PackageManager.NameNotFoundException | Resources.NotFoundException e) {
            return null;
        }
    }
}
