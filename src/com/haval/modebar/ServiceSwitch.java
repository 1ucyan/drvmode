package com.haval.modebar;

import android.Manifest;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;

/** Switches the app's accessibility service on, leaving other apps' services as they are. */
final class ServiceSwitch {
    private static final long RESTART_MS = 700;

    private ServiceSwitch() {}

    static boolean isAllowed(Context context) {
        return context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    static void enable(Context context) {
        List<String> services = enabledServices(context);
        if (without(services, context).size() == services.size()) {
            services.add(self(context).flattenToString());
            save(context, services);
        }
    }

    /** After the permission has been granted: the running service uses it, a stopped one is started. */
    static void start(Context context) {
        ModeBarService service = ModeBarService.running();
        if (service != null) {
            service.onAllowed();
        } else {
            restart(context);
        }
    }

    /** For a service that is listed as enabled but was not started: off, then on again. */
    static void restart(Context context) {
        Context app = context.getApplicationContext();
        save(app, without(enabledServices(app), app));
        new Handler(Looper.getMainLooper()).postDelayed(() -> enable(app), RESTART_MS);
    }

    /** Switched on in Android's settings, whether or not it has been started yet. */
    static boolean isEnabled(Context context) {
        List<String> services = enabledServices(context);
        return without(services, context).size() < services.size();
    }

    static ComponentName self(Context context) {
        return new ComponentName(context, ModeBarService.class);
    }

    private static List<String> enabledServices(Context context) {
        String value = Settings.Secure.getString(
                context.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        List<String> services = new ArrayList<>();
        for (String service : value == null ? new String[0] : value.split(":")) {
            if (!service.isEmpty()) {
                services.add(service);
            }
        }
        return services;
    }

    private static List<String> without(List<String> services, Context context) {
        List<String> others = new ArrayList<>();
        for (String service : services) {
            if (!self(context).equals(ComponentName.unflattenFromString(service))) {
                others.add(service);
            }
        }
        return others;
    }

    private static void save(Context context, List<String> services) {
        ContentResolver resolver = context.getContentResolver();
        Settings.Secure.putString(
                resolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                TextUtils.join(":", services));
        Settings.Secure.putInt(
                resolver, Settings.Secure.ACCESSIBILITY_ENABLED, services.isEmpty() ? 0 : 1);
    }
}
