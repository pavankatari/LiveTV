package com.livetv.app;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.TextView;

import com.livetv.app.data.ChannelFilter;
import com.livetv.app.data.PlaylistStore;
import com.livetv.app.data.Prefs;
import com.livetv.app.model.Channel;
import com.livetv.app.ui.ChannelAdapter;

import java.util.ArrayList;
import java.util.List;

public class SearchActivity extends Activity {
    private GridView resultsGrid;
    private EditText searchInput;
    private TextView resultCountText;

    private final List<Channel> allChannels = new ArrayList<>();
    private final List<Channel> filteredChannels = new ArrayList<>();
    private ChannelAdapter adapter;
    private String currentQuery = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search);

        resultsGrid = findViewById(R.id.resultsGrid);
        searchInput = findViewById(R.id.searchInput);
        resultCountText = findViewById(R.id.resultCountText);

        adapter = new ChannelAdapter(this, filteredChannels);
        adapter.setOnChannelClickListener(new ChannelAdapter.OnChannelClickListener() {
            @Override
            public void onChannelClick(Channel channel, int position) {
                launchPlayer(position);
            }

            @Override
            public void onChannelLongClick(Channel channel, int position) {
                // No long-press action on the search screen.
            }

            @Override
            public void onFavoriteClick(Channel channel, int position) {
                boolean added = com.livetv.app.data.Favorites.toggle(SearchActivity.this, channel);
                android.widget.Toast.makeText(SearchActivity.this,
                        added ? "Added to Favorites" : "Removed from Favorites",
                        android.widget.Toast.LENGTH_SHORT).show();
                adapter.notifyDataSetChanged();
            }
        });
        resultsGrid.setAdapter(adapter);
        applyGridColumnWidth();

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                currentQuery = s == null ? "" : s.toString().trim();
                applySearch();
            }
        });

        resultsGrid.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < filteredChannels.size()) {
                Intent intent = new Intent(this, PlayerActivity.class);
                intent.putExtra(PlayerActivity.EXTRA_MODE, ChannelFilter.MODE_SEARCH);
                intent.putExtra(PlayerActivity.EXTRA_QUERY, currentQuery);
                intent.putExtra(PlayerActivity.EXTRA_INDEX, position);
                startActivity(intent);
            }
        });

        resultCountText.setText("Loading channels...");
        new Thread(() -> {
            final List<Channel> channels = PlaylistStore.loadChannels(this);
            new Handler(Looper.getMainLooper()).post(() -> {
                if (isFinishing()) return;
                allChannels.clear();
                allChannels.addAll(channels);
                applySearch();
            });
        }).start();

        searchInput.post(() -> searchInput.requestFocus());
    }

    private void launchPlayer(int position) {
        if (position < 0 || position >= filteredChannels.size()) {
            return;
        }
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra(PlayerActivity.EXTRA_MODE, ChannelFilter.MODE_SEARCH);
        intent.putExtra(PlayerActivity.EXTRA_QUERY, currentQuery);
        intent.putExtra(PlayerActivity.EXTRA_INDEX, position);
        startActivity(intent);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyGridColumnWidth();
    }

    private void applyGridColumnWidth() {
        if (resultsGrid == null) {
            return;
        }
        String mode = Prefs.getDeviceMode(this);
        int widthDp = getResources().getConfiguration().screenWidthDp;
        int columnDp = ("phone".equals(mode) && widthDp < 600)
                ? Math.max(128, Math.min(170, (widthDp - 32) / 2 - 8)) : 270;
        resultsGrid.setColumnWidth(
                (int) (columnDp * getResources().getDisplayMetrics().density));
    }

    private void applySearch() {
        List<Channel> result = ChannelFilter.filter(
                allChannels, ChannelFilter.MODE_SEARCH, null, currentQuery, null);
        filteredChannels.clear();
        filteredChannels.addAll(result);
        adapter.notifyDataSetChanged();
        if (currentQuery.isEmpty()) {
            resultCountText.setText(filteredChannels.size() + " channels - start typing to search");
        } else {
            resultCountText.setText(filteredChannels.size() + " channels found for \"" + currentQuery + "\"");
        }
    }
}
