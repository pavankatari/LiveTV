package com.livetv.app

import android.app.Activity
import android.app.UiModeManager
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.widget.Button
import com.livetv.app.data.Prefs
import com.livetv.app.util.CrashLogger

class ModeSelectActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLogger.install(this)

        val force = intent?.getBooleanExtra("force", false) == true
        if (!force && Prefs.getDeviceMode(this).isNotEmpty()) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }

        setContentView(R.layout.activity_mode_select)

        val btnPhone = findViewById<Button>(R.id.btnPhoneMode)
        val btnTv = findViewById<Button>(R.id.btnTvMode)
        btnPhone.setOnClickListener { chooseMode("phone") }
        btnTv.setOnClickListener { chooseMode("tv") }

        val uiMode = getSystemService(UI_MODE_SERVICE) as UiModeManager
        val isTv = uiMode.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
        val toFocus = if (isTv) btnTv else btnPhone
        toFocus.post { toFocus.requestFocus() }
    }

    private fun chooseMode(mode: String) {
        Prefs.setDeviceMode(this, mode)
        val intent = Intent(this, MainActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
        finish()
    }
}
