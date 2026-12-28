package com.livetv.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import com.livetv.app.data.Prefs;

public class PlaybackSettingsActivity extends Activity {
    private Button btnEngine;
    private Button btnFormat;
    private Button btnBuffer;
    private Button btnTunneling;
    private Button btnStartup;
    private Button btnStartupChannel;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.settings_playback);
        btnEngine = findViewById(R.id.btnEngine);
        btnFormat = findViewById(R.id.btnFormat);
        btnBuffer = findViewById(R.id.btnBuffer);
        btnTunneling = findViewById(R.id.btnTunneling);
        btnStartup = findViewById(R.id.btnStartup);
        btnStartupChannel = findViewById(R.id.btnStartupChannel);
        status = findViewById(R.id.settingsStatusText);

        updateButtons();

        btnEngine.setOnClickListener(v -> cycle(R.array.engine_values,
                () -> Prefs.getPlaybackEngine(this),
                value -> Prefs.setPlaybackEngine(this, value), btnEngine, "Engine: "));
        btnFormat.setOnClickListener(v -> cycle(R.array.format_values,
                () -> Prefs.getContainerPref(this),
                value -> Prefs.setContainerPref(this, value), btnFormat, "Format: "));
        btnBuffer.setOnClickListener(v -> cycle(R.array.buffer_values,
                () -> Prefs.getBufferSize(this),
                value -> Prefs.setBufferSize(this, value), btnBuffer, "Buffer: "));
        btnTunneling.setOnClickListener(v -> {
            boolean next = !Prefs.isTunnelingEnabled(this);
            Prefs.setTunnelingEnabled(this, next);
            updateButtons();
            setStatus("Tunneling " + (next ? "On" : "Off"));
        });
        btnStartup.setOnClickListener(v -> cycle(R.array.startup_values,
                () -> Prefs.getStartupMode(this),
                value -> Prefs.setStartupMode(this, value), btnStartup, "On open: "));
        btnStartupChannel.setOnClickListener(v ->
                startActivity(new Intent(this, StartupChannelPickerActivity.class)));
    }

    private void cycle(int arrayId,
                       java.util.function.Supplier<String> getter,
                       java.util.function.Consumer<String> setter,
                       Button button, String label) {
        String current = getter.get();
        String[] values = getResources().getStringArray(arrayId);
        String next = values[0];
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) {
                next = values[(i + 1) % values.length];
                break;
            }
        }
        setter.accept(next);
        updateButtons();
        setStatus(label + nextLabel(next) + ". Applies from next channel play.");
    }

    private void updateButtons() {
        btnEngine.setText("Engine: " + engineLabel(Prefs.getPlaybackEngine(this)));
        btnFormat.setText("Format: " + containerLabel(Prefs.getContainerPref(this)));
        btnBuffer.setText("Buffer: " + bufferLabel(Prefs.getBufferSize(this)));
        btnTunneling.setText("Tunneling: " + (Prefs.isTunnelingEnabled(this) ? "On" : "Off"));
        btnStartup.setText("On open: " + startupLabel(Prefs.getStartupMode(this)));
        String name = Prefs.getStartupChannelName(this);
        btnStartupChannel.setText("Startup channel: " + (name.isEmpty() ? "Not set" : name));
    }

    private String nextLabel(String v) {
        if ("auto".equals(v)) return "Auto";
        if ("exo".equals(v)) return "ExoPlayer";
        if ("vlc".equals(v)) return "VLC";
        if ("ts".equals(v)) return "MPEG-TS";
        if ("hls".equals(v)) return "HLS";
        if ("dash".equals(v)) return "DASH";
        if ("normal".equals(v)) return "Normal";
        if ("low".equals(v)) return "Low (fast)";
        if ("high".equals(v)) return "High (stable)";
        if ("favorites".equals(v)) return "Favorites";
        if ("all".equals(v)) return "All channels";
        if ("last".equals(v)) return "Last channel";
        if ("channel".equals(v)) return "Startup channel";
        return v;
    }

    private String engineLabel(String v) {
        if ("exo".equals(v)) return "ExoPlayer";
        if ("vlc".equals(v)) return "VLC Engine";
        return "Auto";
    }
    private String containerLabel(String v) {
        if ("ts".equals(v)) return "MPEG-TS";
        if ("hls".equals(v)) return "HLS";
        if ("dash".equals(v)) return "DASH";
        return "Auto";
    }
    private String bufferLabel(String v) {
        if ("low".equals(v)) return "Low (fast)";
        if ("high".equals(v)) return "High (stable)";
        return "Normal";
    }
    private String startupLabel(String v) {
        if ("all".equals(v)) return "All channels";
        if ("last".equals(v)) return "Last channel";
        if ("channel".equals(v)) return "Startup channel";
        return "Favorites";
    }

    private void setStatus(String text) {
        if (status != null) status.setText(text);
    }
}
