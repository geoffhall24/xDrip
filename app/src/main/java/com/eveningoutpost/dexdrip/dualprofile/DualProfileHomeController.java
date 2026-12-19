package com.eveningoutpost.dexdrip.dualprofile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.ui.charts.FuturisticGlucoseChartView;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Coordinates the Home screen Dual-Profile switcher bar (Profile 1 | Profile 2 | Both),
 * the Futuristic Glucose Chart overlay on Profile 1, the dedicated Profile 2 dashboard,
 * and the simultaneous Dual Split View showing both children at once.
 */
public class DualProfileHomeController {

    private final Activity activity;

    private Button btnPrimary;
    private Button btnSecondary;
    private Button btnBoth;
    private ImageButton btnSettings;

    private View primaryContainer;
    private View legacyChart;
    private FuturisticGlucoseChartView primaryFuturisticChart;

    private View secondaryPanel;
    private TextView secNameText;
    private TextView secBgText;
    private TextView secArrowText;
    private TextView secMetaText;
    private TextView secOmnipodText;
    private TextView secTreatmentsText;
    private FuturisticGlucoseChartView secChart;

    private View bothPanel;
    private TextView bothP1Name;
    private TextView bothP1Bg;
    private TextView bothP1Meta;
    private FuturisticGlucoseChartView bothP1Chart;

    private View recBanner;
    private TextView recTitle;
    private TextView recCount;
    private TextView recBody;
    private Button recBtnDone;
    private Button recBtnAck;

    private TextView bothP2Name;
    private TextView bothP2Bg;
    private TextView bothP2Meta;
    private FuturisticGlucoseChartView bothP2Chart;

    public DualProfileHomeController(Activity activity) {
        this.activity = activity;
        bindViews();
        DualProfileAlarmHelper.ensureChannels(activity);
        DualProfileSyncWorker.schedule(activity);
    }

    private void bindViews() {
        btnPrimary = activity.findViewById(R.id.dp_btn_primary);
        btnSecondary = activity.findViewById(R.id.dp_btn_secondary);
        btnBoth = activity.findViewById(R.id.dp_btn_both);
        btnSettings = activity.findViewById(R.id.dp_btn_settings);

        recBanner = activity.findViewById(R.id.dp_rec_banner);
        recTitle = activity.findViewById(R.id.dp_rec_title);
        recCount = activity.findViewById(R.id.dp_rec_count);
        recBody = activity.findViewById(R.id.dp_rec_body);
        recBtnDone = activity.findViewById(R.id.dp_rec_btn_done);
        recBtnAck = activity.findViewById(R.id.dp_rec_btn_ack);

        primaryContainer = activity.findViewById(R.id.dp_primary_container);
        legacyChart = activity.findViewById(R.id.chart);
        primaryFuturisticChart = activity.findViewById(R.id.futuristic_primary_chart);

        secondaryPanel = activity.findViewById(R.id.dp_secondary_panel);
        secNameText = activity.findViewById(R.id.dp_sec_name);
        secBgText = activity.findViewById(R.id.dp_sec_bg);
        secArrowText = activity.findViewById(R.id.dp_sec_arrow);
        secMetaText = activity.findViewById(R.id.dp_sec_meta);
        secOmnipodText = activity.findViewById(R.id.dp_sec_omnipod);
        secTreatmentsText = activity.findViewById(R.id.dp_sec_treatments);
        secChart = activity.findViewById(R.id.dp_sec_chart);

        bothPanel = activity.findViewById(R.id.dp_both_panel);
        bothP1Name = activity.findViewById(R.id.dp_both_p1_name);
        bothP1Bg = activity.findViewById(R.id.dp_both_p1_bg);
        bothP1Meta = activity.findViewById(R.id.dp_both_p1_meta);
        bothP1Chart = activity.findViewById(R.id.dp_both_p1_chart);

        bothP2Name = activity.findViewById(R.id.dp_both_p2_name);
        bothP2Bg = activity.findViewById(R.id.dp_both_p2_bg);
        bothP2Meta = activity.findViewById(R.id.dp_both_p2_meta);
        bothP2Chart = activity.findViewById(R.id.dp_both_p2_chart);

        if (btnPrimary != null) {
            btnPrimary.setOnClickListener(v -> switchMode(DualProfileManager.MODE_PRIMARY));
        }
        if (btnSecondary != null) {
            btnSecondary.setOnClickListener(v -> {
                switchMode(DualProfileManager.MODE_SECONDARY);
                DualProfileManager.syncNow(activity, (ok, msg) -> refresh());
            });
        }
        if (btnBoth != null) {
            btnBoth.setOnClickListener(v -> {
                switchMode(DualProfileManager.MODE_BOTH);
                DualProfileManager.syncNow(activity, (ok, msg) -> refresh());
            });
        }
        if (btnSettings != null) {
            btnSettings.setOnClickListener(v -> openSettings());
        }

        View secLogBtn = activity.findViewById(R.id.dp_sec_btn_log);
        if (secLogBtn != null) {
            secLogBtn.setOnClickListener(v -> ModernTreatmentDialog.show(activity, 2, null, this::refresh));
        }
        View secSnoozeBtn = activity.findViewById(R.id.dp_sec_btn_snooze);
        if (secSnoozeBtn != null) {
            secSnoozeBtn.setOnClickListener(v -> {
                DualProfileManager.snoozeSecondary(activity, 30);
                DualProfileAlarmHelper.cancelNotification(activity);
                Toast.makeText(activity, "Snoozed " + DualProfileManager.getSecondaryName(activity) + " alarms for 30m", Toast.LENGTH_SHORT).show();
            });
        }
        View secSyncBtn = activity.findViewById(R.id.dp_sec_btn_sync);
        if (secSyncBtn != null) {
            secSyncBtn.setOnClickListener(v -> {
                Toast.makeText(activity, "Syncing " + DualProfileManager.getSecondaryName(activity) + "...", Toast.LENGTH_SHORT).show();
                DualProfileManager.syncNow(activity, (ok, msg) -> {
                    refresh();
                    Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
                });
            });
        }

        View p1Header = activity.findViewById(R.id.dp_both_p1_header);
        if (p1Header != null) {
            p1Header.setOnClickListener(v -> switchMode(DualProfileManager.MODE_PRIMARY));
        }
        View p2Header = activity.findViewById(R.id.dp_both_p2_header);
        if (p2Header != null) {
            p2Header.setOnClickListener(v -> switchMode(DualProfileManager.MODE_SECONDARY));
        }
    }

    private void openSettings() {
        activity.startActivity(new Intent(activity, DualProfileSettingsActivity.class));
    }

    public void switchMode(int mode) {
        DualProfileManager.setActiveMode(activity, mode);
        refresh();
    }

    public void triggerBackgroundSync() {
        DualProfileManager.syncNow(activity, (ok, msg) -> refresh());
    }

    public void refresh() {
        if (btnPrimary == null || primaryContainer == null) return;

        String p1Name = DualProfileManager.getPrimaryName(activity);
        String p2Name = DualProfileManager.getSecondaryName(activity);
        boolean p2Enabled = DualProfileManager.isSecondaryEnabled(activity);

        btnPrimary.setText(p1Name);
        btnSecondary.setText(p2Name);
        btnSecondary.setVisibility(p2Enabled ? View.VISIBLE : View.GONE);
        btnBoth.setVisibility(p2Enabled ? View.VISIBLE : View.GONE);

        int mode = p2Enabled ? DualProfileManager.getActiveMode(activity) : DualProfileManager.MODE_PRIMARY;
        updateTabStyle(btnPrimary, mode == DualProfileManager.MODE_PRIMARY);
        updateTabStyle(btnSecondary, mode == DualProfileManager.MODE_SECONDARY);
        updateTabStyle(btnBoth, mode == DualProfileManager.MODE_BOTH);

        primaryContainer.setVisibility(mode == DualProfileManager.MODE_PRIMARY ? View.VISIBLE : View.GONE);
        if (secondaryPanel != null) {
            secondaryPanel.setVisibility(mode == DualProfileManager.MODE_SECONDARY ? View.VISIBLE : View.GONE);
        }
        if (bothPanel != null) {
            bothPanel.setVisibility(mode == DualProfileManager.MODE_BOTH ? View.VISIBLE : View.GONE);
        }

        boolean mmol = !Pref.getString("units", "mgdl").equals("mgdl");
        float p1Low = parsePrefFloat("lowValue", 70f);
        float p1High = parsePrefFloat("highValue", 250f);
        float p1Target = parsePrefFloat("plus_target_range", 140f);
        int p1Accent = DualProfileManager.getPrimaryAccentColor(activity);

        List<FuturisticGlucoseChartView.GlucosePoint> p1Points = loadPrimaryPoints();
        List<FuturisticGlucoseChartView.TreatmentMarker> p1Markers = loadPrimaryMarkers();

        // Primary futuristic chart overlay
        boolean useFuturistic = DualProfileManager.isFuturisticPrimaryEnabled(activity);
        if (primaryFuturisticChart != null && legacyChart != null) {
            if (useFuturistic && mode == DualProfileManager.MODE_PRIMARY) {
                primaryFuturisticChart.setVisibility(View.VISIBLE);
                legacyChart.setVisibility(View.INVISIBLE);
                primaryFuturisticChart.setChartData(p1Points, p1Markers, p1Low, p1High, p1Target, p1Accent, mmol, 6);
            } else {
                primaryFuturisticChart.setVisibility(View.GONE);
                legacyChart.setVisibility(View.VISIBLE);
            }
        }

        // Secondary & Both panels
        DualProfileManager.SecondarySnapshot p2Snap = DualProfileManager.loadCachedSnapshot(activity);
        float p2Low = DualProfileManager.getSecondaryLowThreshold(activity);
        float p2High = DualProfileManager.getSecondaryHighThreshold(activity);
        float p2Target = DualProfileManager.getSecondaryTargetBg(activity);
        int p2Accent = DualProfileManager.getSecondaryAccentColor(activity);

        if (mode == DualProfileManager.MODE_SECONDARY) {
            bindSecondaryPanel(p2Name, p2Snap, p2Low, p2High, p2Target, p2Accent, mmol);
        } else if (mode == DualProfileManager.MODE_BOTH) {
            bindBothPanel(p1Name, p1Points, p1Markers, p1Low, p1High, p1Target, p1Accent,
                    p2Name, p2Snap, p2Low, p2High, p2Target, p2Accent, mmol);
        }

        bindRecommendationBanner();
    }

    private void bindRecommendationBanner() {
        if (recBanner == null) return;
        List<DualProfileManager.CareRecommendation> pending = DualProfileManager.loadPendingRecommendations(activity);
        if (pending.isEmpty()) {
            recBanner.setVisibility(View.GONE);
            return;
        }
        DualProfileManager.CareRecommendation top = pending.get(0);
        recBanner.setVisibility(View.VISIBLE);

        boolean urgent = "urgent".equalsIgnoreCase(top.priority);
        if (recTitle != null) {
            recTitle.setText((urgent ? "URGENT · " : "") + top.childName + " — From " + top.senderName);
            recTitle.setTextColor(Color.parseColor(urgent ? "#FB7185" : "#38BDF8"));
        }
        if (recCount != null) {
            recCount.setText(pending.size() > 1 ? ("+" + (pending.size() - 1) + " more") : minutesAgo(top.createdAt));
        }
        StringBuilder dose = new StringBuilder();
        if (top.recommendedInsulin > 0) {
            dose.append(String.format(Locale.US, "Bolus %.2fU", top.recommendedInsulin));
        }
        if (top.recommendedCarbs > 0) {
            if (dose.length() > 0) dose.append(" + ");
            dose.append(Math.round(top.recommendedCarbs)).append("g carbs");
        }
        if (recBody != null) {
            recBody.setText(top.message + (dose.length() > 0 ? "  [" + dose + "]" : ""));
        }
        if (recBtnDone != null) {
            recBtnDone.setText(dose.length() > 0 ? "Done & Log" : "Done");
            recBtnDone.setOnClickListener(v -> DualProfileManager.acknowledgeRecommendation(
                    activity, top, "completed", true, (ok, msg) -> {
                        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
                        refresh();
                    }));
        }
        if (recBtnAck != null) {
            recBtnAck.setOnClickListener(v -> DualProfileManager.acknowledgeRecommendation(
                    activity, top, "acknowledged", false, (ok, msg) -> {
                        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
                        refresh();
                    }));
        }
    }

    private void updateTabStyle(Button btn, boolean active) {
        if (btn == null) return;
        btn.setBackgroundResource(active ? R.drawable.bg_pill_button_active : R.drawable.bg_pill_button);
        btn.setTextColor(active ? Color.WHITE : Color.parseColor("#CBD5E1"));
    }

    private void bindSecondaryPanel(
            String p2Name,
            DualProfileManager.SecondarySnapshot snap,
            float lowTh,
            float highTh,
            float targetBg,
            int accent,
            boolean mmol) {
        if (secNameText != null) secNameText.setText(p2Name + " · Dexcom G7 + Omnipod 5");
        if (secBgText != null) {
            secBgText.setText(snap.latestMgdl > 0 ? formatBg(snap.latestMgdl, mmol) : "--");
            secBgText.setTextColor(colorForBg(snap.latestMgdl, lowTh, highTh));
        }
        if (secArrowText != null) {
            secArrowText.setText(snap.latestMgdl > 0 ? DualProfileManager.directionToArrow(snap.latestDirection) : "·");
            secArrowText.setTextColor(accent);
        }
        if (secMetaText != null) {
            String age = snap.latestTimestampMs > 0 ? minutesAgo(snap.latestTimestampMs) : "Tap Settings to paste sync key";
            String delta = snap.latestMgdl > 0
                    ? String.format(Locale.US, "%+.0f %s · ", snap.latestDelta, mmol ? "mmol/L" : "mg/dL")
                    : "";
            secMetaText.setText(delta + age + " · Range " + Math.round(lowTh) + "-" + Math.round(highTh));
        }
        if (secOmnipodText != null) {
            secOmnipodText.setText(String.format(
                    Locale.US,
                    "Omnipod 5: %s  ·  IOB %.2fU  ·  Pod %.0fU  ·  Pixel %s",
                    snap.omnipodMode,
                    snap.iob,
                    snap.reservoir,
                    snap.uploaderBattery > 0 ? (snap.uploaderBattery + "%") : "--"
            ));
        }
        if (secChart != null) {
            secChart.setChartData(snap.points, snap.markers, lowTh, highTh, targetBg, accent, mmol, 6);
        }
        if (secTreatmentsText != null) {
            if (snap.recentTreatments.isEmpty()) {
                secTreatmentsText.setText("No recent treatments logged yet.");
            } else {
                StringBuilder sb = new StringBuilder();
                int lim = Math.min(4, snap.recentTreatments.size());
                for (int i = 0; i < lim; i++) {
                    if (i > 0) sb.append("\n");
                    sb.append("• ").append(snap.recentTreatments.get(i));
                }
                secTreatmentsText.setText(sb.toString());
            }
        }
    }

    private void bindBothPanel(
            String p1Name,
            List<FuturisticGlucoseChartView.GlucosePoint> p1Points,
            List<FuturisticGlucoseChartView.TreatmentMarker> p1Markers,
            float p1Low,
            float p1High,
            float p1Target,
            int p1Accent,
            String p2Name,
            DualProfileManager.SecondarySnapshot p2Snap,
            float p2Low,
            float p2High,
            float p2Target,
            int p2Accent,
            boolean mmol) {

        BgReading lastP1 = null;
        try {
            lastP1 = BgReading.lastNoSenssor();
        } catch (Exception ignored) {
        }
        if (bothP1Name != null) bothP1Name.setText(p1Name);
        if (bothP1Bg != null) {
            if (lastP1 != null && lastP1.calculated_value > 0) {
                float v = (float) lastP1.calculated_value;
                bothP1Bg.setText(formatBg(v, mmol) + " " + lastP1.slopeArrow());
                bothP1Bg.setTextColor(colorForBg(v, p1Low, p1High));
            } else {
                bothP1Bg.setText("--");
                bothP1Bg.setTextColor(Color.parseColor("#F1F5F9"));
            }
        }
        if (bothP1Meta != null) {
            bothP1Meta.setText(lastP1 != null
                    ? minutesAgo(lastP1.timestamp) + " · Range " + Math.round(p1Low) + "-" + Math.round(p1High)
                    : "Waiting for Pixel 11 G7 sync");
        }
        if (bothP1Chart != null) {
            bothP1Chart.setChartData(p1Points, p1Markers, p1Low, p1High, p1Target, p1Accent, mmol, 6);
        }

        if (bothP2Name != null) bothP2Name.setText(p2Name);
        if (bothP2Bg != null) {
            if (p2Snap.latestMgdl > 0) {
                bothP2Bg.setText(formatBg(p2Snap.latestMgdl, mmol) + " " + DualProfileManager.directionToArrow(p2Snap.latestDirection));
                bothP2Bg.setTextColor(colorForBg(p2Snap.latestMgdl, p2Low, p2High));
            } else {
                bothP2Bg.setText("--");
                bothP2Bg.setTextColor(Color.parseColor("#F1F5F9"));
            }
        }
        if (bothP2Meta != null) {
            bothP2Meta.setText(p2Snap.latestTimestampMs > 0
                    ? minutesAgo(p2Snap.latestTimestampMs) + " · IOB " + String.format(Locale.US, "%.2fU", p2Snap.iob) + " · " + p2Snap.omnipodMode
                    : "Tap gear icon to connect " + p2Name);
        }
        if (bothP2Chart != null) {
            bothP2Chart.setChartData(p2Snap.points, p2Snap.markers, p2Low, p2High, p2Target, p2Accent, mmol, 6);
        }
    }

    private void showSecondaryTreatmentDialog() {
        String child = DualProfileManager.getSecondaryName(activity);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * activity.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);

        EditText carbsEt = new EditText(activity);
        carbsEt.setHint("Carbs (grams)");
        carbsEt.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        box.addView(carbsEt);

        EditText insulinEt = new EditText(activity);
        insulinEt.setHint("Omnipod Bolus (units)");
        insulinEt.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        box.addView(insulinEt);

        EditText notesEt = new EditText(activity);
        notesEt.setHint("Note (or 'Pod Change')");
        box.addView(notesEt);

        new AlertDialog.Builder(activity)
                .setTitle("Log Entry for " + child)
                .setView(box)
                .setPositiveButton("Save & Sync", (d, w) -> {
                    double carbs = parseDouble(carbsEt.getText().toString());
                    double insulin = parseDouble(insulinEt.getText().toString());
                    String notes = notesEt.getText().toString().trim();
                    String type = notes.toLowerCase(Locale.US).contains("pod")
                            ? "Pod Change"
                            : (insulin > 0 && carbs > 0 ? "Meal Bolus" : insulin > 0 ? "Correction Bolus" : carbs > 0 ? "Carb Correction" : "Note");
                    DualProfileManager.postTreatment(activity, type, carbs, insulin, notes, (ok, msg) -> {
                        refresh();
                        Toast.makeText(activity, ok ? "Synced treatment for " + child : "Error: " + msg, Toast.LENGTH_SHORT).show();
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private List<FuturisticGlucoseChartView.GlucosePoint> loadPrimaryPoints() {
        List<FuturisticGlucoseChartView.GlucosePoint> list = new ArrayList<>();
        try {
            List<BgReading> readings = BgReading.latest(72);
            if (readings != null) {
                for (BgReading r : readings) {
                    if (r != null && r.calculated_value > 0) {
                        list.add(new FuturisticGlucoseChartView.GlucosePoint(r.timestamp, (float) r.calculated_value, 0f));
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private List<FuturisticGlucoseChartView.TreatmentMarker> loadPrimaryMarkers() {
        List<FuturisticGlucoseChartView.TreatmentMarker> list = new ArrayList<>();
        try {
            List<Treatments> treatments = Treatments.latest(15);
            if (treatments != null) {
                for (Treatments t : treatments) {
                    if (t == null) continue;
                    StringBuilder lbl = new StringBuilder();
                    if (t.insulin > 0) lbl.append(String.format(Locale.US, "%.1fU", t.insulin));
                    if (t.carbs > 0) {
                        if (lbl.length() > 0) lbl.append(" ");
                        lbl.append(Math.round(t.carbs)).append("g");
                    }
                    int color = t.insulin > 0 ? Color.parseColor("#A78BFA") : Color.parseColor("#10B981");
                    list.add(new FuturisticGlucoseChartView.TreatmentMarker(t.timestamp, lbl.toString(), color));
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private float parsePrefFloat(String key, float fallback) {
        try {
            return Float.parseFloat(Pref.getString(key, String.valueOf(fallback)));
        } catch (Exception e) {
            return fallback;
        }
    }

    private double parseDouble(String s) {
        try {
            return Double.parseDouble(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private String formatBg(float mgdl, boolean mmol) {
        if (mmol) return String.format(Locale.US, "%.1f", mgdl / 18.0182f);
        return String.valueOf(Math.round(mgdl));
    }

    private int colorForBg(float mgdl, float lowTh, float highTh) {
        if (mgdl <= 0) return Color.parseColor("#F1F5F9");
        if (mgdl <= lowTh) return Color.parseColor("#EF4444");
        if (mgdl >= highTh) return Color.parseColor("#F59E0B");
        return Color.parseColor("#F8FAFC");
    }

    private String minutesAgo(long ts) {
        long mins = Math.max(0, (System.currentTimeMillis() - ts) / 60_000L);
        if (mins < 1) return "Just now";
        if (mins < 60) return mins + "m ago";
        return (mins / 60) + "h " + (mins % 60) + "m ago";
    }
}
