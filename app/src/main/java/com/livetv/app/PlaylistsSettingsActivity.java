package com.livetv.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.livetv.app.data.EpgStore;
import com.livetv.app.data.PlaylistStore;
import com.livetv.app.data.Prefs;

public class PlaylistsSettingsActivity extends Activity {
    private EditText m3uUrlInput;
    private EditText epgUrlInput;
    private EditText uaInput;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.settings_playlists);
        m3uUrlInput = findViewById(R.id.m3uUrlInput);
        epgUrlInput = findViewById(R.id.epgUrlInput);
        uaInput = findViewById(R.id.uaInput);
        status = findViewById(R.id.settingsStatusText);

        m3uUrlInput.setText(Prefs.getM3uUrl(this));
        epgUrlInput.setText(Prefs.getEpgUrl(this));
        uaInput.setText(Prefs.getUserAgent(this));

        findViewById(R.id.btnSave).setOnClickListener(v -> saveAndLoad());
        findViewById(R.id.btnEpg).setOnClickListener(v -> loadEpg());
        findViewById(R.id.btnSample).setOnClickListener(v -> loadSample());
        findViewById(R.id.btnManagePlaylists).setOnClickListener(v ->
                startActivity(new Intent(this, PlaylistsActivity.class)));
    }

    private void saveAndLoad() {
        String m3u = m3uUrlInput.getText() == null ? "" : m3uUrlInput.getText().toString().trim();
        String epg = epgUrlInput.getText() == null ? "" : epgUrlInput.getText().toString().trim();
        String ua = uaInput.getText() == null ? "" : uaInput.getText().toString().trim();
        Prefs.setUserAgent(this, ua);
        if (!m3u.isEmpty()) {
            PlaylistStore.addOrUpdateSource(this, null, m3u, epg);
        } else {
            Prefs.setUrls(this, "", epg);
        }
        if (!epg.equals(Prefs.getEpgUrl(this))) {
            EpgStore.getInstance().reset();
        }
        setStatus("Saved. Playlist loaded on next home screen visit.");
    }

    private void loadEpg() {
        String url = epgUrlInput.getText() == null ? "" : epgUrlInput.getText().toString().trim();
        if (url.isEmpty()) {
            setStatus("Paste your EPG (XMLTV) URL first.");
            return;
        }
        EpgStore.getInstance().reset();
        setStatus("Loading EPG guide...");
        EpgStore.getInstance().ensureLoaded(this, () -> {
            if (!isFinishing()) {
                setStatus("EPG loaded for " + EpgStore.getInstance().channelCount() + " channels.");
            }
        });
    }

    private void loadSample() {
        setStatus("Loading sample playlist...");
        new Thread(() -> {
            try {
                int count = PlaylistStore.loadSampleToFile(this);
                final String msg = "Sample playlist loaded: " + count + " test channels.";
                new Handler(Looper.getMainLooper()).post(() -> {
                    if (!isFinishing()) setStatus(msg);
                });
            } catch (Exception e) {
                final String msg = "Sample failed: " + e.getMessage();
                new Handler(Looper.getMainLooper()).post(() -> {
                    if (!isFinishing()) setStatus(msg);
                });
            }
        }).start();
    }

    private void setStatus(String text) {
        if (status != null) status.setText(text);
    }
}
