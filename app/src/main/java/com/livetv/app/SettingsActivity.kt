package com.livetv.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView
import com.livetv.app.util.CrashLogger

class SettingsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val appVersionText = findViewById<TextView>(R.id.appVersionText)
        appVersionText.text = "Build ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

        val categoryList = findViewById<ListView>(R.id.settingsCategoryList)
        val categories = arrayOf(
            "Playlists",
            "Playback",
            "Video",
            "Audio",
            "Appearance",
            "Auto Quality",
            "Custom Groups",
            "Parental Control",
            "Kids Mode",
            "Channel Health",
            "Updates",
            "Crash Logs",
            "App & Data"
        )
        val targets = arrayOf<Class<*>>(
            PlaylistsSettingsActivity::class.java,
            PlaybackSettingsActivity::class.java,
            VideoSettingsActivity::class.java,
            AudioSettingsActivity::class.java,
            ThemeSettingsActivity::class.java,
            AutoQualityActivity::class.java,
            CustomGroupsActivity::class.java,
            ParentalControlActivity::class.java,
            KidsModeActivity::class.java,
            ChannelHealthActivity::class.java,
            UpdatesSettingsActivity::class.java,
            CrashLogsSettingsActivity::class.java,
            AppSettingsActivity::class.java
        )
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, categories)
        categoryList.adapter = adapter
        categoryList.setOnItemClickListener { _, _, position, _ ->
            if (position in targets.indices) {
                startActivity(Intent(this@SettingsActivity, targets[position]))
            }
        }
        categoryList.post { categoryList.requestFocus() }

        CrashLogger.install(this)
    }
}
