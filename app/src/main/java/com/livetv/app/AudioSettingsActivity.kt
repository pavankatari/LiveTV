package com.livetv.app

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import com.livetv.app.data.Prefs

class AudioSettingsActivity : Activity() {
    private lateinit var btnAudioOnly: Button
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.settings_audio)
        btnAudioOnly = findViewById(R.id.btnAudioOnly)
        status = findViewById(R.id.settingsStatusText)
        updateButton()

        btnAudioOnly.setOnClickListener {
            val next = !Prefs.getAudioOnlyDefault(this)
            Prefs.setAudioOnlyDefault(this, next)
            updateButton()
            setStatus("Default audio-only: ${if (next) "On" else "Off"}")
        }
    }

    private fun updateButton() {
        btnAudioOnly.text = "Default audio only: ${if (Prefs.getAudioOnlyDefault(this)) "On" else "Off"}"
    }

    private fun setStatus(text: String) {
        status.text = text
    }
}
