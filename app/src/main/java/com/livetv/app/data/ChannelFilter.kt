package com.livetv.app.data

import com.livetv.app.model.Channel
import java.util.Locale

object ChannelFilter {
    const val MODE_ALL = "all"
    const val MODE_FAVORITES = "favorites"
    const val MODE_CATEGORY = "category"
    const val MODE_SEARCH = "search"

    const val CATEGORY_ALL = "All Channels"
    const val CATEGORY_FAVORITES = "Favorites"

    fun categories(all: List<Channel>): List<String> {
        val result = mutableListOf<String>()
        result.add(CATEGORY_ALL)
        result.add(CATEGORY_FAVORITES)
        val seen = LinkedHashSet<String>()
        for (channel in all) {
            val group = channel.group?.trim() ?: ""
            if (group.isNotEmpty() && seen.add(group)) {
                result.add(group)
            }
        }
        return result
    }

    fun filter(
        all: List<Channel>,
        mode: String,
        category: String?,
        query: String?,
        favoriteKeys: Set<String>
    ): List<Channel> {
        val result = mutableListOf<Channel>()
        when (mode) {
            MODE_FAVORITES -> {
                val favs = favoriteKeys.toMutableSet()
                all.filter { Favorites.contains(favs, it) }.forEach { result.add(it) }
                return result
            }
            MODE_CATEGORY -> {
                val wanted = category?.trim() ?: ""
                all.filter { it.group?.trim() == wanted }.forEach { result.add(it) }
                return result
            }
            MODE_SEARCH -> {
                val q = (query ?: "").trim().lowercase(Locale.US)
                all.filter {
                    q.isEmpty() ||
                        it.name.lowercase(Locale.US).contains(q) ||
                        it.group.lowercase(Locale.US).contains(q)
                }.forEach { result.add(it) }
                return result
            }
        }
        result.addAll(all)
        return result
    }

    fun forCategorySelection(
        all: List<Channel>,
        selection: String?,
        favoriteKeys: Set<String>
    ): List<Channel> {
        when {
            selection == CATEGORY_FAVORITES -> return filter(all, MODE_FAVORITES, null, null, favoriteKeys)
            selection == null || selection == CATEGORY_ALL -> return filter(all, MODE_ALL, null, null, favoriteKeys)
            else -> return filter(all, MODE_CATEGORY, selection, null, favoriteKeys)
        }
    }
}
