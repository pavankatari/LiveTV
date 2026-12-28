package com.livetv.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;

import com.livetv.app.data.Prefs;

public class ThemeSettingsActivity extends Activity {
    private Switch largeTextSwitch;
    private Switch highContrastSwitch;
    private Switch familyModeSwitch;
    private Switch familyAutoPlaySwitch;
    private Switch familyFavShelfSwitch;
    private Switch pinEnabledSwitch;
    private Switch pinSettingsSwitch;
    private Switch pinPlaylistsSwitch;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.settings_theme);
        largeTextSwitch = findViewById(R.id.largeTextSwitch);
        highContrastSwitch = findViewById(R.id.highContrastSwitch);
        familyModeSwitch = findViewById(R.id.familyModeSwitch);
        familyAutoPlaySwitch = findViewById(R.id.familyAutoPlaySwitch);
        familyFavShelfSwitch = findViewById(R.id.familyFavShelfSwitch);
        pinEnabledSwitch = findViewById(R.id.pinEnabledSwitch);
        pinSettingsSwitch = findViewById(R.id.pinSettingsSwitch);
        pinPlaylistsSwitch = findViewById(R.id.pinPlaylistsSwitch);
        status = findViewById(R.id.settingsStatusText);

        largeTextSwitch.setChecked(Prefs.getLargeText(this));
        highContrastSwitch.setChecked(Prefs.getHighContrast(this));
        familyModeSwitch.setChecked(Prefs.getFamilyMode(this));
        familyAutoPlaySwitch.setChecked(Prefs.getFamilyAutoplay(this));
        familyFavShelfSwitch.setChecked(Prefs.getFamilyFavShelf(this));
        pinEnabledSwitch.setChecked(Prefs.getPinEnabled(this));
        pinSettingsSwitch.setChecked(Prefs.getPinLockSettings(this));
        pinPlaylistsSwitch.setChecked(Prefs.getPinLockPlaylists(this));
        updateStatus();

        largeTextSwitch.setOnCheckedChangeListener((b, checked) -> {
            Prefs.setLargeText(this, checked);
            updateStatus();
        });
        highContrastSwitch.setOnCheckedChangeListener((b, checked) -> {
            Prefs.setHighContrast(this, checked);
            updateStatus();
        });
        familyModeSwitch.setOnCheckedChangeListener((b, checked) -> {
            Prefs.setFamilyMode(this, checked);
            familyAutoPlaySwitch.setEnabled(checked);
            familyFavShelfSwitch.setEnabled(checked);
            updateStatus();
        });
        familyAutoPlaySwitch.setOnCheckedChangeListener((b, checked) -> Prefs.setFamilyAutoplay(this, checked));
        familyFavShelfSwitch.setOnCheckedChangeListener((b, checked) -> Prefs.setFamilyFavShelf(this, checked));

        pinEnabledSwitch.setOnCheckedChangeListener((b, checked) -> {
            Prefs.setPinEnabled(this, checked);
            if (checked && Prefs.getPinCode(this).isEmpty()) {
                setPinDialog();
            }
            pinSettingsSwitch.setEnabled(checked);
            pinPlaylistsSwitch.setEnabled(checked);
            updateStatus();
        });
        pinSettingsSwitch.setOnCheckedChangeListener((b, checked) -> Prefs.setPinLockSettings(this, checked));
        pinPlaylistsSwitch.setOnCheckedChangeListener((b, checked) -> Prefs.setPinLockPlaylists(this, checked));

        pinSettingsSwitch.setEnabled(Prefs.getPinEnabled(this));
        pinPlaylistsSwitch.setEnabled(Prefs.getPinEnabled(this));

        Button btnSetPin = findViewById(R.id.btnSetPin);
        if (btnSetPin != null) btnSetPin.setOnClickListener(v -> setPinDialog());

        findViewById(R.id.btnTheme).setOnClickListener(v -> showThemePicker());
        findViewById(R.id.btnAccentColor).setOnClickListener(v -> showAccentPicker());
    }

    private void updateStatus() {
        StringBuilder s = new StringBuilder();
        s.append("Theme: ").append(Prefs.getTheme(this)).append("  •  ");
        s.append("Accent: ").append(Prefs.getAccentColor(this)).append("  •  ");
        s.append("Family Mode: ").append(Prefs.getFamilyMode(this) ? "On" : "Off").append("  •  ");
        s.append("PIN Lock: ").append(Prefs.getPinEnabled(this) ? "On" : "Off");
        if (status != null) status.setText(s.toString());
    }

    private void setPinDialog() {
        EditText input = new EditText(this);
        input.setHint("4-digit PIN");
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER |
                android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setFilters(new android.text.InputFilter[]{
                new android.text.InputFilter.LengthFilter(4)});
        new AlertDialog.Builder(this)
                .setTitle("Set PIN Lock")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    String code = input.getText().toString().trim();
                    if (code.length() != 4) {
                        android.widget.Toast.makeText(this, "Enter exactly 4 digits", android.widget.Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Prefs.setPinCode(this, code);
                    if (!Prefs.getPinEnabled(this)) Prefs.setPinEnabled(this, true);
                    pinEnabledSwitch.setChecked(true);
                    pinSettingsSwitch.setEnabled(true);
                    pinPlaylistsSwitch.setEnabled(true);
                    updateStatus();
                }).show();
    }

    private void showThemePicker() {
        String[] themes = {"Dark", "Light", "Black"};
        int sel = "dark".equals(Prefs.getTheme(this)) ? 0
                : "light".equals(Prefs.getTheme(this)) ? 1 : 2;
        new AlertDialog.Builder(this).setTitle("Theme")
                .setSingleChoiceItems(themes, sel, (d, w) -> {
                    String val = w == 0 ? "dark" : w == 1 ? "light" : "black";
                    Prefs.setTheme(this, val);
                    updateStatus();
                    d.dismiss();
                }).setNegativeButton("Cancel", null).show();
    }

    private void showAccentPicker() {
        String[] colors = {"Cyan (#22D3EE)", "Violet (#8B7CFF)", "Gold (#F5C518)", "Green (#4ADE80)", "Rose (#FB7185)"};
        String[] vals = {"#22D3EE", "#8B7CFF", "#F5C518", "#4ADE80", "#FB7185"};
        int sel = 0;
        String cur = Prefs.getAccentColor(this);
        for (int i = 0; i < vals.length; i++) if (vals[i].equals(cur)) sel = i;
        new AlertDialog.Builder(this).setTitle("Accent Color")
                .setSingleChoiceItems(colors, sel, (d, w) -> {
                    Prefs.setAccentColor(this, vals[w]);
                    updateStatus();
                    d.dismiss();
                }).setNegativeButton("Cancel", null).show();
    }
}
