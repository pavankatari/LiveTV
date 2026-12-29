package com.livetv.app

import androidx.activity.ComponentActivity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import com.livetv.app.data.EpgStore
import com.livetv.app.data.PlaylistStore
import com.livetv.app.data.Prefs
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlaylistsSettingsActivity : ComponentActivity() {
    private lateinit var m3uUrlInput: EditText
    private lateinit var epgUrlInput: EditText
    private lateinit var uaInput: EditText
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.settings_playlists)
        m3uUrlInput = findViewById(R.id.m3uUrlInput)
        epgUrlInput = findViewById(R.id.epgUrlInput)
        uaInput = findViewById(R.id.uaInput)
        status = findViewById(R.id.settingsStatusText)

        m3uUrlInput.setText(Prefs.getM3uUrl(this))
        epgUrlInput.setText(Prefs.getEpgUrl(this))
        uaInput.setText(Prefs.getUserAgent(this))

        findViewById<Button>(R.id.btnSave).setOnClickListener { saveAndLoad() }
        findViewById<Button>(R.id.btnEpg).setOnClickListener { loadEpg() }
        findViewById<Button>(R.id.btnSample).setOnClickListener { loadSample() }
        findViewById<Button>(R.id.btnManagePlaylists).setOnClickListener {
            startActivity(Intent(this, PlaylistsActivity::class.java))
        }
    }

    private fun saveAndLoad() {
        val m3u = m3uUrlInput.text.toString().trim()
        val epg = epgUrlInput.text.toString().trim()
        val ua = uaInput.text.toString().trim()
        Prefs.setUserAgent(this, ua)
        if (m3u.isNotEmpty()) {
            PlaylistStore.addOrUpdateSource(this, null, m3u, epg)
        } else {
            Prefs.setUrls(this, "", epg)
        }
        if (epg != Prefs.getEpgUrl(this)) {
            EpgStore.getInstance().reset()
        }
        setStatus("Saved. Playlist loaded on next home screen visit.")
    }

    private fun loadEpg() {
        val url = epgUrlInput.text.toString().trim()
        if (url.isEmpty()) {
            setStatus("Paste your EPG (XMLTV) URL first.")
            return
        }
        EpgStore.getInstance().reset()
        setStatus("Loading EPG guide...")
        EpgStore.getInstance().ensureLoaded(this) {
            if (!isFinishing()) {
                setStatus("EPG loaded for ${EpgStore.getInstance().channelCount()} channels.")
            }
        }
    }

    private fun loadSample() {
        setStatus("Loading sample playlist...")
        lifecycleScope.launch {
            try {
                val count = withContext(Dispatchers.IO) { PlaylistStore.loadSampleToFile(this@PlaylistsSettingsActivity) }
                if (!isFinishing) setStatus("Sample playlist loaded: $count test channels.")
            } catch (e: Exception) {
                if (!isFinishing) setStatus("Sample failed: ${e.message}")
            }
        }
    }

    private fun setStatus(text: String) {
        status.text = text
    }
}
