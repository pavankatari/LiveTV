package com.livetv.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import com.livetv.app.data.EpgStore;
import com.livetv.app.data.Favorites;
import com.livetv.app.data.PlaylistStore;
import com.livetv.app.data.Prefs;
import com.livetv.app.util.CrashLogger;

public class SettingsActivity extends Activity {
    private EditText m3uUrlInput;
    private EditText epgUrlInput;
    private EditText uaInput;
    private TextView settingsStatusText;
    private Button btnEngineCycle;
    private Button btnContainerCycle;
    private Button btnBufferCycle;
    private Button btnTunneling;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        m3uUrlInput = findViewById(R.id.m3uUrlInput);
        epgUrlInput = findViewById(R.id.epgUrlInput);
        uaInput = findViewById(R.id.uaInput);
        settingsStatusText = findViewById(R.id.settingsStatusText);
        Button btnSave = findViewById(R.id.btnSave);
        Button btnEpg = findViewById(R.id.btnEpg);
        Button btnSample = findViewById(R.id.btnSample);
        Button btnClearFav = findViewById(R.id.btnClearFav);
        btnEngineCycle = findViewById(R.id.btnEngineCycle);
        btnContainerCycle = findViewById(R.id.btnContainerCycle);
        btnBufferCycle = findViewById(R.id.btnBufferCycle);
        btnTunneling = findViewById(R.id.btnTunneling);
        Button btnDeviceMode = findViewById(R.id.btnDeviceMode);
        Button btnCrashLog = findViewById(R.id.btnCrashLog);

        m3uUrlInput.setText(Prefs.getM3uUrl(this));
        epgUrlInput.setText(Prefs.getEpgUrl(this));
        uaInput.setText(Prefs.getUserAgent(this));

        btnSave.setOnClickListener(v -> saveAndLoadPlaylist());
        btnEpg.setOnClickListener(v -> loadEpg());
        btnSample.setOnClickListener(v -> loadSample());
        btnClearFav.setOnClickListener(v -> {
            Favorites.clear(this);
            setStatus("Favorites cleared.");
        });

        btnEngineCycle.setOnClickListener(v -> {
            String next = nextValue(Prefs.getPlaybackEngine(this),
                    new String[]{"auto", "exo", "vlc"});
            Prefs.setPlaybackEngine(this, next);
            updatePlaybackButtons();
            setStatus("Playback engine: " + engineLabel(next)
                    + ". Applies from next channel play.");
        });
        btnContainerCycle.setOnClickListener(v -> {
            String next = nextValue(Prefs.getContainerPref(this),
                    new String[]{"auto", "ts", "hls", "dash"});
            Prefs.setContainerPref(this, next);
            updatePlaybackButtons();
            setStatus("Stream format preference: " + containerLabel(next)
                    + ". Applies from next channel play.");
        });
        btnBufferCycle.setOnClickListener(v -> {
            String next = nextValue(Prefs.getBufferSize(this),
                    new String[]{"normal", "low", "high"});
            Prefs.setBufferSize(this, next);
            updatePlaybackButtons();
            setStatus("Buffer: " + bufferLabel(next)
                    + ". Low = faster channel change, High = more stable stream.");
        });
        btnTunneling.setOnClickListener(v -> {
            boolean next = !Prefs.isTunnelingEnabled(this);
            Prefs.setTunnelingEnabled(this, next);
            updatePlaybackButtons();
            setStatus("Tunneling " + (next ? "On" : "Off")
                    + " (TV mode lo better sync/power; next play nunchi apply avuthundi).");
        });
        btnDeviceMode.setOnClickListener(v -> {
            Intent intent = new Intent(this, ModeSelectActivity.class);
            intent.putExtra("force", true);
            startActivity(intent);
        });
        btnCrashLog.setOnClickListener(v -> {
            String crash = CrashLogger.readLastCrash(this);
            setStatus(crash != null ? crash : "No crash recorded yet.");
        });
        updatePlaybackButtons();

        m3uUrlInput.post(() -> m3uUrlInput.requestFocus());
    }

    private void updatePlaybackButtons() {
        btnEngineCycle.setText("Engine: " + engineLabel(Prefs.getPlaybackEngine(this)));
        btnContainerCycle.setText("Format: " + containerLabel(Prefs.getContainerPref(this)));
        btnBufferCycle.setText("Buffer: " + bufferLabel(Prefs.getBufferSize(this)));
        btnTunneling.setText("Tunneling (TV): "
                + (Prefs.isTunnelingEnabled(this) ? "On" : "Off"));
    }

    private String engineLabel(String value) {
        if ("exo".equals(value)) return "ExoPlayer";
        if ("vlc".equals(value)) return "VLC Engine";
        return "Auto";
    }

    private String containerLabel(String value) {
        if ("ts".equals(value)) return "MPEG-TS";
        if ("hls".equals(value)) return "HLS";
        if ("dash".equals(value)) return "DASH";
        return "Auto";
    }

    private String bufferLabel(String value) {
        if ("low".equals(value)) return "Low (fast)";
        if ("high".equals(value)) return "High (stable)";
        return "Normal";
    }

    private String nextValue(String current, String[] values) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) {
                return values[(i + 1) % values.length];
            }
        }
        return values[0];
    }

    private void saveUrlsFromFields() {
        String m3u = m3uUrlInput.getText() == null ? "" : m3uUrlInput.getText().toString().trim();
        String epg = epgUrlInput.getText() == null ? "" : epgUrlInput.getText().toString().trim();
        String oldEpg = Prefs.getEpgUrl(this);
        Prefs.setUrls(this, m3u, epg);
        String ua = uaInput.getText() == null ? "" : uaInput.getText().toString().trim();
        Prefs.setUserAgent(this, ua);
        if (!epg.equals(oldEpg)) {
            EpgStore.getInstance().reset();
        }
    }

    private void saveAndLoadPlaylist() {
        saveUrlsFromFields();
        String url = m3uUrlInput.getText() == null ? "" : m3uUrlInput.getText().toString().trim();
        if (url.isEmpty()) {
            setStatus("Saved. Paste your M3U playlist URL above, then press Save & Load Playlist.");
            return;
        }
        setStatus("Downloading playlist, please wait...");
        PlaylistStore.downloadToFile(this, url, new PlaylistStore.Callback() {
            @Override
            public void onSuccess(int channelCount) {
                setStatus("Playlist loaded: " + channelCount + " channels.\n"
                        + "Press Back to go to the home screen and watch.");
            }

            @Override
            public void onError(String message) {
                setStatus("Playlist download failed: " + message
                        + "\nYour previous playlist is kept. Check the URL and try again.");
            }
        });
    }

    private void loadEpg() {
        saveUrlsFromFields();
        String url = epgUrlInput.getText() == null ? "" : epgUrlInput.getText().toString().trim();
        if (url.isEmpty()) {
            setStatus("Paste your EPG (XMLTV) URL above first, then press Load EPG Guide.");
            return;
        }
        EpgStore.getInstance().reset();
        setStatus("Loading EPG guide, please wait...");
        EpgStore.getInstance().ensureLoaded(this, () -> {
            if (isFinishing()) return;
            if (EpgStore.getInstance().isLoaded()) {
                setStatus("EPG guide loaded for " + EpgStore.getInstance().channelCount()
                        + " channels. Open TV Guide from the home screen.");
            } else {
                setStatus("EPG could not be loaded. Check the EPG URL and try again.");
            }
        });
    }

    private void loadSample() {
        setStatus("Loading sample playlist...");
        new Thread(() -> {
            String message;
            try {
                int count = PlaylistStore.loadSampleToFile(this);
                message = "Sample playlist loaded: " + count
                        + " test channels. Press Back to watch them.";
            } catch (Exception e) {
                message = "Sample playlist failed: " + e.getMessage();
            }
            final String finalMessage = message;
            new Handler(Looper.getMainLooper()).post(() -> {
                if (!isFinishing()) {
                    setStatus(finalMessage);
                }
            });
        }).start();
    }

    private void setStatus(String text) {
        settingsStatusText.setText(text);
    }
}
