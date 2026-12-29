package com.livetv.app

import androidx.activity.ComponentActivity
import android.app.AlertDialog
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Toast
import java.util.Locale
import com.livetv.app.data.ChannelFilter
import com.livetv.app.data.PlaylistStore
import com.livetv.app.data.Prefs
import com.livetv.app.model.Channel
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class StartupChannelPickerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.activity_startup_channel_picker)
        
        lifecycleScope.launch {
            val channels = withContext(Dispatchers.IO) { PlaylistStore.loadChannels(this@StartupChannelPickerActivity) }
                if (isFinishing()) return@launch
                val panel = findViewById<LinearLayout>(R.id.pickerPanel)
                val search = findViewById<EditText>(R.id.pickerSearch)
                val list = findViewById<ListView>(R.id.pickerList)
                val visible = mutableListOf<Channel>()
                val adapter = ArrayAdapter<String>(this@StartupChannelPickerActivity,
                    android.R.layout.simple_list_item_1, mutableListOf())
                list.adapter = adapter
                
                val refresh = Runnable {
                    visible.clear()
                    val names = mutableListOf<String>()
                    val query = search.text.toString().trim().toLowerCase(Locale.ROOT)
                    for (channel in channels) {
                        if (query.isEmpty() || channel.name.toLowerCase(Locale.US).contains(query)) {
                            visible.add(channel)
                            names.add(channel.name)
                        }
                    }
                    adapter.clear()
                    adapter.addAll(names)
                }
                refresh.run()
                search.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                        refresh.run()
                    }
                    override fun afterTextChanged(s: Editable?) {}
                })
                list.setOnItemClickListener { _, _, position, _ ->
                    if (position < 0 || position >= visible.size) return@setOnItemClickListener
                    val channel = visible[position]
                    Prefs.setStartupChannel(this@StartupChannelPickerActivity, channel.url, channel.name, channel.sourceId)
                    Prefs.setStartupMode(this@StartupChannelPickerActivity, "channel")
                    Toast.makeText(this@StartupChannelPickerActivity, "On app open: ${channel.name}", Toast.LENGTH_LONG).show()
                    finish()
                }
        }
    }
}
