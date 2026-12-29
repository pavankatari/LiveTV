package com.livetv.app.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.livetv.app.model.Channel
import com.livetv.app.model.PlaylistSource
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject

/** Persists named playlists and keeps an independent M3U cache for each source. */
object PlaylistStore {
    private const val LEGACY_FILE = "playlist.m3u"
    private const val CATALOG_PREFS = "livetv_playlists"
    private const val KEY_SOURCES = "sources_json"
    private const val KEY_ACTIVE = "active_source"
    private const val MAX_BYTES = 25 * 1024 * 1024

    interface Callback {
        fun onSuccess(channelCount: Int)
        fun onError(message: String)
    }

    fun getSources(context: Context): List<PlaylistSource> {
        val prefs = catalog(context)
        val stored = prefs.getString(KEY_SOURCES, null)
        if (stored != null) return decodeSources(stored)
        val migrated = mutableListOf<PlaylistSource>()
        val oldUrl = Prefs.getM3uUrl(context)
        val oldFile = File(context.getFilesDir(), LEGACY_FILE)
        if (!oldUrl.isEmpty() || (oldFile.exists() && oldFile.length() > 0)) {
            migrated.add(
                PlaylistSource("legacy", "Playlist 1", oldUrl, Prefs.getEpgUrl(context), LEGACY_FILE)
            )
            writeCatalog(context, migrated)
            prefs.edit().putString(KEY_ACTIVE, "legacy").apply()
        }
        return migrated
    }

    fun getActiveSource(context: Context): PlaylistSource? {
        val sources = getSources(context)
        val activeId = catalog(context).getString(KEY_ACTIVE, "")
        return sources.firstOrNull { it.id == activeId } ?: sources.firstOrNull()
    }

    fun addOrUpdateSource(context: Context, name: String?, url: String, epgUrl: String): PlaylistSource {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) throw IllegalArgumentException("Playlist URL is required.")
        val sources = getSources(context).toMutableList()
        val match = sources.firstOrNull { it.url == cleanUrl }
        val updated = if (match != null) {
            PlaylistSource(
                match.id,
                if (name.isNullOrBlank()) match.name else name.trim(),
                cleanUrl, epgUrl, match.cacheFile
            )
        } else {
            val id = sourceId(cleanUrl)
            val file = "playlist_$id.m3u"
            PlaylistSource(
                id,
                if (name.isNullOrBlank()) defaultName(cleanUrl) else name.trim(),
                cleanUrl, epgUrl, file
            )
        }
        if (match != null) {
            val idx = sources.indexOf(match)
            sources[idx] = updated
        } else {
            sources.add(updated)
        }
        writeCatalog(context, sources)
        setActiveSource(context, updated.id)
        return updated
    }

    /** Imports a user-selected M3U file into the same managed playlist catalog. */
    fun importLocalM3u(context: Context, name: String, identity: String, input: InputStream): Int {
        val bytes = readAll(input, MAX_BYTES)
        val text = String(bytes, StandardCharsets.UTF_8)
        val channels = PlaylistParser.parseString(text)
        if (channels.isEmpty()) throw IOException("No channels found in this M3U file.")
        val sourceKey = "file:${if (identity.isNullOrBlank()) "local" else identity}"
        val id = sourceId(sourceKey)
        val sources = getSources(context).toMutableList()
        val found = sources.firstOrNull { it.id == id }
        val cache = if (found == null) "playlist_$id.m3u" else found.cacheFile
        val source = PlaylistSource(
            id,
            if (name.isNullOrBlank()) "Local Playlist" else name.trim(),
            "", "", cache
        )
        if (found == null) sources.add(source) else sources[sources.indexOf(found)] = source
        writeText(File(context.getFilesDir(), cache), text)
        writeCatalog(context, sources)
        setActiveSource(context, id)
        return channels.size
    }

    /** Builds the standard Xtream M3U and XMLTV endpoints from provider credentials. */
    fun addXtreamSource(context: Context, name: String, server: String, username: String, password: String): PlaylistSource {
        val base = Uri.parse(server.trim())
        val scheme = base.scheme
        if ((scheme == null || !(scheme.equals("http", ignoreCase = true) || scheme.equals("https", ignoreCase = true)))
            || base.host == null) {
            throw IllegalArgumentException("Enter a valid server URL, including http:// or https://")
        }
        val cleanUser = username.trim()
        val cleanPass = password.trim()
        if (cleanUser.isEmpty() || cleanPass.isEmpty()) {
            throw IllegalArgumentException("Username and password are required.")
        }
        val playlist = base.buildUpon().encodedPath("/get.php")
            .clearQuery()
            .appendQueryParameter("username", cleanUser)
            .appendQueryParameter("password", cleanPass)
            .appendQueryParameter("type", "m3u_plus")
            .appendQueryParameter("output", "ts")
        val epg = base.buildUpon().encodedPath("/xmltv.php")
            .clearQuery()
            .appendQueryParameter("username", cleanUser)
            .appendQueryParameter("password", cleanPass)
        return addOrUpdateSource(context, name, playlist.build().toString(), epg.build().toString())
    }

    fun setActiveSource(context: Context, sourceId: String) {
        val sources = getSources(context)
        val source = sources.firstOrNull { it.id == sourceId }
        if (source != null) {
            catalog(context).edit().putString(KEY_ACTIVE, source.id).apply()
            Prefs.setUrls(context, source.url, source.epgUrl)
        }
    }

    fun removeSource(context: Context, sourceId: String) {
        val sources = getSources(context).toMutableList()
        val activeId = catalog(context).getString(KEY_ACTIVE, "")
        var removed: PlaylistSource? = null
        for (source in sources.toMutableList()) {
            if (source.id == sourceId) {
                removed = source
                sources.remove(source)
                break
            }
        }
        if (removed == null) return
        File(context.getFilesDir(), removed.cacheFile).delete()
        writeCatalog(context, sources)
        if (sourceId == activeId) {
            if (sources.isEmpty()) {
                catalog(context).edit().remove(KEY_ACTIVE).apply()
                Prefs.setUrls(context, "", "")
            } else {
                setActiveSource(context, sources[0].id)
            }
        }
    }

    fun playlistFile(context: Context): File {
        val active = getActiveSource(context)
        return File(context.getFilesDir(), if (active == null) LEGACY_FILE else active.cacheFile)
    }

    fun hasPlaylist(context: Context): Boolean {
        for (source in getSources(context)) {
            val file = File(context.getFilesDir(), source.cacheFile)
            if (file.exists() && file.length() > 0) return true
        }
        val legacy = File(context.getFilesDir(), LEGACY_FILE)
        return legacy.exists() && legacy.length() > 0
    }

    fun playlistLastModified(context: Context): Long {
        val f = playlistFile(context)
        return if (f.exists()) f.lastModified() else 0L
    }

    fun allPlaylistsLastModified(context: Context): Long {
        var latest = 0L
        for (source in getSources(context)) {
            val file = File(context.getFilesDir(), source.cacheFile)
            latest = maxOf(latest, if (file.exists()) file.lastModified() else 0L)
        }
        return latest
    }

    fun catalogSignature(context: Context): Long {
        var value = 17L
        for (source in getSources(context)) {
            val file = File(context.getFilesDir(), source.cacheFile)
            value = value * 31 + source.id.hashCode()
            value = value * 31 + source.name.hashCode()
            value = value * 31 + source.url.hashCode()
            value = value * 31 + (if (file.exists()) file.lastModified() else 0L)
            value = value * 31 + (if (file.exists()) file.length() else 0L)
        }
        return value
    }

    /** Returns the combined catalog so search, guide, favorites and playback span all sources. */
    fun loadChannels(context: Context): List<Channel> {
        val sources = getSources(context)
        if (sources.isEmpty()) return loadSampleAsset(context)
        val all = mutableListOf<Channel>()
        for (source in sources) all.addAll(loadSourceChannels(context, source.id))
        return all
    }

    fun loadSourceChannels(context: Context, sourceId: String): List<Channel> {
        for (source in getSources(context)) {
            if (source.id != sourceId) continue
            val file = File(context.getFilesDir(), source.cacheFile)
            if (!file.exists()) return emptyList()
            return try {
                FileInputStream(file).use { input ->
                    val parsed = PlaylistParser.parse(input)
                    parsed.map { it.withSource(source.id, source.name) }
                }
            } catch (ignored: IOException) {
                emptyList()
            }
        }
        return emptyList()
    }

    private fun loadSampleAsset(context: Context): List<Channel> {
        return try {
            context.assets.open("sample.m3u").use { input ->
                PlaylistParser.parse(input)
            }
        } catch (ignored: IOException) {
            emptyList()
        }
    }

    @Throws(IOException::class)
    fun loadSampleToFile(context: Context): Int {
        val text: String = context.assets.open("sample.m3u").use { input ->
            String(readAll(input, MAX_BYTES), StandardCharsets.UTF_8)
        }
        val sources = getSources(context).toMutableList()
        var active = sources.firstOrNull { "sample" == it.id }
        if (active == null) {
            active = PlaylistSource("sample", "Sample Playlist", "", "", "playlist_sample.m3u")
            sources.add(active)
            writeCatalog(context, sources)
        }
        catalog(context).edit().putString(KEY_ACTIVE, active.id).apply()
        Prefs.setUrls(context, "", "")
        writeText(File(context.getFilesDir(), active.cacheFile), text)
        return PlaylistParser.parseString(text).size
    }

    @Throws(IOException::class)
    fun saveText(context: Context, text: String) {
        writeText(playlistFile(context), text)
    }

    fun downloadToFile(context: Context, url: String, callback: Callback) {
        val main = Handler(Looper.getMainLooper())
        val source: PlaylistSource
        try {
            val known = findSource(context, url)
            source = if (known == null) addOrUpdateSource(context, defaultName(url), url, "") else known
        } catch (e: Exception) {
            main.post { callback.onError(e.message ?: "Download failed") }
            return
        }
        Thread {
            try {
                var userAgent = Prefs.getUserAgent(context)
                if (userAgent.isEmpty()) {
                    userAgent = "OTT Navigator/1.7.6.1 (Linux;Android ${Build.VERSION.SDK_INT}; " +
                        "${Prefs.getInstallationId(context)}) ExoPlayerLib/2.15.1"
                }
                val client = OkHttpClient.Builder()
                    .cookieJar(CookieStore.getInstance())
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .build()
                val request = Request.Builder().url(source.url)
                    .header("User-Agent", userAgent)
                    .get()
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Server returned HTTP ${response.code}")
                    if (response.body == null) throw IOException("Empty response from server")
                    val bytes = readAll(response.body!!.byteStream(), MAX_BYTES)
                    val text = String(bytes, StandardCharsets.UTF_8)
                    val channels = PlaylistParser.parseString(text)
                    if (channels.isEmpty()) throw IOException("No channels found. Check the M3U URL.")
                    writeText(File(context.getFilesDir(), source.cacheFile), text)
                    val count = channels.size
                    main.post { callback.onSuccess(count) }
                }
            } catch (e: Exception) {
                main.post { callback.onError(e.message ?: "Download failed") }
            }
        }.start()
    }


    /** Coroutine version of [downloadToFile] for WorkManager/background use. Runs on IO. */
    suspend fun downloadToFileSuspend(context: Context, url: String): Int = withContext(Dispatchers.IO) {
        val source = findSource(context, url) ?: addOrUpdateSource(context, defaultName(url), url, "")
        var userAgent = Prefs.getUserAgent(context)
        if (userAgent.isEmpty()) {
            userAgent = "OTT Navigator/1.7.6.1 (Linux;Android ${Build.VERSION.SDK_INT}; " +
                "${Prefs.getInstallationId(context)}) ExoPlayerLib/2.15.1"
        }
        val client = OkHttpClient.Builder()
            .cookieJar(CookieStore.getInstance())
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
        val request = Request.Builder().url(source.url)
            .header("User-Agent", userAgent)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Server returned HTTP ${response.code}")
            if (response.body == null) throw IOException("Empty response from server")
            val bytes = readAll(response.body!!.byteStream(), MAX_BYTES)
            val text = String(bytes, StandardCharsets.UTF_8)
            val channels = PlaylistParser.parseString(text)
            if (channels.isEmpty()) throw IOException("No channels found. Check the M3U URL.")
            writeText(File(context.getFilesDir(), source.cacheFile), text)
            channels.size
        }
    }

    private fun findSource(context: Context, url: String): PlaylistSource? {
        val clean = url.trim()
        return getSources(context).firstOrNull { it.url == clean }
    }

    private fun catalog(context: Context): SharedPreferences =
        context.getApplicationContext().getSharedPreferences(CATALOG_PREFS, Context.MODE_PRIVATE)

    private fun writeCatalog(context: Context, sources: List<PlaylistSource>) {
        val array = JSONArray()
        for (source in sources) {
            try {
                val item = JSONObject()
                item.put("id", source.id)
                item.put("name", source.name)
                item.put("url", source.url)
                item.put("epg", source.epgUrl)
                item.put("cache", source.cacheFile)
                array.put(item)
            } catch (ignored: Exception) {}
        }
        catalog(context).edit().putString(KEY_SOURCES, array.toString()).apply()
    }

    private fun decodeSources(json: String): List<PlaylistSource> {
        val result = mutableListOf<PlaylistSource>()
        try {
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                result.add(
                    PlaylistSource(
                        item.optString("id"),
                        item.optString("name"),
                        item.optString("url"),
                        item.optString("epg"),
                        item.optString("cache")
                    )
                )
            }
        } catch (ignored: Exception) {}
        return result
    }

    @OptIn(kotlin.ExperimentalStdlibApi::class)
    private fun sourceId(url: String): String {
        return try {
            val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
            val hex = StringBuilder("p")
            for (i in 0 until 7) hex.append("%02x".format(digest[i].toInt() and 0xff))
            hex.toString()
        } catch (ignored: Exception) {
            "p" + url.hashCode().toHexString()
        }
    }

    private fun defaultName(url: String): String {
        return try {
            Uri.parse(url).host?.let { if (it.isNotEmpty()) it else "Playlist" } ?: "Playlist"
        } catch (ignored: Exception) {
            "Playlist"
        }
    }

    @Throws(IOException::class)
    private fun writeText(file: File, text: String) {
        FileOutputStream(file).use { out ->
            out.write((if (text == null) "" else text).toByteArray(Charsets.UTF_8))
        }
    }

    @Throws(IOException::class)
    private fun readAll(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var read = input.read(buffer)
        while (read != -1) {
            out.write(buffer, 0, read)
            if (out.size() > maxBytes) throw IOException("Playlist is too large")
            read = input.read(buffer)
        }
        return out.toByteArray()
    }
}
