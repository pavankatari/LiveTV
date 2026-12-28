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
import android.widget.ListView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.ImageView;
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
    private ListView categoryList;
    private LinearLayout categoryChipContainer;
    private GridView channelGrid;
    private LinearLayout rowsContainer;
    private TextView statusText;
    private TextView emptyText;
    private Button btnLastChannel;
    private View recentSection;
    private LinearLayout recentChannelsRow;
    private Spinner playlistFilter;
    private View channelPreviewPanel;
    private ImageView previewLogo;
    private TextView previewChannelName;
    private TextView previewChannelMeta;
    private TextView previewNowNext;
    private Button btnPreviewWatch;

    private final List<Channel> allChannels = new ArrayList<>();
    private final List<Channel> filteredChannels = new ArrayList<>();
    private final List<String> categoryNames = new ArrayList<>();
    private final List<String> sourceNames = new ArrayList<>();
    private final List<String> sourceIds = new ArrayList<>();
    private int selectedRow = 0;

    private ChannelAdapter channelAdapter;
    private ArrayAdapter<String> categoryAdapter;
    private ArrayAdapter<String> sourceAdapter;
    private String selectedSourceId = "";
    private boolean updatingSourceSpinner;
    private String selectedCategory = ChannelFilter.CATEGORY_ALL;
    private boolean startupApplied;
    private boolean pendingAutoLastChannel;
    private boolean pendingAutoStartupChannel;
    private boolean updateChecked;
    private long loadedPlaylistModified = -1L;
    private boolean loading;
    private boolean autoRefreshStarted;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        boolean tvLayout = "tv".equals(Prefs.getDeviceMode(this));
        setContentView(tvLayout ? R.layout.activity_main_tv : R.layout.activity_main);

        statusText = findViewById(R.id.statusText);
        emptyText = findViewById(R.id.emptyText);
        playlistFilter = findViewById(R.id.playlistFilter);
        rowsContainer = findViewById(R.id.rowsContainer);
        channelPreviewPanel = findViewById(R.id.channelPreviewPanel);
        previewLogo = findViewById(R.id.previewLogo);
        previewChannelName = findViewById(R.id.previewChannelName);
        previewChannelMeta = findViewById(R.id.previewChannelMeta);
        previewNowNext = findViewById(R.id.previewNowNext);
        btnPreviewWatch = findViewById(R.id.btnPreviewWatch);

        applyResponsiveCategoryWidth();

        Button btnSearch = findViewById(R.id.btnSearch);
        Button btnGuide = findViewById(R.id.btnGuide);
        Button btnSettings = findViewById(R.id.btnSettings);
        btnLastChannel = findViewById(R.id.btnLastChannel);
        Button btnRefresh = findViewById(R.id.btnRefresh);
        Button btnManagePlaylists = findViewById(R.id.btnManagePlaylists);
        if (btnSearch != null) btnSearch.setOnClickListener(v -> startActivity(new Intent(this, SearchActivity.class)));
        if (btnGuide != null) btnGuide.setOnClickListener(v -> startActivity(new Intent(this, GuideActivity.class)));
        if (btnSettings != null) btnSettings.setOnClickListener(v -> {
            if (Prefs.getPinLockSettings(this)) {
                askPin(() -> startActivity(new Intent(MainActivity.this, SettingsActivity.class)),
                        "Settings");
                return;
            }
            startActivity(new Intent(MainActivity.this, SettingsActivity.class));
        });
        if (btnLastChannel != null) btnLastChannel.setOnClickListener(v -> openLastChannel());
        if (btnRefresh != null) btnRefresh.setOnClickListener(v -> forceRefreshPlaylist());
        if (btnManagePlaylists != null) btnManagePlaylists.setOnClickListener(v ->
                openPlaylists());

        Button navLive = findViewById(R.id.navLive);
        Button navFavorites = findViewById(R.id.navFavorites);
        Button navGuide = findViewById(R.id.navGuide);
        Button navPlaylists = findViewById(R.id.navPlaylists);
        if (navLive != null) navLive.setOnClickListener(v -> selectCategory(ChannelFilter.CATEGORY_ALL));
        if (navFavorites != null) navFavorites.setOnClickListener(v -> selectCategory(ChannelFilter.CATEGORY_FAVORITES));
        if (navGuide != null) navGuide.setOnClickListener(v -> startActivity(new Intent(this, GuideActivity.class)));
        if (navPlaylists != null) navPlaylists.setOnClickListener(v ->
                openPlaylists());

        sourceAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, sourceNames);
        sourceAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        playlistFilter.setAdapter(sourceAdapter);
        playlistFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (!updatingSourceSpinner && position >= 0 && position < sourceIds.size()) {
                    selectedSourceId = sourceIds.get(position);
                    selectedCategory = ChannelFilter.CATEGORY_ALL;
                    renderCategories();
                    if (categoryList != null) {
                        categoryList.setSelection(0);
                        categoryList.setItemChecked(0, true);
                    }
                    applyFilter();
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        refreshChannelsAsync();
        maybeCheckForUpdates();
        if (!Prefs.getEpgUrl(this).isEmpty()) {
            EpgStore.getInstance().ensureLoaded(this, () -> {
                if (!isFinishing() && channelAdapter != null) {
                    channelAdapter.notifyDataSetChanged();
                }
            });
        }
        if (tvLayout) {
            rowsContainer.post(() -> {
                if (rowsContainer.getChildCount() > 0) {
                    View firstRow = rowsContainer.getChildAt(0);
                    firstRow.requestFocus();
                }
            });
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (!"tv".equals(Prefs.getDeviceMode(this))) {
            applyResponsiveCategoryWidth();
            applyGridColumnWidth();
        }
    }

    private void applyGridColumnWidth() {
        if (channelGrid == null) {
            return;
        }
        String mode = Prefs.getDeviceMode(this);
        int widthDp = getResources().getConfiguration().screenWidthDp;
        int columnDp = ("phone".equals(mode) && widthDp < 600)
                ? Math.max(128, Math.min(170, (widthDp - 32) / 2 - 8)) : 270;
        channelGrid.setColumnWidth(
                (int) (columnDp * getResources().getDisplayMetrics().density));
    }

    private void applyResponsiveCategoryWidth() {
        if (categoryList == null) {
            return;
        }
        ViewGroup.LayoutParams lp = categoryList.getLayoutParams();
        if (lp == null) {
            return;
        }
        int widthDp = getResources().getConfiguration().screenWidthDp;
        float density = getResources().getDisplayMetrics().density;
        lp.width = (int) ((widthDp < 600 ? 150 : 240) * density);
        categoryList.setLayoutParams(lp);
    }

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
        if ("tv".equals(Prefs.getDeviceMode(this)) && !filteredChannels.isEmpty() && rowsContainer != null && rowsContainer.getChildCount() == 0) {
            buildRows();
        }
    }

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
            } catch (Exception ignored) {
            }
        }).start();
    }

    private void refreshChannelsAsync() {
        if (loading) {
            return;
        }
        loading = true;
        statusText.setText("Loading channels...");
        new Thread(() -> {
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
                renderCategories();
                applyFilter();
                if (channelGrid != null) {
                    channelGrid.setSelection(0);
                    channelGrid.requestFocus();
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
        }).start();
    }

    private void maybeAutoRefreshPlaylist() {
        if (autoRefreshStarted) {
            return;
        }
        autoRefreshStarted = true;
        String url = Prefs.getM3uUrl(this);
        if (url.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        long modified = PlaylistStore.playlistLastModified(this);
        boolean stale = modified == 0L || (now - modified) > 24L * 60 * 60 * 1000;
        if (!stale) {
            return;
        }
        statusText.setText("Updating playlist...");
        PlaylistStore.downloadToFile(this, url, new PlaylistStore.Callback() {
            @Override
            public void onSuccess(int channelCount) {
                loadedPlaylistModified = -1L;
                refreshChannelsAsync();
            }

            @Override
            public void onError(String message) {
                updateStatus();
            }
        });
    }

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
        if (channelGrid != null) channelGrid.setSelection(0);
        renderRecentChannels();
        updateNavigationSelection();
        emptyText.setVisibility(filteredChannels.isEmpty() ? View.VISIBLE : View.GONE);
        updateStatus();
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            buildRows();
        }
    }

    private void renderCategories() {
        if (categoryAdapter != null) {
            categoryAdapter.notifyDataSetChanged();
            int selectedIndex = categoryNames.indexOf(selectedCategory);
            if (selectedIndex >= 0 && categoryList != null) categoryList.setItemChecked(selectedIndex, true);
            return;
        }
        if (categoryChipContainer == null) return;
        categoryChipContainer.removeAllViews();
        for (String category : categoryNames) {
            boolean selected = category.equals(selectedCategory);
            TextView chip = new TextView(this);
            chip.setText(category);
            chip.setTextSize(13);
            chip.setTextColor(selected ? 0xFFFFFFFF : 0xFFAAB4C8);
            chip.setGravity(android.view.Gravity.CENTER);
            chip.setPadding(dp(14), dp(9), dp(14), dp(9));
            chip.setBackgroundResource(R.drawable.bg_category_chip);
            chip.setFocusable(true);
            chip.setOnFocusChangeListener((v, focused) -> {
                chip.setTextColor(focused ? 0xFFFFFFFF : (selected ? 0xFFFFFFFF : 0xFFAAB4C8));
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            params.setMarginEnd(dp(7));
            categoryChipContainer.addView(chip, params);
            chip.setOnClickListener(v -> {
                selectedCategory = category;
                renderCategories();
                applyFilter();
                channelGrid.setSelection(0);
            });
        }
    }

    private void selectCategory(String category) {
        selectedCategory = category;
        renderCategories();
        applyFilter();
        if (channelGrid != null) channelGrid.setSelection(0);
    }

    private void updateNavigationSelection() {
        Button live = findViewById(R.id.navLive);
        Button favorites = findViewById(R.id.navFavorites);
        if (live != null) {
            boolean selected = ChannelFilter.CATEGORY_ALL.equals(selectedCategory);
            live.setSelected(selected);
            live.setTextColor(selected ? getColor(R.color.accent) : 0xFFC6CEDD);
        }
        if (favorites != null) {
            boolean selected = ChannelFilter.CATEGORY_FAVORITES.equals(selectedCategory);
            favorites.setSelected(selected);
            favorites.setTextColor(selected ? getColor(R.color.accent) : 0xFFC6CEDD);
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    /* ---------- Premium TV Home: Horizontal Rows ---------- */
    private void buildRows() {
        if (rowsContainer == null) return;
        rowsContainer.removeAllViews();
        if (filteredChannels.isEmpty()) {
            emptyText.setVisibility(View.VISIBLE);
            return;
        }
        emptyText.setVisibility(View.GONE);

        // Row categories: All, Favorites, Recommendations, then each group
        List<RowItem> rowItems = new ArrayList<>();
        rowItems.add(new RowItem("All Channels", new ArrayList<>(filteredChannels)));
        Set<String> favs = Favorites.get(this);
        List<Channel> favList = new ArrayList<>();
        for (Channel c : filteredChannels) if (favs.contains(c.name)) favList.add(c);
        if (!favList.isEmpty()) rowItems.add(new RowItem("Favorites", favList));
        // AI recommendations based on watch history
        List<Channel> recent = RecentChannels.resolve(this, allChannels);
        if (!recent.isEmpty()) rowItems.add(new RowItem("Recommended for You", recent));
        for (String cat : categoryNames) {
            if (ChannelFilter.CATEGORY_ALL.equals(cat) || ChannelFilter.CATEGORY_FAVORITES.equals(cat)) continue;
            List<Channel> catChannels = new ArrayList<>();
            for (Channel c : filteredChannels) if (cat.equals(c.group)) catChannels.add(c);
            if (!catChannels.isEmpty()) rowItems.add(new RowItem(cat, catChannels));
        }

        float density = getResources().getDisplayMetrics().density;
        for (RowItem row : rowItems) {
            // Row header
            TextView header = new TextView(this);
            header.setText(row.title);
            header.setTextColor(0xFF22D3EE);
            header.setTextSize(16f);
            header.setTypeface(null, android.graphics.Typeface.BOLD);
            header.setPadding(0, (int) (14 * density), 0, (int) (8 * density));
            rowsContainer.addView(header);

            // Horizontal channel cards
            HorizontalScrollView hsv = new HorizontalScrollView(this);
            hsv.setHorizontalScrollBarEnabled(false);
            hsv.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, (int) (260 * density)));
            LinearLayout rowWrap = new LinearLayout(this);
            rowWrap.setOrientation(LinearLayout.HORIZONTAL);
            rowWrap.setPadding(0, 0, (int) (16 * density), 0);
            for (int i = 0; i < row.channels.size(); i++) {
                View card = makeChannelCard(row.channels.get(i), i);
                card.setFocusable(true);
                card.setClickable(true);
                final int rowPos = i;
                card.setOnFocusChangeListener((v, focused) -> {
                    if (focused) {
                        showPreview(row.channels.get(rowPos));
                        v.setScaleX(1.05f);
                        v.setScaleY(1.05f);
                    } else {
                        v.setScaleX(1f);
                        v.setScaleY(1f);
                    }
                });
                card.setOnClickListener(v -> playChannelInRow(row.title, rowPos));
                card.setOnKeyListener((v, keyCode, event) -> {
                    if (event.getAction() == KeyEvent.ACTION_DOWN
                            && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                            || keyCode == KeyEvent.KEYCODE_ENTER
                            || keyCode == KeyEvent.KEYCODE_BUTTON_A)) {
                        playChannelInRow(row.title, rowPos);
                        return true;
                    }
                    return false;
                });
                rowWrap.addView(card);
                if (i < row.channels.size() - 1) {
                    View spacer = new View(this);
                    spacer.setLayoutParams(new LinearLayout.LayoutParams((int) (10 * density), 1));
                    rowWrap.addView(spacer);
                }
            }
            hsv.addView(rowWrap);
            rowsContainer.addView(hsv);
        }
    }

    private View makeChannelCard(Channel channel, int index) {
        float density = getResources().getDisplayMetrics().density;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setElevation(4f);
        card.setPadding((int) (10 * density), (int) (10 * density), (int) (10 * density), (int) (10 * density));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (200 * density), LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd((int) (10 * density));
        card.setLayoutParams(lp);

        // Card container for logo + badges
        FrameLayout logoContainer = new FrameLayout(this);
        logoContainer.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, (int) (140 * density)));

        ImageView logo = new ImageView(this);
        logo.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        logo.setBackgroundResource(R.drawable.bg_logo_tile);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription(channel.name + " logo");
        LogoLoader.getInstance().load(logo.getContext(), channel.logo, logo);
        logoContainer.addView(logo);

        // EPG Now badge
        EpgStore.NowNext schedule = EpgStore.getInstance().getNowNext(channel);
        if (schedule != null && schedule.nowText != null && !schedule.nowText.isEmpty()) {
            TextView epgBadge = new TextView(this);
            epgBadge.setText("NOW");
            epgBadge.setTextSize(9f);
            epgBadge.setTypeface(null, android.graphics.Typeface.BOLD);
            epgBadge.setTextColor(0xFFFFFFFF);
            epgBadge.setBackgroundColor(0xFF22D3EE);
            epgBadge.setGravity(android.view.Gravity.CENTER);
            FrameLayout.LayoutParams badgeParams = new FrameLayout.LayoutParams(
                    (int) (40 * density), (int) (18 * density));
            badgeParams.gravity = android.view.Gravity.TOP | android.view.Gravity.END;
            badgeParams.setMargins(4, 4, 4, 4);
            epgBadge.setLayoutParams(badgeParams);
            logoContainer.addView(epgBadge);
        }

        // Health indicator (failed stream)
        try {
            org.json.JSONObject health = new org.json.JSONObject(Prefs.getChannelHealth(this));
            if (health.has(channel.url) && !health.optJSONObject(channel.url).optBoolean("ok", true)) {
                TextView healthBadge = new TextView(this);
                healthBadge.setText("⚠");
                healthBadge.setTextSize(14f);
                healthBadge.setTextColor(0xFFFFFFFF);
                healthBadge.setBackgroundColor(0xFFFB7185);
                healthBadge.setGravity(android.view.Gravity.CENTER);
                FrameLayout.LayoutParams hParams = new FrameLayout.LayoutParams(
                        (int) (28 * density), (int) (28 * density));
                hParams.gravity = android.view.Gravity.BOTTOM | android.view.Gravity.END;
                hParams.setMargins(4, 4, 4, 4);
                healthBadge.setLayoutParams(hParams);
                logoContainer.addView(healthBadge);
            }
        } catch (Exception ignored) {}

        card.addView(logoContainer);

        // Favorite badge
        boolean isFav = Favorites.isFavorite(this, channel);
        TextView favBadge = new TextView(this);
        favBadge.setText(isFav ? "★" : "☆");
        favBadge.setTextSize(20f);
        favBadge.setTextColor(isFav ? 0xFFF5C518 : 0xFF9AA3B5);
        favBadge.setGravity(android.view.Gravity.CENTER);
        LinearLayout.LayoutParams favParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        favParams.gravity = android.view.Gravity.END;
        favBadge.setLayoutParams(favParams);
        card.addView(favBadge);

        TextView name = new TextView(this);
        name.setText(channel.name);
        name.setTextColor(0xFFFFFFFF);
        name.setTextSize(Prefs.getLargeText(this) ? 15f : 13f);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setGravity(android.view.Gravity.CENTER);
        name.setPadding(0, (int) (8 * density), 0, 0);
        card.addView(name);

        return card;
    }

    private void showPreview(Channel channel) {
        if (channelPreviewPanel == null) return;
        channelPreviewPanel.setVisibility(View.VISIBLE);
        previewChannelName.setText(channel.name);
        String meta = channel.group == null || channel.group.isEmpty() ? "Live channel" : channel.group;
        if (channel.sourceName != null && !channel.sourceName.isEmpty()) meta += "  •  " + channel.sourceName;
        previewChannelMeta.setText(meta);
        LogoLoader.getInstance().load(previewLogo.getContext(), channel.logo, previewLogo);
        EpgStore.NowNext schedule = EpgStore.getInstance().getNowNext(channel);
        if (schedule == null) {
            previewNowNext.setText("Programme guide\n\nNo schedule information available for this channel.");
        } else {
            previewNowNext.setText("NOW\n" + schedule.nowText + "\n\nNEXT\n" + schedule.nextText);
        }
        boolean favorite = Favorites.isFavorite(this, channel);
        // Speak channel name (TTS accessibility)
        speak(channel.name);
    }

    private void hidePreview() {
        if (channelPreviewPanel != null) channelPreviewPanel.setVisibility(View.GONE);
    }

    private void playChannelInRow(String rowTitle, int posInRow) {
        // Set the right playback mode for the row
        if ("Favorites".equals(rowTitle)) {
            selectedCategory = ChannelFilter.CATEGORY_FAVORITES;
        } else if (rowTitle != null && !"All Channels".equals(rowTitle)
                && !"Recommended for You".equals(rowTitle)) {
            selectedCategory = rowTitle;
        } else {
            selectedCategory = ChannelFilter.CATEGORY_ALL;
        }
        // Rebuild filtered list to find global position
        List<Channel> rowChannels = channelsForRow(rowTitle);
        if (posInRow < 0 || posInRow >= rowChannels.size()) return;
        Channel channel = rowChannels.get(posInRow);
        int globalPos = -1;
        for (int i = 0; i < filteredChannels.size(); i++) {
            if (filteredChannels.get(i).name.equals(channel.name)
                    && filteredChannels.get(i).url.equals(channel.url)) {
                globalPos = i;
                break;
            }
        }
        if (globalPos >= 0) startPlayer(globalPos);
    }

    private List<Channel> channelsForRow(String rowTitle) {
        switch (rowTitle) {
            case "Favorites":
                Set<String> favs = Favorites.get(this);
                List<Channel> f = new ArrayList<>();
                for (Channel c : filteredChannels) if (favs.contains(c.name)) f.add(c);
                return f;
            case "Recommended for You":
                return RecentChannels.resolve(this, allChannels);
            default:
                return new ArrayList<>(filteredChannels);
        }
    }

    /* ---------- TTS Accessibility ---------- */
    private android.speech.tts.TextToSpeech tts;

    private void speak(String text) {
        if (text == null || text.isEmpty()) return;
        try {
            if (tts == null) {
                tts = new android.speech.tts.TextToSpeech(this, status -> {
                    if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                        tts.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "LiveTV");
                    }
                });
            } else {
                tts.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "LiveTV");
            }
        } catch (Exception ignored) {}
    }

    private static class RowItem {
        String title;
        List<Channel> channels;
        RowItem(String title, List<Channel> channels) {
            this.title = title;
            this.channels = channels;
        }
    }

    private void renderRecentChannels() {
        if (recentSection == null || recentChannelsRow == null) return;
        recentChannelsRow.removeAllViews();
        List<Channel> recent = RecentChannels.resolve(this, allChannels);
        recentSection.setVisibility(recent.isEmpty() ? View.GONE : View.VISIBLE);
        if (recent.isEmpty()) return;
        boolean tv = "tv".equals(Prefs.getDeviceMode(this));
        for (Channel channel : recent) {
            LinearLayout card = new LinearLayout(this);
            card.setGravity(android.view.Gravity.CENTER_VERTICAL);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setPadding(dp(9), dp(6), dp(11), dp(6));
            card.setBackgroundResource(R.drawable.bg_card);
            card.setClickable(true);
            card.setFocusable(true);
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                    dp(tv ? 224 : 184), LinearLayout.LayoutParams.MATCH_PARENT);
            cardParams.setMarginEnd(dp(7));
            card.setLayoutParams(cardParams);

            ImageView logo = new ImageView(this);
            logo.setLayoutParams(new LinearLayout.LayoutParams(dp(46), dp(46)));
            logo.setBackgroundResource(R.drawable.bg_logo_tile);
            logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            logo.setContentDescription(channel.name + " logo");
            LogoLoader.getInstance().load(logo.getContext(), channel.logo, logo);
            card.addView(logo);

            LinearLayout labels = new LinearLayout(this);
            labels.setGravity(android.view.Gravity.CENTER_VERTICAL);
            labels.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams labelsParams = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            labelsParams.setMarginStart(dp(9));
            card.addView(labels, labelsParams);

            TextView title = new TextView(this);
            title.setText(channel.name);
            title.setTextColor(getColor(R.color.focus_text));
            title.setTextSize(14);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            title.setMaxLines(1);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            labels.addView(title);

            TextView source = new TextView(this);
            String subtitle = channel.group == null || channel.group.isEmpty()
                    ? channel.sourceName : channel.group;
            source.setText(subtitle == null || subtitle.isEmpty() ? "Live channel" : subtitle);
            source.setTextColor(getColor(R.color.focus_muted_text));
            source.setTextSize(11);
            source.setMaxLines(1);
            source.setEllipsize(android.text.TextUtils.TruncateAt.END);
            labels.addView(source);

            card.setOnFocusChangeListener((v, focused) -> {
                title.setTextColor(focused ? 0xFFFFFFFF : 0xFFF5F6F8);
                source.setTextColor(focused ? 0xFFC9D2F2 : 0xFF9AA3B5);
            });

            card.setOnClickListener(v -> playRecent(channel));
            card.setOnLongClickListener(v -> {
                RecentChannels.remove(this, channel);
                renderRecentChannels();
                Toast.makeText(this, "Removed from watch history", Toast.LENGTH_SHORT).show();
                return true;
            });
            recentChannelsRow.addView(card);
        }
    }

    private void playRecent(Channel channel) {
        int index = 0;
        boolean found = false;
        for (Channel candidate : allChannels) {
            if (!channel.sourceId.isEmpty() && !channel.sourceId.equals(candidate.sourceId)) continue;
            if (candidate.url.equals(channel.url)) { found = true; break; }
            index++;
        }
        if (!found) {
            Toast.makeText(this, "This channel is no longer in the playlist", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra(PlayerActivity.EXTRA_MODE, ChannelFilter.MODE_ALL);
        intent.putExtra(PlayerActivity.EXTRA_INDEX, index);
        intent.putExtra(PlayerActivity.EXTRA_SOURCE_ID, channel.sourceId);
        startActivity(intent);
    }

    private void updateStatus() {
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
            if (hasLast && !lastName.isEmpty()) btnLastChannel.setText("▶  Continue watching  ·  " + lastName);
        }
    }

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

    private void forceRefreshPlaylist() {
        String url = Prefs.getM3uUrl(this);
        if (url.isEmpty()) {
            Toast.makeText(this, "Add a playlist first",
                    Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, PlaylistsActivity.class));
            return;
        }
        statusText.setText("Updating playlist...");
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

    private void openLastChannel() {
        String lastUrl = Prefs.getLastChannelUrl(this);
        if (lastUrl.isEmpty()) {
            return;
        }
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

    private void openPlaylists() {
        if (Prefs.getPinLockPlaylists(this)) {
            askPin(() -> startActivity(new Intent(MainActivity.this, PlaylistsActivity.class)),
                    "Playlists");
            return;
        }
        startActivity(new Intent(MainActivity.this, PlaylistsActivity.class));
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
        input.setHint("Enter parental PIN");
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER |
                android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Parental Control")
                .setMessage("This channel is locked. Enter PIN to watch.")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("OK", (d, w) -> {
                    String pin = input.getText().toString().trim();
                    if (pin.equals(Prefs.getParentalPin(this))) {
                        onSuccess.run();
                    } else {
                        Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show();
                    }
                }).show();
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

    /* ---------- Back button exit confirmation ---------- */
    private boolean exitDialogShown = false;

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

    /* ---------- Remote hint bar ---------- */
    private void showRemoteHint() {
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                // Keep visible; user can dismiss by interacting
            }, 8000);
        }
    }
}
