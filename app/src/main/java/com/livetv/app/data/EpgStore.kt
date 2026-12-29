package com.livetv.app.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.livetv.app.model.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ConcurrentHashMap

object EpgStore {
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)
    @JvmStatic fun getInstance(): EpgStore = this

    data class Programme(
        var title: String = "",
        var start: Long = 0L,
        var stop: Long = 0L
    )

    data class NowNext(
        var nowText: String = "",
        var nextText: String = "",
        var programmeTitle: String = "",
        var progressPercent: Int = 0,
        var minutesLeft: Int = 0
    )

    private val byChannelId = ConcurrentHashMap<String, MutableList<Programme>>()
    private val nameToId = ConcurrentHashMap<String, String>()
    @Volatile private var loaded = false
    @Volatile private var loading = false
    private val pending = mutableListOf<Runnable>()

    fun isLoaded(): Boolean = loaded

    fun channelCount(): Int = byChannelId.size

    fun reset() {
        byChannelId.clear()
        nameToId.clear()
        loaded = false
        loading = false
        pending.clear()
    }

    fun ensureLoaded(context: Context, onDone: Runnable?) {
        val main = Handler(Looper.getMainLooper())
        synchronized(this) {
            if (loaded) {
                main.post { onDone?.run() }
                return
            }
            if (onDone != null) pending.add(onDone)
            if (loading) return
            val url = Prefs.getEpgUrl(context)
            if (url.isNullOrBlank()) {
                val callbacks = pending.toMutableList()
                pending.clear()
                callbacks.forEach { main.post { it.run() } }
                return
            }
            loading = true
            val epgUrl = url
            scope.launch {
                val ok = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    var result = false
                    var connection: HttpURLConnection? = null
                    try {
                        val target = URL(epgUrl)
                        connection = target.openConnection() as HttpURLConnection
                        connection.instanceFollowRedirects = true
                        connection.connectTimeout = 15000
                        connection.readTimeout = 60000
                        connection.setRequestProperty("User-Agent", "LiveTV/1.0 Android")
                        if (connection.responseCode == 200) {
                            connection.inputStream.use { input ->
                                result = parse(input)
                            }
                        }
                    } catch (ignored: Exception) {
                        result = false
                    } finally {
                        connection?.disconnect()
                    }
                    result
                }
                val callbacks: List<Runnable>
                synchronized(this@EpgStore) {
                    loading = false
                    loaded = ok
                    callbacks = pending.toMutableList()
                    pending.clear()
                }
                callbacks.forEach { it.run() }
            }
        }
    }

    private fun parse(input: InputStream): Boolean {
        byChannelId.clear()
        nameToId.clear()
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        val parser = factory.newPullParser()
        parser.setInput(input, null)
        val now = System.currentTimeMillis()
        val from = now - 6L * 60 * 60 * 1000
        val to = now + 48L * 60 * 60 * 1000
        var count = 0
        var currentChannelId: String? = null
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                val tag = parser.name
                when (tag) {
                    "channel" -> currentChannelId = parser.getAttributeValue(null, "id")
                    "display-name" -> {
                        if (currentChannelId != null) {
                            val text = parser.nextText()
                            if (text.isNotBlank()) {
                                nameToId[normalize(text)] = currentChannelId
                            }
                        }
                    }
                    "programme" -> {
                        val channelId = parser.getAttributeValue(null, "channel")
                        val start = parseXmlTvDate(parser.getAttributeValue(null, "start"))
                        val stop = parseXmlTvDate(parser.getAttributeValue(null, "stop"))
                        var title: String? = null
                        var inner = parser.next()
                        while (inner != XmlPullParser.END_DOCUMENT &&
                            !(inner == XmlPullParser.END_TAG && "programme" == parser.name)) {
                            if (inner == XmlPullParser.START_TAG && "title" == parser.name) {
                                if (title == null) {
                                    title = parser.nextText()
                                }
                            }
                            inner = parser.next()
                        }
                        if (title != null && channelId != null && stop > start &&
                            stop > from && start < to) {
                            val p = Programme(title = title.trim(), start = start, stop = stop)
                            var list = byChannelId[channelId]
                            if (list == null) {
                                list = mutableListOf<Programme>()
                                byChannelId[channelId] = list
                            }
                            list.add(p)
                            count++
                        }
                    }
                }
            } else if (event == XmlPullParser.END_TAG && "channel" == parser.name) {
                currentChannelId = null
            }
            event = parser.next()
        }
        for (list in byChannelId.values) {
            list.sortWith(compareBy({ it.start }))
        }
        return count > 0
    }

    fun getNowNext(channel: Channel): NowNext? {
        if (!loaded || channel == null) return null
        var list: MutableList<Programme>? = null
        if (channel.tvgId.isNotEmpty()) {
            list = byChannelId[channel.tvgId]
        }
        if (list == null) {
            val id = nameToId[normalize(channel.name)]
            if (id != null) {
                list = byChannelId[id]
            }
        }
        if (list == null || list.isEmpty()) return null
        val now = System.currentTimeMillis()
        var nowP: Programme? = null
        var nextP: Programme? = null
        for (p in list) {
            if (p.start <= now && now < p.stop && nowP == null) {
                nowP = p
            }
            if (p.start > now && nextP == null) {
                nextP = p
            }
            if (nowP != null && nextP != null) break
        }
        val result = NowNext()
        result.programmeTitle = nowP?.title ?: ""
        if (nowP != null) {
            val duration = maxOf(1L, nowP.stop - nowP.start)
            result.progressPercent = maxOf(0L, minOf(100L, (now - nowP.start) * 100L / duration)).toInt()
            result.minutesLeft = maxOf(0L, (nowP.stop - now + 59999L) / 60000L).toInt()
        }
        result.nowText = if (nowP != null) {
            "Now: ${nowP.title} (${formatTime(nowP.start)}-${formatTime(nowP.stop)})"
        } else "Now: --"
        result.nextText = if (nextP != null) {
            "Next: ${nextP.title} (${formatTime(nextP.start)}-${formatTime(nextP.stop)})"
        } else "Next: --"
        return result
    }

    private fun normalize(text: String): String {
        val lower = text.lowercase(Locale.US)
        return lower.filter { it.isLetterOrDigit() }
    }

    private fun parseXmlTvDate(value: String?): Long {
        if (value.isNullOrBlank()) return 0L
        val v = value.trim().replace(" ", "")
        val v2 = if (v.endsWith("Z")) v.dropLast(1) + "+0000" else v
        val patterns = arrayOf(
            "yyyyMMddHHmmssZ",
            "yyyyMMddHHmmZ",
            "yyyyMMddHHmmss",
            "yyyyMMddHHmm"
        )
        for (pattern in patterns) {
            try {
                val df = SimpleDateFormat(pattern, Locale.US)
                df.isLenient = false
                val parsed = df.parse(v2)
                if (parsed != null) return parsed.time
            } catch (ignored: ParseException) {}
        }
        return 0L
    }

    private fun formatTime(millis: Long): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
}
