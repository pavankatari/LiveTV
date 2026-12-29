package com.livetv.app.data

import android.content.Context
import android.content.SharedPreferences
import com.livetv.app.model.Channel

object HiddenChannels {
    private const val NAME = "livetv_prefs"
    private const val KEY = "hidden_channels"

    fun get(context: Context): MutableSet<String> {
        val prefs = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        val stored = prefs.getStringSet(KEY, null)
        return if (stored == null) mutableSetOf() else HashSet(stored)
    }

    fun isHidden(context: Context, channel: Channel?): Boolean =
        channel != null && get(context).contains(Favorites.keyOf(channel))

    fun toggle(context: Context, channel: Channel): Boolean {
        val hidden = get(context)
        val key = Favorites.keyOf(channel)
        val nowHidden = !hidden.contains(key)
        if (nowHidden) {
            hidden.add(key)
        } else {
            hidden.remove(key)
        }
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY, hidden).apply()
        return nowHidden
    }

    fun clear(context: Context) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .edit().remove(KEY).apply()
    }
}
