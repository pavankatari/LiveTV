package com.livetv.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.livetv.app.data.Prefs;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class KidsModeActivity extends Activity {
    private Switch kidsSwitch;
    private ListView groupsList;
    private TextView status;
    private List<String> allGroups = new ArrayList<>();
    private List<String> allowedGroups = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.settings_kids);
        kidsSwitch = findViewById(R.id.kidsSwitch);
        groupsList = findViewById(R.id.kidsGroupsList);
        status = findViewById(R.id.settingsStatusText);

        kidsSwitch.setChecked(Prefs.getKidsMode(this));
        kidsSwitch.setOnCheckedChangeListener((b, checked) -> {
            Prefs.setKidsMode(this, checked);
            status.setText("Kids Mode: " + (checked ? "On" : "Off"));
        });

        loadGroups();
        refreshList();

        groupsList.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= allGroups.size()) return;
            String g = allGroups.get(position);
            if (allowedGroups.contains(g)) allowedGroups.remove(g);
            else allowedGroups.add(g);
            saveAllowed();
            refreshList();
        });
    }

    private void loadGroups() {
        allGroups.clear();
        // Collect all unique groups from playlist
        com.livetv.app.data.ChannelFilter.categories(
                com.livetv.app.data.PlaylistStore.loadChannels(this))
                .forEach(allGroups::add);
        try {
            JSONArray arr = new JSONArray(Prefs.getKidsAllowedGroups(this));
            for (int i = 0; i < arr.length(); i++) allowedGroups.add(arr.optString(i));
        } catch (Exception ignored) {}
    }

    private void refreshList() {
        List<String> display = new ArrayList<>();
        for (String g : allGroups) {
            display.add((allowedGroups.contains(g) ? "✅  " : "⭕  ") + g);
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, display);
        groupsList.setAdapter(adapter);
        status.setText("Allowed: " + allowedGroups.size() + " / " + allGroups.size() + " groups");
    }

    private void saveAllowed() {
        try {
            JSONArray arr = new JSONArray();
            for (String g : allowedGroups) arr.put(g);
            Prefs.setKidsAllowedGroups(this, arr.toString());
        } catch (Exception ignored) {}
    }
}
