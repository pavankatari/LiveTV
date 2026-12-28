package com.livetv.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.ScrollView;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.livetv.app.data.EpgStore;
import com.livetv.app.data.Favorites;
import com.livetv.app.data.HiddenChannels;
import com.livetv.app.data.PlaylistStore;
import com.livetv.app.data.Prefs;
import com.livetv.app.model.Channel;
import com.livetv.app.model.PlaylistSource;
import com.livetv.app.util.CrashLogger;
import com.livetv.app.util.UpdateChecker;
import com.livetv.app.util.PlaybackLogger;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.List;
import java.util.Set;

public class SettingsActivity extends Activity {
    private EditText m3uUrlInput;
    private EditText epgUrlInput;
    private EditText uaInput;
    private TextView settingsStatusText;
    private Button btnEngineCycle;
    private Button btnContainerCycle;
    private Button btnBufferCycle;
    private Button btnTunneling;
    private Button btnStartupCycle;
    private Button btnStartupChannel;
    private View sectionPlaylists;
    private View sectionPlayback;
    private View sectionVideoAudio;
    private View sectionApp;
    private View groupData;
    private View groupCrashes;
    private View groupUpdates;
    private ScrollView settingsScroll;
    private Button[] categoryButtons;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        TextView appVersionText = findViewById(R.id.appVersionText);
        appVersionText.setText("Build " + BuildConfig.VERSION_NAME + " ("
                + BuildConfig.VERSION_CODE + ")");
        m3uUrlInput = findViewById(R.id.m3uUrlInput);
        epgUrlInput = findViewById(R.id.epgUrlInput);
        uaInput = findViewById(R.id.uaInput);
        settingsStatusText = findViewById(R.id.settingsStatusText);
        Button btnSave = findViewById(R.id.btnSave);
        Button btnEpg = findViewById(R.id.btnEpg);
        Button btnSample = findViewById(R.id.btnSample);
        Button btnClearFav = findViewById(R.id.btnClearFav);
        Button btnUnhideAll = findViewById(R.id.btnUnhideAll);
        Button btnCheckUpdate = findViewById(R.id.btnCheckUpdate);
        btnEngineCycle = findViewById(R.id.btnEngineCycle);
        btnContainerCycle = findViewById(R.id.btnContainerCycle);
        btnBufferCycle = findViewById(R.id.btnBufferCycle);
        btnTunneling = findViewById(R.id.btnTunneling);
        btnStartupCycle = findViewById(R.id.btnStartupCycle);
        btnStartupChannel = findViewById(R.id.btnStartupChannel);
        sectionPlaylists = findViewById(R.id.sectionPlaylists);
        sectionPlayback = findViewById(R.id.sectionPlayback);
        sectionVideoAudio = findViewById(R.id.sectionVideoAudio);
        sectionApp = findViewById(R.id.sectionApp);
        groupData = findViewById(R.id.groupData);
        groupCrashes = findViewById(R.id.groupCrashes);
        groupUpdates = findViewById(R.id.groupUpdates);
        settingsScroll = findViewById(R.id.settingsScroll);
        Button[] catButtons = {
                findViewById(R.id.catPlaylists), findViewById(R.id.catPlayback),
                findViewById(R.id.catVideoAudio), findViewById(R.id.catData),
                findViewById(R.id.catUpdates), findViewById(R.id.catCrashes)};
        String[] cats = {"playlists", "playback", "video", "data", "updates", "crashes"};
        categoryButtons = catButtons;
        for (int i = 0; i < catButtons.length; i++) {
            Button button = catButtons[i];
            if (button != null) {
                button.setTag(cats[i]);
                button.setOnClickListener(v -> showCategory((String) v.getTag()));
            }
        }
        showCategory("playlists");
        Button btnDeviceMode = findViewById(R.id.btnDeviceMode);
        Button btnCrashLog = findViewById(R.id.btnCrashLog);
        Button btnCopyCrashLog = findViewById(R.id.btnCopyCrashLog);
        Button btnClearLogs = findViewById(R.id.btnClearLogs);
        Button btnBackup = findViewById(R.id.btnBackup);
        Button btnRestore = findViewById(R.id.btnRestore);
        Button btnOpenPlaylists = findViewById(R.id.btnOpenPlaylists);

        m3uUrlInput.setText(Prefs.getM3uUrl(this));
        epgUrlInput.setText(Prefs.getEpgUrl(this));
        uaInput.setText(Prefs.getUserAgent(this));

        btnSave.setOnClickListener(v -> saveAndLoadPlaylist());
        btnOpenPlaylists.setOnClickListener(v -> startActivity(new Intent(this, PlaylistsActivity.class)));
        btnEpg.setOnClickListener(v -> loadEpg());
        btnSample.setOnClickListener(v -> loadSample());
        btnClearFav.setOnClickListener(v -> {
            Favorites.clear(this);
            setStatus("Favorites cleared.");
        });
        if (btnUnhideAll != null) {
            btnUnhideAll.setOnClickListener(v -> {
                HiddenChannels.clear(this);
                setStatus("All hidden channels are visible again.");
            });
        }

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
        if (btnStartupCycle != null) {
            btnStartupCycle.setOnClickListener(v -> {
                String next = nextValue(Prefs.getStartupMode(this),
                        new String[]{"favorites", "all", "last", "channel"});
                Prefs.setStartupMode(this, next);
                updatePlaybackButtons();
                setStatus("App open ayinappudu " + startupLabel(next)
                        + " kanipistundi. Next launch nunchi apply avuthundi.");
            });
        }
        if (btnStartupChannel != null) {
            btnStartupChannel.setOnClickListener(v -> showStartupChannelPicker());
        }
        if (btnCheckUpdate != null) {
            btnCheckUpdate.setOnClickListener(v -> checkForUpdateNow());
        }
        btnDeviceMode.setOnClickListener(v -> {
            Intent intent = new Intent(this, ModeSelectActivity.class);
            intent.putExtra("force", true);
            startActivity(intent);
        });
        btnCrashLog.setOnClickListener(v -> {
            String crash = CrashLogger.readLastCrash(this);
            setStatus(crash != null ? crash : "No crash recorded yet.");
        });
        btnCopyCrashLog.setOnClickListener(v -> {
            String crash = CrashLogger.readLastCrash(this);
            String playback = PlaybackLogger.readLast(this);
            if ((crash == null || crash.trim().isEmpty())
                    && (playback == null || playback.trim().isEmpty())) {
                Toast.makeText(this, "No logs to copy.", Toast.LENGTH_SHORT).show();
                return;
            }
            ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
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
        btnClearLogs.setOnClickListener(v -> {
            CrashLogger.clearLastCrash(this);
            PlaybackLogger.clear(this);
            setStatus("Old crash and playback logs cleared. Next channel attempt starts a fresh playback log.");
        });
        if (btnBackup != null) btnBackup.setOnClickListener(v -> exportBackup());
        if (btnRestore != null) btnRestore.setOnClickListener(v -> importBackupDialog());
        updatePlaybackButtons();

        m3uUrlInput.post(() -> m3uUrlInput.requestFocus());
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
            PlaylistSource active = PlaylistStore.getActiveSource(this);
            JSONObject root = new JSONObject();
            root.put("app", "LiveTV");
            root.put("backupVersion", 1);
            root.put("exportedAt", System.currentTimeMillis());
            root.put("prefs", prefs);
            root.put("favorites", favorites);
            root.put("sources", sources);
            root.put("activeUrl", active != null ? active.url : "");
            String json = root.toString();
            String where = "";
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
                where = " Saved: " + out.getAbsolutePath();
            }
            ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("LiveTV backup", json));
            }
            setStatus("Backup ready (copied to clipboard)." + where
                    + " Restore cheyadaniki Restore tap chesi paste cheyandi.");
        } catch (Exception error) {
            Toast.makeText(this, "Backup failed: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void importBackupDialog() {
        EditText input = new EditText(this);
        input.setHint("Paste LiveTV backup JSON");
        input.setMinLines(4);
        input.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        new AlertDialog.Builder(this)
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
            }
            JSONArray favorites = root.optJSONArray("favorites");
            if (favorites != null) {
                Set<String> keys = new HashSet<>();
                for (int i = 0; i < favorites.length(); i++) keys.add(favorites.optString(i));
                Favorites.replaceAll(this, keys);
            }
            JSONArray sources = root.optJSONArray("sources");
            String activeUrl = root.optString("activeUrl", "");
            if (sources != null) {
                for (int i = 0; i < sources.length(); i++) {
                    JSONObject item = sources.optJSONObject(i);
                    if (item == null) continue;
                    String url = item.optString("url", "");
                    if (url.isEmpty()) continue;
                    try {
                        PlaylistSource source = PlaylistStore.addOrUpdateSource(this,
                                item.optString("name", "Playlist"), url, item.optString("epgUrl", ""));
                        if (url.equals(activeUrl)) PlaylistStore.setActiveSource(this, source.id);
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

    private void showStartupChannelPicker() {
        new Thread(() -> {
            final List<Channel> channels = PlaylistStore.loadChannels(this);
            new Handler(Looper.getMainLooper()).post(() -> {
                if (isFinishing()) return;
                android.widget.LinearLayout panel = new android.widget.LinearLayout(this);
                panel.setOrientation(android.widget.LinearLayout.VERTICAL);
                int pad = Math.round(16 * getResources().getDisplayMetrics().density);
                panel.setPadding(pad, pad / 2, pad, 0);
                EditText search = new EditText(this);
                search.setSingleLine(true);
                search.setHint("Search channel for app open");
                search.setTextSize(16f);
                panel.addView(search, new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT));
                ListView list = new ListView(this);
                panel.addView(list, new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                        Math.round(420 * getResources().getDisplayMetrics().density)));
                List<Channel> visible = new ArrayList<>();
                ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                        android.R.layout.simple_list_item_1, new ArrayList<>());
                list.setAdapter(adapter);
                Runnable refresh = () -> {
                    visible.clear();
                    List<String> names = new ArrayList<>();
                    String query = search.getText().toString().trim().toLowerCase(Locale.US);
                    for (Channel channel : channels) {
                        if (query.isEmpty()
                                || channel.name.toLowerCase(Locale.US).contains(query)) {
                            visible.add(channel);
                            names.add(channel.name);
                        }
                    }
                    adapter.clear();
                    adapter.addAll(names);
                    adapter.notifyDataSetChanged();
                };
                refresh.run();
                search.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                    @Override public void afterTextChanged(Editable s) { refresh.run(); }
                });
                final AlertDialog dialog = new AlertDialog.Builder(this)
                        .setTitle("Startup channel")
                        .setView(panel)
                        .setNegativeButton("Cancel", null)
                        .show();
                list.setOnItemClickListener((parent, view, position, id) -> {
                    if (position < 0 || position >= visible.size()) return;
                    Channel channel = visible.get(position);
                    Prefs.setStartupChannel(this, channel.url, channel.name, channel.sourceId);
                    Prefs.setStartupMode(this, "channel");
                    updatePlaybackButtons();
                    Toast.makeText(this, "On app open: " + channel.name,
                            Toast.LENGTH_LONG).show();
                    dialog.dismiss();
                });
            });
        }).start();
    }

    private String startupLabel(String value) {
        if ("all".equals(value)) return "All channels";
        if ("last".equals(value)) return "Last channel";
        if ("channel".equals(value)) return "Startup channel";
        return "Favorites";
    }

    private void showCategory(String category) {
        boolean playlists = "playlists".equals(category);
        boolean playback = "playback".equals(category);
        boolean video = "video".equals(category);
        boolean data = "data".equals(category);
        boolean updates = "updates".equals(category);
        boolean crashes = "crashes".equals(category);
        if (sectionPlaylists != null) {
            sectionPlaylists.setVisibility(playlists ? View.VISIBLE : View.GONE);
        }
        if (sectionPlayback != null) {
            sectionPlayback.setVisibility(playback ? View.VISIBLE : View.GONE);
        }
        if (sectionVideoAudio != null) {
            sectionVideoAudio.setVisibility(video ? View.VISIBLE : View.GONE);
        }
        if (sectionApp != null) {
            sectionApp.setVisibility(data || updates || crashes ? View.VISIBLE : View.GONE);
        }
        if (groupData != null) groupData.setVisibility(data ? View.VISIBLE : View.GONE);
        if (groupCrashes != null) groupCrashes.setVisibility(crashes ? View.VISIBLE : View.GONE);
        if (groupUpdates != null) groupUpdates.setVisibility(updates ? View.VISIBLE : View.GONE);
        if (categoryButtons != null) {
            for (Button button : categoryButtons) {
                if (button != null) {
                    button.setTextColor(category.equals(button.getTag())
                            ? 0xFF22D3EE : 0xFFE8F0EF);
                }
            }
        }
        if (settingsScroll != null) settingsScroll.scrollTo(0, 0);
    }

    private void updatePlaybackButtons() {
        btnEngineCycle.setText("Engine: " + engineLabel(Prefs.getPlaybackEngine(this)));
        btnContainerCycle.setText("Format: " + containerLabel(Prefs.getContainerPref(this)));
        btnBufferCycle.setText("Buffer: " + bufferLabel(Prefs.getBufferSize(this)));
        btnTunneling.setText("Tunneling: "
                + (Prefs.isTunnelingEnabled(this) ? "On" : "Off"));
        if (btnStartupCycle != null) {
            btnStartupCycle.setText("On open: " + startupLabel(Prefs.getStartupMode(this)));
        }
        if (btnStartupChannel != null) {
            String name = Prefs.getStartupChannelName(this);
            btnStartupChannel.setText("Startup channel: " + (name.isEmpty() ? "Not set" : name));
        }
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
        if (!m3u.isEmpty()) {
            PlaylistSource active = PlaylistStore.getActiveSource(this);
            String name = active != null && active.url.equals(m3u) ? active.name : null;
            PlaylistStore.addOrUpdateSource(this, name, m3u, epg);
        } else {
            Prefs.setUrls(this, "", epg);
        }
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
