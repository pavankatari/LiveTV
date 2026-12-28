package com.livetv.app;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.widget.CompoundButton;
import android.widget.Switch;
import android.widget.TextView;

import com.livetv.app.data.Prefs;

public class AutoQualityActivity extends Activity {
    private Switch qualitySwitch;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.settings_auto_quality);
        qualitySwitch = findViewById(R.id.autoQualitySwitch);
        status = findViewById(R.id.settingsStatusText);

        qualitySwitch.setChecked(Prefs.getAutoQuality(this));
        qualitySwitch.setOnCheckedChangeListener((b, checked) -> {
            Prefs.setAutoQuality(this, checked);
            status.setText("Auto Quality: " + (checked ? "On" : "Off")
                    + ". Adjusts video quality based on network speed.");
        });

        status.setText("Auto Quality: " + (Prefs.getAutoQuality(this) ? "On" : "Off"));
    }
}
