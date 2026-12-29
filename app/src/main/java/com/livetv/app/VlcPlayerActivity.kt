package com.livetv.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.livetv.app.data.ChannelFilter
import com.livetv.app.data.EpgStore
import com.livetv.app.data.Favorites
import com.livetv.app.data.PlaylistStore
import com.livetv.app.data.Prefs
import com.livetv.app.model.Channel
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class VlcPlayerActivity : Activity() {

    private var vlcVideoLayout: VLCVideoLayout? = null
    private lateinit var bufferingProgress: ProgressBar
    private lateinit var errorLayout: View
    private lateinit var errorText: TextView
    private lateinit var pausedText: TextView
    private lateinit var topInfo: LinearLayout
    private lateinit var bottomInfo: LinearLayout
    private lateinit var channelNameText: TextView
    private lateinit var channelMetaText: TextView
    private lateinit var nowNextText: TextView
    private lateinit var btnPlayPause: Button
    private lateinit var btnExternalPlayer: Button

    private var libVlc: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val hideOverlayRunnable = Runnable { hideOverlayIfPlaying() }

    private val playlist = mutableListOf<Channel>()
    private var index = -1
    private var mode = ChannelFilter.MODE_ALL
    private var category = ""
    private var query = ""
    private var sourceId = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_vlc_player)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)

        vlcVideoLayout = findViewById(R.id.vlcVideoLayout)
        bufferingProgress = findViewById(R.id.bufferingProgress)
        errorLayout = findViewById(R.id.errorLayout)
        errorText = findViewById(R.id.errorText)
        pausedText = findViewById(R.id.pausedText)
        topInfo = findViewById(R.id.topInfo)
        bottomInfo = findViewById(R.id.bottomInfo)
        channelNameText = findViewById(R.id.channelNameText)
        channelMetaText = findViewById(R.id.channelMetaText)
        nowNextText = findViewById(R.id.nowNextText)
        btnPlayPause = findViewById(R.id.btnPlayPause)
        btnExternalPlayer = findViewById(R.id.btnExternalPlayer)

        val btnPrevChannel = findViewById<Button>(R.id.btnPrevChannel)
        val btnNextChannel = findViewById<Button>(R.id.btnNextChannel)
        btnPrevChannel.setOnClickListener { previousChannel() }
        btnNextChannel.setOnClickListener { nextChannel() }
        btnPlayPause.setOnClickListener { togglePlayPause() }
        btnExternalPlayer.setOnClickListener { openExternalPlayer() }

        val touchLayer = findViewById<View>(R.id.touchLayer)
        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                toggleOverlayVisibility()
                return true
            }
            override fun onDoubleTap(e: MotionEvent): Boolean {
                val x = e.x
                val width = touchLayer.width
                if (width > 0 && x < width / 3f) {
                    seekBy(-10000L)
                } else if (width > 0 && x > 2f * width / 3f) {
                    seekBy(10000L)
                } else {
                    togglePlayPause()
                }
                return true
            }
        })
        touchLayer.setOnTouchListener { v, event -> detector.onTouchEvent(event) }

        mode = intent.getStringExtra(PlayerActivity.EXTRA_MODE) ?: ChannelFilter.MODE_ALL
        category = intent.getStringExtra(PlayerActivity.EXTRA_CATEGORY) ?: ""
        query = intent.getStringExtra(PlayerActivity.EXTRA_QUERY) ?: ""
        sourceId = intent.getStringExtra(PlayerActivity.EXTRA_SOURCE_ID) ?: ""
        index = intent.getIntExtra(PlayerActivity.EXTRA_INDEX, -1)

        initVlc()
        bufferingProgress.visibility = View.VISIBLE
        Thread {
            val all = PlaylistStore.loadChannels(this)
            val favorites = Favorites.get(this)
            val sourceFiltered = mutableListOf<Channel>()
            for (channel in all) {
                if (sourceId.isEmpty() || sourceId == channel.sourceId) sourceFiltered.add(channel)
            }
            val filtered = ChannelFilter.filter(sourceFiltered, mode, category, query, favorites)
            handler.post {
                if (!isFinishing) {
                    playlist.clear()
                    playlist.addAll(filtered)
                    if (playlist.isEmpty()) {
                        bufferingProgress.visibility = View.GONE
                        showError("No channels found in this playlist.")
                    } else {
                        if (index < 0 || index >= playlist.size) index = 0
                        loadCurrentChannel()
                    }
                }
            }
        }.start()
    }

    private fun initVlc() {
        if (mediaPlayer != null) return
        try {
            val options = arrayListOf("--network-caching=1500", "--http-reconnect", "--no-video-title-show")
            libVlc = LibVLC(this, options)
            mediaPlayer = MediaPlayer(libVlc)
            mediaPlayer?.setEventListener { event ->
                handler.post {
                    if (!isFinishing) when (event.type) {
                        MediaPlayer.Event.Playing -> {
                            bufferingProgress.visibility = View.GONE
                            errorLayout.visibility = View.GONE
                            pausedText.visibility = View.GONE
                            syncPlayButton()
                        }
                        MediaPlayer.Event.Paused -> {
                            pausedText.visibility = View.VISIBLE
                            syncPlayButton()
                        }
                        MediaPlayer.Event.Buffering -> {
                            bufferingProgress.visibility = if (event.buffering < 100f) View.VISIBLE else View.GONE
                        }
                        MediaPlayer.Event.EncounteredError -> {
                            bufferingProgress.visibility = View.GONE
                            showError("VLC could not play this channel either.\nPlease share a screenshot of this message.")
                            syncPlayButton()
                        }
                    }
                }
            }
            val videoLayout = vlcVideoLayout
            val player = mediaPlayer
            if (videoLayout != null && player != null) player.attachViews(videoLayout, null, false, false)
        } catch (t: Throwable) {
            try { mediaPlayer?.release() } catch (_: Throwable) {}
            try { libVlc?.release() } catch (_: Throwable) {}
            mediaPlayer = null
            libVlc = null
            showError("VLC engine failed to start: ${t.message}")
        }
    }

    private fun loadCurrentChannel() {
        if (mediaPlayer == null || libVlc == null || playlist.isEmpty() || index < 0 || index >= playlist.size) return
        val channel = playlist[index]
        Prefs.setLastChannel(this, channel.url, channel.name, channel.sourceId)
        val url = channel.url ?: ""
        val userAgent: String = if (channel.userAgent.isNotEmpty()) channel.userAgent else {
            val settingsUa = Prefs.getUserAgent(this)
            if (settingsUa.isEmpty()) defaultUserAgent else settingsUa
        }
        try {
            val media = Media(libVlc, Uri.parse(url))
            media.addOption(":http-user-agent=$userAgent")
            if (channel.referer.isNotEmpty()) media.addOption(":http-referrer=${channel.referer.trim()}")
            if (url.lowercase(Locale.US).startsWith("rtmp://")) media.addOption(":rtmp-live=1")
            mediaPlayer?.stop()
            mediaPlayer?.setMedia(media)
            media.release()
            mediaPlayer?.play()
        } catch (e: Throwable) {
            showError("VLC could not play this channel.\n${e.message}")
            return
        }
        errorLayout.visibility = View.GONE
        pausedText.visibility = View.GONE
        bufferingProgress.visibility = View.VISIBLE
        updateOverlayTexts(channel)
        showOverlay()
        scheduleHideOverlay()
        syncPlayButton()
    }

    private fun updateOverlayTexts(channel: Channel) {
        channelNameText.text = channel.name
        val meta = "${index + 1} / ${playlist.size}  •  VLC Player" + (if (channel.group.isNotEmpty()) "  •  ${channel.group}" else "")
        channelMetaText.text = meta
        val nowNext = EpgStore.getInstance().getNowNext(channel)
        nowNextText.text = if (nowNext != null) "${nowNext.nowText}\n${nowNext.nextText}" else ""
    }

    private fun showError(message: String) {
        errorText.text = message
        errorLayout.visibility = View.VISIBLE
        btnExternalPlayer.visibility = if (playlist.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun openExternalPlayer() {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size) return
        val channel = playlist[index]
        try {
            val intent = Intent(Intent.ACTION_VIEW)
            intent.setDataAndType(Uri.parse(channel.url), "video/*")
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(Intent.createChooser(intent, "Open with player"))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "No external player found. Install VLC or MX Player.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Could not open external player: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun nextChannel() {
        if (playlist.isEmpty()) return
        index = (index + 1) % playlist.size
        loadCurrentChannel()
    }

    private fun previousChannel() {
        if (playlist.isEmpty()) return
        index = (index - 1 + playlist.size) % playlist.size
        loadCurrentChannel()
    }

    private fun seekBy(deltaMs: Long) {
        mediaPlayer?.let {
            try {
                val target = Math.max(0L, it.time + deltaMs)
                it.time = target
            } catch (_: Exception) {}
        }
        showOverlay()
        scheduleHideOverlay()
    }

    private fun togglePlayPause() {
        val player = mediaPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
        syncPlayButton()
    }

    private fun syncPlayButton() {
        btnPlayPause.text = if (mediaPlayer?.isPlaying == true) "Pause" else "Play"
    }

    private fun toggleOverlayVisibility() {
        if (topInfo.visibility == View.VISIBLE) hideOverlay() else {
            showOverlay()
            scheduleHideOverlay()
        }
    }

    private fun showOverlay() {
        topInfo.visibility = View.VISIBLE
        bottomInfo.visibility = View.VISIBLE
    }

    private fun hideOverlay() {
        topInfo.visibility = View.GONE
        bottomInfo.visibility = View.GONE
    }

    private fun hideOverlayIfPlaying() {
        if (mediaPlayer?.isPlaying == true) hideOverlay()
    }

    private fun scheduleHideOverlay() {
        handler.removeCallbacks(hideOverlayRunnable)
        handler.postDelayed(hideOverlayRunnable, 5000L)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_DPAD_UP -> {
                nextChannel()
                true
            }
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_DPAD_DOWN -> {
                previousChannel()
                true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                seekBy(-10000L)
                true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                seekBy(10000L)
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                togglePlayPause()
                true
            }
            KeyEvent.KEYCODE_MENU -> {
                toggleOverlayVisibility()
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    override fun onStart() {
        super.onStart()
        if (!playlist.isEmpty() && mediaPlayer != null) loadCurrentChannel()
    }

    override fun onStop() {
        mediaPlayer?.stop()
        super.onStop()
    }

    override fun onDestroy() {
        handler.removeCallbacks(hideOverlayRunnable)
        mediaPlayer?.stop()
        mediaPlayer?.detachViews()
        mediaPlayer?.release()
        mediaPlayer = null
        libVlc?.release()
        libVlc = null
        super.onDestroy()
    }

    private val defaultUserAgent: String
        get() = "OTT Navigator/1.7.6.1 (Linux;Android ${Build.VERSION.SDK_INT}; ${Prefs.getInstallationId(this)}) ExoPlayerLib/2.15.1"
}
