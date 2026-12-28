package com.livetv.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import com.livetv.app.util.CrashLogger;

public class SettingsActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        TextView appVersionText = findViewById(R.id.appVersionText);
        appVersionText.setText("Build " + BuildConfig.VERSION_NAME + " ("
                + BuildConfig.VERSION_CODE + ")");

        ListView categoryList = findViewById(R.id.settingsCategoryList);
        String[] categories = {
                "Playlists",
                "Playback",
                "Video",
                "Audio",
                "Appearance",
                "Auto Quality",
                "Custom Groups",
                "Parental Control",
                "Kids Mode",
                "Channel Health",
                "Updates",
                "Crash Logs",
                "App & Data"
        };
        Class<?>[] targets = {
                PlaylistsSettingsActivity.class,
                PlaybackSettingsActivity.class,
                VideoSettingsActivity.class,
                AudioSettingsActivity.class,
                ThemeSettingsActivity.class,
                AutoQualityActivity.class,
                CustomGroupsActivity.class,
                ParentalControlActivity.class,
                KidsModeActivity.class,
                ChannelHealthActivity.class,
                UpdatesSettingsActivity.class,
                CrashLogsSettingsActivity.class,
                AppSettingsActivity.class
        };
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, categories);
        categoryList.setAdapter(adapter);
        categoryList.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < targets.length) {
                startActivity(new Intent(SettingsActivity.this, targets[position]));
            }
        });
        categoryList.post(() -> categoryList.requestFocus());

        CrashLogger.install(this);
    }
}
