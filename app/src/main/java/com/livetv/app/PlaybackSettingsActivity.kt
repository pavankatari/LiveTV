package com.livetv.app

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import com.livetv.app.data.Prefs

class PlaybackSettingsActivity : Activity() {
    private lateinit var btnEngine: Button
    private lateinit var btnFormat: Button
    private lateinit var btnBuffer: Button
    private lateinit var btnTunneling: Button
    private lateinit var btnStartup: Button
    private lateinit var btnStartupChannel: Button
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.settings_playback)
        btnEngine = findViewById(R.id.btnEngine)
        btnFormat = findViewById(R.id.btnFormat)
        btnBuffer = findViewById(R.id.btnBuffer)
        btnTunneling = findViewById(R.id.btnTunneling)
        btnStartup = findViewById(R.id.btnStartup)
        btnStartupChannel = findViewById(R.id.btnStartupChannel)
        status = findViewById(R.id.settingsStatusText)

        updateButtons()

        btnEngine.setOnClickListener { cycle(R.array.engine_values, { Prefs.getPlaybackEngine(this) }, { Prefs.setPlaybackEngine(this, it) }, btnEngine, "Engine: ") }
        btnFormat.setOnClickListener { cycle(R.array.format_values, { Prefs.getContainerPref(this) }, { Prefs.setContainerPref(this, it) }, btnFormat, "Format: ") }
        btnBuffer.setOnClickListener { cycle(R.array.buffer_values, { Prefs.getBufferSize(this) }, { Prefs.setBufferSize(this, it) }, btnBuffer, "Buffer: ") }
        btnTunneling.setOnClickListener {
            val next = !Prefs.isTunnelingEnabled(this)
            Prefs.setTunnelingEnabled(this, next)
            updateButtons()
            setStatus("Tunneling ${if (next) "On" else "Off"}")
        }
        btnStartup.setOnClickListener { cycle(R.array.startup_values, { Prefs.getStartupMode(this) }, { Prefs.setStartupMode(this, it) }, btnStartup, "On open: ") }
        btnStartupChannel.setOnClickListener {
            startActivity(Intent(this, StartupChannelPickerActivity::class.java))
        }
    }

    private fun cycle(arrayId: Int, getter: () -> String, setter: (String) -> Unit, button: Button, label: String) {
        val current = getter()
        val values = resources.getStringArray(arrayId)
        var next = values[0]
        for (i in values.indices) {
            if (values[i] == current) {
                next = values[(i + 1) % values.size]
                break
            }
        }
        setter(next)
        updateButtons()
        setStatus("${label}${nextLabel(next)}. Applies from next channel play.")
    }

    private fun updateButtons() {
        btnEngine.text = "Engine: ${engineLabel(Prefs.getPlaybackEngine(this))}"
        btnFormat.text = "Format: ${containerLabel(Prefs.getContainerPref(this))}"
        btnBuffer.text = "Buffer: ${bufferLabel(Prefs.getBufferSize(this))}"
        btnTunneling.text = "Tunneling: ${if (Prefs.isTunnelingEnabled(this)) "On" else "Off"}"
        btnStartup.text = "On open: ${startupLabel(Prefs.getStartupMode(this))}"
        val name = Prefs.getStartupChannelName(this)
        btnStartupChannel.text = "Startup channel: ${if (name.isEmpty()) "Not set" else name}"
    }

    private fun nextLabel(v: String): String = when (v) {
        "auto" -> "Auto"
        "exo" -> "ExoPlayer"
        "vlc" -> "VLC"
        "ts" -> "MPEG-TS"
        "hls" -> "HLS"
        "dash" -> "DASH"
        "normal" -> "Normal"
        "low" -> "Low (fast)"
        "high" -> "High (stable)"
        "favorites" -> "Favorites"
        "all" -> "All channels"
        "last" -> "Last channel"
        "channel" -> "Startup channel"
        else -> v
    }

    private fun engineLabel(v: String): String = when (v) {
        "exo" -> "ExoPlayer"
        "vlc" -> "VLC Engine"
        else -> "Auto"
    }
    private fun containerLabel(v: String): String = when (v) {
        "ts" -> "MPEG-TS"
        "hls" -> "HLS"
        "dash" -> "DASH"
        else -> "Auto"
    }
    private fun bufferLabel(v: String): String = when (v) {
        "low" -> "Low (fast)"
        "high" -> "High (stable)"
        else -> "Normal"
    }
    private fun startupLabel(v: String): String = when (v) {
        "all" -> "All channels"
        "last" -> "Last channel"
        "channel" -> "Startup channel"
        else -> "Favorites"
    }

    private fun setStatus(text: String) {
        status.text = text
    }
}
