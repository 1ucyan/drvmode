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

    interface Listener {
        void onLinkChanged(boolean linked);

        void onValue(String key, String value);
    }

    interface SetCallback {
        void onResult(boolean accepted);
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
    private static final long RETRY_MS = 3000;

    private final String packageName;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final HandlerThread thread = new HandlerThread("vehicle");
    private final Runnable connect = this::connect;
    private final IBinder.DeathRecipient death = this::onAdapterDied;
    private Handler worker;
    private IBinder adapter;

    private final Binder changes = new Binder() {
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
    };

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
                    unsubscribe();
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
        worker.post(() -> {
            boolean accepted = false;
            if (adapter != null) {
                try {
                    accepted = write(KEY_DRIVE_MODE, mode.code);
                } catch (RemoteException | RuntimeException e) {
                    Log.e(TAG, "set failed", e);
                }
            }
            Log.i(TAG, "set " + mode + " accepted=" + accepted);
            boolean result = accepted;
            main.post(() -> callback.onResult(result));
        });
    }

    private void connect() {
        try {
            IBinder found = (IBinder) Class.forName("android.os.ServiceManager")
                    .getMethod("getService", String.class)
                    .invoke(null, SERVICE);
            if (found != null) {
                found.linkToDeath(death, 0);
                adapter = found;
                if (!subscribe()) {
                    Log.w(TAG, "subscription refused");
                }
                main.post(() -> listener.onLinkChanged(true));
                String[] values = read(KEYS);
                for (int i = 0; values != null && i < values.length; i++) {
                    publish(KEYS[i], values[i]);
                }
                return;
            }
            Log.w(TAG, SERVICE + " is not running yet");
        } catch (ReflectiveOperationException | RemoteException | RuntimeException e) {
            Log.e(TAG, "connect failed", e);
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
            adapter = null;
            main.post(() -> listener.onLinkChanged(false));
            worker.removeCallbacks(connect);
            worker.postDelayed(connect, RETRY_MS);
        });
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

    private boolean subscribe() throws RemoteException {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeString(packageName);
            data.writeStringArray(KEYS);
            data.writeStrongBinder(changes);
            adapter.transact(TX_REGISTER, data, reply, 0);
            reply.readException();
            return reply.readInt() != 0;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private void unsubscribe() throws RemoteException {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeString(packageName);
            data.writeStrongBinder(changes);
            adapter.transact(TX_UNREGISTER, data, reply, 0);
            reply.readException();
        } finally {
            data.recycle();
            reply.recycle();
        }
    }
}
