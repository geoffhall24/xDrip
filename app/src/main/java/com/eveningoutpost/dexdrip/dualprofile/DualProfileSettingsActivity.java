package com.eveningoutpost.dexdrip.dualprofile;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.eveningoutpost.dexdrip.BaseAppCompatActivity;
import com.eveningoutpost.dexdrip.R;

import java.util.HashMap;
import java.util.Map;

/**
 * Caregiver configuration screen for Brayden (Profile 1) & Damari (Profile 2)
 * dual-profile sync, independent alert thresholds, Smart Bolus ICR/ISF ratios,
 * push care recommendations, and a robust custom MP3/WAV/OGG/Ringtone audio file chooser.
 */
public class DualProfileSettingsActivity extends BaseAppCompatActivity {

    private static final int REQ_PICK_AUDIO_FILE = 4101;
    private static final int REQ_PICK_RINGTONE = 4102;

    private EditText editP1Name;
    private EditText editP1Icr;
    private EditText editP1Isf;
    private EditText editP1Url;
    private EditText editP1Secret;
    private Switch switchFuturisticPrimary;

    private Switch switchP2Enabled;
    private EditText editP2Name;
    private EditText editP2Url;
    private EditText editP2Secret;
    private EditText editP2UrgentLow;
    private EditText editP2Low;
    private EditText editP2High;
    private EditText editP2Stale;
    private EditText editP2Icr;
    private EditText editP2Isf;
    private Switch switchP2Alarms;
    private TextView statusText;

    private LinearLayout audioSlotsContainer;
    private final Map<String, TextView> audioSlotLabels = new HashMap<>();
    private String pendingAudioSlot = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dual_profile_settings);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Dual-Profile & Audio Studio");
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        editP1Name = findViewById(R.id.dp_p1_name);
        editP1Icr = findViewById(R.id.dp_p1_icr);
        editP1Isf = findViewById(R.id.dp_p1_isf);
        editP1Url = findViewById(R.id.dp_p1_url);
        editP1Secret = findViewById(R.id.dp_p1_secret);
        switchFuturisticPrimary = findViewById(R.id.dp_futuristic_primary);

        switchP2Enabled = findViewById(R.id.dp_p2_enabled);
        editP2Name = findViewById(R.id.dp_p2_name);
        editP2Url = findViewById(R.id.dp_p2_url);
        editP2Secret = findViewById(R.id.dp_p2_secret);
        editP2UrgentLow = findViewById(R.id.dp_p2_urgent_low);
        editP2Low = findViewById(R.id.dp_p2_low);
        editP2High = findViewById(R.id.dp_p2_high);
        editP2Stale = findViewById(R.id.dp_p2_stale);
        editP2Icr = findViewById(R.id.dp_p2_icr);
        editP2Isf = findViewById(R.id.dp_p2_isf);
        switchP2Alarms = findViewById(R.id.dp_p2_alarms);
        statusText = findViewById(R.id.dp_status_text);
        audioSlotsContainer = findViewById(R.id.dp_audio_slots_container);

        loadValues();
        buildAudioChooserRows();

        Button btnSound = findViewById(R.id.dp_btn_sound_channel);
        btnSound.setOnClickListener(v -> {
            saveValues();
            DualProfileAlarmHelper.ensureChannels(this);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent i = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS);
                i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                i.putExtra(Settings.EXTRA_CHANNEL_ID, DualProfileAlarmHelper.CHANNEL_LOW);
                startActivity(i);
            } else {
                Toast.makeText(this, "Customize notification sounds in Android App Settings", Toast.LENGTH_SHORT).show();
            }
        });

        Button btnTestSync = findViewById(R.id.dp_btn_test_sync);
        btnTestSync.setOnClickListener(v -> {
            saveValues();
            statusText.setText("Syncing " + DualProfileManager.getSecondaryName(this) + " & recommendations...");
            DualProfileManager.syncNow(this, (ok, msg) -> {
                statusText.setText(ok ? "Connected: " + msg : "Sync issue: " + msg);
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            });
        });

        Button btnSave = findViewById(R.id.dp_btn_save);
        btnSave.setOnClickListener(v -> {
            saveValues();
            DualProfileSyncWorker.schedule(this);
            Toast.makeText(this, "Dual-Profile & Audio settings saved", Toast.LENGTH_SHORT).show();
            finish();
        });
    }

    private void buildAudioChooserRows() {
        if (audioSlotsContainer == null) return;
        audioSlotsContainer.removeAllViews();
        audioSlotLabels.clear();

        String[][] slots = new String[][]{
                {DualProfileManager.SLOT_URGENT_LOW, "Urgent Low Alarm", "#F43F5E"},
                {DualProfileManager.SLOT_LOW, "Low Glucose Alarm", "#FB7185"},
                {DualProfileManager.SLOT_HIGH, "High Glucose Alarm", "#F59E0B"},
                {DualProfileManager.SLOT_STALE, "Missed / Stale Sensor", "#94A3B8"},
                {DualProfileManager.SLOT_RECOMMENDATION, "Caregiver Push Recommendation", "#38BDF8"}
        };

        float d = getResources().getDisplayMetrics().density;
        for (String[] def : slots) {
            final String slotKey = def[0];
            final String title = def[1];
            final int accent = Color.parseColor(def[2]);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_card_elevated);
            int pad = (int) (12 * d);
            card.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = (int) (10 * d);
            card.setLayoutParams(lp);

            TextView titleTv = new TextView(this);
            titleTv.setText(title);
            titleTv.setTextColor(accent);
            titleTv.setTextSize(13f);
            titleTv.setTypeface(null, android.graphics.Typeface.BOLD);
            card.addView(titleTv);

            TextView currentTv = new TextView(this);
            currentTv.setText("Active: " + DualProfileManager.getAlertAudioName(this, slotKey));
            currentTv.setTextColor(Color.parseColor("#E2E8F0"));
            currentTv.setTextSize(12f);
            LinearLayout.LayoutParams curLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            curLp.topMargin = (int) (3 * d);
            curLp.bottomMargin = (int) (8 * d);
            currentTv.setLayoutParams(curLp);
            card.addView(currentTv);
            audioSlotLabels.put(slotKey, currentTv);

            LinearLayout btnRow = new LinearLayout(this);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);

            Button btnFile = makeCompactButton("Audio File", d);
            btnFile.setOnClickListener(v -> launchAudioFilePicker(slotKey));

            Button btnTone = makeCompactButton("Ringtone", d);
            btnTone.setOnClickListener(v -> launchRingtonePicker(slotKey, title));

            Button btnPlay = makeCompactButton("Test", d);
            btnPlay.setOnClickListener(v -> {
                if (DualProfileAlarmHelper.isAudioPlaying()) {
                    DualProfileAlarmHelper.stopActiveAlertAudio();
                    Toast.makeText(this, "Stopped audio preview", Toast.LENGTH_SHORT).show();
                    return;
                }
                String uriStr = DualProfileManager.getAlertAudioUri(this, slotKey);
                Uri targetUri = (uriStr != null && !uriStr.isEmpty())
                        ? Uri.parse(uriStr)
                        : RingtoneManager.getDefaultUri(
                                DualProfileManager.SLOT_URGENT_LOW.equals(slotKey) || DualProfileManager.SLOT_LOW.equals(slotKey)
                                        ? RingtoneManager.TYPE_ALARM
                                        : RingtoneManager.TYPE_NOTIFICATION);
                boolean ok = DualProfileAlarmHelper.playAudioUri(this, targetUri);
                Toast.makeText(this, ok ? "Playing: " + DualProfileManager.getAlertAudioName(this, slotKey) + " (tap again to stop)" : "Could not play audio file", Toast.LENGTH_SHORT).show();
            });

            Button btnReset = makeCompactButton("Reset", d);
            btnReset.setOnClickListener(v -> {
                DualProfileAlarmHelper.stopActiveAlertAudio();
                DualProfileManager.clearAlertAudio(this, slotKey);
                refreshAudioLabel(slotKey);
                Toast.makeText(this, title + " reset to System Default", Toast.LENGTH_SHORT).show();
            });

            btnRow.addView(btnFile);
            btnRow.addView(btnTone);
            btnRow.addView(btnPlay);
            btnRow.addView(btnReset);
            card.addView(btnRow);

            audioSlotsContainer.addView(card);
        }
    }

    private Button makeCompactButton(String label, float d) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(11f);
        b.setTextColor(Color.parseColor("#E2E8F0"));
        b.setBackgroundResource(R.drawable.bg_pill_button);
        b.setPadding((int) (6 * d), (int) (4 * d), (int) (6 * d), (int) (4 * d));
        b.setMinimumHeight((int) (34 * d));
        b.setMinHeight((int) (34 * d));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, (int) (36 * d), 1f);
        lp.setMarginEnd((int) (4 * d));
        b.setLayoutParams(lp);
        return b;
    }

    private void launchAudioFilePicker(String slotKey) {
        pendingAudioSlot = slotKey;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQ_PICK_AUDIO_FILE);
        } catch (Exception e) {
            Toast.makeText(this, "No audio file browser available on device", Toast.LENGTH_SHORT).show();
        }
    }

    private void launchRingtonePicker(String slotKey, String title) {
        pendingAudioSlot = slotKey;
        Intent intent = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose Ringtone — " + title);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false);
        String existing = DualProfileManager.getAlertAudioUri(this, slotKey);
        if (existing != null && !existing.isEmpty()) {
            intent.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(existing));
        }
        try {
            startActivityForResult(intent, REQ_PICK_RINGTONE);
        } catch (Exception e) {
            Toast.makeText(this, "Ringtone picker unavailable", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != Activity.RESULT_OK || data == null || pendingAudioSlot == null) return;

        if (requestCode == REQ_PICK_AUDIO_FILE) {
            Uri uri = data.getData();
            if (uri != null) {
                try {
                    getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) {
                }
                String displayName = resolveDisplayName(uri);
                DualProfileManager.setAlertAudio(this, pendingAudioSlot, uri.toString(), displayName);
                refreshAudioLabel(pendingAudioSlot);
                DualProfileAlarmHelper.playAudioUri(this, uri);
                Toast.makeText(this, "Saved audio file: " + displayName, Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == REQ_PICK_RINGTONE) {
            Uri uri = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
            if (uri != null) {
                Ringtone rt = RingtoneManager.getRingtone(this, uri);
                String name = rt != null ? rt.getTitle(this) : "System Tone";
                DualProfileManager.setAlertAudio(this, pendingAudioSlot, uri.toString(), name);
                refreshAudioLabel(pendingAudioSlot);
                DualProfileAlarmHelper.playAudioUri(this, uri);
                Toast.makeText(this, "Saved ringtone: " + name, Toast.LENGTH_SHORT).show();
            }
        }
        pendingAudioSlot = null;
    }

    private String resolveDisplayName(Uri uri) {
        String name = null;
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) name = c.getString(idx);
            }
        } catch (Exception ignored) {
        }
        if (name == null || name.trim().isEmpty()) {
            String last = uri.getLastPathSegment();
            name = last != null ? last : "Custom Audio File";
        }
        return name;
    }

    private void refreshAudioLabel(String slotKey) {
        TextView tv = audioSlotLabels.get(slotKey);
        if (tv != null) {
            tv.setText("Active: " + DualProfileManager.getAlertAudioName(this, slotKey));
        }
    }

    private void loadValues() {
        editP1Name.setText(DualProfileManager.getPrimaryName(this));
        editP1Icr.setText(String.valueOf(Math.round(DualProfileManager.getPrimaryCarbRatio(this))));
        editP1Isf.setText(String.valueOf(Math.round(DualProfileManager.getPrimaryIsf(this))));
        editP1Url.setText(DualProfileManager.getPrimaryUrl(this));
        editP1Secret.setText(DualProfileManager.getPrimarySecret(this));
        switchFuturisticPrimary.setChecked(DualProfileManager.isFuturisticPrimaryEnabled(this));

        switchP2Enabled.setChecked(DualProfileManager.isSecondaryEnabled(this));
        editP2Name.setText(DualProfileManager.getSecondaryName(this));
        editP2Url.setText(DualProfileManager.getSecondaryUrl(this));
        editP2Secret.setText(DualProfileManager.getSecondarySecret(this));
        editP2UrgentLow.setText(String.valueOf(Math.round(DualProfileManager.getSecondaryUrgentLowThreshold(this))));
        editP2Low.setText(String.valueOf(Math.round(DualProfileManager.getSecondaryLowThreshold(this))));
        editP2High.setText(String.valueOf(Math.round(DualProfileManager.getSecondaryHighThreshold(this))));
        editP2Stale.setText(String.valueOf(DualProfileManager.getSecondaryStaleMinutes(this)));
        editP2Icr.setText(String.valueOf(Math.round(DualProfileManager.getSecondaryCarbRatio(this))));
        editP2Isf.setText(String.valueOf(Math.round(DualProfileManager.getSecondaryIsf(this))));
        switchP2Alarms.setChecked(DualProfileManager.isSecondaryAlarmsEnabled(this));
    }

    private void saveValues() {
        DualProfileManager.setPrimaryName(this, editP1Name.getText().toString());
        DualProfileManager.setPrimaryCarbRatio(this, parseFloat(editP1Icr, 12f));
        DualProfileManager.setPrimaryIsf(this, parseFloat(editP1Isf, 45f));
        DualProfileManager.setPrimaryUrl(this, editP1Url.getText().toString());
        DualProfileManager.setPrimarySecret(this, editP1Secret.getText().toString());
        DualProfileManager.setFuturisticPrimaryEnabled(this, switchFuturisticPrimary.isChecked());

        DualProfileManager.setSecondaryEnabled(this, switchP2Enabled.isChecked());
        DualProfileManager.setSecondaryName(this, editP2Name.getText().toString());
        DualProfileManager.setSecondaryUrl(this, editP2Url.getText().toString());
        DualProfileManager.setSecondarySecret(this, editP2Secret.getText().toString());
        DualProfileManager.setSecondaryUrgentLowThreshold(this, parseFloat(editP2UrgentLow, 55f));
        DualProfileManager.setSecondaryLowThreshold(this, parseFloat(editP2Low, 70f));
        DualProfileManager.setSecondaryHighThreshold(this, parseFloat(editP2High, 220f));
        DualProfileManager.setSecondaryStaleMinutes(this, Math.round(parseFloat(editP2Stale, 15f)));
        DualProfileManager.setSecondaryCarbRatio(this, parseFloat(editP2Icr, 15f));
        DualProfileManager.setSecondaryIsf(this, parseFloat(editP2Isf, 55f));
        DualProfileManager.setSecondaryAlarmsEnabled(this, switchP2Alarms.isChecked());
        DualProfileAlarmHelper.ensureChannels(this);
    }

    private float parseFloat(EditText et, float fallback) {
        try {
            return Float.parseFloat(et.getText().toString().trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    @Override
    protected void onDestroy() {
        DualProfileAlarmHelper.stopActiveAlertAudio();
        super.onDestroy();
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
