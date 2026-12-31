package com.haval.modebar;

import android.content.ComponentName;
import android.content.Context;
import android.media.browse.MediaBrowser;
import android.media.session.MediaController;
import android.os.Bundle;
import android.os.Handler;
import android.os.ResultReceiver;
import android.os.SystemClock;

/**
 * The factory radio service, the one its own screen talks to: a media browser service that lets every app in and takes
 * its commands through the session. It is called at the first command only and wakes up by that.
 */
final class RadioLink implements Radio.Link {
    static final ComponentName SERVICE = new ComponentName("com.gwm.app.media.server.radio",
            "com.gwm.app.media.server.radio.service.MediaRadioService");
    /** A command that has waited longer is not wanted any more. */
    static final long STALE_MS = Radio.SERVICE_MS;

    private final Context context;
    private final Handler handler;
    private MediaBrowser browser;
    private MediaController controller;
    /** Since when the browser has been trying, uptime. */
    private long since;
    private String waiting;
    private Bundle waitingExtras;
    private long waitingSince;

    RadioLink(Context context, Handler handler) {
        this.context = context;
        this.handler = handler;
    }

    @Override
    public void send(String command, Bundle extras) {
        if (controller != null) {
            deliver(command, extras);
            return;
        }
        waiting = command;
        waitingExtras = extras;
        waitingSince = SystemClock.uptimeMillis();
        if (browser == null || waitingSince - since > STALE_MS) {
            connect();
        }
    }

    private void connect() {
        disconnect();
        since = SystemClock.uptimeMillis();
        try {
            browser = new MediaBrowser(context, SERVICE, new Answer(), null);
            browser.connect();
        } catch (RuntimeException e) {
            DiagLog.add("Служба радио: " + e);
            browser = null;
        }
    }

    private final class Answer extends MediaBrowser.ConnectionCallback {
        @Override
        public void onConnected() {
            DiagLog.add("Служба радио: связь есть");
            try {
                controller = new MediaController(context, browser.getSessionToken());
            } catch (RuntimeException e) {
                DiagLog.add("Служба радио: " + e);
                return;
            }
            String command = waiting;
            waiting = null;
            if (command != null && SystemClock.uptimeMillis() - waitingSince <= STALE_MS) {
                deliver(command, waitingExtras);
            }
        }

        /** The service has gone; the next command calls it anew. */
        @Override
        public void onConnectionSuspended() {
            DiagLog.add("Служба радио: связь прервана");
            disconnect();
        }

        @Override
        public void onConnectionFailed() {
            DiagLog.add("Служба радио: связь не установлена");
            disconnect();
        }
    }

    private void deliver(String command, Bundle extras) {
        try {
            // Without a receiver the service does not check the frequency.
            controller.sendCommand(command, extras, new ResultReceiver(handler) {
                @Override
                protected void onReceiveResult(int code, Bundle data) {
                    if (data != null) {
                        // Unpacked, or the log would only have its size.
                        data.size();
                    }
                    DiagLog.add("Служба радио ответила: " + data);
                }
            });
        } catch (RuntimeException e) {
            DiagLog.add("Служба радио: " + e);
            disconnect();
        }
    }

    private void disconnect() {
        controller = null;
        if (browser != null) {
            MediaBrowser old = browser;
            browser = null;
            old.disconnect();
        }
    }

    @Override
    public void close() {
        waiting = null;
        disconnect();
    }
}
