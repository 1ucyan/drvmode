package com.haval.modebar;

import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

/**
 * The head unit's engineering menu, where debugging over the network is switched on. Only its package is
 * known, so the system is asked which of its screens is the main one; no other screen is ever opened.
 */
final class EngineerMenu {
    static final String PACKAGE = "com.gwm.engineermode";

    private EngineerMenu() {}

    static boolean open(Context context) {
        ComponentName main = main(context.getPackageManager());
        if (main == null) {
            DiagLog.add("Инженерное меню: главный экран не найден");
            return false;
        }
        try {
            context.startActivity(new Intent(Intent.ACTION_MAIN).setComponent(main)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            DiagLog.add("Инженерное меню: " + main.getShortClassName());
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            DiagLog.add("Инженерное меню не открылось: " + e);
            return false;
        }
    }

    private static ComponentName main(PackageManager packages) {
        Intent launch = packages.getLaunchIntentForPackage(PACKAGE);
        if (launch != null && launch.getComponent() != null) {
            return launch.getComponent();
        }
        for (ResolveInfo info : packages.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).setPackage(PACKAGE), 0)) {
            if (info.activityInfo.exported) {
                return new ComponentName(PACKAGE, info.activityInfo.name);
            }
        }
        return null;
    }

    /** For the diagnostics: the screens other apps may open. */
    static String describe(Context context) {
        PackageManager packages = context.getPackageManager();
        PackageInfo info;
        try {
            info = packages.getPackageInfo(PACKAGE, PackageManager.GET_ACTIVITIES);
        } catch (PackageManager.NameNotFoundException e) {
            return "не установлено";
        }
        ComponentName main = main(packages);
        StringBuilder text = new StringBuilder("главный экран ")
                .append(main == null ? "не найден" : main.getClassName()).append("; открытые экраны:");
        if (info.activities != null) {
            for (ActivityInfo screen : info.activities) {
                if (screen.exported) {
                    text.append(' ').append(screen.name);
                    if (screen.permission != null) {
                        text.append(" (").append(screen.permission).append(')');
                    }
                }
            }
        }
        return text.toString();
    }
}
