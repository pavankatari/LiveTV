package com.livetv.app.model

import java.io.Serializable

/** A named M3U source and its local cache identity. */
class PlaylistSource(
    val id: String = "",
    name: String = "Playlist",
    url: String = "",
    epgUrl: String = "",
    cacheFile: String = "playlist.m3u"
) : Serializable {
    val name: String = if (name.isNullOrBlank()) "Playlist" else name.trim()
    val url: String = if (url.isNullOrBlank()) "" else url.trim()
    val epgUrl: String = if (epgUrl.isNullOrBlank()) "" else epgUrl.trim()
    val cacheFile: String = if (cacheFile.isNullOrBlank()) "playlist.m3u" else cacheFile.trim()
}
