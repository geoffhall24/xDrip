package com.eveningoutpost.dexdrip.dualprofile;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Handles 1-tap Snooze action directly from Profile 2's alarm notification.
 */
public class DualProfileSnoozeReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        int minutes = intent != null ? intent.getIntExtra("minutes", 30) : 30;
        DualProfileManager.snoozeSecondary(context, minutes);
        DualProfileAlarmHelper.cancelNotification(context);
    }
}
