package com.livetv.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import com.livetv.app.data.Prefs;

public class VideoSettingsActivity extends Activity {
    private Button btnAspect;
    private Button btnQuality;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.settings_video);
        btnAspect = findViewById(R.id.btnAspect);
        btnQuality = findViewById(R.id.btnQuality);
        status = findViewById(R.id.settingsStatusText);
        updateButtons();

        btnAspect.setOnClickListener(v -> {
            String[] labels = {"Fit · full picture", "Fill · stretch", "Zoom · crop"};
            String[] values = {"fit", "fill", "zoom"};
            int sel = "fill".equals(Prefs.getAspectRatio(this)) ? 1
                    : "zoom".equals(Prefs.getAspectRatio(this)) ? 2 : 0;
            new AlertDialog.Builder(this).setTitle("Aspect ratio")
                    .setSingleChoiceItems(labels, sel, (d, w) -> {
                        Prefs.setAspectRatio(this, values[w]);
                        updateButtons();
                        setStatus("Aspect ratio: " + aspectLabel(values[w]));
                        d.dismiss();
                    }).setNegativeButton("Cancel", null).show();
        });

        btnQuality.setOnClickListener(v -> {
            String[] labels = {"Auto · best", "2160p · 4K", "1080p · Full HD", "720p · HD",
                    "480p · SD", "360p · Data saver"};
            String[] values = {"auto", "2160", "1080", "720", "480", "360"};
            int sel = 0;
            String cur = Prefs.getVideoQuality(this);
            if ("2160".equals(cur)) sel = 1;
            else if ("1080".equals(cur)) sel = 2;
            else if ("720".equals(cur)) sel = 3;
            else if ("480".equals(cur)) sel = 4;
            else if ("360".equals(cur)) sel = 5;
            new AlertDialog.Builder(this).setTitle("Maximum video quality")
                    .setSingleChoiceItems(labels, sel, (d, w) -> {
                        Prefs.setVideoQuality(this, values[w]);
                        updateButtons();
                        setStatus("Video quality cap: " + qualityLabel(values[w]));
                        d.dismiss();
                    }).setNegativeButton("Cancel", null).show();
        });
    }

    private void updateButtons() {
        btnAspect.setText("Aspect ratio: " + aspectLabel(Prefs.getAspectRatio(this)));
        btnQuality.setText("Quality: " + qualityLabel(Prefs.getVideoQuality(this)));
    }

    private String aspectLabel(String v) {
        if ("fill".equals(v)) return "Fill";
        if ("zoom".equals(v)) return "Zoom";
        return "Fit";
    }
    private String qualityLabel(String v) {
        if ("auto".equals(v)) return "Auto";
        return v + "p";
    }

    private void setStatus(String text) {
        if (status != null) status.setText(text);
    }
}
