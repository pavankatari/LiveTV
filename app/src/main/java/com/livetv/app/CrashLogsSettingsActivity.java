package com.livetv.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import com.livetv.app.data.Prefs;
import com.livetv.app.util.CrashLogger;
import com.livetv.app.util.PlaybackLogger;

public class CrashLogsSettingsActivity extends Activity {
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.settings_crashlogs);
        status = findViewById(R.id.settingsStatusText);

        findViewById(R.id.btnCrashLog).setOnClickListener(v -> {
            String crash = CrashLogger.readLastCrash(this);
            setStatus(crash != null ? crash : "No crash recorded yet.");
        });
        findViewById(R.id.btnCopyCrashLog).setOnClickListener(v -> {
            String crash = CrashLogger.readLastCrash(this);
            String playback = PlaybackLogger.readLast(this);
            if ((crash == null || crash.trim().isEmpty())
                    && (playback == null || playback.trim().isEmpty())) {
                Toast.makeText(this, "No logs to copy.", Toast.LENGTH_SHORT).show();
                return;
            }
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                StringBuilder text = new StringBuilder("LiveTV Build ")
                        .append(BuildConfig.VERSION_NAME).append(" (")
                        .append(BuildConfig.VERSION_CODE).append(")\n");
                if (crash != null && !crash.trim().isEmpty()) {
                    text.append("\n--- Last crash ---\n").append(crash);
                }
                if (playback != null && !playback.trim().isEmpty()) {
                    text.append("\n\n--- Last playback error ---\n").append(playback);
                }
                clipboard.setPrimaryClip(ClipData.newPlainText("LiveTV logs", text.toString()));
                Toast.makeText(this, "Logs copied.", Toast.LENGTH_SHORT).show();
            }
        });
        findViewById(R.id.btnClearLogs).setOnClickListener(v -> {
            CrashLogger.clearLastCrash(this);
            PlaybackLogger.clear(this);
            setStatus("Crash and playback logs cleared.");
        });
    }

    private void setStatus(String text) {
        if (status != null) status.setText(text);
    }
}
