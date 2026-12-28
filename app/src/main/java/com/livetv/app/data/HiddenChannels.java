package com.livetv.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.livetv.app.model.Channel;

import java.util.HashSet;
import java.util.Set;

public final class HiddenChannels {
    private static final String NAME = "livetv_prefs";
    private static final String KEY = "hidden_channels";

    private HiddenChannels() {}

    public static Set<String> get(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(NAME, Context.MODE_PRIVATE);
        Set<String> stored = prefs.getStringSet(KEY, null);
        return stored == null ? new HashSet<>() : new HashSet<>(stored);
    }

    public static boolean isHidden(Context context, Channel channel) {
        return channel != null && get(context).contains(Favorites.keyOf(channel));
    }

    public static boolean toggle(Context context, Channel channel) {
        if (channel == null) return false;
        Set<String> hidden = get(context);
        String key = Favorites.keyOf(channel);
        boolean nowHidden;
        if (hidden.contains(key)) {
            hidden.remove(key);
            nowHidden = false;
        } else {
            hidden.add(key);
            nowHidden = true;
        }
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
                .edit().putStringSet(KEY, hidden).apply();
        return nowHidden;
    }

    public static void clear(Context context) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
                .edit().remove(KEY).apply();
    }
}
