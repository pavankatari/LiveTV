package com.livetv.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.livetv.app.data.Favorites;
import com.livetv.app.data.HiddenChannels;
import com.livetv.app.data.PlaylistStore;
import com.livetv.app.data.Prefs;
import com.livetv.app.model.PlaylistSource;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class AppSettingsActivity extends Activity {
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.settings_app);
        status = findViewById(R.id.settingsStatusText);

        findViewById(R.id.btnDeviceMode).setOnClickListener(v -> {
            Intent intent = new Intent(this, ModeSelectActivity.class);
            intent.putExtra("force", true);
            startActivity(intent);
        });
        findViewById(R.id.btnBackup).setOnClickListener(v -> exportBackup());
        findViewById(R.id.btnRestore).setOnClickListener(v -> importBackupDialog());
        findViewById(R.id.btnClearFav).setOnClickListener(v -> {
            Favorites.clear(this);
            setStatus("Favorites cleared.");
        });
        findViewById(R.id.btnUnhideAll).setOnClickListener(v -> {
            HiddenChannels.clear(this);
            setStatus("All hidden channels are visible again.");
        });
        findViewById(R.id.btnSampleApp).setOnClickListener(v -> loadSample());
    }

    private void exportBackup() {
        try {
            JSONObject prefs = new JSONObject();
            prefs.put("m3uUrl", Prefs.getM3uUrl(this));
            prefs.put("epgUrl", Prefs.getEpgUrl(this));
            prefs.put("userAgent", Prefs.getUserAgent(this));
            prefs.put("deviceMode", Prefs.getDeviceMode(this));
            prefs.put("engine", Prefs.getPlaybackEngine(this));
            prefs.put("container", Prefs.getContainerPref(this));
            prefs.put("buffer", Prefs.getBufferSize(this));
            prefs.put("tunneling", Prefs.isTunnelingEnabled(this));
            prefs.put("quality", Prefs.getVideoQuality(this));
            prefs.put("aspect", Prefs.getAspectRatio(this));
            prefs.put("rotation", Prefs.getRotationMode(this));
            prefs.put("audioOnly", Prefs.getAudioOnlyDefault(this));
            JSONArray favorites = new JSONArray();
            for (String key : Favorites.get(this)) favorites.put(key);
            JSONArray sources = new JSONArray();
            List<PlaylistSource> stored = PlaylistStore.getSources(this);
            for (PlaylistSource source : stored) {
                JSONObject item = new JSONObject();
                item.put("name", source.name);
                item.put("url", source.url);
                item.put("epgUrl", source.epgUrl);
                sources.put(item);
            }
            JSONObject root = new JSONObject();
            root.put("app", "LiveTV");
            root.put("backupVersion", 1);
            root.put("exportedAt", System.currentTimeMillis());
            root.put("prefs", prefs);
            root.put("favorites", favorites);
            root.put("sources", sources);
            String json = root.toString();
            File dir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
            if (dir != null) {
                if (!dir.exists()) dir.mkdirs();
                File out = new File(dir, "LiveTV-backup.json");
                FileOutputStream stream = new FileOutputStream(out);
                try {
                    stream.write(json.getBytes(StandardCharsets.UTF_8));
                } finally {
                    stream.close();
                }
            }
            copyToClipboard(json);
            setStatus("Backup copied to clipboard.");
        } catch (Exception error) {
            Toast.makeText(this, "Backup failed: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void copyToClipboard(String json) {
        android.content.ClipboardManager clipboard =
                (android.content.ClipboardManager) getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("LiveTV backup", json));
        }
    }

    private void importBackupDialog() {
        EditText input = new EditText(this);
        input.setHint("Paste LiveTV backup JSON");
        input.setMinLines(4);
        input.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        new android.app.AlertDialog.Builder(this)
                .setTitle("Restore backup")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Restore", (dialog, which) -> applyBackup(input.getText().toString()))
                .show();
    }

    private void applyBackup(String json) {
        try {
            JSONObject root = new JSONObject(json);
            if (!"LiveTV".equals(root.optString("app"))) {
                throw new IllegalArgumentException("Not a LiveTV backup");
            }
            JSONObject prefs = root.optJSONObject("prefs");
            if (prefs != null) {
                Prefs.setUrls(this, prefs.optString("m3uUrl", ""), prefs.optString("epgUrl", ""));
                Prefs.setUserAgent(this, prefs.optString("userAgent", ""));
                if (prefs.has("deviceMode")) {
                    Prefs.setDeviceMode(this, prefs.optString("deviceMode", "phone"));
                }
                Prefs.setPlaybackEngine(this, prefs.optString("engine", "auto"));
                Prefs.setContainerPref(this, prefs.optString("container", "auto"));
                Prefs.setBufferSize(this, prefs.optString("buffer", "normal"));
                if (prefs.has("tunneling")) {
                    Prefs.setTunnelingEnabled(this, prefs.optBoolean("tunneling", false));
                }
                Prefs.setVideoQuality(this, prefs.optString("quality", "auto"));
                Prefs.setAspectRatio(this, prefs.optString("aspect", "fit"));
                Prefs.setRotationMode(this, prefs.optString("rotation", "auto"));
                if (prefs.has("audioOnly")) {
                    Prefs.setAudioOnlyDefault(this, prefs.optBoolean("audioOnly", false));
                }
            }
            JSONArray favorites = root.optJSONArray("favorites");
            if (favorites != null) {
                Set<String> keys = new HashSet<>();
                for (int i = 0; i < favorites.length(); i++) keys.add(favorites.optString(i));
                Favorites.replaceAll(this, keys);
            }
            JSONArray sources = root.optJSONArray("sources");
            if (sources != null) {
                for (int i = 0; i < sources.length(); i++) {
                    JSONObject item = sources.optJSONObject(i);
                    if (item == null) continue;
                    String url = item.optString("url", "");
                    if (url.isEmpty()) continue;
                    try {
                        PlaylistStore.addOrUpdateSource(this,
                                item.optString("name", "Playlist"), url, item.optString("epgUrl", ""));
                    } catch (Exception ignored) {
                    }
                }
            }
            Toast.makeText(this, "Backup restored. Settings refresh avuthundi.", Toast.LENGTH_LONG).show();
            recreate();
        } catch (Exception error) {
            Toast.makeText(this, "Restore failed: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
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
