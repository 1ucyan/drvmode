package com.haval.modebar;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

final class BuildInfo {
    private BuildInfo() {}

    /** Whether it has been installed over another version. */
    static boolean isUpdated(Context context) {
        try {
            PackageInfo own = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return own.lastUpdateTime > own.firstInstallTime;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    static String version(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }
}
