package com.livetv.app;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import com.livetv.app.data.Prefs;

public class AudioSettingsActivity extends Activity {
    private Button btnAudioOnly;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.settings_audio);
        btnAudioOnly = findViewById(R.id.btnAudioOnly);
        status = findViewById(R.id.settingsStatusText);
        updateButton();

        btnAudioOnly.setOnClickListener(v -> {
            boolean next = !Prefs.getAudioOnlyDefault(this);
            Prefs.setAudioOnlyDefault(this, next);
            updateButton();
            setStatus("Default audio-only: " + (next ? "On" : "Off"));
        });
    }

    private void updateButton() {
        btnAudioOnly.setText("Default audio only: "
                + (Prefs.getAudioOnlyDefault(this) ? "On" : "Off"));
    }

    private void setStatus(String text) {
        if (status != null) status.setText(text);
    }
}
