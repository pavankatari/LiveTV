package com.livetv.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.livetv.app.data.Prefs;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ParentalControlActivity extends Activity {
    private EditText pinInput;
    private ListView channelList;
    private TextView status;
    private List<String> allChannelNames = new ArrayList<>();
    private List<String> lockedChannels = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.settings_parental);
        pinInput = findViewById(R.id.parentalPinInput);
        channelList = findViewById(R.id.parentalChannelList);
        status = findViewById(R.id.settingsStatusText);

        String pin = Prefs.getParentalPin(this);
        pinInput.setText(pin);
        pinInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(Editable s) {
                Prefs.setParentalPin(ParentalControlActivity.this, s.toString());
            }
        });

        loadLocked();
        refreshList();

        findViewById(R.id.btnSetPin).setOnClickListener(v -> {
            String p = pinInput.getText().toString().trim();
            if (p.length() < 4) {
                Toast.makeText(this, "PIN must be 4+ digits", Toast.LENGTH_SHORT).show();
                return;
            }
            Prefs.setParentalPin(this, p);
            Toast.makeText(this, "Parental PIN set", Toast.LENGTH_SHORT).show();
        });
    }

    private void loadLocked() {
        lockedChannels.clear();
        try {
            JSONArray arr = new JSONArray(Prefs.getParentalLocked(this));
            for (int i = 0; i < arr.length(); i++) lockedChannels.add(arr.optString(i));
        } catch (Exception ignored) {}
        allChannelNames.clear();
        com.livetv.app.data.PlaylistStore.loadChannels(this).forEach(c -> allChannelNames.add(c.name));
    }

    private void refreshList() {
        List<String> display = new ArrayList<>();
        for (String name : allChannelNames) {
            display.add(lockedChannels.contains(name) ? "🔒  " + name : "🔓  " + name);
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, display);
        channelList.setAdapter(adapter);
        channelList.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= allChannelNames.size()) return;
            String name = allChannelNames.get(position);
            if (lockedChannels.contains(name)) lockedChannels.remove(name);
            else lockedChannels.add(name);
            saveLocked();
            refreshList();
        });
    }

    private void saveLocked() {
        try {
            JSONArray arr = new JSONArray();
            for (String c : lockedChannels) arr.put(c);
            Prefs.setParentalLocked(this, arr.toString());
        } catch (Exception ignored) {}
        status.setText("Locked: " + lockedChannels.size() + " channels");
    }
}
