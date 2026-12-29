package com.livetv.app

import android.app.Activity
import android.app.AlertDialog
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import com.livetv.app.data.Prefs
import com.livetv.app.data.PlaylistStore
import org.json.JSONArray

class ParentalControlActivity : Activity() {
    private lateinit var pinInput: EditText
    private lateinit var channelList: ListView
    private lateinit var status: TextView
    private val allChannelNames = mutableListOf<String>()
    private val lockedChannels = mutableListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.settings_parental)
        pinInput = findViewById(R.id.parentalPinInput)
        channelList = findViewById(R.id.parentalChannelList)
        status = findViewById(R.id.settingsStatusText)

        val pin = Prefs.getParentalPin(this)
        pinInput.setText(pin)
        pinInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable) {
                Prefs.setParentalPin(this@ParentalControlActivity, s.toString())
            }
        })

        loadLocked()
        refreshList()

        findViewById<Button>(R.id.btnSetPin).setOnClickListener {
            val p = pinInput.text.toString().trim()
            if (p.length < 4) {
                Toast.makeText(this, "PIN must be 4+ digits", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            Prefs.setParentalPin(this, p)
            Toast.makeText(this, "Parental PIN set", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadLocked() {
        lockedChannels.clear()
        try {
            val arr = JSONArray(Prefs.getParentalLocked(this))
            for (i in 0 until arr.length()) lockedChannels.add(arr.optString(i))
        } catch (_: Exception) {}
        allChannelNames.clear()
        PlaylistStore.loadChannels(this).forEach { allChannelNames.add(it.name) }
    }

    private fun refreshList() {
        val display = allChannelNames.map { if (lockedChannels.contains(it)) "🔒  $it" else "🔓  $it" }
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, display)
        channelList.adapter = adapter
        channelList.setOnItemClickListener { _, _, position, _ ->
            if (position !in allChannelNames.indices) return@setOnItemClickListener
            val name = allChannelNames[position]
            if (lockedChannels.contains(name)) lockedChannels.remove(name)
            else lockedChannels.add(name)
            saveLocked()
            refreshList()
        }
    }

    private fun saveLocked() {
        try {
            val arr = JSONArray()
            for (c in lockedChannels) arr.put(c)
            Prefs.setParentalLocked(this, arr.toString())
        } catch (_: Exception) {}
        status.text = "Locked: ${lockedChannels.size} channels"
    }
}
