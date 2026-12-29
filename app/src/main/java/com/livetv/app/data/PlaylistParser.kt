package com.livetv.app.data

import com.livetv.app.model.Channel
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.regex.Matcher
import java.util.regex.Pattern
import org.json.JSONObject

object PlaylistParser {
    private val ATTR = Pattern.compile("([\\w\\-]+)\\s*=\\s*(?:\"([^\"]*)\"|(\\S+))")

    fun parse(input: InputStream): List<Channel> {
        val out = mutableListOf<Channel>()
        val reader = BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8))
        var pendingName: String? = null
        var pendingLogo = ""
        var pendingGroup = ""
        var pendingId = ""
        var pendingUserAgent = ""
        var pendingReferer = ""
        var pendingManifestType = ""
        var pendingDrmType = ""
        var pendingDrmKey = ""
        var pendingDrmData = ""
        val pendingDrmHeaders = ConcurrentHashMap<String, String>()
        val pendingHeaders = ConcurrentHashMap<String, String>()

        var line: String? = reader.readLine()
        while (line != null) {
            var trimmed = line.trim()
            if (trimmed.startsWith("\uFEFF")) {
                trimmed = trimmed.substring(1).trim()
            }
            if (trimmed.isEmpty()) {
                line = reader.readLine()
                continue
            }
            when {
                trimmed.startsWith("#EXTINF") -> {
                    pendingId = ""
                    pendingLogo = ""
                    pendingGroup = ""
                    pendingName = nameAfterComma(trimmed)
                    val m = ATTR.matcher(trimmed)
                    while (m.find()) {
                        val key = m.group(1).toLowerCase(Locale.US)
                        val value = m.group(2)?.let { it } ?: m.group(3) ?: ""
                        if (value.endsWith(",")) {
                            value.substring(0, value.length - 1).also { }
                        }
                        when (key) {
                            "tvg-logo" -> pendingLogo = value
                            "group-title" -> pendingGroup = value
                            "tvg-id" -> pendingId = value
                            "http-user-agent", "user-agent" -> {
                                pendingUserAgent = value
                                putHeader(pendingHeaders, "User-Agent", value)
                            }
                            "http-referrer", "referrer" -> {
                                pendingReferer = value
                                putHeader(pendingHeaders, "Referer", value)
                            }
                        }
                    }
                }
                trimmed.startsWith("#EXTVLCOPT") -> {
                    val colon = trimmed.indexOf(':')
                    val content = if (colon >= 0) trimmed.substring(colon + 1) else trimmed
                    val vlcMatcher = ATTR.matcher(content)
                    while (vlcMatcher.find()) {
                        val key = vlcMatcher.group(1).toLowerCase(Locale.US)
                        val value = vlcMatcher.group(2)?.let { it } ?: vlcMatcher.group(3) ?: ""
                        when (key) {
                            "http-user-agent", "user-agent" -> {
                                pendingUserAgent = value
                                putHeader(pendingHeaders, "User-Agent", value)
                            }
                            "http-referrer", "referrer" -> {
                                pendingReferer = value
                                putHeader(pendingHeaders, "Referer", value)
                            }
                            "http-origin", "origin" -> putHeader(pendingHeaders, "Origin", value)
                        }
                    }
                }
                trimmed.startsWith("#EXTHTTP") -> {
                    val colon = trimmed.indexOf(':')
                    val content = if (colon >= 0) trimmed.substring(colon + 1).trim() else ""
                    parseExtHttp(content, pendingHeaders)
                }
                trimmed.startsWith("#KODIPROP") -> {
                    val colon = trimmed.indexOf(':')
                    val content = if (colon >= 0) trimmed.substring(colon + 1).trim() else ""
                    val eq = content.indexOf('=')
                    if (eq > 0) {
                        val prop = content.substring(0, eq).trim().toLowerCase(Locale.US)
                        val value = content.substring(eq + 1).trim()
                        when (prop) {
                            "inputstream.adaptive.stream_headers", "inputstream.adaptive.manifest_headers" ->
                                parseHeaderPairs(value, pendingHeaders)
                            "inputstream.adaptive.manifest_type" ->
                                pendingManifestType = value.trim().toLowerCase(Locale.US)
                            "inputstream.adaptive.license_type" ->
                                pendingDrmType = value.trim()
                            "inputstream.adaptive.license_data" ->
                                pendingDrmData = value.trim()
                            "inputstream.adaptive.license_key" ->
                                pendingDrmKey = extractLicenseKey(value.trim(), pendingDrmHeaders)
                            "inputstream.adaptive.drm_legacy" -> {
                                val pipe = value.indexOf('|')
                                if (pipe > 0) {
                                    pendingDrmType = value.substring(0, pipe).trim()
                                    pendingDrmKey = extractLicenseKey(
                                        value.substring(pipe + 1).trim(), pendingDrmHeaders
                                    )
                                }
                            }
                        }
                    }
                }
                trimmed.startsWith("#") -> {}
                pendingName != null -> {
                    var streamUrl = trimmed
                    val pipe = trimmed.indexOf('|')
                    if (pipe > 0) {
                        streamUrl = trimmed.substring(0, pipe).trim()
                        parseHeaderPairs(trimmed.substring(pipe + 1), pendingHeaders)
                    }
                    val ua = getHeaderIgnoreCase(pendingHeaders, "User-Agent") ?: ""
                    if (ua.isNotEmpty()) {
                        pendingUserAgent = ua
                    }
                    var ref = getHeaderIgnoreCase(pendingHeaders, "Referer") ?: ""
                    if (ref.isEmpty()) {
                        ref = getHeaderIgnoreCase(pendingHeaders, "Referrer") ?: ""
                    }
                    if (ref.isNotEmpty()) {
                        pendingReferer = ref
                    }
                    out.add(
                        Channel(
                            pendingName, streamUrl, pendingLogo, pendingGroup, pendingId,
                            pendingUserAgent, pendingReferer, pendingHeaders.toMap(),
                            pendingManifestType,
                            pendingDrmType, pendingDrmKey, pendingDrmData,
                            pendingDrmHeaders.toMap()
                        )
                    )
                    pendingName = null
                    pendingUserAgent = ""
                    pendingReferer = ""
                    pendingManifestType = ""
                    pendingDrmType = ""
                    pendingDrmKey = ""
                    pendingDrmData = ""
                    pendingDrmHeaders.clear()
                    pendingHeaders.clear()
                }
            }
            line = reader.readLine()
        }
        return out
    }

    fun parseString(text: String?): List<Channel> {
        if (text.isNullOrEmpty()) return emptyList()
        return parse(java.io.ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)))
    }

    private fun putHeader(headers: MutableMap<String, String>, name: String, value: String) {
        if (name.isNullOrBlank() || value.isNullOrBlank()) return
        val trimmedName = name.trim()
        headers.keys.removeAll { it.equals(trimmedName, ignoreCase = true) }
        headers[trimmedName] = value.trim()
    }

    private fun getHeaderIgnoreCase(headers: Map<String, String>, name: String): String? {
        return headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
    }

    private fun parseHeaderPairs(text: String?, headers: MutableMap<String, String>) {
        if (text.isNullOrEmpty()) return
        val pairs = text.split("&")
        for (pair in pairs) {
            if (pair.isNullOrEmpty()) continue
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val name = pair.substring(0, eq).trim()
            val rawValue = pair.substring(eq + 1).trim()
            val value = try { URLDecoder.decode(rawValue, "UTF-8") } catch (_: Exception) { rawValue }
            putHeader(headers, name, value)
        }
    }

    private fun parseExtHttp(content: String?, headers: MutableMap<String, String>) {
        if (content.isNullOrEmpty()) return
        if (content.startsWith("{")) {
            try {
                val obj = JSONObject(content)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    putHeader(headers, key, obj.optString(key, ""))
                }
                return
            } catch (ignored: Exception) {
                // Fall through to pair parsing.
            }
        }
        parseHeaderPairs(content, headers)
    }

    private fun extractLicenseKey(value: String?, drmHeaders: MutableMap<String, String>): String {
        if (value.isNullOrBlank()) return ""
        val lower = value.lowercase(Locale.US)
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            val pipe = value.indexOf('|')
            if (pipe > 0) {
                val rest = value.substring(pipe + 1)
                val secondPipe = rest.indexOf('|')
                val headersPart = if (secondPipe >= 0) rest.substring(0, secondPipe) else rest
                parseHeaderPairs(headersPart, drmHeaders)
                return value.substring(0, pipe).trim()
            }
        }
        return value.trim()
    }

    private fun nameAfterComma(extinfLine: String): String {
        var inQuotes = false
        for (i in extinfLine.indices) {
            val c = extinfLine[i]
            if (c == '"') {
                inQuotes = !inQuotes
            } else if (c == ',' && !inQuotes) {
                val name = extinfLine.substring(i + 1).trim()
                return if (name.isEmpty()) "Channel" else name
            }
        }
        return "Channel"
    }
}
