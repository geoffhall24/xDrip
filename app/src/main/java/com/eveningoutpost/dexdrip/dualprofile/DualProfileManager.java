package com.eveningoutpost.dexdrip.dualprofile;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.ui.charts.FuturisticGlucoseChartView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Isolated storage, Nightscout REST sync, custom alert audio catalog,
 * push care recommendations, and Omnipod/treatment telemetry manager
 * for Dual-Profile Caregiver Mode (Profile 1: native xDrip+, Profile 2: companion child).
 */
public class DualProfileManager {
    private static final String TAG = "DualProfileManager";
    private static final String PREFS = "xdrip_dual_profile_v1";

    public static final int MODE_PRIMARY = 0;
    public static final int MODE_SECONDARY = 1;
    public static final int MODE_BOTH = 2;

    public static final String SLOT_URGENT_LOW = "urgent_low";
    public static final String SLOT_LOW = "low";
    public static final String SLOT_HIGH = "high";
    public static final String SLOT_STALE = "stale";
    public static final String SLOT_RECOMMENDATION = "recommendation";

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final MediaType JSON_MEDIA = MediaType.parse("application/json; charset=utf-8");

    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build();

    public interface SyncCallback {
        void onComplete(boolean ok, String message);
    }

    public static class CareRecommendation {
        public String id = "";
        public int profileSlot = 2; // 1 = primary (Brayden), 2 = secondary (Damari)
        public String childName = "";
        public String senderName = "Caregiver";
        public String senderRole = "caregiver";
        public String actionType = "care";
        public double recommendedCarbs = 0;
        public double recommendedInsulin = 0;
        public String message = "";
        public String priority = "normal";
        public long createdAt = 0L;
        public String baseUrl = "";
        public String secretHash = "";
    }

    public static class SecondarySnapshot {
        public final List<FuturisticGlucoseChartView.GlucosePoint> points = new ArrayList<>();
        public final List<FuturisticGlucoseChartView.TreatmentMarker> markers = new ArrayList<>();
        public final List<String> recentTreatments = new ArrayList<>();
        public float latestMgdl = 0f;
        public float latestDelta = 0f;
        public long latestTimestampMs = 0L;
        public String latestDirection = "Flat";
        public float iob = 0f;
        public float cob = 0f;
        public float reservoir = 0f;
        public int uploaderBattery = 0;
        public String omnipodMode = "Automated";
        public long lastSyncMs = 0L;
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ===== View & Display Preferences =====
    public static int getActiveMode(Context ctx) {
        return prefs(ctx).getInt("active_mode", MODE_PRIMARY);
    }

    public static void setActiveMode(Context ctx, int mode) {
        prefs(ctx).edit().putInt("active_mode", mode).apply();
    }

    public static boolean isFuturisticPrimaryEnabled(Context ctx) {
        return prefs(ctx).getBoolean("futuristic_primary_chart", true);
    }

    public static void setFuturisticPrimaryEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean("futuristic_primary_chart", enabled).apply();
    }

    // ===== Profile 1 (Primary) Metadata & Optional Hub Link (for Push Recommendations) =====
    public static String getPrimaryName(Context ctx) {
        return prefs(ctx).getString("p1_name", "Brayden");
    }

    public static void setPrimaryName(Context ctx, String name) {
        prefs(ctx).edit().putString("p1_name", name == null || name.trim().isEmpty() ? "Brayden" : name.trim()).apply();
    }

    public static String getPrimaryUrl(Context ctx) {
        return prefs(ctx).getString("p1_ns_url", "https://xdrip-family-hub-540115503212.us-east1.run.app/api/v1/brayden/");
    }

    public static void setPrimaryUrl(Context ctx, String url) {
        prefs(ctx).edit().putString("p1_ns_url", url == null ? "" : url.trim()).apply();
    }

    public static String getPrimarySecret(Context ctx) {
        return prefs(ctx).getString("p1_ns_secret", "");
    }

    public static void setPrimarySecret(Context ctx, String secret) {
        prefs(ctx).edit().putString("p1_ns_secret", secret == null ? "" : secret.trim()).apply();
    }

    public static float getPrimaryCarbRatio(Context ctx) {
        return prefs(ctx).getFloat("p1_icr", 12f);
    }

    public static void setPrimaryCarbRatio(Context ctx, float icr) {
        prefs(ctx).edit().putFloat("p1_icr", Math.max(1f, icr)).apply();
    }

    public static float getPrimaryIsf(Context ctx) {
        return prefs(ctx).getFloat("p1_isf", 45f);
    }

    public static void setPrimaryIsf(Context ctx, float isf) {
        prefs(ctx).edit().putFloat("p1_isf", Math.max(5f, isf)).apply();
    }

    public static int getPrimaryAccentColor(Context ctx) {
        try {
            return Color.parseColor(prefs(ctx).getString("p1_accent", "#38BDF8"));
        } catch (Exception e) {
            return Color.parseColor("#38BDF8");
        }
    }

    // ===== Profile 2 (Companion Child) Config =====
    public static boolean isSecondaryEnabled(Context ctx) {
        return prefs(ctx).getBoolean("p2_enabled", true);
    }

    public static void setSecondaryEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean("p2_enabled", enabled).apply();
    }

    public static String getSecondaryName(Context ctx) {
        return prefs(ctx).getString("p2_name", "Damari");
    }

    public static void setSecondaryName(Context ctx, String name) {
        prefs(ctx).edit().putString("p2_name", name == null || name.trim().isEmpty() ? "Damari" : name.trim()).apply();
    }

    public static int getSecondaryAccentColor(Context ctx) {
        try {
            return Color.parseColor(prefs(ctx).getString("p2_accent", "#A78BFA"));
        } catch (Exception e) {
            return Color.parseColor("#A78BFA");
        }
    }

    public static String getSecondaryUrl(Context ctx) {
        return prefs(ctx).getString("p2_ns_url", "https://xdrip-family-hub-540115503212.us-east1.run.app/api/v1/damari/");
    }

    public static void setSecondaryUrl(Context ctx, String url) {
        prefs(ctx).edit().putString("p2_ns_url", url == null ? "" : url.trim()).apply();
    }

    public static String getSecondarySecret(Context ctx) {
        return prefs(ctx).getString("p2_ns_secret", "");
    }

    public static void setSecondarySecret(Context ctx, String secret) {
        prefs(ctx).edit().putString("p2_ns_secret", secret == null ? "" : secret.trim()).apply();
    }

    public static float getSecondaryLowThreshold(Context ctx) {
        return prefs(ctx).getFloat("p2_low", 70f);
    }

    public static void setSecondaryLowThreshold(Context ctx, float v) {
        prefs(ctx).edit().putFloat("p2_low", v).apply();
    }

    public static float getSecondaryUrgentLowThreshold(Context ctx) {
        return prefs(ctx).getFloat("p2_urgent_low", 55f);
    }

    public static void setSecondaryUrgentLowThreshold(Context ctx, float v) {
        prefs(ctx).edit().putFloat("p2_urgent_low", v).apply();
    }

    public static float getSecondaryHighThreshold(Context ctx) {
        return prefs(ctx).getFloat("p2_high", 220f);
    }

    public static void setSecondaryHighThreshold(Context ctx, float v) {
        prefs(ctx).edit().putFloat("p2_high", v).apply();
    }

    public static float getSecondaryTargetBg(Context ctx) {
        return prefs(ctx).getFloat("p2_target", 140f);
    }

    public static void setSecondaryTargetBg(Context ctx, float v) {
        prefs(ctx).edit().putFloat("p2_target", v).apply();
    }

    public static float getSecondaryCarbRatio(Context ctx) {
        return prefs(ctx).getFloat("p2_icr", 15f);
    }

    public static void setSecondaryCarbRatio(Context ctx, float icr) {
        prefs(ctx).edit().putFloat("p2_icr", Math.max(1f, icr)).apply();
    }

    public static float getSecondaryIsf(Context ctx) {
        return prefs(ctx).getFloat("p2_isf", 55f);
    }

    public static void setSecondaryIsf(Context ctx, float isf) {
        prefs(ctx).edit().putFloat("p2_isf", Math.max(5f, isf)).apply();
    }

    public static int getSecondaryStaleMinutes(Context ctx) {
        return prefs(ctx).getInt("p2_stale_min", 15);
    }

    public static void setSecondaryStaleMinutes(Context ctx, int m) {
        prefs(ctx).edit().putInt("p2_stale_min", m).apply();
    }

    public static boolean isSecondaryAlarmsEnabled(Context ctx) {
        return prefs(ctx).getBoolean("p2_alarms_enabled", true);
    }

    public static void setSecondaryAlarmsEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean("p2_alarms_enabled", enabled).apply();
    }

    public static long getSecondarySnoozedUntil(Context ctx) {
        return prefs(ctx).getLong("p2_snoozed_until", 0L);
    }

    public static void snoozeSecondary(Context ctx, int minutes) {
        long until = minutes <= 0 ? 0L : System.currentTimeMillis() + minutes * 60_000L;
        prefs(ctx).edit().putLong("p2_snoozed_until", until).apply();
    }

    public static boolean isSecondaryConfigured(Context ctx) {
        String u = getSecondaryUrl(ctx);
        return u != null && (u.startsWith("https://") || u.startsWith("http://"));
    }

    public static boolean isPrimaryHubConfigured(Context ctx) {
        String u = getPrimaryUrl(ctx);
        String s = getPrimarySecret(ctx);
        return u != null && (u.startsWith("https://") || u.startsWith("http://")) && s != null && !s.isEmpty();
    }

    // ===== Robust Custom Alert Audio Chooser Storage =====
    public static String getAlertAudioUri(Context ctx, String slot) {
        return prefs(ctx).getString("audio_uri_" + slot, "");
    }

    public static String getAlertAudioName(Context ctx, String slot) {
        return prefs(ctx).getString("audio_name_" + slot, "System Default");
    }

    public static void setAlertAudio(Context ctx, String slot, String uriStr, String displayName) {
        prefs(ctx).edit()
                .putString("audio_uri_" + slot, uriStr == null ? "" : uriStr)
                .putString("audio_name_" + slot, displayName == null || displayName.trim().isEmpty() ? "Custom Audio" : displayName.trim())
                .apply();
    }

    public static void clearAlertAudio(Context ctx, String slot) {
        prefs(ctx).edit()
                .remove("audio_uri_" + slot)
                .remove("audio_name_" + slot)
                .apply();
    }

    // ===== Helpers =====
    public static String sha1Hex(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        if (raw.matches("^[a-fA-F0-9]{40}$")) return raw.toLowerCase(Locale.US);
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] bytes = md.digest(raw.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) {
                sb.append(String.format(Locale.US, "%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return raw;
        }
    }

    public static String normalizeBaseUrl(String rawUrl) {
        String u = rawUrl == null ? "" : rawUrl.trim();
        while (u.endsWith("/")) {
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }

    public static String directionToArrow(String direction) {
        if (direction == null) return "→";
        switch (direction) {
            case "DoubleUp": return "⇈";
            case "SingleUp": return "↑";
            case "FortyFiveUp": return "↗";
            case "FortyFiveDown": return "↘";
            case "SingleDown": return "↓";
            case "DoubleDown": return "⇊";
            case "Flat": return "→";
            default: return "·";
        }
    }

    // ===== Pending Care Recommendations Cache =====
    public static List<CareRecommendation> loadPendingRecommendations(Context ctx) {
        List<CareRecommendation> list = new ArrayList<>();
        SharedPreferences p = prefs(ctx);
        parseRecArray(p.getString("cached_recs_p1", "[]"), 1,
                getPrimaryName(ctx), normalizeBaseUrl(getPrimaryUrl(ctx)), sha1Hex(getPrimarySecret(ctx)), list);
        parseRecArray(p.getString("cached_recs_p2", "[]"), 2,
                getSecondaryName(ctx), normalizeBaseUrl(getSecondaryUrl(ctx)), sha1Hex(getSecondarySecret(ctx)), list);
        list.sort((a, b) -> Long.compare(b.createdAt, a.createdAt));
        return list;
    }

    private static void parseRecArray(
            String json, int slot, String fallbackName, String baseUrl, String secretHash, List<CareRecommendation> out) {
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                CareRecommendation r = new CareRecommendation();
                r.id = o.optString("id", "");
                if (r.id.isEmpty()) continue;
                r.profileSlot = slot;
                r.childName = o.optString("childName", fallbackName);
                r.senderName = o.optString("senderName", "Caregiver");
                r.senderRole = o.optString("senderRole", "caregiver");
                r.actionType = o.optString("actionType", "care");
                r.recommendedCarbs = o.optDouble("recommendedCarbs", 0);
                r.recommendedInsulin = o.optDouble("recommendedInsulin", 0);
                r.message = o.optString("message", "");
                r.priority = o.optString("priority", "normal");
                r.createdAt = o.optLong("createdAt", System.currentTimeMillis());
                r.baseUrl = baseUrl;
                r.secretHash = secretHash;
                out.add(r);
            }
        } catch (Exception e) {
            Log.w(TAG, "Error parsing cached recommendations: " + e.getMessage());
        }
    }

    private static void removeRecFromCache(Context ctx, int slot, String recId) {
        String key = slot == 1 ? "cached_recs_p1" : "cached_recs_p2";
        try {
            JSONArray arr = new JSONArray(prefs(ctx).getString(key, "[]"));
            JSONArray kept = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                if (!recId.equals(o.optString("id", ""))) {
                    kept.put(o);
                }
            }
            prefs(ctx).edit().putString(key, kept.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public static void acknowledgeRecommendation(
            final Context ctx,
            final CareRecommendation rec,
            final String status,
            final boolean logTreatment,
            final SyncCallback callback) {
        if (rec == null || rec.id == null || rec.id.isEmpty()) {
            if (callback != null) MAIN.post(() -> callback.onComplete(false, "Missing recommendation ID"));
            return;
        }
        final Context appCtx = ctx.getApplicationContext();
        EXECUTOR.execute(() -> {
            try {
                if (rec.baseUrl != null && !rec.baseUrl.isEmpty()) {
                    JSONObject payload = new JSONObject();
                    payload.put("status", status);
                    Request.Builder rb = new Request.Builder()
                            .url(rec.baseUrl + "/recommendations/" + rec.id + "/ack")
                            .post(RequestBody.create(JSON_MEDIA, payload.toString()));
                    if (rec.secretHash != null && !rec.secretHash.isEmpty()) {
                        rb.header("api-secret", rec.secretHash);
                    }
                    try (Response resp = HTTP.newCall(rb.build()).execute()) {
                        if (!resp.isSuccessful()) {
                            Log.w(TAG, "Ack HTTP " + resp.code());
                        }
                    }
                }

                if (logTreatment && (rec.recommendedCarbs > 0 || rec.recommendedInsulin > 0)) {
                    String note = "Per " + rec.senderName + ": " + rec.message;
                    if (rec.profileSlot == 1) {
                        Treatments t = Treatments.create(rec.recommendedCarbs, rec.recommendedInsulin, System.currentTimeMillis());
                        if (t != null) {
                            t.notes = note;
                            t.save();
                        }
                    } else {
                        String type = rec.recommendedInsulin > 0 && rec.recommendedCarbs > 0
                                ? "Meal Bolus"
                                : rec.recommendedInsulin > 0 ? "Correction Bolus" : "Carb Correction";
                        postTreatmentSyncInternal(appCtx, type, rec.recommendedCarbs, rec.recommendedInsulin, "", note, System.currentTimeMillis());
                    }
                }

                removeRecFromCache(appCtx, rec.profileSlot, rec.id);
                DualProfileAlarmHelper.cancelRecommendationNotification(appCtx, rec.id);
                DualProfileAlarmHelper.stopActiveAlertAudio();

                if (callback != null) {
                    MAIN.post(() -> callback.onComplete(true, logTreatment ? "Done & logged for " + rec.childName : "Acknowledged for " + rec.childName));
                }
            } catch (Exception e) {
                Log.e(TAG, "Ack recommendation failed: " + e.getMessage());
                if (callback != null) {
                    final String msg = e.getMessage() != null ? e.getMessage() : "Error";
                    MAIN.post(() -> callback.onComplete(false, msg));
                }
            }
        });
    }

    public static SecondarySnapshot loadCachedSnapshot(Context ctx) {
        SecondarySnapshot snap = new SecondarySnapshot();
        SharedPreferences p = prefs(ctx);
        snap.lastSyncMs = p.getLong("p2_last_sync", 0L);

        try {
            JSONArray entries = new JSONArray(p.getString("p2_cache_entries", "[]"));
            for (int i = 0; i < entries.length(); i++) {
                JSONObject o = entries.getJSONObject(i);
                float sgv = (float) o.optDouble("sgv", 0);
                long date = o.optLong("date", 0);
                float delta = (float) o.optDouble("delta", 0);
                if (sgv > 0 && date > 0) {
                    snap.points.add(new FuturisticGlucoseChartView.GlucosePoint(date, sgv, delta));
                    if (date >= snap.latestTimestampMs) {
                        snap.latestTimestampMs = date;
                        snap.latestMgdl = sgv;
                        snap.latestDelta = delta;
                        snap.latestDirection = o.optString("direction", "Flat");
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Error reading cached entries: " + e.getMessage());
        }

        try {
            JSONArray treatments = new JSONArray(p.getString("p2_cache_treatments", "[]"));
            for (int i = 0; i < treatments.length(); i++) {
                JSONObject t = treatments.getJSONObject(i);
                long ts = t.optLong("createdAt", 0);
                if (ts == 0 && t.has("created_at")) {
                    try {
                        ts = java.time.Instant.parse(t.getString("created_at")).toEpochMilli();
                    } catch (Exception ignored) {
                    }
                }
                double carbs = t.optDouble("carbs", 0);
                double insulin = t.optDouble("insulin", 0);
                String eventType = t.optString("eventType", "Note");
                String mealTag = t.optString("mealTag", "");
                String notes = t.optString("notes", "");
                StringBuilder lbl = new StringBuilder();
                if (insulin > 0) lbl.append(String.format(Locale.US, "%.2fU", insulin));
                if (carbs > 0) {
                    if (lbl.length() > 0) lbl.append(" ");
                    lbl.append(Math.round(carbs)).append("g");
                }
                if (lbl.length() == 0 && eventType.toLowerCase(Locale.US).contains("pod")) {
                    lbl.append("POD");
                }
                int color = insulin > 0 ? Color.parseColor("#A78BFA") : Color.parseColor("#10B981");
                if (ts > 0) {
                    snap.markers.add(new FuturisticGlucoseChartView.TreatmentMarker(ts, lbl.toString(), color));
                }
                StringBuilder row = new StringBuilder(eventType);
                if (!mealTag.isEmpty()) row.append(" [").append(mealTag).append("]");
                if (lbl.length() > 0) row.append(" · ").append(lbl);
                if (!notes.isEmpty()) row.append(" — ").append(notes);
                snap.recentTreatments.add(row.toString());
            }
        } catch (Exception e) {
            Log.w(TAG, "Error reading cached treatments: " + e.getMessage());
        }

        try {
            JSONArray ds = new JSONArray(p.getString("p2_cache_status", "[]"));
            if (ds.length() > 0) {
                JSONObject o = ds.getJSONObject(0);
                snap.uploaderBattery = o.optInt("uploaderBattery", 0);
                JSONObject pump = o.optJSONObject("pump");
                if (pump != null) {
                    snap.reservoir = (float) pump.optDouble("reservoir", 0);
                    JSONObject st = pump.optJSONObject("status");
                    if (st != null) {
                        snap.omnipodMode = st.optString("status", "Automated");
                    }
                }
                JSONObject openaps = o.optJSONObject("openaps");
                if (openaps != null) {
                    JSONObject iobObj = openaps.optJSONObject("iob");
                    if (iobObj != null) snap.iob = (float) iobObj.optDouble("iob", 0);
                    JSONObject sug = openaps.optJSONObject("suggested");
                    if (sug != null) snap.cob = (float) sug.optDouble("COB", 0);
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Error reading cached devicestatus: " + e.getMessage());
        }

        return snap;
    }

    public static void syncNow(final Context ctx, final SyncCallback callback) {
        final Context appCtx = ctx.getApplicationContext();
        final boolean hasP2 = isSecondaryEnabled(appCtx) && isSecondaryConfigured(appCtx);
        final boolean hasP1Recs = isPrimaryHubConfigured(appCtx);

        if (!hasP2 && !hasP1Recs) {
            if (callback != null) {
                MAIN.post(() -> callback.onComplete(false, "Configure sync URL & secret in Dual-Profile Settings"));
            }
            return;
        }

        EXECUTOR.execute(() -> {
            boolean anySuccess = false;
            String lastError = null;
            SharedPreferences.Editor ed = prefs(appCtx).edit();

            if (hasP2) {
                try {
                    String baseUrl = normalizeBaseUrl(getSecondaryUrl(appCtx));
                    String secretHash = sha1Hex(getSecondarySecret(appCtx));

                    String entriesBody = httpGet(baseUrl + "/entries.json?count=72", secretHash);
                    String treatmentsBody = httpGet(baseUrl + "/treatments.json?count=20", secretHash);
                    String statusBody = httpGet(baseUrl + "/devicestatus.json?count=1", secretHash);

                    if (entriesBody != null) ed.putString("p2_cache_entries", entriesBody);
                    if (treatmentsBody != null) ed.putString("p2_cache_treatments", treatmentsBody);
                    if (statusBody != null) ed.putString("p2_cache_status", statusBody);
                    ed.putLong("p2_last_sync", System.currentTimeMillis());

                    if (!secretHash.isEmpty()) {
                        try {
                            String p2Recs = httpGet(baseUrl + "/recommendations", secretHash);
                            if (p2Recs != null) ed.putString("cached_recs_p2", p2Recs);
                        } catch (Exception recEx) {
                            Log.w(TAG, "P2 recommendations poll skipped: " + recEx.getMessage());
                        }
                    }
                    anySuccess = true;
                } catch (Exception e) {
                    Log.e(TAG, "Secondary sync failed: " + e.getMessage());
                    lastError = e.getMessage();
                }
            }

            if (hasP1Recs) {
                try {
                    String p1Url = normalizeBaseUrl(getPrimaryUrl(appCtx));
                    String p1SecretHash = sha1Hex(getPrimarySecret(appCtx));
                    String p1Recs = httpGet(p1Url + "/recommendations", p1SecretHash);
                    if (p1Recs != null) ed.putString("cached_recs_p1", p1Recs);
                    anySuccess = true;
                } catch (Exception e) {
                    Log.w(TAG, "P1 recommendations poll failed: " + e.getMessage());
                    if (lastError == null) lastError = e.getMessage();
                }
            }

            ed.apply();

            if (hasP2) {
                DualProfileAlarmHelper.evaluateAndNotify(appCtx);
            }
            DualProfileAlarmHelper.notifyNewRecommendations(appCtx);

            if (callback != null) {
                final boolean ok = anySuccess;
                final String msg = ok
                        ? "Synced " + getSecondaryName(appCtx) + (hasP1Recs ? " & alerts" : "")
                        : (lastError != null ? lastError : "Sync error");
                MAIN.post(() -> callback.onComplete(ok, msg));
            }
        });
    }

    public static void postTreatment(
            final Context ctx,
            final String eventType,
            final double carbs,
            final double insulin,
            final String notes,
            final SyncCallback callback) {
        postTreatment(ctx, eventType, carbs, insulin, "", notes, System.currentTimeMillis(), callback);
    }

    public static void postTreatment(
            final Context ctx,
            final String eventType,
            final double carbs,
            final double insulin,
            final String mealTag,
            final String notes,
            final long timestampMs,
            final SyncCallback callback) {
        if (!isSecondaryConfigured(ctx)) {
            if (callback != null) {
                MAIN.post(() -> callback.onComplete(false, "Configure secondary profile URL first"));
            }
            return;
        }

        final Context appCtx = ctx.getApplicationContext();
        EXECUTOR.execute(() -> {
            try {
                postTreatmentSyncInternal(appCtx, eventType, carbs, insulin, mealTag, notes, timestampMs);
                syncNow(appCtx, callback);
            } catch (Exception e) {
                Log.e(TAG, "Post treatment failed: " + e.getMessage());
                if (callback != null) {
                    final String msg = e.getMessage() != null ? e.getMessage() : "Upload failed";
                    MAIN.post(() -> callback.onComplete(false, msg));
                }
            }
        });
    }

    private static void postTreatmentSyncInternal(
            Context appCtx, String eventType, double carbs, double insulin, String mealTag, String notes, long timestampMs) throws Exception {
        String baseUrl = normalizeBaseUrl(getSecondaryUrl(appCtx));
        String secretHash = sha1Hex(getSecondarySecret(appCtx));

        JSONObject payload = new JSONObject();
        payload.put("eventType", eventType);
        payload.put("carbs", carbs);
        payload.put("insulin", insulin);
        payload.put("mealTag", mealTag == null ? "" : mealTag);
        payload.put("notes", notes == null ? "" : notes);
        payload.put("enteredBy", "xDrip+ Dual");
        payload.put("created_at", java.time.Instant.ofEpochMilli(timestampMs).toString());

        Request.Builder rb = new Request.Builder()
                .url(baseUrl + "/treatments.json")
                .post(RequestBody.create(JSON_MEDIA, payload.toString()));
        if (!secretHash.isEmpty()) {
            rb.header("api-secret", secretHash);
        }

        try (Response resp = HTTP.newCall(rb.build()).execute()) {
            if (!resp.isSuccessful()) {
                throw new RuntimeException("HTTP " + resp.code());
            }
        }
    }

    private static String httpGet(String url, String secretHash) throws Exception {
        Request.Builder rb = new Request.Builder().url(url).get();
        if (!secretHash.isEmpty()) {
            rb.header("api-secret", secretHash);
        }
        try (Response resp = HTTP.newCall(rb.build()).execute()) {
            if (!resp.isSuccessful()) {
                throw new RuntimeException("HTTP " + resp.code() + " from " + url);
            }
            return resp.body() != null ? resp.body().string() : "[]";
        }
    }
}
