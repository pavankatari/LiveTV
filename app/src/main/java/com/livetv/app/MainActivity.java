package com.livetv.app;

import android.app.Activity;
import android.content.Intent;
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
import android.widget.TextView;
import android.widget.Toast;

import com.livetv.app.data.ChannelFilter;
import com.livetv.app.data.EpgStore;
import com.livetv.app.data.Favorites;
import com.livetv.app.data.PlaylistStore;
import com.livetv.app.data.Prefs;
import com.livetv.app.model.Channel;
import com.livetv.app.ui.ChannelAdapter;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class MainActivity extends Activity {
    private ListView categoryList;
    private GridView channelGrid;
    private TextView statusText;
    private TextView emptyText;

    private final List<Channel> allChannels = new ArrayList<>();
    private final List<Channel> filteredChannels = new ArrayList<>();
    private final List<String> categoryNames = new ArrayList<>();

    private ChannelAdapter channelAdapter;
    private ArrayAdapter<String> categoryAdapter;
    private String selectedCategory = ChannelFilter.CATEGORY_ALL;
    private long loadedPlaylistModified = -1L;
    private boolean loading;
    private boolean autoRefreshStarted;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        categoryList = findViewById(R.id.categoryList);
        channelGrid = findViewById(R.id.channelGrid);
        statusText = findViewById(R.id.statusText);
        emptyText = findViewById(R.id.emptyText);

        applyResponsiveCategoryWidth();

        categoryAdapter = new ArrayAdapter<>(this, R.layout.item_category, categoryNames);
        categoryList.setAdapter(categoryAdapter);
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
                if (position >= 0 && position < filteredChannels.size()) {
                    toggleFavorite(filteredChannels.get(position));
                }
            }
        });
        channelGrid.setAdapter(channelAdapter);

        Button btnSearch = findViewById(R.id.btnSearch);
        Button btnGuide = findViewById(R.id.btnGuide);
        Button btnSettings = findViewById(R.id.btnSettings);
        btnSearch.setOnClickListener(v -> startActivity(new Intent(this, SearchActivity.class)));
        btnGuide.setOnClickListener(v -> startActivity(new Intent(this, GuideActivity.class)));
        btnSettings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));

        categoryList.setOnItemClickListener((parent, view, position, id) -> {
            selectedCategory = categoryNames.get(position);
            applyFilter();
            channelGrid.setSelection(0);
            channelGrid.requestFocus();
        });

        channelGrid.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < filteredChannels.size()) {
                startPlayer(position);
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
                }
            });
        }
        categoryList.post(() -> categoryList.requestFocus());
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyResponsiveCategoryWidth();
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
        long modified = PlaylistStore.playlistLastModified(this);
        if (loadedPlaylistModified != -1L && modified != loadedPlaylistModified) {
            refreshChannelsAsync();
        } else if (!allChannels.isEmpty()) {
            applyFilter();
        }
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
                loadedPlaylistModified = PlaylistStore.playlistLastModified(MainActivity.this);
                categoryNames.clear();
                categoryNames.addAll(ChannelFilter.categories(allChannels));
                if (!categoryNames.contains(selectedCategory)) {
                    selectedCategory = ChannelFilter.CATEGORY_ALL;
                }
                categoryAdapter.notifyDataSetChanged();
                applyFilter();
                maybeAutoRefreshPlaylist();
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
        Set<String> favorites = Favorites.get(this);
        List<Channel> result = ChannelFilter.forCategorySelection(allChannels, selectedCategory, favorites);
        filteredChannels.clear();
        filteredChannels.addAll(result);
        channelAdapter.notifyDataSetChanged();
        emptyText.setVisibility(filteredChannels.isEmpty() ? View.VISIBLE : View.GONE);
        updateStatus();
    }

    private void updateStatus() {
        String text = filteredChannels.size() + " / " + allChannels.size() + " channels";
        if (!PlaylistStore.hasPlaylist(this)) {
            text += "  •  Sample playlist (add your M3U in Settings)";
        }
        statusText.setText(text);
    }

    private void toggleFavorite(Channel channel) {
        boolean nowFavorite = Favorites.toggle(this, channel);
        Toast.makeText(this,
                nowFavorite ? "Added to Favorites: " + channel.name
                        : "Removed from Favorites: " + channel.name,
                Toast.LENGTH_SHORT).show();
        if (ChannelFilter.CATEGORY_FAVORITES.equals(selectedCategory)) {
            applyFilter();
        }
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
        startActivity(intent);
    }
}
