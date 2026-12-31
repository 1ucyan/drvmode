package com.haval.modebar;

import android.os.Binder;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;
import android.util.Log;

import java.util.Arrays;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Talks to the head unit's "gwm_adapter" system service.
 *
 * All calls run on a worker thread, all callbacks arrive on the main thread. The link is restored
 * by itself when the service starts late or restarts.
 */
final class Vehicle {
    static final String KEY_DRIVE_MODE = "car.drive_setting.drive_mode";
    /** The reversing or surround-view camera on screen, see isCameraOn. */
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
    static final String KEY_SEAT = "car.comfort.setting.chair_mem_posn_set_swt";
    /** The place the car's I Space app uses for a rest: "1" saves it, "2" moves the seat there. */
    static final String KEY_REST = "car.comfort.setting.chair_rest_set_swt";
    /** The seat's answer to a save: "1" done, "-1" not done, then "0" again. A recall has no answer. */
    static final String KEY_REST_ANSWER = "car.comfort.setting.chair_rest_set_swt_fb";
    private static final String REST_SAVE = "1";
    /**
     * I Space tells the car that its rest mode is open, "1", and closed, "2", and uses KEY_REST only in between.
     * Seen on the car on 25.12.2026: without this neither command works, and with the ignition off they do not
     * work even with it. The car locks its doors at "1", 0.4 s later; nothing in the head unit can unlock them.
     */
    static final String KEY_REST_MODE = "car.basic.app_mode_fb";
    private static final String REST_MODE_ON = "1";
    private static final String REST_MODE_OFF = "2";
    /** Between a change of the rest mode and the command for the seat. */
    static final long REST_MODE_MS = 500;
    /**
     * The same for a recall: half a second after the mode was opened the seat often did not move, but it did at
     * a second tap, some two seconds later. 2.5 s worked; a second is what the user asked for.
     */
    static final long REST_RECALL_MS = 1000;
    /**
     * How long the rest mode stays on after a save. After a recall it is not closed by time: at "2" the seat goes
     * back to where it was before the recall (seen on the car on 26.12.2026, no other command was on the bus).
     * It is closed when another place is chosen. I Space also closes it when the ignition goes off and when the car
     * leaves P; here it stays: the seat would move under the driver, who may long have put it elsewhere with its own
     * buttons, and the car tells nothing of those (seen on 30.12.2026: at ignition off it went to place 4).
     */
    static final long REST_AFTER_SAVE_MS = 3000;
    /** The car's own comfort entry: "1" on, "0" off. */
    static final String KEY_COMFORT = "car.comfort_setting.seat_welcome_config";
    /** The adaptive cruise control, see Cruise. */
    static final String KEY_CRUISE = "car.intelligent_driving_info.acc_state";
    /** "1" while the media sound is muted; writing it mutes or unmutes. */
    static final String KEY_MUTE = "sys.settings.audio.media_mute_state";

    /** "0" is closed. "1" is opened with a button, "3" by the reverse gear on some cars; "2" was not seen. */
    static boolean isCameraOn(String value) {
        return "1".equals(value) || "2".equals(value) || "3".equals(value);
    }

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
        /** Place 4 was not asked for: the car takes that only with the ignition on. */
        IGNITION_OFF,
        /** The seat was not asked to move: the car goes faster than the head unit's own screen allows. */
        TOO_FAST,
        ACCEPTED
    }

    /** Remembers over a restart of the app that the seat is held in place 4. */
    interface RestMemory {
        boolean isHeld();

        void setHeld(boolean held);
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
            KEY_GEAR, KEY_MUTE, KEY_REST_ANSWER, KEY_COMFORT, KEY_CRUISE};
    private static final String[] SINGLE_KEYS = Stream.of(Arrays.stream(EXTRA_KEYS), CarButton.keys().stream(),
            Arrays.stream(Radio.KEYS)).flatMap(keys -> keys).toArray(String[]::new);
    private static final long RETRY_MS = 3000;

    private final String packageName;
    private final Listener listener;
    private final RestMemory memory;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final HandlerThread thread = new HandlerThread("vehicle");
    private final Runnable connect = this::connect;
    private final Runnable endRest = this::endRest;
    private final Runnable openRest = () -> sayRestMode(REST_MODE_ON);
    private final IBinder.DeathRecipient death = this::onAdapterDied;
    private Handler worker;
    private IBinder adapter;
    /** The car has been told that the rest mode is open. Worker thread only. */
    private boolean resting;
    /** The seat was sent to place 4 and stays there for as long as the mode is open. Worker thread only. */
    private boolean held;
    /** The ignition has been off since, or the app was not running: the next recall opens the mode anew. Worker only. */
    private boolean stale;
    /** From when on the seat takes a recall of place 4, uptime. Worker thread only. */
    private long restReady;
    /** A recall that is waiting for that; the next request takes its place. Worker thread only. */
    private Runnable waiting;

    private final Binder changes = new Changes();
    private final Binder[] extraChanges = new Binder[SINGLE_KEYS.length];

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

    Vehicle(String packageName, Listener listener, RestMemory memory) {
        this.packageName = packageName;
        this.listener = listener;
        this.memory = memory;
        held = memory.isHeld();
        resting = held;
        stale = held;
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
                // An update of the app must not move the seat.
                if (resting && !held) {
                    endRest();
                }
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
     * onlyParked, that it is slow enough for the head unit's own rule. Place 4 also needs the ignition.
     */
    void recallSeat(SeatSlot slot, boolean onlyParked, SetCallback callback) {
        askSeat(slot.key, slot.recallCode, onlyParked, callback);
    }

    /** Saves the seat's present place as place 4. The seat does not move, but in motion nobody should be doing this. */
    void saveRest(SetCallback callback) {
        askSeat(KEY_REST, REST_SAVE, true, callback);
    }

    /** The car's speed at this moment, NaN if it does not tell. */
    void readSpeed(Consumer<Float> callback) {
        worker.post(() -> {
            float speed = Float.NaN;
            if (adapter != null) {
                try {
                    speed = speed(read(new String[] {KEY_GEAR, KEY_SPEED}));
                } catch (RemoteException | RuntimeException e) {
                    Log.w(TAG, "readSpeed failed", e);
                }
            }
            float now = speed;
            main.post(() -> callback.accept(now));
        });
    }

    private void askSeat(String key, String code, boolean onlyParked, SetCallback callback) {
        worker.post(() -> {
            if (waiting != null) {
                worker.removeCallbacks(waiting);
                waiting = null;
                // The request that takes its place may fail, and then nobody else closes the mode.
                if (!held) {
                    worker.postDelayed(endRest, REST_AFTER_SAVE_MS);
                }
            }
            boolean rest = KEY_REST.equals(key);
            // Nothing is said to the car if the seat may not be asked now; sendSeat then tells why.
            if (!rest && !resting || seatCheck(rest, onlyParked).result != Result.ACCEPTED) {
                sendSeat(key, code, onlyParked, callback);
                return;
            }
            Runnable send = () -> sendSeat(key, code, onlyParked, callback);
            if (!rest) {
                endRest();
                worker.postDelayed(send, REST_MODE_MS);
                return;
            }
            long now = SystemClock.uptimeMillis();
            worker.removeCallbacks(endRest);
            if (resting && stale && !REST_SAVE.equals(code)) {
                // The seat starts on its way back for this half a second, but it is sent to place 4 next. Before a
                // save it must not move at all.
                sayRestMode(REST_MODE_OFF);
                worker.postAtTime(openRest, now + REST_MODE_MS);
                restReady = now + REST_MODE_MS + REST_RECALL_MS;
                stale = false;
            } else if (!resting || stale) {
                resting = true;
                restReady = now + REST_RECALL_MS;
                sayRestMode(REST_MODE_ON);
            }
            if (REST_SAVE.equals(code)) {
                worker.postDelayed(send, REST_MODE_MS);
            } else {
                waiting = () -> {
                    waiting = null;
                    send.run();
                };
                worker.postAtTime(waiting, Math.max(now, restReady));
            }
        });
    }

    private void sendSeat(String key, String code, boolean onlyParked, SetCallback callback) {
        boolean rest = KEY_REST.equals(key);
        SeatCheck check = seatCheck(rest, onlyParked);
        Result result = check.result;
        if (result == Result.ACCEPTED) {
            try {
                result = write(key, code) ? Result.ACCEPTED : Result.REFUSED;
            } catch (RemoteException | RuntimeException e) {
                Log.e(TAG, "sendSeat failed", e);
                result = Result.NO_LINK;
            }
        }
        if (rest && resting) {
            worker.removeCallbacks(endRest);
            if (!REST_SAVE.equals(code) && result == Result.ACCEPTED) {
                setHeld(true);
            } else if (!held) {
                worker.postDelayed(endRest, REST_AFTER_SAVE_MS);
            }
        }
        DiagLog.add("Память кресла, " + (rest ? "положение 4, " : "") + "код " + code + ": " + result
                + " (передача и скорость: " + check.state + (onlyParked ? "" : "; по правилам ГУ") + ")");
        Result done = result;
        main.post(() -> callback.onResult(done));
    }

    private static final class SeatCheck {
        final Result result;
        /** Gear and speed as the car gave them, for the log. */
        final String state;

        SeatCheck(Result result, String state) {
            this.result = result;
            this.state = state;
        }
    }

    /** Whether the seat may be asked to move at this moment: ACCEPTED, or what is in the way. */
    private SeatCheck seatCheck(boolean rest, boolean onlyParked) {
        if (adapter == null) {
            return new SeatCheck(Result.NO_LINK, "");
        }
        try {
            if (rest) {
                String[] power = read(new String[] {KEY_POWER});
                // An unknown state is left to the car.
                if (power != null && power.length > 0 && power[0] != null && power[0].matches("[013]")) {
                    return new SeatCheck(Result.IGNITION_OFF, "зажигание " + power[0]);
                }
            }
            String[] now = read(new String[] {KEY_GEAR, KEY_SPEED});
            return new SeatCheck(onlyParked && !isParked(now) ? Result.NOT_PARKED
                    : !onlyParked && !isSlow(now) ? Result.TOO_FAST : Result.ACCEPTED,
                    now == null ? "нет данных" : String.join(", ", now));
        } catch (RemoteException | RuntimeException e) {
            Log.e(TAG, "seatCheck failed", e);
            return new SeatCheck(Result.NO_LINK, e.toString());
        }
    }

    private void endRest() {
        worker.removeCallbacks(endRest);
        if (adapter == null) {
            worker.postDelayed(endRest, RETRY_MS);
            return;
        }
        worker.removeCallbacks(openRest);
        resting = false;
        stale = false;
        setHeld(false);
        sayRestMode(REST_MODE_OFF);
    }

    private void setHeld(boolean now) {
        if (held != now) {
            held = now;
            memory.setHeld(now);
        }
    }

    /** A refusal is only noted: the seat may still take the command. */
    private void sayRestMode(String value) {
        String result;
        try {
            result = write(KEY_REST_MODE, value) ? "принят" : "отклонён";
        } catch (RemoteException | RuntimeException e) {
            Log.w(TAG, "sayRestMode failed", e);
            result = e.toString();
        }
        DiagLog.add("Режим отдыха, код " + value + ": " + result);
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
                for (int i = 0; i < SINGLE_KEYS.length; i++) {
                    String[] one = {SINGLE_KEYS[i]};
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
        if (KEY_POWER.equals(key) && "0".equals(value) && held && !stale) {
            stale = true;
            DiagLog.add("Зажигание выключено: положение 4 было вызвано, креслу ничего не посылаю");
        }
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
