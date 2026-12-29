package com.livetv.app

import android.app.Activity
import android.app.AlertDialog
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import com.livetv.app.data.Prefs

class VideoSettingsActivity : Activity() {
    private lateinit var btnAspect: Button
    private lateinit var btnQuality: Button
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.settings_video)
        btnAspect = findViewById(R.id.btnAspect)
        btnQuality = findViewById(R.id.btnQuality)
        status = findViewById(R.id.settingsStatusText)
        updateButtons()

        btnAspect.setOnClickListener {
            val labels = arrayOf("Fit · full picture", "Fill · stretch", "Zoom · crop")
            val values = arrayOf("fit", "fill", "zoom")
            val sel = when {
                Prefs.getAspectRatio(this) == "fill" -> 1
                Prefs.getAspectRatio(this) == "zoom" -> 2
                else -> 0
            }
            AlertDialog.Builder(this).setTitle("Aspect ratio")
                .setSingleChoiceItems(labels, sel) { dialog, w ->
                    Prefs.setAspectRatio(this, values[w])
                    updateButtons()
                    setStatus("Aspect ratio: ${aspectLabel(values[w])}")
                    dialog.dismiss()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        btnQuality.setOnClickListener {
            val labels = arrayOf("Auto · best", "2160p · 4K", "1080p · Full HD", "720p · HD", "480p · SD", "360p · Data saver")
            val values = arrayOf("auto", "2160", "1080", "720", "480", "360")
            val cur = Prefs.getVideoQuality(this)
            var sel = 0
            sel = when {
                cur == "2160" -> 1
                cur == "1080" -> 2
                cur == "720" -> 3
                cur == "480" -> 4
                cur == "360" -> 5
                else -> 0
            }
            AlertDialog.Builder(this).setTitle("Maximum video quality")
                .setSingleChoiceItems(labels, sel) { dialog, w ->
                    Prefs.setVideoQuality(this, values[w])
                    updateButtons()
                    setStatus("Video quality cap: ${qualityLabel(values[w])}")
                    dialog.dismiss()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun updateButtons() {
        btnAspect.text = "Aspect ratio: ${aspectLabel(Prefs.getAspectRatio(this))}"
        btnQuality.text = "Quality: ${qualityLabel(Prefs.getVideoQuality(this))}"
    }

    private fun aspectLabel(v: String): String = when (v) {
        "fill" -> "Fill"
        "zoom" -> "Zoom"
        else -> "Fit"
    }
    private fun qualityLabel(v: String): String = when (v) {
        "auto" -> "Auto"
        else -> "$v p"
    }

    private fun setStatus(text: String) {
        status.text = text
    }
}
