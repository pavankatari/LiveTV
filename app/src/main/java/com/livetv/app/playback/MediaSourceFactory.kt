package com.livetv.app.playback

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.UdpDataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.DrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.smoothstreaming.SsMediaSource
import com.livetv.app.model.Channel
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.regex.Matcher
import java.util.regex.Pattern
import java.util.Locale

/** Interprets a channel's stream description and creates its Media3 source. */
object MediaSourceFactory {
    const val KIND_HLS = 1
    const val KIND_DASH = 2
    const val KIND_PROGRESSIVE = 3
    const val KIND_SS = 4

    private val FETCHED_CLEARKEY = ConcurrentHashMap<String, ByteArray>()

    fun create(channel: Channel, kind: Int, plainHttp: Boolean, userAgent: String, requests: StreamRequestFactory): MediaSource {
        val url = channel.url ?: ""
        val lower = url.lowercase(Locale.US)
        val uri = Uri.parse(url)
        val item = buildMediaItem(channel, uri)
        if (lower.startsWith("rtsp://") || lower.startsWith("rtsps://")) {
            return applyDrm(RtspMediaSource.Factory(), channel).createMediaSource(item)
        }
        if (lower.startsWith("udp://") || lower.startsWith("rtp://")) {
            return ProgressiveMediaSource.Factory { UdpDataSource() }.createMediaSource(item)
        }

        val dataSource = requests.create(channel, userAgent, plainHttp)
        return when (kind) {
            KIND_HLS -> applyDrm(HlsMediaSource.Factory(dataSource), channel).createMediaSource(item)
            KIND_DASH -> {
                var dashSource: DataSource.Factory = dataSource
                if (isClearkey(channel)) {
                    dashSource = ManifestRewriteFactory(dashSource)
                }
                applyDrm(DashMediaSource.Factory(dashSource), channel).createMediaSource(item)
            }
            KIND_SS -> applyDrm(SsMediaSource.Factory(dataSource), channel).createMediaSource(item)
            else -> applyDrm(ProgressiveMediaSource.Factory(dataSource), channel).createMediaSource(item)
        }
    }

    fun inferKind(channel: Channel): Int {
        val type = channel.manifestType ?: ""
        val typeLower = type.lowercase(Locale.US)
        if (typeLower.contains("mpd") || typeLower.contains("dash")) return KIND_DASH
        if (typeLower.contains("hls")) return KIND_HLS
        if (typeLower.contains("ism")) return KIND_SS
        val url = channel.url ?: ""
        val urlLower = url.lowercase(Locale.US)
        if (urlLower.contains(".mpd")) return KIND_DASH
        if (urlLower.contains(".m3u8")) return KIND_HLS
        if (urlLower.contains(".ism")) return KIND_SS
        return KIND_PROGRESSIVE
    }

    fun alternateKind(kind: Int): Int {
        return when (kind) {
            KIND_HLS, KIND_DASH -> KIND_PROGRESSIVE
            KIND_SS -> KIND_HLS
            else -> KIND_HLS
        }
    }

    fun formatName(kind: Int): String {
        return when (kind) {
            KIND_HLS -> "HLS"
            KIND_DASH -> "DASH"
            KIND_SS -> "SmoothStreaming"
            else -> "progressive"
        }
    }

    private fun buildMediaItem(channel: Channel, uri: Uri): MediaItem {
        val builder = MediaItem.Builder().setUri(uri)
        val type = channel.drmType ?: ""
        val key = channel.drmLicenseKey?.trim() ?: ""
        val typeLower = type.lowercase(Locale.US)
        var scheme: UUID? = null
        when {
            typeLower.contains("widevine") -> scheme = C.WIDEVINE_UUID
            typeLower.contains("playready") -> scheme = C.PLAYREADY_UUID
            typeLower.contains("clearkey") -> scheme = C.CLEARKEY_UUID
            key.isNotEmpty() -> scheme = if (staticClearKeyResponseBytes(channel) != null) C.CLEARKEY_UUID else C.WIDEVINE_UUID
        }
        val schemeUuid = scheme
        if (schemeUuid != null) {
            try {
                val drmBuilder = MediaItem.DrmConfiguration.Builder(schemeUuid)
                val isClearKey = C.CLEARKEY_UUID.equals(schemeUuid)
                if (!isClearKey && key.isNotEmpty()) drmBuilder.setLicenseUri(key)
                if (channel.drmHeaders != null && channel.drmHeaders.isNotEmpty()) {
                    drmBuilder.setLicenseRequestHeaders(java.util.HashMap(channel.drmHeaders))
                }
                builder.setDrmConfiguration(drmBuilder.build())
            } catch (_: Exception) {}
        }
        return builder.build()
    }

    private fun applyDrm(factory: MediaSource.Factory, channel: Channel): MediaSource.Factory {
        val response = staticClearKeyResponseBytes(channel)
        if (response == null) return factory
        val manager = DefaultDrmSessionManager.Builder()
            .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
            .build(LocalMediaDrmCallback(response))
        val provider = object : DrmSessionManagerProvider {
            override fun get(mediaItem: MediaItem): DrmSessionManager = manager
        }
        return factory.setDrmSessionManagerProvider(provider)
    }

    private fun staticClearKeyResponseBytes(channel: Channel): ByteArray? {
        val type = channel.drmType ?: ""
        val key = channel.drmLicenseKey?.trim() ?: ""
        val typeLower = type.lowercase(Locale.US)
        val clearKey = typeLower.contains("clearkey") || (typeLower.isEmpty() && looksLikeStaticClearKey(key))
        if (!clearKey || key.isEmpty()) return null
        if (key.startsWith("http")) {
            val fetched = FETCHED_CLEARKEY[key]
            if (fetched != null) return fetched
        }
        return try {
            val pairs = mutableListOf<Array<String>>()
            if (key.startsWith("{")) {
                val jsonObj = JSONObject(key)
                if (jsonObj.has("keys")) return key.toByteArray(Charsets.UTF_8)
                val keysIterator = jsonObj.keys()
                while (keysIterator.hasNext()) {
                    val kid = keysIterator.next()
                    pairs.add(arrayOf(kid, jsonObj.optString(kid, "")))
                }
            } else {
                for (part in key.split(",")) {
                    val pair = part.trim()
                    val colon = pair.indexOf(':')
                    if (colon <= 0) return null
                    pairs.add(arrayOf(pair.substring(0, colon).trim(), pair.substring(colon + 1).trim()))
                }
            }
            buildClearKeyJwk(pairs)
        } catch (_: Exception) {
            null
        }
    }

    private fun buildClearKeyJwk(pairs: List<Array<String>>): ByteArray? {
        val json = StringBuilder("{\"keys\":[")
        for (i in pairs.indices) {
            val kid = hexToBytes(pairs[i][0])
            val keyBytes = hexToBytes(pairs[i][1])
            if (kid == null || keyBytes == null) return null
            if (i > 0) json.append(',')
            json.append("{\"kty\":\"oct\",\"kid\":\"").append(base64Url(kid)).append("\",\"k\":\"").append(base64Url(keyBytes)).append("\"}")
        }
        json.append("],\"type\":\"temporary\"}")
        return json.toString().toByteArray(Charsets.UTF_8)
    }

    private fun looksLikeStaticClearKey(key: String?): Boolean {
        if (key.isNullOrBlank()) return false
        val value = key.trim()
        if (value.startsWith("{")) return true
        val colon = value.indexOf(':')
        return colon > 0 && isHex(value.substring(0, colon)) && isHex(value.substring(colon + 1).trim())
    }

    private fun isHex(value: String?): Boolean {
        if (value.isNullOrBlank() || value.length < 16 || value.length % 2 != 0) return false
        for (i in value.indices) {
            if (Character.digit(value[i], 16) < 0) return false
        }
        return true
    }

    private fun hexToBytes(value: String?): ByteArray? {
        if (value.isNullOrBlank() || value.length < 2 || value.length % 2 != 0) return null
        val bytes = ByteArray(value.length / 2)
        for (i in bytes.indices) {
            val high = Character.digit(value[i * 2], 16)
            val low = Character.digit(value[i * 2 + 1], 16)
            if (high < 0 || low < 0) return null
            bytes[i] = ((high shl 4) + low).toByte()
        }
        return bytes
    }

    private fun base64Url(bytes: ByteArray): String {
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun hasFetchedClearkey(licenseUrl: String?): Boolean {
        return licenseUrl != null && FETCHED_CLEARKEY.containsKey(licenseUrl)
    }

    fun getPersistedClearkey(context: Context, licenseUrl: String): ByteArray? {
        if (context == null || licenseUrl.isNullOrBlank()) return null
        val cached = FETCHED_CLEARKEY[licenseUrl]
        if (cached != null) return cached
        return try {
            val stored = context.getSharedPreferences("livetv_prefs", Context.MODE_PRIVATE).getString("clearkey_$licenseUrl", null)
            if (stored != null && stored.isNotEmpty()) {
                val jwk = stored.toByteArray(Charsets.UTF_8)
                FETCHED_CLEARKEY[licenseUrl] = jwk
                jwk
            } else null
        } catch (_: Exception) {
            null
        }
    }

    fun fetchClearkeyKeys(context: Context, channel: Channel, userAgent: String): ByteArray? {
        return try {
            val licenseUrl = channel.drmLicenseKey ?: ""
            if (!licenseUrl.startsWith("http")) return null
            val cached = FETCHED_CLEARKEY[licenseUrl]
            if (cached != null) return cached
            val kids = mutableListOf<String>()
            try {
                val manifest = httpText(channel.url, "GET", null, channel, userAgent, 512 * 1024)
                val matcher = Pattern.compile("(?i)default_KID=\"([^\"]+)\"").matcher(manifest)
                while (matcher.find()) {
                    val hex = matcher.group(1).replace("-", "")
                    if (hex.length == 32 && isHex(hex)) {
                        val hexBytes = hexToBytes(hex)
                        if (hexBytes != null) kids.add(base64Url(hexBytes))
                    }
                }
            } catch (_: Exception) {}
            if (kids.isEmpty()) kids.add("")
            val kidArray = JSONArray()
            for (kid in kids) kidArray.put(kid)
            val request = JSONObject()
            request.put("kids", kidArray)
            val response = httpText(licenseUrl, "POST", request.toString(), channel, userAgent, 128 * 1024)
            if (response.isNullOrBlank()) return null
            val jsonObj = JSONObject(response)
            val keys = jsonObj.optJSONArray("keys")
            if (keys == null || keys.length() == 0) return null
            val pairs = mutableListOf<Array<String>>()
            for (i in 0 until keys.length()) {
                val entry = keys.optJSONObject(i) ?: continue
                val kid = entry.optString("kid", "")
                val key = entry.optString("k", "")
                if (kid.isEmpty() || key.isEmpty()) continue
                pairs.add(arrayOf(hexEncode(b64urlDecode(kid)), hexEncode(b64urlDecode(key))))
            }
            if (pairs.isEmpty()) return null
            val jwk = buildClearKeyJwk(pairs) ?: return null
            FETCHED_CLEARKEY[licenseUrl] = jwk
            if (context != null) {
                try {
                    context.getSharedPreferences("livetv_prefs", Context.MODE_PRIVATE).edit()
                        .putString("clearkey_$licenseUrl", String(jwk, Charsets.UTF_8))
                        .apply()
                } catch (_: Exception) {}
            }
            jwk
        } catch (_: Exception) {
            null
        }
    }

    private fun httpText(url: String, method: String, body: String?, channel: Channel, userAgent: String, maxBytes: Int): String? {
        return try {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 8000
                connection.readTimeout = 8000
                connection.instanceFollowRedirects = true
                connection.requestMethod = method
                connection.setRequestProperty("User-Agent", userAgent)
                if (channel.headers != null) {
                    for ((key, value) in channel.headers) {
                        if (!key.equals("User-Agent", ignoreCase = true)) {
                            connection.setRequestProperty(key, value)
                        }
                    }
                }
                if (channel.referer.isNotEmpty()) {
                    connection.setRequestProperty("Referer", channel.referer.trim())
                }
                if (body != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { output -> output.write(body.toByteArray(Charsets.UTF_8)) }
                }
                val code = connection.responseCode
                val input = if (code >= 400) connection.errorStream else connection.inputStream
                if (input == null) return ""
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var read = input.read(buffer)
                var total = 0
                while (read != -1) {
                    total += read
                    if (total > maxBytes) break
                    output.write(buffer, 0, read)
                    read = input.read(buffer)
                }
                input.close()
                String(output.toByteArray(), Charsets.UTF_8)
            } finally {
                connection.disconnect()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun b64urlDecode(value: String): ByteArray {
        val padded = value.trim()
        var p = padded
        while (p.length % 4 != 0) p += "="
        return Base64.decode(p, Base64.URL_SAFE or Base64.NO_WRAP)
    }

    private fun hexEncode(bytes: ByteArray): String {
        return bytes.joinToString("") { String.format(Locale.US, "%02x", it.toInt() and 0xff) }
    }

    private fun isClearkey(channel: Channel): Boolean {
        val type = channel.drmType ?: ""
        return type.lowercase(Locale.US).contains("clearkey")
    }

    private fun readAllBytes(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var read = input.read(buffer)
        while (read != -1) {
            output.write(buffer, 0, read)
            read = input.read(buffer)
        }
        return output.toByteArray()
    }

    private class ManifestRewriteFactory(private val delegate: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource = ManifestRewriteDataSource(delegate.createDataSource())
    }

    private class ManifestRewriteDataSource(private val delegate: DataSource) : DataSource {
        private var stream: InputStream? = null
        private var uri: Uri? = null

        override fun open(dataSpec: DataSpec): Long {
            val opened = delegate.open(dataSpec)
            val finalUri = delegate.uri
            uri = finalUri ?: dataSpec.uri
            val path = uri?.path ?: ""
            val pathLower = path.lowercase(Locale.US)
            if (dataSpec.position == 0L && pathLower.contains(".mpd")) {
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var read = delegate.read(buffer, 0, buffer.size)
                while (read != -1) {
                    output.write(buffer, 0, read)
                    read = delegate.read(buffer, 0, buffer.size)
                }
                delegate.close()
                val text = String(output.toByteArray(), Charsets.UTF_8)
                val rewritten = text
                    .replace(Regex("(?i)EDEF8BA9-79D6-4ACE-A3C8-27DCD51D21ED"), "1077efec-c0b2-4d02-ace3-3c1e52e2fb4b")
                    .replace(Regex("(?i)9A04F079-9840-4286-AB92-E65BE0885F5E"), "1077efec-c0b2-4d02-ace3-3c1e52e2fb4b")
                    .replace(Regex("(?s)<cenc:pssh>.*?</cenc:pssh>"), "")
                    .replace(Regex("(?s)<pssh>.*?</pssh>"), "")
                val rewrittenBytes = rewritten.toByteArray(Charsets.UTF_8)
                stream = ByteArrayInputStream(rewrittenBytes)
                return rewrittenBytes.size.toLong()
            }
            return opened
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            return if (stream != null) stream!!.read(buffer, offset, length) else delegate.read(buffer, offset, length)
        }

        override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
            delegate.addTransferListener(transferListener)
        }

        override fun getUri(): Uri? = uri

        override fun close() {
            try { stream?.close() } catch (_: Exception) {}
            stream = null
            delegate.close()
        }
    }
}
