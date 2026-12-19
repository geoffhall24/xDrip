package com.eveningoutpost.dexdrip.dualprofile;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import java.util.List;

/**
 * Handles 1-tap Done & Log or Acknowledge actions directly from a Push Care Recommendation notification.
 */
public class DualProfileRecommendationReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String recId = intent.getStringExtra("rec_id");
        String status = intent.getStringExtra("status");
        boolean logTreatment = intent.getBooleanExtra("log_treatment", false);
        if (recId == null || recId.isEmpty()) return;

        DualProfileAlarmHelper.stopActiveAlertAudio();
        DualProfileAlarmHelper.cancelRecommendationNotification(context, recId);

        List<DualProfileManager.CareRecommendation> pending = DualProfileManager.loadPendingRecommendations(context);
        DualProfileManager.CareRecommendation target = null;
        for (DualProfileManager.CareRecommendation r : pending) {
            if (recId.equals(r.id)) {
                target = r;
                break;
            }
        }
        if (target == null) return;

        final PendingResult pr = goAsync();
        DualProfileManager.acknowledgeRecommendation(
                context,
                target,
                status != null ? status : "acknowledged",
                logTreatment,
                (ok, msg) -> {
                    Toast.makeText(context.getApplicationContext(), msg, Toast.LENGTH_SHORT).show();
                    pr.finish();
                }
        );
    }
}
