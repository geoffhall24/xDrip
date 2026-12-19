package com.eveningoutpost.dexdrip.dualprofile;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Periodic WorkManager job keeping Profile 2 (e.g., Damari) synced and alarm-evaluated
 * in the background regardless of which profile is displayed.
 */
public class DualProfileSyncWorker extends Worker {

    private static final String WORK_NAME = "xdrip_dual_profile_sync";

    public DualProfileSyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context ctx = getApplicationContext();
        if (!DualProfileManager.isSecondaryEnabled(ctx) || !DualProfileManager.isSecondaryConfigured(ctx)) {
            return Result.success();
        }
        CountDownLatch latch = new CountDownLatch(1);
        DualProfileManager.syncNow(ctx, (ok, msg) -> latch.countDown());
        try {
            latch.await(20, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
        }
        return Result.success();
    }

    public static void schedule(Context ctx) {
        try {
            Constraints constraints = new Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build();
            PeriodicWorkRequest req = new PeriodicWorkRequest.Builder(
                    DualProfileSyncWorker.class, 15, TimeUnit.MINUTES)
                    .setConstraints(constraints)
                    .build();
            WorkManager.getInstance(ctx.getApplicationContext()).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    req
            );
        } catch (Exception ignored) {
        }
    }
}
