package com.livetv.app

import androidx.activity.ComponentActivity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import com.livetv.app.data.ChannelFilter
import com.livetv.app.data.EpgStore
import com.livetv.app.data.PlaylistStore
import com.livetv.app.data.Prefs
import com.livetv.app.model.Channel
import com.livetv.app.ui.GuideAdapter
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GuideActivity : ComponentActivity() {
    private lateinit var guideList: ListView
    private lateinit var guideStatusText: TextView

    private val allChannels = mutableListOf<Channel>()
    private lateinit var adapter: GuideAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_guide)

        guideList = findViewById(R.id.guideList)
        guideStatusText = findViewById(R.id.guideStatusText)
        adapter = GuideAdapter(this, allChannels)
        adapter.setOnChannelClickListener(object : GuideAdapter.OnChannelClickListener {
            override fun onChannelClick(channel: Channel, position: Int) {
                launchPlayer(position)
            }
        })
        guideList.adapter = adapter

        guideList.setOnItemClickListener { _, _, position, _ ->
            if (position in allChannels.indices) {
                val intent = Intent(this, PlayerActivity::class.java)
                intent.putExtra(PlayerActivity.EXTRA_MODE, ChannelFilter.MODE_ALL)
                intent.putExtra(PlayerActivity.EXTRA_INDEX, position)
                startActivity(intent)
            }
        }

        guideStatusText.text = "Loading channels..."
        lifecycleScope.launch {
            val channels = withContext(Dispatchers.IO) { PlaylistStore.loadChannels(this@GuideActivity) }
            if (isFinishing) return@launch
            allChannels.clear()
            allChannels.addAll(channels)
            adapter.notifyDataSetChanged()
            loadEpg()
        }
    }

    private fun launchPlayer(position: Int) {
        if (position !in allChannels.indices) return
        val intent = Intent(this, PlayerActivity::class.java)
        intent.putExtra(PlayerActivity.EXTRA_MODE, ChannelFilter.MODE_ALL)
        intent.putExtra(PlayerActivity.EXTRA_INDEX, position)
        startActivity(intent)
    }

    private fun loadEpg() {
        val epgUrl = Prefs.getEpgUrl(this)
        if (epgUrl.isEmpty()) {
            guideStatusText.text = "Showing ${allChannels.size} channels. Add an EPG (XMLTV) URL in Settings to see programme guide."
            return
        }
        if (EpgStore.getInstance().isLoaded()) {
            adapter.notifyDataSetChanged()
            guideStatusText.text = "Guide loaded for ${EpgStore.getInstance().channelCount()} channels. Tap a channel to watch."
            return
        }
        guideStatusText.text = "Loading TV guide..."
        EpgStore.getInstance().ensureLoaded(this) {
            if (isFinishing) return@ensureLoaded
            adapter.notifyDataSetChanged()
            if (EpgStore.getInstance().isLoaded()) {
                guideStatusText.text = "Guide loaded for ${EpgStore.getInstance().channelCount()} channels. Tap a channel to watch."
            } else {
                guideStatusText.text = "Guide could not be loaded. Check the EPG URL in Settings."
            }
        }
    }
}
