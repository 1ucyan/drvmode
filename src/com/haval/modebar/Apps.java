package com.haval.modebar;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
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
    }

    private static final String[] LAUNCHERS =
            {Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER};

    private Apps() {}

    /** Sorted by name. Reads every app's resources, so not for the main thread. */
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
        return apps;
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
        PackageManager packages = context.getPackageManager();
        try {
            return String.valueOf(
                    packages.getApplicationLabel(packages.getApplicationInfo(packageName, 0)));
        } catch (PackageManager.NameNotFoundException e) {
            return packageName;
        }
    }

    static void launch(Context context, String packageName) {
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
