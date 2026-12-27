package com.livetv.app.data;

import okhttp3.Cookie;
import okhttp3.CookieJar;
import okhttp3.HttpUrl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Shared in-memory cookie store used by both playlist downloads and stream
 * requests, so session cookies set by the provider carry over to playback.
 */
public final class CookieStore implements CookieJar {
    private static final CookieStore INSTANCE = new CookieStore();

    private final Map<String, List<Cookie>> store = new HashMap<>();

    private CookieStore() {}

    public static CookieStore getInstance() {
        return INSTANCE;
    }

    @Override
    public synchronized void saveFromResponse(HttpUrl url, List<Cookie> cookies) {
        List<Cookie> existing = store.get(url.host());
        if (existing == null) {
            existing = new ArrayList<>();
            store.put(url.host(), existing);
        }
        for (Cookie cookie : cookies) {
            Iterator<Cookie> it = existing.iterator();
            while (it.hasNext()) {
                Cookie old = it.next();
                if (old.name().equals(cookie.name())
                        && old.domain().equalsIgnoreCase(cookie.domain())
                        && old.path().equals(cookie.path())) {
                    it.remove();
                }
            }
            existing.add(cookie);
        }
    }

    @Override
    public synchronized List<Cookie> loadForRequest(HttpUrl url) {
        List<Cookie> out = new ArrayList<>();
        for (List<Cookie> list : store.values()) {
            for (Cookie cookie : list) {
                if (cookie.matches(url)) {
                    out.add(cookie);
                }
            }
        }
        return out;
    }
}
