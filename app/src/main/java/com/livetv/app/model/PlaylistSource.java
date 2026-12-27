package com.livetv.app.model;

import java.io.Serializable;

/** A named M3U source and its local cache identity. */
public final class PlaylistSource implements Serializable {
    private static final long serialVersionUID = 1L;

    public final String id;
    public final String name;
    public final String url;
    public final String epgUrl;
    public final String cacheFile;

    public PlaylistSource(String id, String name, String url, String epgUrl, String cacheFile) {
        this.id = id == null ? "" : id;
        this.name = name == null || name.trim().isEmpty() ? "Playlist" : name.trim();
        this.url = url == null ? "" : url.trim();
        this.epgUrl = epgUrl == null ? "" : epgUrl.trim();
        this.cacheFile = cacheFile == null || cacheFile.isEmpty() ? "playlist.m3u" : cacheFile;
    }
}
