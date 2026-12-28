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
            return channel.sourceId == null || channel.sourceId.isEmpty()
                    ? channel.url : channel.sourceId + "|" + channel.url;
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
        return contains(get(context), channel);
    }

    public static boolean contains(Set<String> favs, Channel channel) {
        if (favs == null || channel == null) return false;
        if (favs.contains(keyOf(channel))) return true;
        // Keep favorites made before multi-playlist support working.
        return channel.sourceId != null && !channel.sourceId.isEmpty()
                && channel.url != null && favs.contains(channel.url);
    }

    /** Returns true if the channel is a favorite after the toggle. */
    public static boolean toggle(Context context, Channel channel) {
        Set<String> favs = get(context);
        String key = keyOf(channel);
        boolean wasFavorite = contains(favs, channel);
        if (wasFavorite) {
            favs.remove(key);
            if (channel.url != null) favs.remove(channel.url);
        } else favs.add(key);
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
                .edit().putStringSet(KEY, favs).apply();
        return !wasFavorite;
    }

    public static void replaceAll(Context context, Set<String> keys) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
                .edit().putStringSet(KEY, keys == null ? new HashSet<>() : new HashSet<>(keys)).apply();
    }

    public static void clear(Context context) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
                .edit().remove(KEY).apply();
    }
}
