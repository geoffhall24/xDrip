package com.eveningoutpost.dexdrip.dualprofile;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import com.eveningoutpost.dexdrip.Home;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

import java.util.Locale;

/**
 * Independent notification & alarm evaluator for Profile 2 (e.g., Damari) with
 * dedicated Android notification channels so each child can have unique tones,
 * thresholds, and snooze controls.
 */
public class DualProfileAlarmHelper {

    public static final String CHANNEL_URGENT_LOW = "xdrip_dual_p2_urgent_low";
    public static final String CHANNEL_LOW = "xdrip_dual_p2_low";
    public static final String CHANNEL_HIGH = "xdrip_dual_p2_high";
    public static final String CHANNEL_STALE = "xdrip_dual_p2_stale";

    private static final int NOTIFICATION_ID = 42022;

    public static void ensureChannels(Context ctx) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        String name = DualProfileManager.getSecondaryName(ctx);
        Uri alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        Uri notifUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        AudioAttributes alarmAttrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();

        createChannel(nm, CHANNEL_URGENT_LOW, name + " — Urgent Low Alarm", NotificationManager.IMPORTANCE_HIGH, alarmUri, alarmAttrs);
        createChannel(nm, CHANNEL_LOW, name + " — Low Glucose Alarm", NotificationManager.IMPORTANCE_HIGH, alarmUri, alarmAttrs);
        createChannel(nm, CHANNEL_HIGH, name + " — High Glucose Alarm", NotificationManager.IMPORTANCE_HIGH, notifUri, alarmAttrs);
        createChannel(nm, CHANNEL_STALE, name + " — Missed Readings Alert", NotificationManager.IMPORTANCE_DEFAULT, notifUri, null);
    }

    private static void createChannel(NotificationManager nm, String id, String label, int importance, Uri sound, AudioAttributes attrs) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationChannel ch = new NotificationChannel(id, label, importance);
        ch.enableVibration(true);
        if (sound != null) {
            ch.setSound(sound, attrs);
        }
        nm.createNotificationChannel(ch);
    }

    public static void evaluateAndNotify(Context ctx) {
        if (!DualProfileManager.isSecondaryEnabled(ctx) || !DualProfileManager.isSecondaryAlarmsEnabled(ctx)) {
            return;
        }
        long now = System.currentTimeMillis();
        if (DualProfileManager.getSecondarySnoozedUntil(ctx) > now) {
            return;
        }

        DualProfileManager.SecondarySnapshot snap = DualProfileManager.loadCachedSnapshot(ctx);
        if (snap.latestTimestampMs <= 0 || snap.latestMgdl <= 0) {
            return;
        }

        ensureChannels(ctx);

        String childName = DualProfileManager.getSecondaryName(ctx);
        boolean mmol = !Pref.getString("units", "mgdl").equals("mgdl");
        String bgStr = mmol
                ? String.format(Locale.US, "%.1f mmol/L", snap.latestMgdl / 18.0182f)
                : String.format(Locale.US, "%d mg/dL", Math.round(snap.latestMgdl));
        String arrow = DualProfileManager.directionToArrow(snap.latestDirection);

        long ageMinutes = (now - snap.latestTimestampMs) / 60_000L;
        float urgentLow = DualProfileManager.getSecondaryUrgentLowThreshold(ctx);
        float low = DualProfileManager.getSecondaryLowThreshold(ctx);
        float high = DualProfileManager.getSecondaryHighThreshold(ctx);
        int stale = DualProfileManager.getSecondaryStaleMinutes(ctx);

        String channelId = null;
        String title = null;
        String body = null;

        if (snap.latestMgdl <= urgentLow) {
            channelId = CHANNEL_URGENT_LOW;
            title = childName + " — URGENT LOW " + bgStr + " " + arrow;
            body = "Glucose is at or below urgent threshold (" + Math.round(urgentLow) + "). Check immediately.";
        } else if (snap.latestMgdl <= low) {
            channelId = CHANNEL_LOW;
            title = childName + " — LOW " + bgStr + " " + arrow;
            body = "Glucose dropped below " + Math.round(low) + " · Omnipod IOB " + String.format(Locale.US, "%.2fU", snap.iob);
        } else if (snap.latestMgdl >= high) {
            channelId = CHANNEL_HIGH;
            title = childName + " — HIGH " + bgStr + " " + arrow;
            body = "Glucose above " + Math.round(high) + " · Omnipod IOB " + String.format(Locale.US, "%.2fU", snap.iob);
        } else if (ageMinutes >= stale) {
            channelId = CHANNEL_STALE;
            title = childName + " — Stale Sensor (" + ageMinutes + "m ago)";
            body = "Last reading " + bgStr + " from Pixel 11.";
        }

        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        if (channelId == null) {
            nm.cancel(NOTIFICATION_ID);
            return;
        }

        Intent openIntent = new Intent(ctx, Home.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent openPi = PendingIntent.getActivity(ctx, 202, openIntent, flags);

        Intent snoozeIntent = new Intent(ctx, DualProfileSnoozeReceiver.class);
        snoozeIntent.putExtra("minutes", 30);
        PendingIntent snoozePi = PendingIntent.getBroadcast(ctx, 203, snoozeIntent, flags);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(ctx, channelId)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setContentIntent(openPi)
                .addAction(android.R.drawable.ic_lock_idle_alarm, "Snooze 30m", snoozePi);

        nm.notify(NOTIFICATION_ID, builder.build());
    }

    public static void cancelNotification(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.cancel(NOTIFICATION_ID);
        }
    }
}
