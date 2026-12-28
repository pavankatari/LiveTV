package com.livetv.app;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.GridView;
import android.widget.TextView;

import com.livetv.app.data.ChannelFilter;
import com.livetv.app.data.HiddenChannels;
import com.livetv.app.data.PlaylistStore;
import com.livetv.app.data.Prefs;
import com.livetv.app.model.Channel;
import com.livetv.app.ui.ChannelAdapter;
import com.livetv.app.util.ChannelActions;

import java.util.ArrayList;
import java.util.List;

import org.json.JSONArray;

public class SearchActivity extends Activity {
    private GridView resultsGrid;
    private EditText searchInput;
    private TextView resultCountText;
    private LinearLayout historySection;
    private LinearLayout historyChips;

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
        historySection = findViewById(R.id.historySection);
        historyChips = findViewById(R.id.historyChips);
        TextView btnClearHistory = findViewById(R.id.btnClearHistory);
        if (btnClearHistory != null) {
            btnClearHistory.setOnClickListener(v -> {
                saveHistory(new ArrayList<>());
                renderHistory();
            });
        }
        renderHistory();

        adapter = new ChannelAdapter(this, filteredChannels);
        adapter.setOnChannelClickListener(new ChannelAdapter.OnChannelClickListener() {
            @Override
            public void onChannelClick(Channel channel, int position) {
                launchPlayer(position);
            }

            @Override
            public void onChannelLongClick(Channel channel, int position) {
                if (position < 0 || position >= filteredChannels.size()) return;
                ChannelActions.showOptions(SearchActivity.this, channel,
                        () -> launchPlayer(position),
                        () -> applySearch());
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

        searchInput.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH
                    || actionId == EditorInfo.IME_ACTION_DONE) {
                recordQuery(currentQuery);
            }
            return false;
        });

        resultsGrid.setOnItemClickListener((parent, view, position, id) -> launchPlayer(position));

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
        recordQuery(currentQuery);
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
        if (adapter != null) {
            adapter.setRowLayout(!"phone".equals(mode) || widthDp >= 600);
        }
        resultsGrid.setColumnWidth(
                (int) (columnDp * getResources().getDisplayMetrics().density));
    }

    private List<String> loadHistory() {
        List<String> history = new ArrayList<>();
        try {
            String raw = getSharedPreferences("livetv_prefs", MODE_PRIVATE)
                    .getString("search_history", null);
            if (raw != null) {
                JSONArray array = new JSONArray(raw);
                for (int i = 0; i < array.length(); i++) history.add(array.optString(i));
            }
        } catch (Exception ignored) {
        }
        return history;
    }

    private void saveHistory(List<String> history) {
        try {
            JSONArray array = new JSONArray();
            for (String query : history) array.put(query);
            getSharedPreferences("livetv_prefs", MODE_PRIVATE).edit()
                    .putString("search_history", array.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private void recordQuery(String queryText) {
        if (queryText == null) return;
        String query = queryText.trim();
        if (query.length() < 2) return;
        List<String> history = loadHistory();
        history.removeIf(entry -> entry.equalsIgnoreCase(query));
        history.add(0, query);
        while (history.size() > 12) history.remove(history.size() - 1);
        saveHistory(history);
        renderHistory();
    }

    private void renderHistory() {
        if (historyChips == null || historySection == null) return;
        historyChips.removeAllViews();
        for (String query : loadHistory()) {
            TextView chip = new TextView(this);
            chip.setText(query);
            chip.setTextSize(14);
            chip.setTextColor(0xFFFFFFFF);
            chip.setPadding(dp(14), dp(8), dp(14), dp(8));
            chip.setBackgroundResource(R.drawable.bg_category_inactive);
            chip.setFocusable(true);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            params.setMarginEnd(dp(7));
            chip.setLayoutParams(params);
            chip.setOnClickListener(v -> {
                searchInput.setText(query);
                searchInput.setSelection(query.length());
            });
            historyChips.addView(chip);
        }
        updateHistoryVisibility();
    }

    private void updateHistoryVisibility() {
        if (historySection == null) return;
        boolean show = currentQuery.isEmpty() && !loadHistory().isEmpty();
        historySection.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void applySearch() {
        List<Channel> result = ChannelFilter.filter(
                allChannels, ChannelFilter.MODE_SEARCH, null, currentQuery, null);
        result.removeIf(channel -> HiddenChannels.isHidden(this, channel));
        filteredChannels.clear();
        filteredChannels.addAll(result);
        adapter.notifyDataSetChanged();
        if (currentQuery.isEmpty()) {
            resultCountText.setText(filteredChannels.size() + " channels - start typing to search");
        } else {
            resultCountText.setText(filteredChannels.size() + " channels found for \"" + currentQuery + "\"");
        }
        updateHistoryVisibility();
    }
}
