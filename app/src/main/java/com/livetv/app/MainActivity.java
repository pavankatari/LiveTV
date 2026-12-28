package com.livetv.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.livetv.app.data.ChannelFilter;
import com.livetv.app.data.EpgStore;
import com.livetv.app.data.Favorites;
import com.livetv.app.data.HiddenChannels;
import com.livetv.app.data.PlaylistStore;
import com.livetv.app.data.Prefs;
import com.livetv.app.data.RecentChannels;
import com.livetv.app.model.Channel;
import com.livetv.app.model.PlaylistSource;
import com.livetv.app.ui.ChannelAdapter;
import com.livetv.app.util.ChannelActions;
import com.livetv.app.util.UpdateChecker;
import com.livetv.app.util.LogoLoader;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class MainActivity extends Activity {
    // Views (null-safe)
    private TextView statusText;
    private TextView emptyText;
    private Button btnLastChannel;
    private Spinner playlistFilter;
    private View channelPreviewPanel;
    private ImageView previewLogo;
    private TextView previewChannelName;
    private TextView previewChannelMeta;
    private TextView previewNowNext;
    private Button btnPreviewWatch;

    // Navigation buttons
    private Button btnSearch;
    private Button btnGuide;
    private Button btnSettings;
    private Button btnRefresh;
    private Button btnManagePlaylists;
    private Button navLive;
    private Button navFavorites;
    private Button navGuide;
    private Button navPlaylists;
    private Button btnMovies; // Future: Movies button

    // Data
    private final List<Channel> allChannels = new ArrayList<>();
    private final List<Channel> filteredChannels = new ArrayList<>();
    private final List<String> categoryNames = new ArrayList<>();
    private final List<String> sourceNames = new ArrayList<>();
    private final List<String> sourceIds = new ArrayList<>();

    private ChannelAdapter channelAdapter;
    private ArrayAdapter<String> sourceAdapter;
    private String selectedSourceId = "";
    private boolean updatingSourceSpinner;
    private String selectedCategory = ChannelFilter.CATEGORY_ALL;

    // State
    private boolean startupApplied;
    private boolean pendingAutoLastChannel;
    private boolean pendingAutoStartupChannel;
    private boolean updateChecked;
    private long loadedPlaylistModified = -1L;
    private boolean loading;
    private boolean autoRefreshStarted;
    private boolean isTvMode;

    // Back button exit confirmation
    private boolean exitDialogShown = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        isTvMode = "tv".equals(Prefs.getDeviceMode(this));
        if (isTvMode) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.activity_main_tv);

        initViews();
        setupButtons();
        setupSpinners();
        setupChannelGrid();
        setupPreviewPanel();

        refreshChannelsAsync();
        maybeCheckForUpdates();
        loadEPG();

        // Auto-play last channel for family mode
        if (Prefs.getFamilyMode(this) && Prefs.getFamilyAutoplay(this)) {
            pendingAutoLastChannel = true;
        }
    }

    /* ---------- View initialization (null-safe) ---------- */
    private void initViews() {
        statusText = safeFindViewById(R.id.statusText);
        emptyText = safeFindViewById(R.id.emptyText);
        playlistFilter = safeFindViewById(R.id.playlistFilter);
        btnLastChannel = safeFindViewById(R.id.btnLastChannel);
        channelPreviewPanel = safeFindViewById(R.id.channelPreviewPanel);
        previewLogo = safeFindViewById(R.id.previewLogo);
        previewChannelName = safeFindViewById(R.id.previewChannelName);
        previewChannelMeta = safeFindViewById(R.id.previewChannelMeta);
        previewNowNext = safeFindViewById(R.id.previewNowNext);
        btnPreviewWatch = safeFindViewById(R.id.btnPreviewWatch);

        btnSearch = safeFindViewById(R.id.btnSearch);
        btnGuide = safeFindViewById(R.id.btnGuide);
        btnSettings = safeFindViewById(R.id.btnSettings);
        btnRefresh = safeFindViewById(R.id.btnRefresh);
        btnManagePlaylists = safeFindViewById(R.id.btnManagePlaylists);
        navLive = safeFindViewById(R.id.navLive);
        navFavorites = safeFindViewById(R.id.navFavorites);
        navGuide = safeFindViewById(R.id.navGuide);
        navPlaylists = safeFindViewById(R.id.navPlaylists);
        btnMovies = safeFindViewById(R.id.btnMovies);
    }

    @SuppressWarnings("unchecked")
    private <T extends View> T safeFindViewById(int id) {
        return (T) findViewById(id);
    }

    /* ---------- Button setup ---------- */
    private void setupButtons() {
        if (btnSearch != null)
            btnSearch.setOnClickListener(v -> startActivity(new Intent(this, SearchActivity.class)));
        if (btnGuide != null)
            btnGuide.setOnClickListener(v -> startActivity(new Intent(this, GuideActivity.class)));
        if (btnSettings != null)
            btnSettings.setOnClickListener(v -> openSettings());
        if (btnLastChannel != null)
            btnLastChannel.setOnClickListener(v -> openLastChannel());
        if (btnRefresh != null)
            btnRefresh.setOnClickListener(v -> forceRefreshPlaylist());
        if (btnManagePlaylists != null)
            btnManagePlaylists.setOnClickListener(v -> openPlaylists());
        if (navLive != null)
            navLive.setOnClickListener(v -> selectCategory(ChannelFilter.CATEGORY_ALL));
        if (navFavorites != null)
            navFavorites.setOnClickListener(v -> selectCategory(ChannelFilter.CATEGORY_FAVORITES));
        if (navGuide != null)
            navGuide.setOnClickListener(v -> startActivity(new Intent(this, GuideActivity.class)));
        if (navPlaylists != null)
            navPlaylists.setOnClickListener(v -> openPlaylists());
        if (btnMovies != null)
            btnMovies.setOnClickListener(v -> openMovies());
        if (btnPreviewWatch != null)
            btnPreviewWatch.setOnClickListener(v -> playPreviewChannel());
    }

    private void setupSpinners() {
        if (playlistFilter == null || sourceAdapter == null) return;
        sourceAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, sourceNames);
        sourceAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        playlistFilter.setAdapter(sourceAdapter);
        playlistFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (!updatingSourceSpinner && position >= 0 && position < sourceIds.size()) {
                    selectedSourceId = sourceIds.get(position);
                    selectedCategory = ChannelFilter.CATEGORY_ALL;
                    applyFilter();
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void setupChannelGrid() {
        channelAdapter = new ChannelAdapter(this, filteredChannels);
        channelAdapter.setOnChannelClickListener(new ChannelAdapter.OnChannelClickListener() {
            @Override
            public void onChannelClick(Channel channel, int position) {
                if (position >= 0 && position < filteredChannels.size()) {
                    startPlayer(position);
                }
            }
            @Override
            public void onChannelLongClick(Channel channel, int position) {
                if (position < 0 || position >= filteredChannels.size()) return;
                ChannelActions.showOptions(MainActivity.this, channel,
                        () -> startPlayer(position),
                        () -> applyFilter());
            }
            @Override
            public void onFavoriteClick(Channel channel, int position) {
                toggleFavorite(channel);
            }
        });
        channelAdapter.setRowLayout(isTvMode);
    }

    private void setupPreviewPanel() {
        if (btnPreviewWatch != null)
            btnPreviewWatch.setOnClickListener(v -> playPreviewChannel());
    }

    /* ---------- Navigation helpers ---------- */
    private void openSettings() {
        if (Prefs.getPinLockSettings(this)) {
            askPin(() -> startActivity(new Intent(MainActivity.this, SettingsActivity.class)), "Settings");
        } else {
            startActivity(new Intent(MainActivity.this, SettingsActivity.class));
        }
    }

    private void openPlaylists() {
        if (Prefs.getPinLockPlaylists(this)) {
            askPin(() -> startActivity(new Intent(MainActivity.this, PlaylistsActivity.class)), "Playlists");
        } else {
            startActivity(new Intent(MainActivity.this, PlaylistsActivity.class));
        }
    }

    private void openMovies() {
        // Future: Movies/Series section
        startActivity(new Intent(MainActivity.this, com.livetv.app.movies.MoviesActivity.class));
    }

    /* ---------- Lifecycle ---------- */
    @Override
    protected void onResume() {
        super.onResume();
        refreshSourceFilter();
        maybeCheckForUpdates();
        long modified = PlaylistStore.catalogSignature(this);
        if (loadedPlaylistModified != -1L && modified != loadedPlaylistModified) {
            refreshChannelsAsync();
        } else if (!allChannels.isEmpty()) {
            applyFilter();
        }
        if (isTvMode && !filteredChannels.isEmpty()) {
            GridView grid = safeFindViewById(R.id.channelGrid);
            if (grid != null && grid.getAdapter() != null) {
                grid.post(() -> grid.requestFocus());
            }
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
    }

    /* ---------- Channel loading ---------- */
    private void refreshChannelsAsync() {
        if (loading) return;
        loading = true;
        setStatus("Loading channels...");
        new Thread(() -> {
            try {
                final List<Channel> channels = PlaylistStore.loadChannels(MainActivity.this);
                new Handler(Looper.getMainLooper()).post(() -> {
                    loading = false;
                    if (isFinishing()) return;
                    allChannels.clear();
                    allChannels.addAll(channels);
                    loadedPlaylistModified = PlaylistStore.catalogSignature(MainActivity.this);
                    refreshSourceFilter();
                    categoryNames.clear();
                    categoryNames.addAll(ChannelFilter.categories(allChannels));
                    if (!startupApplied) {
                        startupApplied = true;
                        String startupMode = Prefs.getStartupMode(MainActivity.this);
                        if ("last".equals(startupMode)) {
                            pendingAutoLastChannel = true;
                        } else if ("channel".equals(startupMode)) {
                            pendingAutoStartupChannel = true;
                        } else if (!"all".equals(startupMode)
                                && !Favorites.get(MainActivity.this).isEmpty()) {
                            selectedCategory = ChannelFilter.CATEGORY_FAVORITES;
                        }
                    }
                    if (!categoryNames.contains(selectedCategory)) {
                        selectedCategory = ChannelFilter.CATEGORY_ALL;
                    }
                    applyFilter();
                    GridView grid = safeFindViewById(R.id.channelGrid);
                    if (grid != null) {
                        grid.setSelection(0);
                        grid.requestFocus();
                    }
                    maybeAutoRefreshPlaylist();
                    if (pendingAutoLastChannel) {
                        pendingAutoLastChannel = false;
                        openLastChannel();
                    } else if (pendingAutoStartupChannel) {
                        pendingAutoStartupChannel = false;
                        openStartupChannel();
                    } else if (Prefs.getFamilyMode(this) && Prefs.getFamilyAutoplay(this)) {
                        openLastChannel();
                    }
                });
            } catch (Exception e) {
                loading = false;
                new Handler(Looper.getMainLooper()).post(() ->
                        setStatus("Error loading channels: " + e.getMessage()));
            }
        }).start();
    }

    private void loadEPG() {
        if (Prefs.getEpgUrl(this).isEmpty()) return;
        EpgStore.getInstance().ensureLoaded(this, () -> {
            if (!isFinishing() && channelAdapter != null) {
                channelAdapter.notifyDataSetChanged();
            }
        });
    }

    private void maybeAutoRefreshPlaylist() {
        if (autoRefreshStarted) return;
        autoRefreshStarted = true;
        String url = Prefs.getM3uUrl(this);
        if (url.isEmpty()) return;
        long now = System.currentTimeMillis();
        long modified = PlaylistStore.playlistLastModified(this);
        boolean stale = modified == 0L || (now - modified) > 24L * 60 * 60 * 1000;
        if (!stale) return;
        setStatus("Updating playlist...");
        PlaylistStore.downloadToFile(this, url, new PlaylistStore.Callback() {
            @Override
            public void onSuccess(int channelCount) {
                loadedPlaylistModified = -1L;
                refreshChannelsAsync();
            }
            @Override
            public void onError(String message) {
                setStatus("Playlist update failed: " + message);
            }
        });
    }

    /* ---------- Filter & UI ---------- */
    private void applyFilter() {
        List<Channel> sourceFiltered = new ArrayList<>();
        for (Channel channel : allChannels) {
            if (selectedSourceId.isEmpty() || selectedSourceId.equals(channel.sourceId)) {
                sourceFiltered.add(channel);
            }
        }
        Set<String> favorites = Favorites.get(this);
        List<Channel> result = ChannelFilter.forCategorySelection(sourceFiltered, selectedCategory, favorites);
        result.removeIf(channel -> HiddenChannels.isHidden(this, channel));
        if (Prefs.getKidsMode(this)) {
            try {
                org.json.JSONArray arr = new org.json.JSONArray(Prefs.getKidsAllowedGroups(this));
                java.util.Set<String> allowed = new java.util.HashSet<>();
                for (int i = 0; i < arr.length(); i++) allowed.add(arr.optString(i));
                result.removeIf(channel -> channel.group == null || channel.group.isEmpty()
                        || !allowed.contains(channel.group));
            } catch (Exception ignored) {}
        }
        filteredChannels.clear();
        filteredChannels.addAll(result);
        if (channelAdapter != null) channelAdapter.notifyDataSetChanged();
        GridView grid = safeFindViewById(R.id.channelGrid);
        if (grid != null) grid.setSelection(0);
        if (emptyText != null) {
            emptyText.setVisibility(filteredChannels.isEmpty() ? View.VISIBLE : View.GONE);
        }
        updateStatus();
    }

    private void refreshSourceFilter() {
        if (playlistFilter == null || sourceAdapter == null) return;
        List<PlaylistSource> sources = PlaylistStore.getSources(this);
        String previous = selectedSourceId;
        sourceNames.clear();
        sourceIds.clear();
        sourceNames.add("All Playlists");
        sourceIds.add("");
        for (PlaylistSource source : sources) {
            sourceNames.add(source.name);
            sourceIds.add(source.id);
        }
        int selected = Math.max(0, sourceIds.indexOf(previous));
        if (!sourceIds.contains(previous)) selected = 0;
        selectedSourceId = sourceIds.get(selected);
        updatingSourceSpinner = true;
        sourceAdapter.notifyDataSetChanged();
        playlistFilter.setSelection(selected, false);
        updatingSourceSpinner = false;
    }

    private void updateStatus() {
        if (statusText == null) return;
        String text = filteredChannels.size() + " / " + allChannels.size() + " channels"
                + "  •  " + PlaylistStore.getSources(this).size() + " playlists";
        if (!PlaylistStore.hasPlaylist(this)) {
            text += "  •  Add a playlist to get started";
        }
        statusText.setText(text);
        if (btnLastChannel != null) {
            String lastName = Prefs.getLastChannelName(this);
            boolean hasLast = !Prefs.getLastChannelUrl(this).isEmpty();
            btnLastChannel.setVisibility(hasLast ? View.VISIBLE : View.GONE);
            if (hasLast && !lastName.isEmpty()) {
                btnLastChannel.setText("▶  Continue watching  ·  " + lastName);
            }
        }
    }

    private void setStatus(String text) {
        if (statusText != null) statusText.setText(text);
    }

    /* ---------- Playback ---------- */
    private void startPlayer(int positionInFiltered) {
        if (positionInFiltered < 0 || positionInFiltered >= filteredChannels.size()) return;
        Channel channel = filteredChannels.get(positionInFiltered);
        if (isParentalLocked(channel)) {
            askParentalPin(() -> startPlayerDirect(positionInFiltered));
            return;
        }
        startPlayerDirect(positionInFiltered);
    }

    private void startPlayerDirect(int positionInFiltered) {
        Intent intent = new Intent(this, PlayerActivity.class);
        if (ChannelFilter.CATEGORY_FAVORITES.equals(selectedCategory)) {
            intent.putExtra(PlayerActivity.EXTRA_MODE, ChannelFilter.MODE_FAVORITES);
        } else if (ChannelFilter.CATEGORY_ALL.equals(selectedCategory)) {
            intent.putExtra(PlayerActivity.EXTRA_MODE, ChannelFilter.MODE_ALL);
        } else {
            intent.putExtra(PlayerActivity.EXTRA_MODE, ChannelFilter.MODE_CATEGORY);
            intent.putExtra(PlayerActivity.EXTRA_CATEGORY, selectedCategory);
        }
        intent.putExtra(PlayerActivity.EXTRA_INDEX, positionInFiltered);
        intent.putExtra(PlayerActivity.EXTRA_SOURCE_ID, selectedSourceId);
        startActivity(intent);
    }

    private void playPreviewChannel() {
        GridView grid = safeFindViewById(R.id.channelGrid);
        int pos = grid != null ? grid.getSelectedItemPosition() : 0;
        startPlayer(pos);
    }

    private void forceRefreshPlaylist() {
        String url = Prefs.getM3uUrl(this);
        if (url.isEmpty()) {
            Toast.makeText(this, "Add a playlist first", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, PlaylistsActivity.class));
            return;
        }
        setStatus("Updating playlist...");
        PlaylistStore.downloadToFile(this, url, new PlaylistStore.Callback() {
            @Override
            public void onSuccess(int channelCount) {
                loadedPlaylistModified = -1L;
                Toast.makeText(MainActivity.this,
                        "Playlist updated: " + channelCount + " channels",
                        Toast.LENGTH_SHORT).show();
                refreshChannelsAsync();
            }
            @Override
            public void onError(String message) {
                Toast.makeText(MainActivity.this,
                        "Playlist update failed: " + message, Toast.LENGTH_LONG).show();
                updateStatus();
            }
        });
    }

    private void openLastChannel() {
        String lastUrl = Prefs.getLastChannelUrl(this);
        if (lastUrl.isEmpty()) return;
        String lastSourceId = Prefs.getLastChannelSourceId(this);
        for (int i = 0; i < allChannels.size(); i++) {
            if (lastUrl.equals(allChannels.get(i).url)
                    && (lastSourceId.isEmpty() || lastSourceId.equals(allChannels.get(i).sourceId))) {
                int sourceIndex = 0;
                if (!lastSourceId.isEmpty()) {
                    for (int j = 0; j < i; j++) {
                        if (lastSourceId.equals(allChannels.get(j).sourceId)) sourceIndex++;
                    }
                } else sourceIndex = i;
                Intent intent = new Intent(this, PlayerActivity.class);
                intent.putExtra(PlayerActivity.EXTRA_MODE, ChannelFilter.MODE_ALL);
                intent.putExtra(PlayerActivity.EXTRA_INDEX, sourceIndex);
                intent.putExtra(PlayerActivity.EXTRA_SOURCE_ID, allChannels.get(i).sourceId);
                startActivity(intent);
                return;
            }
        }
        Toast.makeText(this, "Last channel is not in the current playlist",
                Toast.LENGTH_SHORT).show();
    }

    private void openStartupChannel() {
        String url = Prefs.getStartupChannelUrl(this);
        if (url.isEmpty()) return;
        String sourceId = Prefs.getStartupChannelSourceId(this);
        for (int i = 0; i < allChannels.size(); i++) {
            Channel channel = allChannels.get(i);
            if (url.equals(channel.url)
                    && (sourceId.isEmpty() || sourceId.equals(channel.sourceId))) {
                int sourceIndex = i;
                if (!sourceId.isEmpty()) {
                    sourceIndex = 0;
                    for (int j = 0; j < i; j++) {
                        if (sourceId.equals(allChannels.get(j).sourceId)) sourceIndex++;
                    }
                }
                Intent intent = new Intent(this, PlayerActivity.class);
                intent.putExtra(PlayerActivity.EXTRA_MODE, ChannelFilter.MODE_ALL);
                intent.putExtra(PlayerActivity.EXTRA_INDEX, sourceIndex);
                intent.putExtra(PlayerActivity.EXTRA_SOURCE_ID, channel.sourceId);
                startActivity(intent);
                return;
            }
        }
        Toast.makeText(this, "Startup channel playlist lo ledu", Toast.LENGTH_SHORT).show();
    }

    /* ---------- Favorites ---------- */
    private void toggleFavorite(Channel channel) {
        boolean nowFavorite = Favorites.toggle(this, channel);
        Toast.makeText(this,
                nowFavorite ? "Added to Favorites: " + channel.name
                        : "Removed from Favorites: " + channel.name,
                Toast.LENGTH_SHORT).show();
        if (channelAdapter != null) channelAdapter.notifyDataSetChanged();
        if (ChannelFilter.CATEGORY_FAVORITES.equals(selectedCategory)) {
            applyFilter();
        }
    }

    private void selectCategory(String category) {
        selectedCategory = category;
        applyFilter();
        GridView grid = safeFindViewById(R.id.channelGrid);
        if (grid != null) grid.setSelection(0);
    }

    /* ---------- Parental Control ---------- */
    private boolean isParentalLocked(Channel channel) {
        try {
            org.json.JSONArray arr = new org.json.JSONArray(Prefs.getParentalLocked(this));
            for (int i = 0; i < arr.length(); i++) {
                if (arr.optString(i).equals(channel.name)) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    private void askParentalPin(Runnable onSuccess) {
        EditText input = new EditText(this);
        input.setHint("Enter PIN");
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER |
                android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setFilters(new android.text.InputFilter[]{
                new android.text.InputFilter.LengthFilter(4)});
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Parental Control")
                .setMessage("This channel is locked. Enter PIN to watch.")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("OK", (d, w) -> {
                    String code = input.getText().toString().trim();
                    if (code.equals(Prefs.getPinCode(this))) {
                        onSuccess.run();
                    } else {
                        Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    private void askPin(Runnable onSuccess, String feature) {
        EditText input = new EditText(this);
        input.setHint("Enter PIN");
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER |
                android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setFilters(new android.text.InputFilter[]{
                new android.text.InputFilter.LengthFilter(4)});
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("PIN Lock")
                .setMessage("Enter PIN to open " + feature)
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("OK", (d, w) -> {
                    String code = input.getText().toString().trim();
                    if (code.equals(Prefs.getPinCode(this))) {
                        onSuccess.run();
                    } else {
                        Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    /* ---------- Update checker ---------- */
    private void maybeCheckForUpdates() {
        long lastCheck = Prefs.getLastUpdateCheck(this);
        long now = System.currentTimeMillis();
        if (now - lastCheck < 6L * 3600L * 1000L) return;
        Prefs.setLastUpdateCheck(this, now);
        new Thread(() -> {
            try {
                UpdateChecker.Release release = UpdateChecker.fetchLatestBlocking();
                if (release != null && UpdateChecker.isNewerVersion(release.versionName)) {
                    runOnUiThread(() -> UpdateChecker.showUpdateDialog(this, release));
                }
            } catch (Exception ignored) {}
        }).start();
    }

    /* ---------- Back button exit confirmation ---------- */

    @Override
    public void onBackPressed() {
        if (exitDialogShown) return;
        exitDialogShown = true;
        new AlertDialog.Builder(this)
                .setTitle("Exit LiveTV?")
                .setMessage("Press Back again to close the app.")
                .setNegativeButton("Cancel", (d, w) -> exitDialogShown = false)
                .setPositiveButton("Exit", (d, w) -> {
                    exitDialogShown = false;
                    finishAffinity();
                    System.exit(0);
                })
                .setOnDismissListener(d -> exitDialogShown = false)
                .show();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
            // Number key zapping - handled in PlayerActivity
            return super.onKeyDown(keyCode, event);
        }
        return super.onKeyDown(keyCode, event);
    }
}
