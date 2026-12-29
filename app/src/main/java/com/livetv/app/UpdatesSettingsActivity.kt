package com.livetv.app

import androidx.activity.ComponentActivity
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.TextView
import com.livetv.app.data.Prefs
import com.livetv.app.util.UpdateChecker
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class UpdatesSettingsActivity : ComponentActivity() {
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
        setStatus("Update check avuthundi\u2026")
        lifecycleScope.launch {
            var errorMessage: String? = null
            val release = try {
                withContext(Dispatchers.IO) { UpdateChecker.fetchLatestBlocking() }
            } catch (e: Exception) {
                errorMessage = e.message
                null
            }
            if (isFinishing) return@launch
            when {
                release != null && UpdateChecker.isNewerVersion(release.versionName) ->
                    UpdateChecker.showUpdateDialog(this@UpdatesSettingsActivity, release)
                errorMessage != null -> setStatus("Update check failed: $errorMessage")
                else -> setStatus("Mee app latest version (${BuildConfig.VERSION_NAME}) lo undi.")
            }
        }
    }

    private fun setStatus(text: String) {
        status.text = text
    }
}
