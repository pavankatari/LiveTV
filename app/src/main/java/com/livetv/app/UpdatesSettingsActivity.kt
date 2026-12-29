package com.livetv.app

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.TextView
import com.livetv.app.data.Prefs
import com.livetv.app.util.UpdateChecker

class UpdatesSettingsActivity : Activity() {
    private lateinit var btnCheck: Button
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.settings_updates)
        btnCheck = findViewById(R.id.btnCheckUpdate)
        status = findViewById(R.id.settingsStatusText)

        val info = StringBuilder()
        info.append("Version ").append(BuildConfig.VERSION_NAME).append(" (").append(BuildConfig.VERSION_CODE).append(")\n")
        info.append("Updates are also checked automatically on app startup.")
        val infoText = findViewById<TextView>(R.id.updatesInfo)
        infoText?.text = info.toString()

        btnCheck.setOnClickListener { checkForUpdateNow() }
    }

    private fun checkForUpdateNow() {
        setStatus("Update check avuthundi…")
        Thread {
            try {
                val release = UpdateChecker.fetchLatestBlocking()
                runOnUiThread {
                    if (isFinishing) return@runOnUiThread
                    if (release != null && UpdateChecker.isNewerVersion(release.versionName)) {
                        UpdateChecker.showUpdateDialog(this, release)
                    } else {
                        setStatus("Mee app latest version (${BuildConfig.VERSION_NAME}) lo undi.")
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    if (!isFinishing) {
                        setStatus("Update check failed: ${error.message}")
                    }
                }
            }
        }.start()
    }

    private fun setStatus(text: String) {
        status.text = text
    }
}
