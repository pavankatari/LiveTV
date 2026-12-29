package com.livetv.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import com.livetv.app.BuildConfig
import com.livetv.app.data.Prefs
import com.livetv.app.util.CrashLogger
import com.livetv.app.util.PlaybackLogger

class CrashLogsSettingsActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.settings_crashlogs)
        status = findViewById(R.id.settingsStatusText)

        findViewById<Button>(R.id.btnCrashLog).setOnClickListener {
            val crash = CrashLogger.readLastCrash(this)
            setStatus(crash ?: "No crash recorded yet.")
        }
        findViewById<Button>(R.id.btnCopyCrashLog).setOnClickListener {
            val crash = CrashLogger.readLastCrash(this)
            val playback = PlaybackLogger.readLast(this)
            if ((crash?.isNullOrBlank() ?: true) && (playback?.isNullOrBlank() ?: true)) {
                Toast.makeText(this, "No logs to copy.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            if (clipboard != null) {
                val text = StringBuilder("LiveTV Build ")
                    .append(BuildConfig.VERSION_NAME).append(" (")
                    .append(BuildConfig.VERSION_CODE).append(")\n")
                if (crash != null && crash.trim().isNotEmpty()) {
                    text.append("\n--- Last crash ---\n").append(crash)
                }
                if (playback != null && playback.trim().isNotEmpty()) {
                    text.append("\n\n--- Last playback error ---\n").append(playback)
                }
                clipboard.setPrimaryClip(ClipData.newPlainText("LiveTV logs", text.toString()))
                Toast.makeText(this, "Logs copied.", Toast.LENGTH_SHORT).show()
            }
        }
        findViewById<Button>(R.id.btnClearLogs).setOnClickListener {
            CrashLogger.clearLastCrash(this)
            PlaybackLogger.clear(this)
            setStatus("Crash and playback logs cleared.")
        }
    }

    private fun setStatus(text: String) {
        status.text = text
    }
}
