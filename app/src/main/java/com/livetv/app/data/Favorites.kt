package com.livetv.app.data

import android.content.Context
import android.content.SharedPreferences
import com.livetv.app.model.Channel

object Favorites {
    private const val NAME = "livetv_prefs"
    private const val KEY = "favorite_urls"

    fun keyOf(channel: Channel): String {
        return if (channel.url.isNotEmpty()) {
            if (channel.sourceId.isNullOrEmpty()) channel.url else "${channel.sourceId}|${channel.url}"
        } else channel.name
    }

    fun get(context: Context): MutableSet<String> {
        val prefs = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        val stored = prefs.getStringSet(KEY, null)
        return if (stored == null) mutableSetOf() else HashSet(stored)
    }

    fun isFavorite(context: Context, channel: Channel): Boolean = contains(get(context), channel)

    fun contains(favs: MutableSet<String>, channel: Channel): Boolean {
        if (favs.isEmpty() || channel == null) return false
        if (favs.contains(keyOf(channel))) return true
        // Keep favorites made before multi-playlist support working.
        return channel.sourceId.isNotEmpty() && channel.url.isNotEmpty() && favs.contains(channel.url)
    }

    /** Returns true if the channel is a favorite after the toggle. */
    fun toggle(context: Context, channel: Channel): Boolean {
        val favs = get(context)
        val key = keyOf(channel)
        val wasFavorite = contains(favs, channel)
        if (wasFavorite) {
            favs.remove(key)
            if (channel.url.isNotEmpty()) favs.remove(channel.url)
        } else {
            favs.add(key)
        }
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY, favs).apply()
        return !wasFavorite
    }

    fun replaceAll(context: Context, keys: Set<String>) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY, HashSet(keys)).apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .edit().remove(KEY).apply()
    }
}
