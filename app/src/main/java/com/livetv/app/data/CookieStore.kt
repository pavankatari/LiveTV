package com.livetv.app.data

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared in-memory cookie store used by both playlist downloads and stream
 * requests, so session cookies set by the provider carry over to playback.
 */
object CookieStore : CookieJar {
    @JvmStatic fun getInstance(): CookieStore = this

    private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val host = url.host
        val existing = store.getOrPut(host) { mutableListOf() }
        for (cookie in cookies) {
            existing.removeAll { old ->
                old.name == cookie.name &&
                    old.domain.equals(cookie.domain, ignoreCase = true) &&
                    old.path == cookie.path
            }
            existing.add(cookie)
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val out = mutableListOf<Cookie>()
        for (list in store.values) {
            for (cookie in list) {
                if (cookie.matches(url)) out.add(cookie)
            }
        }
        return out
    }
}
