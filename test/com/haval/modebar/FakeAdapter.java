package com.haval.modebar;
import android.os.*; import java.util.*;
/** Answers like the decompiled GwmAdapterServer: same parcels, permission by the package name in the request. */
class FakeAdapter extends Binder {
    final Map<String,String> cache = new HashMap<>(); final List<String> sets = new ArrayList<>(); final List<byte[]> rawSets = new ArrayList<>();
    final Map<IBinder,List<String>> listeners = new LinkedHashMap<>(); IBinder.DeathRecipient death; boolean carObeys = true, denyWrite = false;
    @Override public void linkToDeath(DeathRecipient r, int f) { death = r; }
    @Override public boolean unlinkToDeath(DeathRecipient r, int f) { death = null; return true; }
    @Override protected boolean onTransact(int code, Parcel d, Parcel r, int flags) throws RemoteException {
        byte[] raw = code == 2 ? d.marshall() : null;
        d.enforceInterface("com.gwm.android.adapter.IGwmAdapterService");
        if (code == 1 || code == 2) {
            if (d.readInt() == 0) throw new AssertionError("null request");
            String pkg = d.readString(); String[] keys = d.createStringArray(), values = d.createStringArray(); int sync = d.readInt();
            if (d.dataAvail() != 0) throw new AssertionError("extra data");
            if (code == 1) {
                if (sync != 1) throw new AssertionError("async read returns nothing");
                String[] out = new String[keys.length]; for (int i = 0; i < keys.length; i++) out[i] = cache.get(keys[i]);
                r.writeNoException(); r.writeStringArray(out); return true;
            }
            boolean ok = !denyWrite && pkg.equals("com.gwm.app.vehicle.center") && keys.length == values.length;
            if (ok) { rawSets.add(raw); sets.add(keys[0] + "=" + values[0]); }
            r.writeNoException(); r.writeInt(ok ? 1 : 0);
            if (ok && carObeys) push(keys[0], values[0]);
            return true;
        }
        String pkg = d.readString();
        if (code == 3) { List<String> k = Arrays.asList(d.createStringArray()); listeners.put(d.readStrongBinder(), k); r.writeNoException(); r.writeInt(1); return true; }
        if (code == 4) { listeners.remove(d.readStrongBinder()); r.writeNoException(); r.writeInt(1); return true; }
        return false;
    }
    void push(String key, String value) throws RemoteException {
        if (value.equals(cache.put(key, value))) return;
        for (Map.Entry<IBinder,List<String>> e : listeners.entrySet()) if (e.getValue().contains(key)) {
            Parcel p = Parcel.obtain(); p.writeInterfaceToken("com.gwm.android.adapter.IDataChangedListener"); p.writeString(key); p.writeString(value);
            e.getKey().transact(1, p, null, 1); p.recycle();
        }
    }
}
