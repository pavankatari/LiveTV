package com.livetv.app.data

import android.content.Context
import android.content.SharedPreferences
import com.livetv.app.model.Channel
import org.json.JSONArray
import org.json.JSONObject

/** Stores a small, device-local watch history without duplicating playlist entries. */
object RecentChannels {
    private const val PREFS = "livetv_prefs"
    private const val KEY = "recent_channels_v1"
    private const val LIMIT = 12

    fun record(context: Context, channel: Channel) {
        if (channel.url.isNullOrBlank()) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = read(prefs)
        val updated = JSONArray()
        try {
            val current = JSONObject()
            current.put("url", channel.url)
            current.put("source", channel.sourceId)
            current.put("name", channel.name)
            updated.put(current)
            for (i in 0 until old.length()) {
                if (updated.length() >= LIMIT) break
                val item = old.optJSONObject(i)
                if (item == null || same(item, channel.url, channel.sourceId)) continue
                updated.put(item)
            }
            prefs.edit().putString(KEY, updated.toString()).apply()
        } catch (ignored: Exception) {}
    }

    fun resolve(context: Context, catalog: List<Channel>): List<Channel> {
        val result = mutableListOf<Channel>()
        val history = read(context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE))
        for (i in 0 until history.length()) {
            val item = history.optJSONObject(i)
            if (item == null) continue
            val url = item.optString("url", "")
            val source = item.optString("source", "")
            for (channel in catalog) {
                if (url == channel.url && (source.isEmpty() || source == channel.sourceId)) {
                    result.add(channel)
                    break
                }
            }
            if (result.size == 8) break
        }
        return result
    }

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY).apply()
    }

    fun remove(context: Context, channel: Channel?) {
        if (channel == null) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = read(prefs)
        val updated = JSONArray()
        for (i in 0 until old.length()) {
            val item = old.optJSONObject(i)
            if (item != null && !same(item, channel.url, channel.sourceId)) updated.put(item)
        }
        prefs.edit().putString(KEY, updated.toString()).apply()
    }

    private fun read(prefs: SharedPreferences): JSONArray {
        return try { JSONArray(prefs.getString(KEY, "[]")) } catch (ignored: Exception) { JSONArray() }
    }

    private fun same(item: JSONObject, url: String, source: String?): Boolean {
        return url == item.optString("url", "") && source == item.optString("source", "")
    }
}
