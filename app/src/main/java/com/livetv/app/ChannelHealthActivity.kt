package com.livetv.app

import androidx.activity.ComponentActivity
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import com.livetv.app.data.Prefs
import com.livetv.app.data.PlaylistStore
import com.livetv.app.model.Channel
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class ChannelHealthActivity : ComponentActivity() {
    private lateinit var listView: ListView
    private lateinit var status: TextView
    private lateinit var btnCheck: Button
    private val items = mutableListOf<HealthItem>()
    private lateinit var adapter: ArrayAdapter<String>

    private data class HealthItem(
        var name: String = "",
        var url: String = "",
        var result: String = "",
        var ok: Boolean = false
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.settings_health)
        listView = findViewById(R.id.healthList)
        status = findViewById(R.id.settingsStatusText)
        btnCheck = findViewById(R.id.btnHealthCheck)

        loadHealth()
        refreshList()

        btnCheck.setOnClickListener { runHealthCheck() }
    }

    private fun loadHealth() {
        items.clear()
        try {
            val obj = JSONObject(Prefs.getChannelHealth(this))
            val keys = obj.keys()
            while (keys.hasNext()) {
                val url = keys.next()
                val o = obj.getJSONObject(url)
                val h = HealthItem()
                h.name = o.optString("name", url)
                h.url = url
                h.ok = o.optBoolean("ok", false)
                h.result = o.optString("result", "")
                items.add(h)
            }
        } catch (_: Exception) {}
    }

    private fun refreshList() {
        val display = mutableListOf<String>()
        for (h in items) {
            display.add("${if (h.ok) "✅  " else "❌  "}${h.name}  ·  ${h.result}")
        }
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, display)
        listView.adapter = adapter
        val okCount = items.count { it.ok }
        status.text = "Checked: ${items.size}  ·  OK: $okCount  ·  Failed: ${items.size - okCount}"
    }

    private fun runHealthCheck() {
        btnCheck.isEnabled = false
        btnCheck.text = "Checking..."
        status.text = "Running health check..."

        lifecycleScope.launch {
            val channels = withContext(Dispatchers.IO) { PlaylistStore.loadChannels(this@ChannelHealthActivity) }
            val results = mutableListOf<HealthItem>()
            for (c in channels) {
                val ok = withContext(Dispatchers.IO) { testUrl(c.url) }
                results.add(HealthItem(name = c.name, url = c.url, ok = ok, result = if (ok) "OK" else "Failed"))
                items.clear()
                items.addAll(results)
                refreshList()
            }
            saveHealth(results.toList())
            btnCheck.isEnabled = true
            btnCheck.text = "Run Health Check"
            refreshList()
            Toast.makeText(this@ChannelHealthActivity, "Health check complete", Toast.LENGTH_SHORT).show()
        }
    }

    private fun testUrl(url: String): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            val u = URL(url)
            conn = u.openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", "LiveTV/1.0 HealthCheck")
            conn.requestMethod = "HEAD"
            val code = conn.responseCode
            code in 200 until 400
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    private fun saveHealth(results: List<HealthItem>) {
        try {
            val obj = JSONObject()
            for (h in results) {
                val o = JSONObject()
                o.put("name", h.name)
                o.put("ok", h.ok)
                o.put("result", h.result)
                obj.put(h.url, o)
            }
            Prefs.setChannelHealth(this, obj.toString())
        } catch (_: Exception) {}
    }
}
