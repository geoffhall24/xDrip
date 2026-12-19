package com.eveningoutpost.dexdrip.dualprofile;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.eveningoutpost.dexdrip.BaseAppCompatActivity;
import com.eveningoutpost.dexdrip.R;

/**
 * Caregiver configuration screen for Brayden (Profile 1) & Damari (Profile 2)
 * dual-profile sync, independent alert thresholds, futuristic chart toggle,
 * and unique Android notification channel alarm sounds.
 */
public class DualProfileSettingsActivity extends BaseAppCompatActivity {

    private EditText editP1Name;
    private Switch switchFuturisticPrimary;
    private Switch switchP2Enabled;
    private EditText editP2Name;
    private EditText editP2Url;
    private EditText editP2Secret;
    private EditText editP2UrgentLow;
    private EditText editP2Low;
    private EditText editP2High;
    private EditText editP2Stale;
    private Switch switchP2Alarms;
    private TextView statusText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dual_profile_settings);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Dual-Profile Settings");
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        editP1Name = findViewById(R.id.dp_p1_name);
        switchFuturisticPrimary = findViewById(R.id.dp_futuristic_primary);
        switchP2Enabled = findViewById(R.id.dp_p2_enabled);
        editP2Name = findViewById(R.id.dp_p2_name);
        editP2Url = findViewById(R.id.dp_p2_url);
        editP2Secret = findViewById(R.id.dp_p2_secret);
        editP2UrgentLow = findViewById(R.id.dp_p2_urgent_low);
        editP2Low = findViewById(R.id.dp_p2_low);
        editP2High = findViewById(R.id.dp_p2_high);
        editP2Stale = findViewById(R.id.dp_p2_stale);
        switchP2Alarms = findViewById(R.id.dp_p2_alarms);
        statusText = findViewById(R.id.dp_status_text);

        loadValues();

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
            statusText.setText("Syncing " + DualProfileManager.getSecondaryName(this) + "...");
            DualProfileManager.syncNow(this, (ok, msg) -> {
                statusText.setText(ok ? "Connected: " + msg : "Sync issue: " + msg);
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            });
        });

        Button btnSave = findViewById(R.id.dp_btn_save);
        btnSave.setOnClickListener(v -> {
            saveValues();
            DualProfileSyncWorker.schedule(this);
            Toast.makeText(this, "Dual-Profile settings saved", Toast.LENGTH_SHORT).show();
            finish();
        });
    }

    private void loadValues() {
        editP1Name.setText(DualProfileManager.getPrimaryName(this));
        switchFuturisticPrimary.setChecked(DualProfileManager.isFuturisticPrimaryEnabled(this));
        switchP2Enabled.setChecked(DualProfileManager.isSecondaryEnabled(this));
        editP2Name.setText(DualProfileManager.getSecondaryName(this));
        editP2Url.setText(DualProfileManager.getSecondaryUrl(this));
        editP2Secret.setText(DualProfileManager.getSecondarySecret(this));
        editP2UrgentLow.setText(String.valueOf(Math.round(DualProfileManager.getSecondaryUrgentLowThreshold(this))));
        editP2Low.setText(String.valueOf(Math.round(DualProfileManager.getSecondaryLowThreshold(this))));
        editP2High.setText(String.valueOf(Math.round(DualProfileManager.getSecondaryHighThreshold(this))));
        editP2Stale.setText(String.valueOf(DualProfileManager.getSecondaryStaleMinutes(this)));
        switchP2Alarms.setChecked(DualProfileManager.isSecondaryAlarmsEnabled(this));
    }

    private void saveValues() {
        DualProfileManager.setPrimaryName(this, editP1Name.getText().toString());
        DualProfileManager.setFuturisticPrimaryEnabled(this, switchFuturisticPrimary.isChecked());
        DualProfileManager.setSecondaryEnabled(this, switchP2Enabled.isChecked());
        DualProfileManager.setSecondaryName(this, editP2Name.getText().toString());
        DualProfileManager.setSecondaryUrl(this, editP2Url.getText().toString());
        DualProfileManager.setSecondarySecret(this, editP2Secret.getText().toString());
        DualProfileManager.setSecondaryUrgentLowThreshold(this, parseFloat(editP2UrgentLow, 55f));
        DualProfileManager.setSecondaryLowThreshold(this, parseFloat(editP2Low, 70f));
        DualProfileManager.setSecondaryHighThreshold(this, parseFloat(editP2High, 220f));
        DualProfileManager.setSecondaryStaleMinutes(this, Math.round(parseFloat(editP2Stale, 15f)));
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
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
