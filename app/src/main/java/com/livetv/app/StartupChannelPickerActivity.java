package com.livetv.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Toast;

import com.livetv.app.data.ChannelFilter;
import com.livetv.app.data.PlaylistStore;
import com.livetv.app.data.Prefs;
import com.livetv.app.model.Channel;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class StartupChannelPickerActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.activity_startup_channel_picker);
        new Thread(() -> {
            final List<Channel> channels = PlaylistStore.loadChannels(this);
            new Handler(Looper.getMainLooper()).post(() -> {
                if (isFinishing()) return;
                LinearLayout panel = findViewById(R.id.pickerPanel);
                EditText search = findViewById(R.id.pickerSearch);
                ListView list = findViewById(R.id.pickerList);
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
                };
                refresh.run();
                search.addTextChangedListener(new TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
                    public void onTextChanged(CharSequence s, int st, int b, int c) { refresh.run(); }
                    public void afterTextChanged(Editable s) {}
                });
                list.setOnItemClickListener((parent, view, position, id) -> {
                    if (position < 0 || position >= visible.size()) return;
                    Channel channel = visible.get(position);
                    Prefs.setStartupChannel(this, channel.url, channel.name, channel.sourceId);
                    Prefs.setStartupMode(this, "channel");
                    Toast.makeText(this, "On app open: " + channel.name,
                            Toast.LENGTH_LONG).show();
                    finish();
                });
            });
        }).start();
    }
}
