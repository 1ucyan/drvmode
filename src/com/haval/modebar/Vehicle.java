package com.haval.modebar;

import android.os.Binder;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;

/**
 * Talks to the head unit's "gwm_adapter" system service.
 *
 * All calls run on a worker thread, all callbacks arrive on the main thread. The link is restored
 * by itself when the service starts late or restarts.
 */
final class Vehicle {
    static final String KEY_DRIVE_MODE = "car.drive_setting.drive_mode";
    /** "1" while the reversing or surround-view camera is on screen. */
    static final String KEY_CAMERA = "sys.avm.preview_status";
    /** Ignition: "0" off, "1" accessories, "2" on, "3" starting, as the adapter's own code reads it. */
    static final String KEY_POWER = "car.basic.power_mode";
    /**
     * The car's own "Сохранять режим вождения". The adapter of this head unit knows it; the name is
     * built like the drive mode's own, the second spelling is the one other GWM head units use.
     */
    static final String KEY_MODE_MEMORY = "car.drive_setting.drive_mode_memory";
    static final String KEY_MODE_MEMORY_OTHER = "car.drive.setting.drive_mode_memory";

    /** Steering wheel buttons, "[button,action]". Only changes count: a value read is an old press. */
    static final String KEY_WHEEL = "sys.other.keyevent_notify";
    /** "1" opens the surround-view camera, "0" closes it. */
    static final String KEY_CAMERA_ACTION = "sys.avm.preview_control_action";

    static final String KEY_GEAR = "car.basic.gear_status";
    /** As the car's own settings app has it: ID_GEAR_STATUS_P. */
    static final String GEAR_PARK = "3";
    static final String KEY_SPEED = "car.basic.vehicle_speed";
    /**
     * Below this speed, in any gear, the seat screen of the car's own settings app lets the seat be moved.
     * Neither the adapter nor anything behind it is known to check that, so this app has to.
     */
    private static final float SEAT_SPEED_LIMIT = 7;
    /** The driver's seat memory. Only the codes of SeatSlot may be written: 1, 2 and 3 save the place. */
    private static final String KEY_SEAT = "car.comfort.setting.chair_mem_posn_set_swt";
    /** "1" while the media sound is muted; writing it mutes or unmutes. */
    static final String KEY_MUTE = "sys.settings.audio.media_mute_state";

    interface Listener {
        void onLinkChanged(boolean linked);

        void onValue(String key, String value);
    }

    /** How a request to the car ended. */
    enum Result {
        /** The adapter is not there or failed to answer. */
        NO_LINK,
        /** The adapter answered and turned the value down. */
        REFUSED,
        /** The seat was not asked to move: the car is not in P or does not stand. */
        NOT_PARKED,
        /** The seat was not asked to move: the car goes faster than the head unit's own screen allows. */
        TOO_FAST,
        ACCEPTED
    }

    interface SetCallback {
        void onResult(Result result);
    }

    private static final String TAG = "ModeBar";
    private static final String SERVICE = "gwm_adapter";
    private static final String DESCRIPTOR = "com.gwm.android.adapter.IGwmAdapterService";
    private static final String LISTENER_DESCRIPTOR = "com.gwm.android.adapter.IDataChangedListener";
    private static final int TX_GET = 1;
    private static final int TX_SET = 2;
    private static final int TX_REGISTER = 3;
    private static final int TX_UNREGISTER = 4;
    private static final int TX_ON_CHANGED = 1;

    /**
     * Writing needs SET_DATA, which only system apps hold. The adapter checks it against the package
     * name inside the request, so the request names the factory vehicle app, as DriveMod does.
     */
    private static final String WRITER_PACKAGE = "com.gwm.app.vehicle.center";

    private static final String[] KEYS = {KEY_DRIVE_MODE, KEY_CAMERA};
    /**
     * Asked for one by one: if this head unit does not know one of them, a refusal must not cost the
     * drive mode, the camera or the others.
     */
    private static final String[] EXTRA_KEYS = {KEY_POWER, KEY_MODE_MEMORY, KEY_MODE_MEMORY_OTHER, KEY_WHEEL,
            KEY_GEAR, KEY_MUTE};
    private static final long RETRY_MS = 3000;

    private final String packageName;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final HandlerThread thread = new HandlerThread("vehicle");
    private final Runnable connect = this::connect;
    private final IBinder.DeathRecipient death = this::onAdapterDied;
    private Handler worker;
    private IBinder adapter;

    private final Binder changes = new Changes();
    private final Binder[] extraChanges = new Binder[EXTRA_KEYS.length];

    private final class Changes extends Binder {
        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                throws RemoteException {
            if (code != TX_ON_CHANGED) {
                return super.onTransact(code, data, reply, flags);
            }
            data.enforceInterface(LISTENER_DESCRIPTOR);
            String key = data.readString();
            String value = data.readString();
            // Through the worker, so that an older value being read there cannot arrive later.
            worker.post(() -> publish(key, value));
            return true;
        }
    }

    Vehicle(String packageName, Listener listener) {
        this.packageName = packageName;
        this.listener = listener;
    }

    void start() {
        thread.start();
        worker = new Handler(thread.getLooper());
        worker.post(connect);
    }

    void stop() {
        worker.removeCallbacks(connect);
        worker.post(() -> {
            if (adapter != null) {
                adapter.unlinkToDeath(death, 0);
                try {
                    unsubscribe(changes);
                    for (Binder extra : extraChanges) {
                        if (extra != null) {
                            unsubscribe(extra);
                        }
                    }
                } catch (RemoteException | RuntimeException e) {
                    Log.w(TAG, "unsubscribe failed", e);
                }
                adapter = null;
            }
        });
        thread.quitSafely();
        main.removeCallbacksAndMessages(null);
    }

    void setMode(DriveMode mode, SetCallback callback) {
        set(KEY_DRIVE_MODE, mode.code, callback);
    }

    void set(String key, String value, SetCallback callback) {
        worker.post(() -> {
            Result result = Result.NO_LINK;
            if (adapter != null) {
                try {
                    result = write(key, value) ? Result.ACCEPTED : Result.REFUSED;
                } catch (RemoteException | RuntimeException e) {
                    Log.e(TAG, "set failed", e);
                    DiagLog.add("Запись " + key + " не удалась: " + e);
                }
            }
            Log.i(TAG, "set " + key + "=" + value + " " + result);
            DiagLog.add("Запись " + key + "=" + value + ": " + result);
            Result done = result;
            main.post(() -> callback.onResult(done));
        });
    }

    /**
     * Moves the seat to a saved place, if the car says at this moment that it is in P and stands or, without
     * onlyParked, that it is slow enough for the head unit's own rule.
     */
    void recallSeat(SeatSlot slot, boolean onlyParked, SetCallback callback) {
        worker.post(() -> {
            Result result = Result.NO_LINK;
            String state = "";
            if (adapter != null) {
                try {
                    String[] now = read(new String[] {KEY_GEAR, KEY_SPEED});
                    state = now == null ? "нет данных" : String.join(", ", now);
                    result = onlyParked && !isParked(now) ? Result.NOT_PARKED
                            : !onlyParked && !isSlow(now) ? Result.TOO_FAST
                            : write(KEY_SEAT, slot.recallCode) ? Result.ACCEPTED : Result.REFUSED;
                } catch (RemoteException | RuntimeException e) {
                    Log.e(TAG, "recallSeat failed", e);
                    state = e.toString();
                }
            }
            DiagLog.add("Память кресла, код " + slot.recallCode + ": " + result
                    + " (передача и скорость: " + state + (onlyParked ? "" : "; по правилам ГУ") + ")");
            Result done = result;
            main.post(() -> callback.onResult(done));
        });
    }

    private static boolean isParked(String[] gearAndSpeed) {
        return speed(gearAndSpeed) == 0 && GEAR_PARK.equals(gearAndSpeed[0]);
    }

    private static boolean isSlow(String[] gearAndSpeed) {
        float speed = speed(gearAndSpeed);
        return speed >= 0 && speed < SEAT_SPEED_LIMIT;
    }

    /** NaN, which is neither zero nor below any limit, when the car did not tell. */
    private static float speed(String[] gearAndSpeed) {
        if (gearAndSpeed == null || gearAndSpeed.length < 2 || gearAndSpeed[1] == null) {
            return Float.NaN;
        }
        try {
            return Float.parseFloat(gearAndSpeed[1]);
        } catch (NumberFormatException e) {
            return Float.NaN;
        }
    }

    private void connect() {
        try {
            IBinder found = (IBinder) Class.forName("android.os.ServiceManager")
                    .getMethod("getService", String.class)
                    .invoke(null, SERVICE);
            if (found != null) {
                found.linkToDeath(death, 0);
                adapter = found;
                if (!subscribe(KEYS, changes)) {
                    Log.w(TAG, "subscription refused");
                    DiagLog.add("Адаптер отказал в подписке на режим и камеру");
                }
                main.post(() -> listener.onLinkChanged(true));
                publishAll(KEYS);
                for (int i = 0; i < EXTRA_KEYS.length; i++) {
                    String[] one = {EXTRA_KEYS[i]};
                    try {
                        if (extraChanges[i] == null) {
                            extraChanges[i] = new Changes();
                        }
                        if (!subscribe(one, extraChanges[i])) {
                            DiagLog.add("Адаптер отказал в подписке на " + one[0]);
                        }
                        if (!KEY_WHEEL.equals(one[0])) {
                            publishAll(one);
                        }
                    } catch (RemoteException | RuntimeException e) {
                        DiagLog.add(one[0] + " недоступен: " + e);
                    }
                }
                return;
            }
            Log.w(TAG, SERVICE + " is not running yet");
        } catch (ReflectiveOperationException | RemoteException | RuntimeException e) {
            Log.e(TAG, "connect failed", e);
            DiagLog.add("Связь с адаптером не установлена: " + e);
            if (adapter != null) {
                adapter.unlinkToDeath(death, 0);
                adapter = null;
                main.post(() -> listener.onLinkChanged(false));
            }
        }
        worker.postDelayed(connect, RETRY_MS);
    }

    private void onAdapterDied() {
        worker.post(() -> {
            Log.w(TAG, SERVICE + " died");
            DiagLog.add("Адаптер машины перезапустился");
            adapter = null;
            main.post(() -> listener.onLinkChanged(false));
            worker.removeCallbacks(connect);
            worker.postDelayed(connect, RETRY_MS);
        });
    }

    private void publishAll(String[] keys) throws RemoteException {
        String[] values = read(keys);
        for (int i = 0; values != null && i < values.length && i < keys.length; i++) {
            publish(keys[i], values[i]);
        }
    }

    private void publish(String key, String value) {
        Log.i(TAG, key + "=" + value);
        main.post(() -> listener.onValue(key, value));
    }

    private String[] read(String[] keys) throws RemoteException {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            writeRequest(data, packageName, keys, null, 1);
            adapter.transact(TX_GET, data, reply, 0);
            reply.readException();
            return reply.createStringArray();
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private boolean write(String key, String value) throws RemoteException {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            writeRequest(data, WRITER_PACKAGE, new String[] {key}, new String[] {value}, 0);
            adapter.transact(TX_SET, data, reply, 0);
            reply.readException();
            return reply.readInt() != 0;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    /** The adapter's RequestData: package, keys, values, sync flag, after a "not null" marker. */
    private static void writeRequest(
            Parcel data, String caller, String[] keys, String[] values, int sync) {
        data.writeInterfaceToken(DESCRIPTOR);
        data.writeInt(1);
        data.writeString(caller);
        data.writeStringArray(keys);
        data.writeStringArray(values);
        data.writeInt(sync);
    }

    private boolean subscribe(String[] keys, Binder listener) throws RemoteException {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeString(packageName);
            data.writeStringArray(keys);
            data.writeStrongBinder(listener);
            adapter.transact(TX_REGISTER, data, reply, 0);
            reply.readException();
            return reply.readInt() != 0;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private void unsubscribe(Binder listener) throws RemoteException {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeString(packageName);
            data.writeStrongBinder(listener);
            adapter.transact(TX_UNREGISTER, data, reply, 0);
            reply.readException();
        } finally {
            data.recycle();
            reply.recycle();
        }
    }
}
