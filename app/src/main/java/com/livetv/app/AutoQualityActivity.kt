package com.livetv.app

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.widget.Switch
import android.widget.TextView
import com.livetv.app.data.Prefs

class AutoQualityActivity : Activity() {
    private lateinit var qualitySwitch: Switch
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.settings_auto_quality)
        qualitySwitch = findViewById(R.id.autoQualitySwitch)
        status = findViewById(R.id.settingsStatusText)

        qualitySwitch.isChecked = Prefs.getAutoQuality(this)
        qualitySwitch.setOnCheckedChangeListener { _, checked ->
            Prefs.setAutoQuality(this, checked)
            status.text = "Auto Quality: ${if (checked) "On" else "Off"}. Adjusts video quality based on network speed."
        }

        status.text = "Auto Quality: ${if (Prefs.getAutoQuality(this)) "On" else "Off"}"
    }
}
