package com.livetv.app;

import android.app.Activity;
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
import android.widget.GridView;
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
    private Button btnPreviewFavorite;
    private int previewPosition = -1;
    private int tvPreviewArmedPosition = -1;

    private final List<Channel> allChannels = new ArrayList<>();
    private final List<Channel> filteredChannels = new ArrayList<>();
    private final List<String> categoryNames = new ArrayList<>();
    private final List<String> sourceNames = new ArrayList<>();
    private final List<String> sourceIds = new ArrayList<>();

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

        categoryList = findViewById(R.id.categoryList);
        categoryChipContainer = findViewById(R.id.categoryChipContainer);
        channelGrid = findViewById(R.id.channelGrid);
        statusText = findViewById(R.id.statusText);
        emptyText = findViewById(R.id.emptyText);
        playlistFilter = findViewById(R.id.playlistFilter);
        recentSection = findViewById(R.id.recentSection);
        recentChannelsRow = findViewById(R.id.recentChannelsRow);
        channelPreviewPanel = findViewById(R.id.channelPreviewPanel);
        previewLogo = findViewById(R.id.previewLogo);
        previewChannelName = findViewById(R.id.previewChannelName);
        previewChannelMeta = findViewById(R.id.previewChannelMeta);
        previewNowNext = findViewById(R.id.previewNowNext);
        btnPreviewWatch = findViewById(R.id.btnPreviewWatch);
        btnPreviewFavorite = findViewById(R.id.btnPreviewFavorite);

        applyResponsiveCategoryWidth();

        if (categoryList != null) {
            categoryAdapter = new ArrayAdapter<>(this, R.layout.item_category, categoryNames);
            categoryList.setAdapter(categoryAdapter);
            categoryList.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
        }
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
                Channel target = filteredChannels.get(position);
                ChannelActions.showOptions(MainActivity.this, target,
                        () -> startPlayer(position),
                        () -> applyFilter());
            }

            @Override
            public void onFavoriteClick(Channel channel, int position) {
                toggleFavorite(channel);
            }
        });
        channelAdapter.setRowLayout("tv".equals(Prefs.getDeviceMode(this)));
        channelGrid.setAdapter(channelAdapter);
        applyGridColumnWidth();

        Button btnSearch = findViewById(R.id.btnSearch);
        Button btnGuide = findViewById(R.id.btnGuide);
        Button btnSettings = findViewById(R.id.btnSettings);
        btnLastChannel = findViewById(R.id.btnLastChannel);
        Button btnRefresh = findViewById(R.id.btnRefresh);
        Button btnManagePlaylists = findViewById(R.id.btnManagePlaylists);
        TextView btnClearRecent = findViewById(R.id.btnClearRecent);
        if (btnSearch != null) btnSearch.setOnClickListener(v -> startActivity(new Intent(this, SearchActivity.class)));
        if (btnGuide != null) btnGuide.setOnClickListener(v -> startActivity(new Intent(this, GuideActivity.class)));
        if (btnSettings != null) btnSettings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        if (btnLastChannel != null) btnLastChannel.setOnClickListener(v -> openLastChannel());
        if (btnRefresh != null) btnRefresh.setOnClickListener(v -> forceRefreshPlaylist());
        if (btnManagePlaylists != null) btnManagePlaylists.setOnClickListener(v ->
                startActivity(new Intent(this, PlaylistsActivity.class)));
        if (btnClearRecent != null) btnClearRecent.setOnClickListener(v -> {
            RecentChannels.clear(this);
            renderRecentChannels();
        });

        Button navLive = findViewById(R.id.navLive);
        Button navFavorites = findViewById(R.id.navFavorites);
        Button navGuide = findViewById(R.id.navGuide);
        Button navPlaylists = findViewById(R.id.navPlaylists);
        if (navLive != null) navLive.setOnClickListener(v -> selectCategory(ChannelFilter.CATEGORY_ALL));
        if (navFavorites != null) navFavorites.setOnClickListener(v -> selectCategory(ChannelFilter.CATEGORY_FAVORITES));
        if (navGuide != null) navGuide.setOnClickListener(v -> startActivity(new Intent(this, GuideActivity.class)));
        if (navPlaylists != null) navPlaylists.setOnClickListener(v ->
                startActivity(new Intent(this, PlaylistsActivity.class)));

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

        if (categoryList != null) categoryList.setOnItemClickListener((parent, view, position, id) -> {
            selectedCategory = categoryNames.get(position);
            categoryList.setItemChecked(position, true);
            renderCategories();
            applyFilter();
            channelGrid.setSelection(0);
            channelGrid.requestFocus();
        });

        channelGrid.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < filteredChannels.size()) {
                if (tvLayout) {
                    if (tvPreviewArmedPosition == position) {
                        tvPreviewArmedPosition = -1;
                        startPlayer(position);
                    } else {
                        tvPreviewArmedPosition = position;
                        updateChannelPreview(position);
                        String meta = previewChannelMeta.getText().toString();
                        previewChannelMeta.setText(meta + "  ·  Press OK again to watch");
                    }
                } else {
                    startPlayer(position);
                }
            }
        });
        channelGrid.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position != previewPosition) tvPreviewArmedPosition = -1;
                updateChannelPreview(position);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {
                updateChannelPreview(-1);
            }
        });

        if (btnPreviewWatch != null) btnPreviewWatch.setOnClickListener(v -> {
            if (previewPosition >= 0 && previewPosition < filteredChannels.size()) startPlayer(previewPosition);
        });
        if (btnPreviewFavorite != null) btnPreviewFavorite.setOnClickListener(v -> {
            if (previewPosition >= 0 && previewPosition < filteredChannels.size()) {
                toggleFavorite(filteredChannels.get(previewPosition));
                updateChannelPreview(previewPosition);
            }
        });

        channelGrid.setOnItemLongClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < filteredChannels.size()) {
                toggleFavorite(filteredChannels.get(position));
            }
            return true;
        });

        channelGrid.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_MENU) {
                int position = channelGrid.getSelectedItemPosition();
                if (position >= 0 && position < filteredChannels.size()) {
                    toggleFavorite(filteredChannels.get(position));
                }
                return true;
            }
            return false;
        });

        refreshChannelsAsync();
        if (!Prefs.getEpgUrl(this).isEmpty()) {
            EpgStore.getInstance().ensureLoaded(this, () -> {
                if (!isFinishing() && channelAdapter != null) {
                    channelAdapter.notifyDataSetChanged();
                    updateChannelPreview(previewPosition);
                }
            });
        }
        if (categoryList != null) categoryList.post(() -> categoryList.requestFocus());
        else channelGrid.post(() -> channelGrid.requestFocus());
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyResponsiveCategoryWidth();
        applyGridColumnWidth();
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
        filteredChannels.clear();
        filteredChannels.addAll(result);
        channelAdapter.notifyDataSetChanged();
        if (channelGrid != null) channelGrid.setSelection(0);
        updateChannelPreview(filteredChannels.isEmpty() ? -1 : 0);
        renderRecentChannels();
        updateNavigationSelection();
        emptyText.setVisibility(filteredChannels.isEmpty() ? View.VISIBLE : View.GONE);
        updateStatus();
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
            chip.setBackgroundResource(selected
                    ? R.drawable.bg_category_active : R.drawable.bg_category_inactive);
            chip.setFocusable(true);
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

    private void updateChannelPreview(int position) {
        if (channelPreviewPanel == null) return;
        if (position < 0 || position >= filteredChannels.size()) {
            previewPosition = -1;
            channelPreviewPanel.setVisibility(View.INVISIBLE);
            return;
        }
        previewPosition = position;
        channelPreviewPanel.setVisibility(View.VISIBLE);
        Channel channel = filteredChannels.get(position);
        previewChannelName.setText(channel.name);
        String meta = channel.group == null || channel.group.isEmpty() ? "Live channel" : channel.group;
        if (channel.sourceName != null && !channel.sourceName.isEmpty()) meta += "  ·  " + channel.sourceName;
        previewChannelMeta.setText(meta);
        LogoLoader.getInstance().load(previewLogo.getContext(), channel.logo, previewLogo);
        EpgStore.NowNext schedule = EpgStore.getInstance().getNowNext(channel);
        if (schedule == null) {
            previewNowNext.setText("Programme guide\n\nNo schedule information available for this channel.");
        } else {
            previewNowNext.setText("NOW\n" + schedule.nowText + "\n\nNEXT\n" + schedule.nextText);
        }
        boolean favorite = Favorites.isFavorite(this, channel);
        btnPreviewFavorite.setText(favorite ? "★" : "☆");
        btnPreviewFavorite.setTextColor(favorite ? getColor(R.color.gold) : 0xFFF5F6F8);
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
        channelAdapter.notifyDataSetChanged();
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

    private void startPlayer(int positionInFiltered) {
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
}
