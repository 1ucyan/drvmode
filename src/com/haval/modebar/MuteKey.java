package com.haval.modebar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.Binder;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;

/**
 * Keeps the sound on during a double press of Mute.
 *
 * The head unit's "hardkey_service" asks a default listener of a button before it does its own work.
 * While a double press has an action, this listener takes Mute for itself: a second press within
 * WheelKey.DOUBLE_MS means the action, without one the sound is muted or unmuted from here.
 * Without a double action, without access to the service, during a call, or once muting from here has
 * failed, the button is the car's own, as before.
 */
final class MuteKey {
    /** Longer than WheelKey waits, so that a double press can never mute as well. */
    static final long SINGLE_MS = WheelKey.DOUBLE_MS + 60;
    static final long CONFIRM_MS = 800;

    private static final String SERVICE = "hardkey_service";
    private static final String DESCRIPTOR = "com.gwm.app.hardkey.IHardKeyService";
    private static final String LISTENER_DESCRIPTOR = "com.gwm.app.hardkey.IHardKeyListener";
    private static final String SERVICE_STARTED = "com.gwm.intent.action.HARDKEY_SERVICE_START";
    private static final int TX_REGISTER_DEFAULT = 1;
    private static final int TX_UNREGISTER_DEFAULT = 2;
    private static final int TX_ON_KEY = 1;
    private static final long RETRY_MS = 5000;
    private static final int RETRIES = 24;

    interface Sound {
        void setMuted(boolean muted);
    }

    private final Context context;
    private final Sound sound;
    private final AudioManager audio;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final HandlerThread thread = new HandlerThread("hardkey");
    private final Handler worker;
    private final Runnable connect = this::connect;
    private final Runnable single = this::onSingle;
    private final Runnable confirm = this::onConfirmTime;
    private final IBinder.DeathRecipient death = this::onServiceDied;
    private final BroadcastReceiver started = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            worker.post(() -> {
                service = null;
                retries = 0;
                reconnect(0);
            });
        }
    };

    /** The service asks on a thread of its own and waits for the answer, so this must be quick. */
    private final Binder listener = new Binder() {
        /** The press now going on was taken at its start. */
        private volatile boolean taken;

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code != TX_ON_KEY) {
                return super.onTransact(code, data, reply, flags);
            }
            data.enforceInterface(LISTENER_DESCRIPTOR);
            boolean mine = false;
            if (data.readInt() != 0) {
                int action = data.readInt();
                int key = data.readInt();
                if (key == WheelButton.MUTE.code) {
                    if (action == WheelKey.DOWN) {
                        taken = active && audio.getMode() == AudioManager.MODE_NORMAL;
                    }
                    mine = taken;
                    if (mine) {
                        main.post(() -> onKey(action));
                    }
                }
            }
            if (reply != null) {
                reply.writeNoException();
                reply.writeInt(mine ? 1 : 0);
            }
            return true;
        }
    };

    // Used on the worker thread only.
    private IBinder service;
    private int retries;

    private volatile boolean active;
    private volatile boolean registered;

    // Used on the main thread only.
    private boolean wanted;
    private boolean linked;
    private boolean failed;
    private boolean closed;
    /** A short press has ended and may turn out to be the first of two. */
    private boolean waiting;
    private boolean second;
    private Boolean muted;
    /** What the sound was asked to be and is not yet, or null. */
    private Boolean asked;
    private boolean triedStream;

    MuteKey(Context context, Sound sound) {
        this.context = context;
        this.sound = sound;
        audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        thread.start();
        worker = new Handler(thread.getLooper());
        context.registerReceiver(started, new IntentFilter(SERVICE_STARTED));
    }

    void close() {
        closed = true;
        active = false;
        context.unregisterReceiver(started);
        main.removeCallbacksAndMessages(null);
        worker.removeCallbacksAndMessages(null);
        worker.post(this::disconnect);
        thread.quitSafely();
    }

    /** Whether a double press has an action now. */
    void setWanted(boolean wanted) {
        if (this.wanted != wanted) {
            this.wanted = wanted;
            failed = false;
            update();
        }
    }

    /** Without the adapter neither a double press is seen nor the sound can be muted. */
    void setLinked(boolean linked) {
        this.linked = linked;
        if (!linked) {
            muted = null;
        }
        update();
    }

    /** The car reported whether the sound is muted. */
    void onMuted(String value) {
        muted = "1".equals(value);
        if (muted.equals(asked)) {
            asked = null;
            main.removeCallbacks(confirm);
        }
    }

    /** One line for the diagnostics. */
    String state() {
        return !wanted ? "не нужен, двойное нажатие не назначено"
                : failed ? "звук не переключился, кнопка возвращена машине"
                : registered ? "работает" : "нет доступа к службе кнопок";
    }

    private void update() {
        boolean now = wanted && linked && !failed && !closed;
        active = now;
        worker.removeCallbacks(connect);
        worker.post(now ? () -> {
            retries = 0;
            connect();
        } : this::disconnect);
    }

    private void onKey(int action) {
        if (closed) {
            return;
        }
        if (action == WheelKey.DOWN) {
            second = waiting;
            waiting = false;
            main.removeCallbacks(single);
        } else if (action == WheelKey.UP && !second) {
            waiting = true;
            main.postDelayed(single, SINGLE_MS);
        }
    }

    private void onSingle() {
        waiting = false;
        boolean target = !(asked != null ? asked : muted != null && muted);
        asked = target;
        triedStream = false;
        DiagLog.add("Mute: звук " + (target ? "выключить" : "включить"));
        sound.setMuted(target);
        main.removeCallbacks(confirm);
        main.postDelayed(confirm, CONFIRM_MS);
    }

    /** The car did not report the change: another way once, then the button goes back to the car. */
    private void onConfirmTime() {
        if (asked == null) {
            return;
        }
        if (!triedStream) {
            triedStream = true;
            DiagLog.add("Mute: адаптер не подтвердил, пробую системный звук");
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    asked ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE, 0);
            main.postDelayed(confirm, CONFIRM_MS);
            return;
        }
        asked = null;
        failed = true;
        DiagLog.add("Mute: звук не переключился, кнопка возвращена машине");
        update();
    }

    private void onServiceDied() {
        worker.post(() -> {
            DiagLog.add("Служба кнопок руля перезапустилась");
            service = null;
            registered = false;
            retries = 0;
            reconnect(RETRY_MS);
        });
    }

    private void reconnect(long delay) {
        worker.removeCallbacks(connect);
        worker.postDelayed(connect, delay);
    }

    private void connect() {
        if (service != null || !active) {
            return;
        }
        try {
            IBinder found = (IBinder) Class.forName("android.os.ServiceManager")
                    .getMethod("getService", String.class).invoke(null, SERVICE);
            if (found != null) {
                call(found, TX_REGISTER_DEFAULT);
                found.linkToDeath(death, 0);
                service = found;
                registered = true;
                DiagLog.add("Mute: перехват включён");
                return;
            }
            if (retries == 0) {
                DiagLog.add("Mute: служба кнопок руля недоступна");
            }
        } catch (ReflectiveOperationException | RemoteException | RuntimeException e) {
            if (retries == 0) {
                DiagLog.add("Mute: перехват не включился: " + e);
            }
        }
        if (++retries < RETRIES) {
            reconnect(RETRY_MS);
        }
    }

    private void disconnect() {
        if (service == null) {
            return;
        }
        try {
            service.unlinkToDeath(death, 0);
            call(service, TX_UNREGISTER_DEFAULT);
        } catch (RemoteException | RuntimeException e) {
            DiagLog.add("Mute: перехват не снялся: " + e);
        }
        service = null;
        registered = false;
        DiagLog.add("Mute: перехват выключен");
    }

    private void call(IBinder target, int code) throws RemoteException {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeString(context.getPackageName());
            if (code == TX_REGISTER_DEFAULT) {
                data.writeIntArray(new int[] {WheelButton.MUTE.code});
            }
            data.writeStrongBinder(listener);
            target.transact(code, data, reply, 0);
            reply.readException();
        } finally {
            data.recycle();
            reply.recycle();
        }
    }
}
