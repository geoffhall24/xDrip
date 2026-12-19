package com.eveningoutpost.dexdrip.dualprofile;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Futuristic Carbs & Omnipod 5 Bolus entry dialog replacing xDrip+'s legacy calculator keypad
 * with quick-add pills, carb slider, 0.05U precision steppers, live Smart Bolus Estimator,
 * meal tags, time offsets, and dual-profile child switching (with 1-tap Classic Keypad fallback).
 */
public class ModernTreatmentDialog {

    public interface OnTreatmentSavedListener {
        void onSaved();
    }

    private static final String[] EVENT_TYPES = new String[]{
            "Meal Bolus", "Correction Bolus", "Carb Correction", "Pod Change", "Note"
    };
    private static final String[] MEAL_TAGS = new String[]{
            "Breakfast", "Lunch", "Dinner", "Snack", "Low Treat", "Sports"
    };
    private static final int[] TIME_OFFSETS_MIN = new int[]{0, -5, -10, -15, -30};

    public static void show(
            final Activity activity,
            final int initialProfileSlot,
            final Runnable classicKeypadFallback,
            final OnTreatmentSavedListener listener) {

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View root = LayoutInflater.from(activity).inflate(R.layout.dialog_modern_treatment, null);
        dialog.setContentView(root);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT);
        }

        final int[] selectedProfile = new int[]{initialProfileSlot == 2 ? 2 : 1};
        final String[] selectedEvent = new String[]{"Meal Bolus"};
        final String[] selectedTag = new String[]{""};
        final int[] selectedOffsetMin = new int[]{0};
        final double[] carbsVal = new double[]{0};
        final double[] insulinVal = new double[]{0};
        final double[] smartSuggested = new double[]{0};

        Button btnClassic = root.findViewById(R.id.mt_btn_classic);
        if (classicKeypadFallback == null) {
            btnClassic.setVisibility(View.GONE);
        } else {
            btnClassic.setOnClickListener(v -> {
                dialog.dismiss();
                classicKeypadFallback.run();
            });
        }

        Button btnP1 = root.findViewById(R.id.mt_btn_p1);
        Button btnP2 = root.findViewById(R.id.mt_btn_p2);
        btnP1.setText(DualProfileManager.getPrimaryName(activity));
        btnP2.setText(DualProfileManager.getSecondaryName(activity));
        if (!DualProfileManager.isSecondaryEnabled(activity)) {
            btnP2.setVisibility(View.GONE);
            selectedProfile[0] = 1;
        }

        TextView tvCarbs = root.findViewById(R.id.mt_carbs_value);
        SeekBar carbsSlider = root.findViewById(R.id.mt_carbs_slider);
        TextView tvInsulin = root.findViewById(R.id.mt_insulin_value);
        TextView tvSmartDetail = root.findViewById(R.id.mt_smart_bolus_detail);
        Button btnApplySmart = root.findViewById(R.id.mt_btn_apply_smart);
        EditText etNotes = root.findViewById(R.id.mt_notes);

        float d = activity.getResources().getDisplayMetrics().density;

        Runnable refreshReadouts = () -> {
            tvCarbs.setText(Math.round(carbsVal[0]) + " g");
            int sliderPos = Math.max(0, Math.min(120, (int) Math.round(carbsVal[0])));
            if (carbsSlider.getProgress() != sliderPos) {
                carbsSlider.setProgress(sliderPos);
            }
            tvInsulin.setText(String.format(Locale.US, "%.2f U", insulinVal[0]));

            // Update child pill styling
            stylePill(btnP1, selectedProfile[0] == 1);
            stylePill(btnP2, selectedProfile[0] == 2);

            // Compute live Smart Bolus Estimate
            float liveBg = 0f;
            float iob = 0f;
            float target;
            float icr;
            float isf;
            if (selectedProfile[0] == 1) {
                try {
                    BgReading last = BgReading.lastNoSenssor();
                    if (last != null) liveBg = (float) last.calculated_value;
                } catch (Exception ignored) {
                }
                target = parsePrefFloat("plus_target_range", 150f);
                icr = DualProfileManager.getPrimaryCarbRatio(activity);
                isf = DualProfileManager.getPrimaryIsf(activity);
            } else {
                DualProfileManager.SecondarySnapshot snap = DualProfileManager.loadCachedSnapshot(activity);
                liveBg = snap.latestMgdl;
                iob = snap.iob;
                target = DualProfileManager.getSecondaryTargetBg(activity);
                icr = DualProfileManager.getSecondaryCarbRatio(activity);
                isf = DualProfileManager.getSecondaryIsf(activity);
            }

            double mealBolus = carbsVal[0] > 0 && icr > 0 ? carbsVal[0] / icr : 0.0;
            double corrBolus = (liveBg > target && isf > 0) ? (liveBg - target) / isf : 0.0;
            double net = Math.max(0.0, mealBolus + corrBolus - iob);
            // Round to Omnipod 5 0.05U step
            net = Math.round(net * 20.0) / 20.0;
            smartSuggested[0] = net;

            String bgLabel = liveBg > 0 ? (Math.round(liveBg) + " mg/dL") : "--";
            tvSmartDetail.setText(String.format(
                    Locale.US,
                    "BG %s · Target %d · ICR 1:%d · ISF %d · IOB %.2fU",
                    bgLabel, Math.round(target), Math.round(icr), Math.round(isf), iob));
            btnApplySmart.setText(String.format(Locale.US, "Apply %.2fU", net));
        };

        btnP1.setOnClickListener(v -> {
            selectedProfile[0] = 1;
            refreshReadouts.run();
        });
        btnP2.setOnClickListener(v -> {
            selectedProfile[0] = 2;
            refreshReadouts.run();
        });

        // Event Type Chips
        LinearLayout eventContainer = root.findViewById(R.id.mt_event_types);
        List<Button> eventButtons = new ArrayList<>();
        for (final String ev : EVENT_TYPES) {
            Button b = makeChip(activity, ev, d);
            b.setOnClickListener(v -> {
                selectedEvent[0] = ev;
                for (Button eb : eventButtons) stylePill(eb, eb == b);
                if ("Pod Change".equals(ev)) {
                    carbsVal[0] = 0;
                    insulinVal[0] = 0;
                    if (etNotes.getText().toString().trim().isEmpty()) {
                        etNotes.setText("Omnipod 5 pod change");
                    }
                    refreshReadouts.run();
                }
            });
            stylePill(b, ev.equals(selectedEvent[0]));
            eventButtons.add(b);
            eventContainer.addView(b);
        }

        // Carbs Controls
        root.findViewById(R.id.mt_carbs_minus).setOnClickListener(v -> {
            carbsVal[0] = Math.max(0, carbsVal[0] - 5);
            refreshReadouts.run();
        });
        root.findViewById(R.id.mt_carbs_plus).setOnClickListener(v -> {
            carbsVal[0] = Math.min(300, carbsVal[0] + 5);
            refreshReadouts.run();
        });
        carbsSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    carbsVal[0] = progress;
                    refreshReadouts.run();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        LinearLayout carbsPresets = root.findViewById(R.id.mt_carbs_presets);
        int[] carbAdds = new int[]{5, 10, 15, 30, 45};
        for (final int add : carbAdds) {
            Button b = makePresetButton(activity, "+" + add + "g", d);
            b.setOnClickListener(v -> {
                carbsVal[0] = Math.min(300, carbsVal[0] + add);
                refreshReadouts.run();
            });
            carbsPresets.addView(b);
        }
        Button clearCarbs = makePresetButton(activity, "0", d);
        clearCarbs.setOnClickListener(v -> {
            carbsVal[0] = 0;
            refreshReadouts.run();
        });
        carbsPresets.addView(clearCarbs);

        // Smart Bolus Apply
        btnApplySmart.setOnClickListener(v -> {
            insulinVal[0] = smartSuggested[0];
            refreshReadouts.run();
            Toast.makeText(activity, String.format(Locale.US, "Applied %.2fU estimate", insulinVal[0]), Toast.LENGTH_SHORT).show();
        });

        // Insulin Controls (0.05U Omnipod precision)
        root.findViewById(R.id.mt_ins_minus_half).setOnClickListener(v -> {
            insulinVal[0] = round05(Math.max(0, insulinVal[0] - 0.5));
            refreshReadouts.run();
        });
        root.findViewById(R.id.mt_ins_minus_fine).setOnClickListener(v -> {
            insulinVal[0] = round05(Math.max(0, insulinVal[0] - 0.05));
            refreshReadouts.run();
        });
        root.findViewById(R.id.mt_ins_plus_fine).setOnClickListener(v -> {
            insulinVal[0] = round05(Math.min(40, insulinVal[0] + 0.05));
            refreshReadouts.run();
        });
        root.findViewById(R.id.mt_ins_plus_half).setOnClickListener(v -> {
            insulinVal[0] = round05(Math.min(40, insulinVal[0] + 0.5));
            refreshReadouts.run();
        });

        LinearLayout insPresets = root.findViewById(R.id.mt_insulin_presets);
        double[] insAdds = new double[]{0.25, 0.5, 1.0, 2.0, 5.0};
        for (final double add : insAdds) {
            String lbl = add == Math.floor(add) ? String.format(Locale.US, "+%.0fU", add) : String.format(Locale.US, "+%.2gU", add);
            Button b = makePresetButton(activity, lbl, d);
            b.setOnClickListener(v -> {
                insulinVal[0] = round05(Math.min(40, insulinVal[0] + add));
                refreshReadouts.run();
            });
            insPresets.addView(b);
        }
        Button clearIns = makePresetButton(activity, "0", d);
        clearIns.setOnClickListener(v -> {
            insulinVal[0] = 0;
            refreshReadouts.run();
        });
        insPresets.addView(clearIns);

        // Meal Tags
        LinearLayout tagContainer = root.findViewById(R.id.mt_meal_tags);
        List<Button> tagButtons = new ArrayList<>();
        for (final String tag : MEAL_TAGS) {
            Button b = makeChip(activity, tag, d);
            b.setOnClickListener(v -> {
                if (tag.equals(selectedTag[0])) {
                    selectedTag[0] = "";
                } else {
                    selectedTag[0] = tag;
                }
                for (Button tb : tagButtons) {
                    stylePill(tb, tb.getText().toString().equals(selectedTag[0]));
                }
            });
            stylePill(b, false);
            tagButtons.add(b);
            tagContainer.addView(b);
        }

        // Time Offsets
        LinearLayout timeContainer = root.findViewById(R.id.mt_time_offsets);
        List<Button> timeButtons = new ArrayList<>();
        for (final int min : TIME_OFFSETS_MIN) {
            Button b = makePresetButton(activity, min == 0 ? "Now" : (min + "m"), d);
            b.setOnClickListener(v -> {
                selectedOffsetMin[0] = min;
                for (Button tb : timeButtons) stylePill(tb, tb == b);
            });
            stylePill(b, min == 0);
            timeButtons.add(b);
            timeContainer.addView(b);
        }

        root.findViewById(R.id.mt_btn_cancel).setOnClickListener(v -> dialog.dismiss());

        root.findViewById(R.id.mt_btn_save).setOnClickListener(v -> {
            double c = carbsVal[0];
            double ins = insulinVal[0];
            String note = etNotes.getText().toString().trim();
            String tag = selectedTag[0];
            String ev = selectedEvent[0];
            long ts = System.currentTimeMillis() + (selectedOffsetMin[0] * 60_000L);

            if (c <= 0 && ins <= 0 && note.isEmpty() && !"Pod Change".equals(ev)) {
                Toast.makeText(activity, "Add carbs, insulin, or a note first", Toast.LENGTH_SHORT).show();
                return;
            }

            String combinedNote = note;
            if (!tag.isEmpty()) {
                combinedNote = "[" + tag + "] " + combinedNote;
            }
            if ("Pod Change".equals(ev) && combinedNote.isEmpty()) {
                combinedNote = "Omnipod 5 Pod Change";
            }

            if (selectedProfile[0] == 1) {
                if (c > 0 || ins > 0) {
                    Treatments t = Treatments.create(c, ins, ts);
                    if (t != null && !combinedNote.isEmpty()) {
                        t.notes = combinedNote.trim();
                        t.save();
                    }
                } else {
                    Treatments.create_note(combinedNote.trim(), ts);
                }
                Toast.makeText(activity, "Logged for " + DualProfileManager.getPrimaryName(activity), Toast.LENGTH_SHORT).show();
                dialog.dismiss();
                if (listener != null) listener.onSaved();
            } else {
                String child = DualProfileManager.getSecondaryName(activity);
                DualProfileManager.postTreatment(activity, ev, c, ins, tag, note, ts, (ok, msg) -> {
                    Toast.makeText(activity, ok ? "Synced treatment for " + child : "Error: " + msg, Toast.LENGTH_SHORT).show();
                    if (listener != null) listener.onSaved();
                });
                dialog.dismiss();
            }
        });

        refreshReadouts.run();
        dialog.show();
    }

    private static double round05(double v) {
        return Math.round(v * 20.0) / 20.0;
    }

    private static float parsePrefFloat(String key, float fallback) {
        try {
            return Float.parseFloat(Pref.getString(key, String.valueOf(fallback)));
        } catch (Exception e) {
            return fallback;
        }
    }

    private static void stylePill(Button btn, boolean active) {
        btn.setBackgroundResource(active ? R.drawable.bg_pill_button_active : R.drawable.bg_pill_button);
        btn.setTextColor(active ? Color.WHITE : Color.parseColor("#CBD5E1"));
    }

    private static Button makeChip(Activity act, String label, float d) {
        Button b = new Button(act);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(11f);
        b.setPadding((int) (10 * d), (int) (4 * d), (int) (10 * d), (int) (4 * d));
        b.setMinHeight((int) (32 * d));
        b.setMinimumHeight((int) (32 * d));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, (int) (32 * d));
        lp.setMarginEnd((int) (6 * d));
        b.setLayoutParams(lp);
        return b;
    }

    private static Button makePresetButton(Activity act, String label, float d) {
        Button b = new Button(act);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(11f);
        b.setTextColor(Color.parseColor("#E2E8F0"));
        b.setBackgroundResource(R.drawable.bg_pill_button);
        b.setPadding((int) (4 * d), (int) (2 * d), (int) (4 * d), (int) (2 * d));
        b.setMinHeight((int) (32 * d));
        b.setMinimumHeight((int) (32 * d));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, (int) (32 * d), 1f);
        lp.setMarginEnd((int) (4 * d));
        b.setLayoutParams(lp);
        return b;
    }
}
