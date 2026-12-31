package com.haval.modebar;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.function.Supplier;

/**
 * The way to the car's own home screen out of any app. Android Auto is an app like any other: the home screen comes in
 * front of it. CarPlay is a window above all apps, and what changes under it does not make it leave. It gives the
 * screen away when a system window without the mark "above CarPlay" is shown and the app under it changes meanwhile,
 * so there is such a window for a moment, a dark veil, and an activity of ours on the way to the home screen: the home
 * screen may already be the app under CarPlay.
 */
final class CarHome {
    static final String CARPLAY = "com.gdc.carplay";
    static final String ANDROID_AUTO = "com.gwm.app.aap";
    private static final String CARPLAY_BIND = "gdc.intent.action.GDC_SERVICE_BIND";
    private static final String CARPLAY_SERVICE = "com.gdc.carplay.sdk.ICarPlayServiceBinder";
    private static final int GET_SCREEN_STATE = 23;
    /** The answer: CarPlay has the screen. */
    private static final int ACTIVE = 0;

    /** A service that runs answers at once; one that does not run is not started. */
    static final long ANSWER_MS = 300;
    /** From the veil to the change of the app under it. */
    static final long VEIL_MS = 400;
    static final long LOOK_MS = 200;
    /** The veil stays at least so long after the app has changed, and at most so long if CarPlay does not leave. */
    static final long LEAST_MS = 800;
    static final long MOST_MS = 3000;
    /** Until the home screen should be in front. */
    static final long CHECK_MS = 900;

    private final AccessibilityService service;
    private final WindowManager windows;
    private final Handler handler;
    private final Supplier<String> front;
    private IBinder carPlay;
    private ServiceConnection connection;
    private View veil;
    private boolean busy;
    /** CarPlay has not answered yet. */
    private boolean asking;

    /** @param front the app on the screen, without CarPlay */
    CarHome(AccessibilityService service, WindowManager windows, Handler handler, Supplier<String> front) {
        this.service = service;
        this.windows = windows;
        this.handler = handler;
        this.front = front;
    }

    void go() {
        if (busy) {
            return;
        }
        busy = true;
        asking = true;
        connection = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder binder) {
                carPlay = binder;
                decide();
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {
                carPlay = null;
            }
        };
        handler.postDelayed(decide, ANSWER_MS);
        try {
            // Without BIND_AUTO_CREATE: a CarPlay that does not run has nothing on the screen.
            if (!service.bindService(new Intent(CARPLAY_BIND).setPackage(CARPLAY), connection, 0)) {
                decide();
            }
        } catch (SecurityException e) {
            DiagLog.add("«Домой»: CarPlay не отвечает: " + e.getMessage());
            decide();
        }
    }

    private final Runnable decide = this::decide;

    private void decide() {
        if (!asking) {
            return;
        }
        asking = false;
        handler.removeCallbacks(decide);
        Boolean asked = hasScreen();
        boolean shown = asked != null ? asked : hasWindow();
        DiagLog.add("«Домой»: впереди " + front.get() + ", CarPlay " + (shown ? "на экране" : "не на экране")
                + (asked == null ? " (по окнам)" : ""));
        if (shown) {
            leaveCarPlay();
        } else {
            openHome();
        }
    }

    /** Null when CarPlay does not say. */
    private Boolean hasScreen() {
        if (carPlay == null) {
            return null;
        }
        Parcel question = Parcel.obtain();
        Parcel answer = Parcel.obtain();
        try {
            question.writeInterfaceToken(CARPLAY_SERVICE);
            if (!carPlay.transact(GET_SCREEN_STATE, question, answer, 0)) {
                return null;
            }
            answer.readException();
            return answer.readInt() == 0 ? null : (Boolean) (answer.readInt() == ACTIVE);
        } catch (RemoteException | RuntimeException e) {
            DiagLog.add("«Домой»: CarPlay не сказал, на экране ли он: " + e);
            return null;
        } finally {
            question.recycle();
            answer.recycle();
        }
    }

    private boolean hasWindow() {
        for (AccessibilityWindowInfo window : service.getWindows()) {
            AccessibilityNodeInfo root = window.getRoot();
            if (root != null && CARPLAY.contentEquals(String.valueOf(root.getPackageName()))) {
                return true;
            }
        }
        return false;
    }

    // ----- an ordinary app, Android Auto too -----

    private void openHome() {
        String before = front.get();
        boolean opened = Apps.openCarHome(service);
        if (!opened) {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME);
        }
        handler.postDelayed(() -> {
            if (!busy) {
                return;
            }
            String now = front.get();
            boolean stays = now != null && now.equals(before) && !Apps.isCarHome(now);
            DiagLog.add("«Домой»: теперь впереди " + now + (stays ? ", нажимаю «Домой» системы" : ""));
            if (stays && opened) {
                service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME);
            }
            finish();
        }, CHECK_MS);
    }

    // ----- CarPlay -----

    private void leaveCarPlay() {
        veil = new View(service);
        veil.setBackgroundColor(service.getColor(R.color.window));
        // It must take the focus: CarPlay yields to a window the user can answer, not to a mere sign.
        LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT,
                LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                LayoutParams.FLAG_LAYOUT_IN_SCREEN | LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.OPAQUE);
        params.setTitle("OneTap home");
        windows.addView(veil, params);
        handler.postDelayed(() -> {
            if (!busy) {
                return;
            }
            service.startActivity(new Intent(service, HomeActivity.class).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
            handler.postDelayed(() -> look(LEAST_MS), LEAST_MS);
        }, VEIL_MS);
    }

    private void look(long passed) {
        if (!busy) {
            return;
        }
        boolean stays = Boolean.TRUE.equals(hasScreen());
        if (stays && passed < MOST_MS) {
            handler.postDelayed(() -> look(passed + LOOK_MS), LOOK_MS);
            return;
        }
        removeVeil();
        DiagLog.add("«Домой»: CarPlay " + (stays ? "не отдал экран" : "отдал экран") + " за " + passed + " мс");
        handler.postDelayed(() -> {
            if (busy) {
                DiagLog.add("«Домой»: теперь впереди " + front.get() + ", CarPlay "
                        + (Boolean.TRUE.equals(hasScreen()) ? "на экране" : "не на экране"));
                finish();
            }
        }, CHECK_MS);
    }

    private void removeVeil() {
        if (veil != null) {
            windows.removeView(veil);
            veil = null;
        }
    }

    private void finish() {
        busy = false;
        asking = false;
        carPlay = null;
        if (connection != null) {
            try {
                service.unbindService(connection);
            } catch (IllegalArgumentException e) {
                // It was never bound.
            }
            connection = null;
        }
    }

    void close() {
        handler.removeCallbacks(decide);
        removeVeil();
        finish();
    }
}
