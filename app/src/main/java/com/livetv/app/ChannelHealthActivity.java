package com.livetv.app;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.livetv.app.data.Prefs;

import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ChannelHealthActivity extends Activity {
    private ListView listView;
    private TextView status;
    private Button btnCheck;
    private List<HealthItem> items = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private Handler main = new Handler(Looper.getMainLooper());

    private static class HealthItem {
        String name, url, result;
        boolean ok;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.settings_health);
        listView = findViewById(R.id.healthList);
        status = findViewById(R.id.settingsStatusText);
        btnCheck = findViewById(R.id.btnHealthCheck);

        loadHealth();
        refreshList();

        btnCheck.setOnClickListener(v -> runHealthCheck());
    }

    private void loadHealth() {
        items.clear();
        try {
            JSONObject obj = new JSONObject(Prefs.getChannelHealth(this));
            java.util.Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                String url = keys.next();
                JSONObject o = obj.getJSONObject(url);
                HealthItem h = new HealthItem();
                h.name = o.optString("name", url);
                h.url = url;
                h.ok = o.optBoolean("ok", false);
                h.result = o.optString("result", "");
                items.add(h);
            }
        } catch (Exception ignored) {}
    }

    private void refreshList() {
        List<String> display = new ArrayList<>();
        for (HealthItem h : items) {
            display.add((h.ok ? "✅  " : "❌  ") + h.name + "  ·  " + h.result);
        }
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, display);
        listView.setAdapter(adapter);
        int ok = 0;
        for (HealthItem h : items) if (h.ok) ok++;
        status.setText("Checked: " + items.size() + "  ·  OK: " + ok + "  ·  Failed: " + (items.size() - ok));
    }

    private void runHealthCheck() {
        btnCheck.setEnabled(false);
        btnCheck.setText("Checking...");
        status.setText("Running health check...");

        new Thread(() -> {
            List<com.livetv.app.model.Channel> channels =
                    com.livetv.app.data.PlaylistStore.loadChannels(ChannelHealthActivity.this);
            List<HealthItem> results = new ArrayList<>();
            for (com.livetv.app.model.Channel c : channels) {
                HealthItem h = new HealthItem();
                h.name = c.name;
                h.url = c.url;
                boolean ok = testUrl(c.url);
                h.ok = ok;
                h.result = ok ? "OK" : "Failed";
                results.add(h);
                main.post(() -> refreshList());
            }
            items = results;
            saveHealth(results);
            main.post(() -> {
                btnCheck.setEnabled(true);
                btnCheck.setText("Run Health Check");
                refreshList();
                Toast.makeText(ChannelHealthActivity.this, "Health check complete", Toast.LENGTH_SHORT).show();
            });
        }).start();
    }

    private boolean testUrl(String url) {
        HttpURLConnection conn = null;
        try {
            URL u = new URL(url);
            conn = (HttpURLConnection) u.openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", "LiveTV/1.0 HealthCheck");
            conn.setRequestMethod("HEAD");
            int code = conn.getResponseCode();
            return code >= 200 && code < 400;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private void saveHealth(List<HealthItem> results) {
        try {
            JSONObject obj = new JSONObject();
            for (HealthItem h : results) {
                JSONObject o = new JSONObject();
                o.put("name", h.name);
                o.put("ok", h.ok);
                o.put("result", h.result);
                obj.put(h.url, o);
            }
            Prefs.setChannelHealth(this, obj.toString());
        } catch (Exception ignored) {}
    }
}
