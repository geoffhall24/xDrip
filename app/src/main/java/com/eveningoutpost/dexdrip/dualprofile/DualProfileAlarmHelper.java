package com.eveningoutpost.dexdrip.dualprofile;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import com.eveningoutpost.dexdrip.Home;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Independent notification, custom audio file playback, and Push Care Recommendation
 * alert evaluator for Dual-Profile Caregiver Mode.
 */
public class DualProfileAlarmHelper {
    private static final String TAG = "DualProfileAlarmHelper";
    private static final String NOTIFIED_PREFS = "xdrip_dual_notified_v1";

    public static final String CHANNEL_URGENT_LOW = "xdrip_dual_p2_urgent_low";
    public static final String CHANNEL_LOW = "xdrip_dual_p2_low";
    public static final String CHANNEL_HIGH = "xdrip_dual_p2_high";
    public static final String CHANNEL_STALE = "xdrip_dual_p2_stale";
    public static final String CHANNEL_RECOMMENDATIONS = "xdrip_dual_recommendations";

    private static final int NOTIFICATION_ID = 42022;
    private static final int REC_NOTIFICATION_BASE = 43000;

    private static MediaPlayer activePlayer;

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
        createChannel(nm, CHANNEL_RECOMMENDATIONS, "Caregiver Push Recommendations", NotificationManager.IMPORTANCE_HIGH, notifUri, alarmAttrs);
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

    public static synchronized boolean playAudioUri(Context ctx, Uri uri) {
        stopActiveAlertAudio();
        if (uri == null) return false;
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            mp.setDataSource(ctx.getApplicationContext(), uri);
            mp.setOnCompletionListener(player -> {
                try {
                    player.release();
                } catch (Exception ignored) {
                }
                synchronized (DualProfileAlarmHelper.class) {
                    if (activePlayer == player) activePlayer = null;
                }
            });
            mp.setOnErrorListener((player, what, extra) -> {
                try {
                    player.release();
                } catch (Exception ignored) {
                }
                synchronized (DualProfileAlarmHelper.class) {
                    if (activePlayer == player) activePlayer = null;
                }
                return true;
            });
            mp.prepare();
            mp.start();
            activePlayer = mp;
            return true;
        } catch (Exception e) {
            Log.w(TAG, "Custom audio playback failed: " + e.getMessage());
            return false;
        }
    }

    public static synchronized boolean playSlotAudio(Context ctx, String slot) {
        String uriStr = DualProfileManager.getAlertAudioUri(ctx, slot);
        if (uriStr == null || uriStr.isEmpty()) return false;
        return playAudioUri(ctx, Uri.parse(uriStr));
    }

    public static synchronized boolean isAudioPlaying() {
        try {
            return activePlayer != null && activePlayer.isPlaying();
        } catch (Exception e) {
            return false;
        }
    }

    public static synchronized void stopActiveAlertAudio() {
        if (activePlayer != null) {
            try {
                if (activePlayer.isPlaying()) activePlayer.stop();
            } catch (Exception ignored) {
            }
            try {
                activePlayer.release();
            } catch (Exception ignored) {
            }
            activePlayer = null;
        }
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
        String audioSlot = null;
        String title = null;
        String body = null;

        if (snap.latestMgdl <= urgentLow) {
            channelId = CHANNEL_URGENT_LOW;
            audioSlot = DualProfileManager.SLOT_URGENT_LOW;
            title = childName + " — URGENT LOW " + bgStr + " " + arrow;
            body = "Glucose is at or below urgent threshold (" + Math.round(urgentLow) + "). Check immediately.";
        } else if (snap.latestMgdl <= low) {
            channelId = CHANNEL_LOW;
            audioSlot = DualProfileManager.SLOT_LOW;
            title = childName + " — LOW " + bgStr + " " + arrow;
            body = "Glucose dropped below " + Math.round(low) + " · Omnipod IOB " + String.format(Locale.US, "%.2fU", snap.iob);
        } else if (snap.latestMgdl >= high) {
            channelId = CHANNEL_HIGH;
            audioSlot = DualProfileManager.SLOT_HIGH;
            title = childName + " — HIGH " + bgStr + " " + arrow;
            body = "Glucose above " + Math.round(high) + " · Omnipod IOB " + String.format(Locale.US, "%.2fU", snap.iob);
        } else if (ageMinutes >= stale) {
            channelId = CHANNEL_STALE;
            audioSlot = DualProfileManager.SLOT_STALE;
            title = childName + " — Stale Sensor (" + ageMinutes + "m ago)";
            body = "Last reading " + bgStr + " from Pixel 11.";
        }

        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        if (channelId == null) {
            nm.cancel(NOTIFICATION_ID);
            return;
        }

        boolean playedCustom = playSlotAudio(ctx, audioSlot);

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

        if (playedCustom) {
            builder.setSilent(true);
        }

        nm.notify(NOTIFICATION_ID, builder.build());
    }

    public static void notifyNewRecommendations(Context ctx) {
        List<DualProfileManager.CareRecommendation> recs = DualProfileManager.loadPendingRecommendations(ctx);
        if (recs.isEmpty()) return;

        ensureChannels(ctx);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        SharedPreferences np = ctx.getApplicationContext().getSharedPreferences(NOTIFIED_PREFS, Context.MODE_PRIVATE);
        Set<String> seen = new HashSet<>(np.getStringSet("seen_ids", new HashSet<>()));
        boolean changed = false;

        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0);

        for (DualProfileManager.CareRecommendation rec : recs) {
            if (rec.id == null || rec.id.isEmpty() || seen.contains(rec.id)) continue;

            seen.add(rec.id);
            changed = true;

            boolean playedCustom = playSlotAudio(ctx, DualProfileManager.SLOT_RECOMMENDATION);
            int notifId = recNotificationId(rec.id);

            StringBuilder dose = new StringBuilder();
            if (rec.recommendedInsulin > 0) {
                dose.append(String.format(Locale.US, "Bolus %.2fU", rec.recommendedInsulin));
            }
            if (rec.recommendedCarbs > 0) {
                if (dose.length() > 0) dose.append(" + ");
                dose.append(Math.round(rec.recommendedCarbs)).append("g carbs");
            }
            String title = ("urgent".equalsIgnoreCase(rec.priority) ? "URGENT Recommendation — " : "Care Recommendation — ") + rec.childName;
            String body = rec.senderName + ": " + rec.message + (dose.length() > 0 ? " (" + dose + ")" : "");

            Intent openIntent = new Intent(ctx, Home.class);
            openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent openPi = PendingIntent.getActivity(ctx, notifId + 1, openIntent, flags);

            Intent doneIntent = new Intent(ctx, DualProfileRecommendationReceiver.class);
            doneIntent.putExtra("rec_id", rec.id);
            doneIntent.putExtra("slot", rec.profileSlot);
            doneIntent.putExtra("status", "completed");
            doneIntent.putExtra("log_treatment", true);
            PendingIntent donePi = PendingIntent.getBroadcast(ctx, notifId + 2, doneIntent, flags);

            Intent ackIntent = new Intent(ctx, DualProfileRecommendationReceiver.class);
            ackIntent.putExtra("rec_id", rec.id);
            ackIntent.putExtra("slot", rec.profileSlot);
            ackIntent.putExtra("status", "acknowledged");
            ackIntent.putExtra("log_treatment", false);
            PendingIntent ackPi = PendingIntent.getBroadcast(ctx, notifId + 3, ackIntent, flags);

            NotificationCompat.Builder builder = new NotificationCompat.Builder(ctx, CHANNEL_RECOMMENDATIONS)
                    .setSmallIcon(R.drawable.ic_launcher)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                    .setAutoCancel(true)
                    .setContentIntent(openPi)
                    .addAction(android.R.drawable.checkbox_on_background, dose.length() > 0 ? "Done & Log" : "Done", donePi)
                    .addAction(android.R.drawable.ic_menu_send, "Acknowledge", ackPi);

            if (playedCustom) {
                builder.setSilent(true);
            }

            nm.notify(notifId, builder.build());
        }

        if (changed) {
            np.edit().putStringSet("seen_ids", seen).apply();
        }
    }

    public static int recNotificationId(String recId) {
        return REC_NOTIFICATION_BASE + Math.abs(recId.hashCode() % 5000);
    }

    public static void cancelRecommendationNotification(Context ctx, String recId) {
        if (recId == null) return;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.cancel(recNotificationId(recId));
        }
    }

    public static void cancelNotification(Context ctx) {
        stopActiveAlertAudio();
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.cancel(NOTIFICATION_ID);
        }
    }
}
