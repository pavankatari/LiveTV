package com.livetv.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.ListView;
import android.widget.TextView;

import com.livetv.app.data.ChannelFilter;
import com.livetv.app.data.EpgStore;
import com.livetv.app.data.PlaylistStore;
import com.livetv.app.data.Prefs;
import com.livetv.app.model.Channel;
import com.livetv.app.ui.GuideAdapter;

import java.util.ArrayList;
import java.util.List;

public class GuideActivity extends Activity {
    private ListView guideList;
    private TextView guideStatusText;

    private final List<Channel> allChannels = new ArrayList<>();
    private GuideAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_guide);

        guideList = findViewById(R.id.guideList);
        guideStatusText = findViewById(R.id.guideStatusText);
        adapter = new GuideAdapter(this, allChannels);
        adapter.setOnChannelClickListener((channel, position) -> launchPlayer(position));
        guideList.setAdapter(adapter);

        guideList.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < allChannels.size()) {
                Intent intent = new Intent(this, PlayerActivity.class);
                intent.putExtra(PlayerActivity.EXTRA_MODE, ChannelFilter.MODE_ALL);
                intent.putExtra(PlayerActivity.EXTRA_INDEX, position);
                startActivity(intent);
            }
        });

        guideStatusText.setText("Loading channels...");
        new Thread(() -> {
            final List<Channel> channels = PlaylistStore.loadChannels(this);
            new Handler(Looper.getMainLooper()).post(() -> {
                if (isFinishing()) return;
                allChannels.clear();
                allChannels.addAll(channels);
                adapter.notifyDataSetChanged();
                loadEpg();
            });
        }).start();
    }

    private void launchPlayer(int position) {
        if (position < 0 || position >= allChannels.size()) {
            return;
        }
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra(PlayerActivity.EXTRA_MODE, ChannelFilter.MODE_ALL);
        intent.putExtra(PlayerActivity.EXTRA_INDEX, position);
        startActivity(intent);
    }

    private void loadEpg() {
        String epgUrl = Prefs.getEpgUrl(this);
        if (epgUrl.isEmpty()) {
            guideStatusText.setText("Showing " + allChannels.size()
                    + " channels. Add an EPG (XMLTV) URL in Settings to see programme guide.");
            return;
        }
        if (EpgStore.getInstance().isLoaded()) {
            adapter.notifyDataSetChanged();
            guideStatusText.setText("Guide loaded for " + EpgStore.getInstance().channelCount()
                    + " channels. Tap a channel to watch.");
            return;
        }
        guideStatusText.setText("Loading TV guide...");
        EpgStore.getInstance().ensureLoaded(this, () -> {
            if (isFinishing()) return;
            adapter.notifyDataSetChanged();
            if (EpgStore.getInstance().isLoaded()) {
                guideStatusText.setText("Guide loaded for " + EpgStore.getInstance().channelCount()
                        + " channels. Tap a channel to watch.");
            } else {
                guideStatusText.setText("Guide could not be loaded. Check the EPG URL in Settings.");
            }
        });
    }
}
