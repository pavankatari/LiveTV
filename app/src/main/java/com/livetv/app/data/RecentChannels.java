package com.livetv.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.livetv.app.model.Channel;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Stores a small, device-local watch history without duplicating playlist entries. */
public final class RecentChannels {
    private static final String PREFS = "livetv_prefs";
    private static final String KEY = "recent_channels_v1";
    private static final int LIMIT = 12;

    private RecentChannels() {}

    public static synchronized void record(Context context, Channel channel) {
        if (channel == null || channel.url == null || channel.url.trim().isEmpty()) return;
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray old = read(prefs);
        JSONArray updated = new JSONArray();
        try {
            JSONObject current = new JSONObject();
            current.put("url", channel.url);
            current.put("source", channel.sourceId);
            current.put("name", channel.name);
            updated.put(current);
            for (int i = 0; i < old.length() && updated.length() < LIMIT; i++) {
                JSONObject item = old.optJSONObject(i);
                if (item == null || same(item, channel.url, channel.sourceId)) continue;
                updated.put(item);
            }
            prefs.edit().putString(KEY, updated.toString()).apply();
        } catch (Exception ignored) {}
    }

    public static synchronized List<Channel> resolve(Context context, List<Channel> catalog) {
        ArrayList<Channel> result = new ArrayList<>();
        JSONArray history = read(context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE));
        for (int i = 0; i < history.length(); i++) {
            JSONObject item = history.optJSONObject(i);
            if (item == null) continue;
            String url = item.optString("url", "");
            String source = item.optString("source", "");
            for (Channel channel : catalog) {
                if (url.equals(channel.url) && (source.isEmpty() || source.equals(channel.sourceId))) {
                    result.add(channel);
                    break;
                }
            }
            if (result.size() == 8) break;
        }
        return result;
    }

    public static synchronized void clear(Context context) {
        context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().remove(KEY).apply();
    }

    public static synchronized void remove(Context context, Channel channel) {
        if (channel == null) return;
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray old = read(prefs);
        JSONArray updated = new JSONArray();
        for (int i = 0; i < old.length(); i++) {
            JSONObject item = old.optJSONObject(i);
            if (item != null && !same(item, channel.url, channel.sourceId)) updated.put(item);
        }
        prefs.edit().putString(KEY, updated.toString()).apply();
    }

    private static JSONArray read(SharedPreferences prefs) {
        try { return new JSONArray(prefs.getString(KEY, "[]")); }
        catch (Exception ignored) { return new JSONArray(); }
    }

    private static boolean same(JSONObject item, String url, String source) {
        return url.equals(item.optString("url", ""))
                && source.equals(item.optString("source", ""));
    }
}
