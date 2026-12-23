package com.haval.modebar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The system starts an enabled service by itself; this only repairs a list cleared on reboot or by an update. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if ((Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action))
                && ServiceSwitch.isAllowed(context)) {
            ServiceSwitch.enable(context);
        }
    }
}
