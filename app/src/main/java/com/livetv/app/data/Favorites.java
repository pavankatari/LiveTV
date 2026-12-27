package com.livetv.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.livetv.app.model.Channel;

import java.util.HashSet;
import java.util.Set;

public final class Favorites {
    private static final String NAME = "livetv_prefs";
    private static final String KEY = "favorite_urls";

    private Favorites() {}

    public static String keyOf(Channel channel) {
        if (channel.url != null && !channel.url.isEmpty()) {
            return channel.url;
        }
        return channel.name;
    }

    public static Set<String> get(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(NAME, Context.MODE_PRIVATE);
        Set<String> stored = prefs.getStringSet(KEY, null);
        if (stored == null) {
            return new HashSet<>();
        }
        return new HashSet<>(stored);
    }

    public static boolean isFavorite(Context context, Channel channel) {
        return get(context).contains(keyOf(channel));
    }

    /** Returns true if the channel is a favorite after the toggle. */
    public static boolean toggle(Context context, Channel channel) {
        Set<String> favs = get(context);
        String key = keyOf(channel);
        boolean nowFavorite;
        if (favs.contains(key)) {
            favs.remove(key);
            nowFavorite = false;
        } else {
            favs.add(key);
            nowFavorite = true;
        }
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
                .edit().putStringSet(KEY, favs).apply();
        return nowFavorite;
    }

    public static void clear(Context context) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
                .edit().remove(KEY).apply();
    }
}
