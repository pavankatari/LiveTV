package com.livetv.app;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import com.livetv.app.data.Prefs;
import com.livetv.app.util.UpdateChecker;

public class UpdatesSettingsActivity extends Activity {
    private Button btnCheck;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.settings_updates);
        btnCheck = findViewById(R.id.btnCheckUpdate);
        status = findViewById(R.id.settingsStatusText);

        StringBuilder info = new StringBuilder();
        info.append("Version ").append(BuildConfig.VERSION_NAME)
                .append(" (").append(BuildConfig.VERSION_CODE).append(")\n");
        info.append("Updates are also checked automatically on app startup.");
        TextView infoText = findViewById(R.id.updatesInfo);
        if (infoText != null) infoText.setText(info.toString());

        btnCheck.setOnClickListener(v -> checkForUpdateNow());
    }

    private void checkForUpdateNow() {
        setStatus("Update check avuthundi…");
        new Thread(() -> {
            try {
                UpdateChecker.Release release = UpdateChecker.fetchLatestBlocking();
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    if (release != null && UpdateChecker.isNewerVersion(release.versionName)) {
                        UpdateChecker.showUpdateDialog(this, release);
                    } else {
                        setStatus("Mee app latest version (" + BuildConfig.VERSION_NAME + ") lo undi.");
                    }
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (!isFinishing()) {
                        setStatus("Update check failed: " + error.getMessage());
                    }
                });
            }
        }).start();
    }

    private void setStatus(String text) {
        if (status != null) status.setText(text);
    }
}
