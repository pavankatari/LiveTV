package com.livetv.app

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.livetv.app.data.Prefs
import com.livetv.app.data.ChannelFilter
import com.livetv.app.data.PlaylistStore
import org.json.JSONArray

class KidsModeActivity : Activity() {
    private lateinit var kidsSwitch: Switch
    private lateinit var groupsList: ListView
    private lateinit var status: TextView
    private val allGroups = mutableListOf<String>()
    private val allowedGroups = mutableListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.settings_kids)
        kidsSwitch = findViewById(R.id.kidsSwitch)
        groupsList = findViewById(R.id.kidsGroupsList)
        status = findViewById(R.id.settingsStatusText)

        kidsSwitch.isChecked = Prefs.getKidsMode(this)
        kidsSwitch.setOnCheckedChangeListener { _, checked ->
            Prefs.setKidsMode(this, checked)
            status.text = "Kids Mode: ${if (checked) "On" else "Off"}"
        }

        loadGroups()
        refreshList()

        groupsList.setOnItemClickListener { _, _, position, _ ->
            if (position !in allGroups.indices) return@setOnItemClickListener
            val g = allGroups[position]
            if (allowedGroups.contains(g)) allowedGroups.remove(g)
            else allowedGroups.add(g)
            saveAllowed()
            refreshList()
        }
    }

    private fun loadGroups() {
        allGroups.clear()
        ChannelFilter.categories(PlaylistStore.loadChannels(this)).forEach { allGroups.add(it) }
        try {
            val arr = JSONArray(Prefs.getKidsAllowedGroups(this))
            for (i in 0 until arr.length()) allowedGroups.add(arr.optString(i))
        } catch (_: Exception) {}
    }

    private fun refreshList() {
        val display = allGroups.map { "${if (allowedGroups.contains(it)) "✅  " else "⭕  "}$it" }
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, display)
        groupsList.adapter = adapter
        status.text = "Allowed: ${allowedGroups.size} / ${allGroups.size} groups"
    }

    private fun saveAllowed() {
        try {
            val arr = JSONArray()
            for (g in allowedGroups) arr.put(g)
            Prefs.setKidsAllowedGroups(this, arr.toString())
        } catch (_: Exception) {}
    }
}
