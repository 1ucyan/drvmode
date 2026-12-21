package com.haval.modebar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The system starts an enabled service by itself; this only repairs a list cleared on reboot. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())
                && ServiceSwitch.isAllowed(context)) {
            ServiceSwitch.enable(context);
        }
    }
}
