package com.livetv.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import com.livetv.app.data.Favorites
import com.livetv.app.data.HiddenChannels
import com.livetv.app.data.PlaylistStore
import com.livetv.app.data.Prefs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.HashSet

class AppSettingsActivity : Activity() {
    private var status: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.settings_app)
        status = findViewById(R.id.settingsStatusText)

        findViewById<View>(R.id.btnDeviceMode).setOnClickListener {
            val intent = Intent(this, ModeSelectActivity::class.java)
            intent.putExtra("force", true)
            startActivity(intent)
        }
        findViewById<View>(R.id.btnBackup).setOnClickListener { exportBackup() }
        findViewById<View>(R.id.btnRestore).setOnClickListener { importBackupDialog() }
        findViewById<View>(R.id.btnClearFav).setOnClickListener {
            Favorites.clear(this)
            setStatus("Favorites cleared.")
        }
        findViewById<View>(R.id.btnUnhideAll).setOnClickListener {
            HiddenChannels.clear(this)
            setStatus("All hidden channels are visible again.")
        }
        findViewById<View>(R.id.btnSampleApp).setOnClickListener { loadSample() }
    }

    private fun exportBackup() {
        try {
            val prefs = JSONObject()
            prefs.put("m3uUrl", Prefs.getM3uUrl(this))
            prefs.put("epgUrl", Prefs.getEpgUrl(this))
            prefs.put("userAgent", Prefs.getUserAgent(this))
            prefs.put("deviceMode", Prefs.getDeviceMode(this))
            prefs.put("engine", Prefs.getPlaybackEngine(this))
            prefs.put("container", Prefs.getContainerPref(this))
            prefs.put("buffer", Prefs.getBufferSize(this))
            prefs.put("tunneling", Prefs.isTunnelingEnabled(this))
            prefs.put("quality", Prefs.getVideoQuality(this))
            prefs.put("aspect", Prefs.getAspectRatio(this))
            prefs.put("rotation", Prefs.getRotationMode(this))
            prefs.put("audioOnly", Prefs.getAudioOnlyDefault(this))
            val favorites = JSONArray()
            for (key in Favorites.get(this)) favorites.put(key)
            val sources = JSONArray()
            val stored = PlaylistStore.getSources(this)
            for (source in stored) {
                val item = JSONObject()
                item.put("name", source.name)
                item.put("url", source.url)
                item.put("epgUrl", source.epgUrl)
                sources.put(item)
            }
            val root = JSONObject()
            root.put("app", "LiveTV")
            root.put("backupVersion", 1)
            root.put("exportedAt", System.currentTimeMillis())
            root.put("prefs", prefs)
            root.put("favorites", favorites)
            root.put("sources", sources)
            val json = root.toString()
            val dir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
            if (dir != null) {
                if (!dir.exists()) dir.mkdirs()
                val out = File(dir, "LiveTV-backup.json")
                FileOutputStream(out).use { stream ->
                    stream.write(json.toByteArray(StandardCharsets.UTF_8))
                }
            }
            copyToClipboard(json)
            setStatus("Backup copied to clipboard.")
        } catch (error: Exception) {
            Toast.makeText(this, "Backup failed: " + error.message, Toast.LENGTH_LONG).show()
        }
    }

    private fun copyToClipboard(json: String) {
        val clipboard =
            getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("LiveTV backup", json))
        }
    }

    private fun importBackupDialog() {
        val input = EditText(this)
        input.hint = "Paste LiveTV backup JSON"
        input.minLines = 4
        input.gravity = Gravity.TOP or Gravity.START
        AlertDialog.Builder(this)
            .setTitle("Restore backup")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Restore") { _, _ -> applyBackup(input.text.toString()) }
            .show()
    }

    private fun applyBackup(json: String) {
        try {
            val root = JSONObject(json)
            if ("LiveTV" != root.optString("app")) {
                throw IllegalArgumentException("Not a LiveTV backup")
            }
            val prefs = root.optJSONObject("prefs")
            if (prefs != null) {
                Prefs.setUrls(this, prefs.optString("m3uUrl", ""), prefs.optString("epgUrl", ""))
                Prefs.setUserAgent(this, prefs.optString("userAgent", ""))
                if (prefs.has("deviceMode")) {
                    Prefs.setDeviceMode(this, prefs.optString("deviceMode", "phone"))
                }
                Prefs.setPlaybackEngine(this, prefs.optString("engine", "auto"))
                Prefs.setContainerPref(this, prefs.optString("container", "auto"))
                Prefs.setBufferSize(this, prefs.optString("buffer", "normal"))
                if (prefs.has("tunneling")) {
                    Prefs.setTunnelingEnabled(this, prefs.optBoolean("tunneling", false))
                }
                Prefs.setVideoQuality(this, prefs.optString("quality", "auto"))
                Prefs.setAspectRatio(this, prefs.optString("aspect", "fit"))
                Prefs.setRotationMode(this, prefs.optString("rotation", "auto"))
                if (prefs.has("audioOnly")) {
                    Prefs.setAudioOnlyDefault(this, prefs.optBoolean("audioOnly", false))
                }
            }
            val favorites = root.optJSONArray("favorites")
            if (favorites != null) {
                val keys = HashSet<String>()
                for (i in 0 until favorites.length()) keys.add(favorites.optString(i))
                Favorites.replaceAll(this, keys)
            }
            val sources = root.optJSONArray("sources")
            if (sources != null) {
                for (i in 0 until sources.length()) {
                    val item = sources.optJSONObject(i) ?: continue
                    val url = item.optString("url", "")
                    if (url.isEmpty()) continue
                    try {
                        PlaylistStore.addOrUpdateSource(
                            this,
                            item.optString("name", "Playlist"), url, item.optString("epgUrl", "")
                        )
                    } catch (ignored: Exception) {
                    }
                }
            }
            Toast.makeText(this, "Backup restored. Settings refresh avuthundi.", Toast.LENGTH_LONG).show()
            recreate()
        } catch (error: Exception) {
            Toast.makeText(this, "Restore failed: " + error.message, Toast.LENGTH_LONG).show()
        }
    }

    private fun loadSample() {
        setStatus("Loading sample playlist...")
        Thread {
            try {
                val count = PlaylistStore.loadSampleToFile(this@AppSettingsActivity)
                val msg = "Sample playlist loaded: $count test channels."
                Handler(Looper.getMainLooper()).post {
                    if (!isFinishing) setStatus(msg)
                }
            } catch (e: Exception) {
                val msg = "Sample failed: " + e.message
                Handler(Looper.getMainLooper()).post {
                    if (!isFinishing) setStatus(msg)
                }
            }
        }.start()
    }

    private fun setStatus(text: String) {
        status?.text = text
    }
}
