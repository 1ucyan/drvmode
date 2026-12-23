package com.haval.modebar;

import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.provider.Settings;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Installed apps. */
final class Apps {
    static final class App {
        final String packageName;
        final String label;
        final boolean system;

        App(PackageManager packages, ApplicationInfo info) {
            packageName = info.packageName;
            label = String.valueOf(packages.getApplicationLabel(info));
            system = (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
        }

        private App(String packageName, String label) {
            this.packageName = packageName;
            this.label = label;
            system = true;
        }
    }

    private static final String[] LAUNCHERS =
            {Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER};

    /** Android's own settings: the head unit keeps them out of its lists, but their main screen opens by name. */
    static final String ANDROID_SETTINGS = "com.android.settings";
    private static final ComponentName ANDROID_SETTINGS_SCREEN =
            new ComponentName(ANDROID_SETTINGS, "com.android.settings.Settings");

    private Apps() {}

    /** Sorted by name; a list to choose from has the settings of Android first. Reads every app's resources, so not for the main thread. */
    static List<App> load(Context context, boolean onlyWithScreen) {
        PackageManager packages = context.getPackageManager();
        Map<String, ApplicationInfo> found = new TreeMap<>();
        if (onlyWithScreen) {
            for (String category : LAUNCHERS) {
                Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(category);
                for (ResolveInfo info : packages.queryIntentActivities(intent, 0)) {
                    found.put(info.activityInfo.packageName, info.activityInfo.applicationInfo);
                }
            }
        } else {
            for (ApplicationInfo info : packages.getInstalledApplications(0)) {
                found.put(info.packageName, info);
            }
        }
        List<App> apps = new ArrayList<>();
        for (ApplicationInfo info : found.values()) {
            apps.add(new App(packages, info));
        }
        Collator collator = Collator.getInstance();
        apps.sort((a, b) -> collator.compare(a.label, b.label));
        if (onlyWithScreen && hasAndroidSettings(packages)) {
            apps.removeIf(app -> app.packageName.equals(ANDROID_SETTINGS));
            apps.add(0, new App(ANDROID_SETTINGS, context.getString(R.string.android_settings)));
        }
        return apps;
    }

    private static boolean hasAndroidSettings(PackageManager packages) {
        try {
            packages.getActivityInfo(ANDROID_SETTINGS_SCREEN, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Null when the app is not installed. */
    static Drawable icon(Context context, String packageName) {
        try {
            return context.getPackageManager().getApplicationIcon(packageName);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    static String label(Context context, String packageName) {
        if (packageName.equals(ANDROID_SETTINGS)) {
            return context.getString(R.string.android_settings);
        }
        PackageManager packages = context.getPackageManager();
        try {
            return String.valueOf(
                    packages.getApplicationLabel(packages.getApplicationInfo(packageName, 0)));
        } catch (PackageManager.NameNotFoundException e) {
            return packageName;
        }
    }

    /** The main page, even if another one was left open. */
    static void openAndroidSettings(Context context) {
        int flags = Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP;
        for (Intent intent : new Intent[] {
                new Intent(Intent.ACTION_MAIN).setComponent(ANDROID_SETTINGS_SCREEN),
                new Intent(Settings.ACTION_SETTINGS).setPackage(ANDROID_SETTINGS)}) {
            try {
                context.startActivity(intent.addFlags(flags));
                return;
            } catch (ActivityNotFoundException | SecurityException e) {
                DiagLog.add("Настройки Android не открылись: " + e);
            }
        }
        Toast.makeText(context, R.string.toast_no_android_settings, Toast.LENGTH_LONG).show();
    }

    static void launch(Context context, String packageName) {
        if (packageName.equals(ANDROID_SETTINGS)) {
            openAndroidSettings(context);
            return;
        }
        PackageManager packages = context.getPackageManager();
        Intent intent = packages.getLaunchIntentForPackage(packageName);
        if (intent == null) {
            intent = packages.getLeanbackLaunchIntentForPackage(packageName);
        }
        try {
            if (intent != null) {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            }
        } catch (ActivityNotFoundException | SecurityException e) {
            // Reported below, like an app that has been removed.
        }
        Toast.makeText(context, context.getString(R.string.toast_not_started, label(context, packageName)),
                Toast.LENGTH_LONG).show();
    }
}
