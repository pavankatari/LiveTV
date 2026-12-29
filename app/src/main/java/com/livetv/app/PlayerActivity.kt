package com.livetv.app

import android.app.Activity
import android.app.AlertDialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.Rational
import android.view.GestureDetector
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.livetv.app.data.ChannelFilter
import com.livetv.app.data.EpgStore
import com.livetv.app.data.Favorites
import com.livetv.app.data.PlaylistStore
import com.livetv.app.data.Prefs
import com.livetv.app.data.RecentChannels
import com.livetv.app.model.Channel
import com.livetv.app.playback.MediaSourceFactory
import com.livetv.app.playback.StreamRequestFactory
import com.livetv.app.util.LogoLoader
import com.livetv.app.util.PlaybackLogger
import org.json.JSONArray
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

class PlayerActivity : Activity() {

    companion object {
        const val EXTRA_MODE = "mode"
        const val EXTRA_CATEGORY = "category"
        const val EXTRA_QUERY = "query"
        const val EXTRA_INDEX = "index"
        const val EXTRA_SOURCE_ID = "source_id"

        private const val FALLBACK_UA_2 = "Lavf/57.83.100"
        private val PROBED_KINDS = ConcurrentHashMap<String, Int>()

        private const val KIND_HLS = 1
        private const val KIND_DASH = 2
        private const val KIND_PROGRESSIVE = 3
        private const val KIND_SS = 4

        private const val NOTIF_CHANNEL = "livetv_playback"
        private const val NOTIF_ID = 1001

        private fun allMessages(error: Throwable): String {
            val messages = StringBuilder()
            var cause: Throwable? = error
            while (cause != null) {
                val message = cause.message
                if (!message.isNullOrEmpty()) {
                    if (messages.isNotEmpty()) {
                        messages.append(" | ")
                    }
                    messages.append(message)
                }
                val className = cause.javaClass.simpleName
                if (messages.isNotEmpty()) {
                    messages.append(" [").append(className).append("]")
                }
                cause = cause.cause
            }
            return messages.toString()
        }

        private fun isDecoderError(error: PlaybackException): Boolean {
            var cause: Throwable? = error
            while (cause != null) {
                val className = cause.javaClass.simpleName
                if (className.contains("DecoderInit") || className.contains("DecoderException")) {
                    return true
                }
                val message = cause.message
                if (message != null && (message.contains("No suitable decoders")
                            || message.contains("Decoder init failed"))) {
                    return true
                }
                cause = cause.cause
            }
            return false
        }
    }

    private fun defaultUserAgent(): String {
        return "LiveTV/1.8 (Linux;Android " + Build.VERSION.SDK_INT + "; " +
                Prefs.getInstallationId(this) + ") ExoPlayerLib/2.19.1"
    }

    private fun ottStyleUserAgent(): String {
        return "OTT Navigator/1.7.6.1 (Linux;Android " + Build.VERSION.SDK_INT + "; " +
                Prefs.getInstallationId(this) + ") ExoPlayerLib/2.15.1"
    }

    private fun tiviMateStyleUserAgent(): String {
        return "TiviMate/5.0 (Linux;Android " + Build.VERSION.SDK_INT + "; " +
                Prefs.getInstallationId(this) + ") ExoPlayerLib/2.19.1"
    }

    private lateinit var playerView: PlayerView
    private lateinit var bufferingProgress: ProgressBar
    private lateinit var errorLayout: View
    private lateinit var errorText: TextView
    private lateinit var pausedText: TextView
    private lateinit var topInfo: View
    private lateinit var bottomInfo: View
    private lateinit var scrimTop: View
    private lateinit var scrimBottom: View
    private lateinit var channelNameText: TextView
    private lateinit var channelLogo: ImageView
    private lateinit var channelMetaText: TextView
    private lateinit var playbackStatusText: TextView
    private lateinit var nowNextText: TextView
    private lateinit var btnPlayPause: Button
    private lateinit var btnFavoriteChannel: Button
    private lateinit var btnPlayerOptions: Button
    private lateinit var playbackStatsText: TextView
    private lateinit var btnExternalPlayer: Button
    private lateinit var vlcLayout: VLCVideoLayout
    private var libVlc: LibVLC? = null
    private var vlcPlayer: MediaPlayer? = null
    private var useVlcEngine = false
    private var multicastLock: WifiManager.MulticastLock? = null
    private lateinit var btnVlcPlayer: Button
    private lateinit var btnOtherPlaylistCopy: Button
    private lateinit var btnQuickPip: Button
    private lateinit var btnRotateScreen: Button
    private var btnCaptureFrame: Button? = null
    private var btnShareChannel: Button? = null

    private var player: ExoPlayer? = null
    private val streamRequestFactory = StreamRequestFactory
    private var trackSelector: DefaultTrackSelector? = null
    private val handler = Handler(Looper.getMainLooper())
    private val hideOverlayRunnable = Runnable { hideOverlayIfPlaying() }
    private val loadWatchdogRunnable = Runnable { onLoadTimeout() }
    private var hasRenderedFirstFrame = false
    private val firstFrameWatchdogRunnable = Runnable { onFirstFrameTimeout() }
    private var digitBuffer = ""
    private val digitJumpRunnable = Runnable { jumpToDigitChannel() }
    private var statsVisible = false
    private var sleepDeadlineMs: Long = 0
    private var bufferingStartTime = 0L
    private val bufferingHealRunnable = Runnable { healBuffering() }
    private val sleepTimerRunnable = Runnable {
        player?.pause()
        val vlc = vlcPlayer
        if (vlc != null && vlc.isPlaying) vlc.pause()
        syncPlayButton()
        pausedText.text = "Sleep timer finished"
        pausedText.visibility = View.VISIBLE
        showOverlay()
        Toast.makeText(this, "Sleep timer finished", Toast.LENGTH_LONG).show()
        sleepDeadlineMs = 0L
    }
    private val statsRunnable: Runnable = object : Runnable {
        override fun run() {
            if (!statsVisible) return
            updatePlaybackStats()
            handler.postDelayed(this, 1000L)
        }
    }

    private val playlist = mutableListOf<Channel>()
    private var index = -1
    private var mode = ChannelFilter.MODE_ALL
    private var category = ""
    private var query = ""
    private var sourceId = ""
    private var currentFailovers = mutableListOf<String>()
    private var failoverIndex = 0
    private val zapHistory = mutableListOf<Int>()

    private var sourceAttempt = 0
    private var activeUserAgent = ""
    private var usePlainHttp = true
    private var initialKind = KIND_PROGRESSIVE
    private var activeKind = KIND_PROGRESSIVE
    private var disabledAudio = false
    private var disabledVideo = false
    private var audioOnly = false

    private var playerOptionsDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.activity_player)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_FULLSCREEN,
            WindowManager.LayoutParams.FLAG_FULLSCREEN
        )
        createNotificationChannel()

        playerView = findViewById<PlayerView>(R.id.playerView)
        bufferingProgress = findViewById<ProgressBar>(R.id.bufferingProgress)
        errorLayout = findViewById<View>(R.id.errorLayout)
        errorText = findViewById<TextView>(R.id.errorText)
        pausedText = findViewById<TextView>(R.id.pausedText)
        topInfo = findViewById<View>(R.id.topInfo)
        bottomInfo = findViewById<View>(R.id.bottomInfo)
        scrimTop = findViewById<View>(R.id.scrimTop)
        scrimBottom = findViewById<View>(R.id.scrimBottom)
        channelNameText = findViewById<TextView>(R.id.channelNameText)
        channelLogo = findViewById<ImageView>(R.id.channelLogo)
        channelMetaText = findViewById<TextView>(R.id.channelMetaText)
        playbackStatusText = findViewById<TextView>(R.id.playbackStatusText)
        playbackStatsText = findViewById<TextView>(R.id.playbackStatsText)
        nowNextText = findViewById<TextView>(R.id.nowNextText)
        btnPlayPause = findViewById<Button>(R.id.btnPlayPause)
        btnFavoriteChannel = findViewById<Button>(R.id.btnFavoriteChannel)
        btnPlayerOptions = findViewById<Button>(R.id.btnPlayerOptions)
        btnPlayerOptions.setOnClickListener { showPlayerOptions() }
        btnQuickPip = findViewById<Button>(R.id.btnQuickPip)
        btnQuickPip.setOnClickListener { enterPictureInPicture() }
        btnRotateScreen = findViewById<Button>(R.id.btnRotateScreen)
        btnRotateScreen.setOnClickListener { cycleRotationMode() }
        updateRotateButton()
        btnExternalPlayer = findViewById<Button>(R.id.btnExternalPlayer)
        btnExternalPlayer.setOnClickListener { openExternalPlayer() }
        vlcLayout = findViewById<VLCVideoLayout>(R.id.vlcLayout)
        // VLC/Exo engine toggle moved to the More options menu.
        btnVlcPlayer = findViewById<Button>(R.id.btnVlcPlayer)
        btnVlcPlayer.setOnClickListener { launchVlcPlayer() }
        btnOtherPlaylistCopy = findViewById<Button>(R.id.btnOtherPlaylistCopy)
        btnOtherPlaylistCopy.setOnClickListener { showOtherPlaylistCopies() }

        val btnPrevChannel = findViewById<Button>(R.id.btnPrevChannel)
        val btnNextChannel = findViewById<Button>(R.id.btnNextChannel)
        btnPrevChannel.setOnClickListener { previousChannel() }
        btnNextChannel.setOnClickListener { nextChannel() }
        btnPlayPause.setOnClickListener { togglePlayPause() }
        btnFavoriteChannel.setOnClickListener { toggleCurrentFavorite() }
        applyAspectRatio(Prefs.getAspectRatio(this))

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
        touchLayer.setOnTouchListener { _, event -> detector.onTouchEvent(event) }

        mode = intent.getStringExtra(EXTRA_MODE) ?: ""
        if (mode.isEmpty()) mode = ChannelFilter.MODE_ALL
        category = intent.getStringExtra(EXTRA_CATEGORY) ?: ""
        query = intent.getStringExtra(EXTRA_QUERY) ?: ""
        sourceId = intent.getStringExtra(EXTRA_SOURCE_ID) ?: ""
        index = intent.getIntExtra(EXTRA_INDEX, -1)
        val notifAction = intent.action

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
                        if (index < 0 || index >= playlist.size) {
                            index = 0
                        }
                        initPlayer()
                        loadCurrentChannel()
                        if ("ACTION_PLAY_PAUSE" == notifAction) {
                            togglePlayPause()
                        } else if ("ACTION_NEXT" == notifAction) {
                            nextChannel()
                        } else if ("ACTION_PREV" == notifAction) {
                            previousChannel()
                        }
                    }
                }
            }
        }.start()
    }

    override fun onStart() {
        super.onStart()
        if (!playlist.isEmpty() && player == null) {
            initPlayer()
            loadCurrentChannel()
        }
        if (statsVisible) handler.post(statsRunnable)
    }

    override fun onStop() {
        releasePlayer()
        releaseVlc()
        releaseMulticastLock()
        useVlcEngine = false
        super.onStop()
    }

    private val vlcEventListener: MediaPlayer.EventListener = object : MediaPlayer.EventListener {
        override fun onEvent(event: MediaPlayer.Event) {
            val type = event.type
            if (type == MediaPlayer.Event.Playing) {
                applyRotationForVideo(vlcVideoWidth(), vlcVideoHeight())
                recordCurrentChannel()
                cancelLoadWatchdog()
                playbackStatusText.text = "LIVE · PLAYING"
                bufferingProgress.visibility = View.GONE
                errorLayout.visibility = View.GONE
                pausedText.visibility = View.GONE
                syncPlayButton()
                if (!playlist.isEmpty() && index >= 0 && index < playlist.size) {
                    updateOverlayTexts(playlist[index])
                }
                            } else if (type == MediaPlayer.Event.Buffering) {
                playbackStatusText.text = if (event.buffering >= 100f) "LIVE · READY" else "BUFFERING · VLC"
                bufferingProgress.visibility = if (event.buffering >= 100f) View.GONE else View.VISIBLE
                if (event.buffering < 100f) {
                    bufferingStartTime = System.currentTimeMillis()
                    handler.removeCallbacks(bufferingHealRunnable)
                    handler.postDelayed(bufferingHealRunnable, 5000L)
                } else {
                    handler.removeCallbacks(bufferingHealRunnable)
                    bufferingStartTime = 0L
                }
            } else if (type == MediaPlayer.Event.Paused) {} else if (type == MediaPlayer.Event.Paused) {
                pausedText.visibility = View.VISIBLE
                syncPlayButton()
                showOverlay()
                handler.removeCallbacks(hideOverlayRunnable)
            } else if (type == MediaPlayer.Event.EncounteredError) {
                bufferingProgress.visibility = View.GONE
                playbackStatusText.text = "VLC ERROR"
                val message = "VLC engine also could not play this stream.\n" +
                    "The stream may need provider activation, or it is not a playable media stream."
                PlaybackLogger.write(this@PlayerActivity, message)
                showError(message)
            }
        }
    }

    private fun ensureVlc() {
        if (libVlc != null && vlcPlayer != null) {
            return
        }
        try {
            val options = arrayListOf("--network-caching=1500", "--http-reconnect")
            val lc = LibVLC(this, options)
            libVlc = lc
            val mp = MediaPlayer(lc)
            vlcPlayer = mp
            mp.attachViews(vlcLayout, null, false, false)
            mp.setEventListener(vlcEventListener)
        } catch (t: Throwable) {
            try {
                vlcPlayer?.release()
            } catch (_: Throwable) {
            }
            try {
                libVlc?.release()
            } catch (_: Throwable) {
            }
            vlcPlayer = null
            libVlc = null
        }
    }

    private fun releaseVlc() {
        val vp = vlcPlayer
        if (vp != null) {
            try {
                vp.stop()
                vp.detachViews()
            } catch (_: Exception) {
            }
            vp.release()
            vlcPlayer = null
        }
        val lc = libVlc
        if (lc != null) {
            lc.release()
            libVlc = null
        }
        vlcLayout.visibility = View.GONE
        playerView.visibility = View.VISIBLE
    }

    private fun acquireMulticastLockIfNeeded(channel: Channel) {
        val lower = channel.url.lowercase(Locale.US)
        if (!lower.startsWith("udp://") && !lower.startsWith("rtp://")) {
            return
        }
        try {
            if (multicastLock == null) {
                val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                if (wifi != null) {
                    multicastLock = wifi.createMulticastLock("LiveTV")
                    multicastLock?.setReferenceCounted(false)
                }
            }
            val lock = multicastLock
            if (lock != null && !lock.isHeld) {
                lock.acquire()
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseMulticastLock() {
        try {
            val lock = multicastLock
            if (lock != null && lock.isHeld) {
                lock.release()
            }
        } catch (_: Exception) {
        }
    }

    private fun effectiveUserAgent(channel: Channel): String {
        if (channel.userAgent.isNotEmpty()) {
            return channel.userAgent
        }
        val settingsUa = Prefs.getUserAgent(this)
        return if (settingsUa.isEmpty()) ottStyleUserAgent() else settingsUa
    }

    private fun hasExplicitUserAgent(channel: Channel): Boolean {
        return channel.userAgent.trim().isNotEmpty() ||
            Prefs.getUserAgent(this).trim().isNotEmpty()
    }

    private fun startVlcChannel(channel: Channel) {
        val drmChannel = channel.drmLicenseKey.isNotEmpty() || channel.drmType.isNotEmpty()
        if (drmChannel) {
            // VLC/FFmpeg here has no ClearKey/Widevine keys for this channel;
            // feeding it encrypted segments only shows green scrambled video.
            useVlcEngine = false
            bufferingProgress.visibility = View.GONE
            showError(
                "This channel is DRM protected (ClearKey/Widevine). " +
                    "VLC cannot decrypt it — use the ExoPlayer engine " +
                    "(More options → ExoPlayer engine)."
            )
            return
        }
        ensureVlc()
        val currentLibVlc = libVlc
        val currentVlcPlayer = vlcPlayer
        if (currentVlcPlayer == null || currentLibVlc == null) {
            showError("VLC engine is unavailable on this device.")
            return
        }
        player?.stop()
        applyAspectRatio(Prefs.getAspectRatio(this))
        playerView.visibility = View.GONE
        vlcLayout.visibility = View.VISIBLE
        errorLayout.visibility = View.GONE
        pausedText.visibility = View.GONE
        bufferingProgress.visibility = View.VISIBLE
        playbackStatusText.text = "CONNECTING · VLC"
        acquireMulticastLockIfNeeded(channel)
        try {
            val media = Media(currentLibVlc, Uri.parse(channel.url))
            media.addOption(":http-user-agent=" + effectiveUserAgent(channel))
            if (channel.referer.trim().isNotEmpty()) {
                media.addOption(":http-referrer=" + channel.referer.trim())
            }
            currentVlcPlayer.setMedia(media)
            media.release()
            currentVlcPlayer.play()
        } catch (e: Throwable) {
            showError("VLC engine failed: " + e.message)
            return
        }
        updateOverlayTexts(channel)
        channelMetaText.text = channelMetaText.text.toString() + "  •  Loading (VLC)..."
        showOverlay()
        scheduleHideOverlay()
        armLoadWatchdog()
    }

    private fun initPlayer() {
        if (player != null) {
            return
        }
        val selector = DefaultTrackSelector(this)
        trackSelector = selector
        try {
            selector.setParameters(selector.buildUponParameters().setTunnelingEnabled(false))
        } catch (_: Exception) {
        }
        applyVideoQuality(Prefs.getVideoQuality(this), false)
        val loadControlBuilder = DefaultLoadControl.Builder()
        val bufferSize = Prefs.getBufferSize(this)
        if ("low" == bufferSize) {
            loadControlBuilder.setBufferDurationsMs(1500, 8000, 1000, 1500)
        } else if ("high" == bufferSize) {
            loadControlBuilder.setBufferDurationsMs(10000, 120000, 5000, 10000)
        } else {
            loadControlBuilder.setBufferDurationsMs(2500, 50000, 1500, 2500)
        }
        val loadControl: LoadControl = loadControlBuilder.build()
        val exoPlayer = ExoPlayer.Builder(this)
            .setTrackSelector(selector)
            .setLoadControl(loadControl)
            .build()
        player = exoPlayer
        playerView.player = exoPlayer
        exoPlayer.addListener(object : Player.Listener {
            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
                applyRotationForVideo(videoWidth(), videoHeight())
                recordCurrentChannel()
                showPlaybackNotification(
                    if (playlist.isEmpty() || index < 0 || index >= playlist.size) null else playlist[index]
                )
                preloadNextChannel()
                handler.removeCallbacks(firstFrameWatchdogRunnable)
                val p = player
                if (p != null) {
                    playbackStatusText.text = if (p.isPlaying) "LIVE · PLAYING" else "VIDEO READY · PAUSED"
                }
                PlaybackLogger.append(this@PlayerActivity, "Player.Listener confirmed rendered video frame.")
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                applyRotationForVideo(videoSize.width, videoSize.height)
            }

            override fun onTracksChanged(tracks: Tracks) {
                PlaybackLogger.append(this@PlayerActivity, "Tracks: " + describeTracks(tracks))
                val p = player
                if (p != null && p.playbackState == Player.STATE_READY && !hasRenderedFirstFrame) {
                    updateReadyStatus(tracks)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val p = player ?: return
                if (p.playbackState != Player.STATE_READY) {
                    return
                }
                if (hasRenderedFirstFrame) {
                    playbackStatusText.text = if (isPlaying) "LIVE · VIDEO" else "VIDEO READY · PAUSED"
                } else {
                    updateReadyStatus(p.currentTracks)
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_BUFFERING) {
                    handler.removeCallbacks(firstFrameWatchdogRunnable)
                    hasRenderedFirstFrame = false
                    bufferingProgress.visibility = View.VISIBLE
                    playbackStatusText.text = "CONNECTING · " +
                        MediaSourceFactory.formatName(activeKind) +
                        " · " + (sourceAttempt + 1) + "/5" +
                        (player?.let { " · " + it.bufferedPercentage + "%" } ?: "")
                    if (Prefs.getAutoQuality(this@PlayerActivity)) {
                        val buffered = player?.bufferedPercentage ?: 0
                        if (buffered < 30) {
                            applyAutoQualityCap("480")
                        } else if (buffered < 60) {
                            applyAutoQualityCap("720")
                        } else {
                            applyAutoQualityCap("1080")
                        }
                    }
                } else {
                    bufferingProgress.visibility = View.GONE
                }
                if (state == Player.STATE_READY) {
                    cancelLoadWatchdog()
                    hasRenderedFirstFrame = false
                    player?.currentTracks?.let { updateReadyStatus(it) }
                    handler.removeCallbacks(firstFrameWatchdogRunnable)
                    handler.postDelayed(firstFrameWatchdogRunnable, 10000L)
                    PlaybackLogger.append(
                        this@PlayerActivity,
                        "Playback ready (this does not confirm video output). Format=" +
                            MediaSourceFactory.formatName(activeKind) +
                            "\nTracks: " + (player?.currentTracks?.let { describeTracks(it) } ?: "")
                    )
                    errorLayout.visibility = View.GONE
                    syncPlayButton()
                    if (!playlist.isEmpty() && index >= 0 && index < playlist.size) {
                        updateOverlayTexts(playlist[index])
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                handler.removeCallbacks(firstFrameWatchdogRunnable)
                bufferingProgress.visibility = View.GONE
                val channel: Channel? =
                    if (playlist.isEmpty() || index < 0 || index >= playlist.size) null else playlist[index]
                val diagnostics = "ExoPlayer attempt " + (sourceAttempt + 1) + "/5" +
                    "\nFormat: " + MediaSourceFactory.formatName(activeKind) +
                    "\nTransport: " + (if (usePlainHttp) "Media3 HTTP" else "OkHttp") +
                    "\nUser-Agent source: " + userAgentSource(channel) +
                    "\n" + describeError(error)
                PlaybackLogger.append(this@PlayerActivity, diagnostics)
                if (tryRecoverFromError(error)) {
                    playbackStatusText.text = "RETRYING · " + (sourceAttempt + 1) + "/5"
                    return
                }
                playbackStatusText.text = "STREAM ERROR"
                val drmChannel = channel != null &&
                    (channel.drmLicenseKey.isNotEmpty() || channel.drmType.isNotEmpty())
                val message = describeError(error) + if (drmChannel) {
                    "\n\nThis channel needs ExoPlayer DRM. Close OTT Navigator fully, " +
                        "wait 1-2 minutes, then tap Reload."
                } else {
                    "\n\nTap More options → VLC Engine to try the VLC decoder " +
                        "(other formats/codecs, RTMP, UDP)."
                }
                PlaybackLogger.write(this@PlayerActivity, message)
                showError(message)
            }
        })
    }

    private fun updateReadyStatus(tracks: Tracks) {
        var selectedVideo = false
        var selectedAudio = false
        var hasVideoTrack = false
        var hasSupportedVideoTrack = false
        for (group in tracks.groups) {
            if (group.type == C.TRACK_TYPE_VIDEO) {
                hasVideoTrack = true
                for (i in 0 until group.length) {
                    if (group.isTrackSupported(i)) hasSupportedVideoTrack = true
                }
            }
            if (!group.isSelected) continue
            if (group.type == C.TRACK_TYPE_VIDEO) selectedVideo = true
            if (group.type == C.TRACK_TYPE_AUDIO) selectedAudio = true
        }
        if (!selectedVideo) {
            if (selectedAudio) playbackStatusText.text = "AUDIO ONLY · NO VIDEO TRACK"
            else if (hasVideoTrack && !hasSupportedVideoTrack) playbackStatusText.text = "VIDEO TRACK UNSUPPORTED"
            else if (hasVideoTrack) playbackStatusText.text = "VIDEO TRACK NOT SELECTED"
            else playbackStatusText.text = "READY · NO TRACK"
        } else {
            val p = player
            playbackStatusText.text = if (p != null && p.isPlaying) "LIVE · PLAYING" else "VIDEO READY · PAUSED"
        }
    }

    private fun showPlayerOptions() {
        val timer = if (sleepDeadlineMs > System.currentTimeMillis()) {
            "Sleep timer · " + maxOf(
                1L,
                (sleepDeadlineMs - System.currentTimeMillis() + 59999) / 60000
            ) + " min left"
        } else {
            "Sleep timer"
        }
        val speed = String.format(
            Locale.getDefault(), "%.2g×",
            player?.playbackParameters?.speed ?: 1f
        )
        val labels = arrayOf(
            "Guide", "Audio track", "Video track", "Subtitles", "Video quality", "Aspect ratio",
            "Playback speed", if (statsVisible) "Playback stats · On" else "Playback stats · Off", timer,
            "Picture in picture", "Screen rotation", "Reload stream", "Capture frame", "Share channel",
            if (useVlcEngine) "Engine · VLC" else "Engine · ExoPlayer",
            if (audioOnly) "Audio only · On" else "Audio only · Off",
            "Other playlist copy"
        )
        val details = arrayOf(
            playlist.size.toString() + " channels", "Choose language", "Choose resolution",
            "Choose or disable", Prefs.getVideoQuality(this).uppercase(Locale.US),
            Prefs.getAspectRatio(this).uppercase(Locale.US), speed,
            "Codec and buffer details", "Power-off timer", "Mini player",
            rotationLabel(Prefs.getRotationMode(this)),
            "Reconnect current channel", "Save current frame", "Send channel link", "Switch decoder",
            "Disable video playback", "Find same channel elsewhere"
        )

        val scroll = ScrollView(this)
        scroll.setFillViewport(false)
        scroll.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, dp(490)
        )
        val rows = LinearLayout(this)
        rows.orientation = LinearLayout.VERTICAL
        rows.setPadding(dp(10), dp(4), dp(10), dp(4))
        for (start in labels.indices step 2) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            val rowParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            rowParams.bottomMargin = dp(7)
            for (column in 0 until 2) {
                if (start + column >= labels.size) break
                val option = start + column
                val tile = Button(this)
                tile.text = labels[option] + "\n" + details[option]
                tile.isAllCaps = false
                tile.gravity = Gravity.CENTER_VERTICAL or Gravity.START
                tile.setPadding(dp(14), dp(8), dp(10), dp(8))
                tile.setTextColor(getColor(R.color.focus_text))
                tile.textSize = 13f
                tile.isSingleLine = false
                tile.maxLines = 2
                tile.ellipsize = TextUtils.TruncateAt.END
                tile.setBackgroundResource(R.drawable.bg_card)
                tile.isFocusable = true
                val tileParams = LinearLayout.LayoutParams(0, dp(66), 1f)
                tileParams.setMarginEnd(dp(5))
                row.addView(tile, tileParams)
                tile.setOnClickListener {
                    playerOptionsDialog?.dismiss()
                    handlePlayerOption(option)
                }
            }
            rows.addView(row, rowParams)
        }
        scroll.addView(rows)
        playerOptionsDialog = AlertDialog.Builder(this)
            .setTitle("Player options")
            .setView(scroll)
            .setNegativeButton("Close", null)
            .create()
        playerOptionsDialog?.show()
    }

    private fun handlePlayerOption(which: Int) {
        when (which) {
            0 -> showChannelGuide()
            1 -> showTrackPicker(C.TRACK_TYPE_AUDIO, false)
            2 -> showTrackPicker(C.TRACK_TYPE_VIDEO, false)
            3 -> showTrackPicker(C.TRACK_TYPE_TEXT, true)
            4 -> showVideoQualityPicker()
            5 -> showAspectRatioPicker()
            6 -> showPlaybackSpeedPicker()
            7 -> setStatsVisible(!statsVisible)
            8 -> showSleepTimerPicker()
            9 -> enterPictureInPicture()
            10 -> cycleRotationMode()
            11 -> reloadStream()
            12 -> captureFrame()
            13 -> shareChannel()
            14 -> {
                useVlcEngine = !useVlcEngine
                if (!playlist.isEmpty()) loadCurrentChannel()
            }
            15 -> toggleAudioOnly()
            else -> showOtherPlaylistCopies()
        }
    }

    private fun showOtherPlaylistCopies() {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size) return
        val current = playlist[index]
        Toast.makeText(this, "Checking your other playlists…", Toast.LENGTH_SHORT).show()
        Thread {
            val all = PlaylistStore.loadChannels(this)
            val matches = mutableListOf<Channel>()
            val normalizedName = normalizeChannelName(current.name)
            for (candidate in all) {
                if (candidate.url == current.url) continue
                if (candidate.sourceId == current.sourceId) continue
                val sameId = current.tvgId.isNotEmpty() && current.tvgId.equals(candidate.tvgId, ignoreCase = true)
                val sameName = normalizedName.isNotEmpty() &&
                    normalizedName == normalizeChannelName(candidate.name)
                if (sameId || sameName) matches.add(candidate)
            }
            matches.sortWith(object : Comparator<Channel> {
                override fun compare(left: Channel, right: Channel): Int {
                    val sourceOrder = left.sourceName.compareTo(right.sourceName, ignoreCase = true)
                    return if (sourceOrder != 0) sourceOrder else left.name.compareTo(right.name, ignoreCase = true)
                }
            })
            handler.post {
                if (!isFinishing) {
                    if (matches.isEmpty()) {
                        Toast.makeText(
                            this, "No matching channel copy found in other playlists",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        val labels = Array(matches.size) { "" }
                        for (i in matches.indices) {
                            val candidate = matches[i]
                            val source = if (candidate.sourceName.isEmpty()) "Other playlist" else candidate.sourceName
                            val group = if (candidate.group.isEmpty()) "" else " · " + candidate.group
                            labels[i] = candidate.name + "\n" + source + group
                        }
                        AlertDialog.Builder(this).setTitle("Try another playlist copy")
                            .setItems(labels) { _, which ->
                                playPlaylistCopy(matches[which], all)
                            }
                            .setNegativeButton("Cancel", null).show()
                    }
                }
            }
        }.start()
    }

    private fun normalizeChannelName(name: String?): String {
        if (name == null) return ""
        return name.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]"), "")
    }

    private fun playPlaylistCopy(channel: Channel, all: List<Channel>) {
        var sourceIndex = 0
        var found = false
        for (candidate in all) {
            if (channel.sourceId != candidate.sourceId) continue
            if (channel.url == candidate.url) {
                found = true
                break
            }
            sourceIndex++
        }
        if (!found) {
            Toast.makeText(this, "That playlist copy is no longer available", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(this, PlayerActivity::class.java)
        intent.putExtra(EXTRA_MODE, ChannelFilter.MODE_ALL)
        intent.putExtra(EXTRA_INDEX, sourceIndex)
        intent.putExtra(EXTRA_SOURCE_ID, channel.sourceId)
        startActivity(intent)
        finish()
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).roundToInt()
    }

    private fun isTvMode(): Boolean {
        return "tv" == Prefs.getDeviceMode(this)
    }

    private fun applyRotationForVideo(width: Int, height: Int) {
        if (isInPictureInPictureMode) {
            return
        }
        if (isTvMode()) {
            try {
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            } catch (_: Exception) {
            }
            return
        }
        val rotationMode = Prefs.getRotationMode(this)
        val orientation: Int
        if ("landscape" == rotationMode) {
            orientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else if ("portrait" == rotationMode) {
            orientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else if ("free" == rotationMode) {
            orientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else {
            orientation = if (height > width) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        }
        try {
            requestedOrientation = orientation
        } catch (_: Exception) {
        }
    }

    private fun rotationLabel(value: String?): String {
        if ("landscape" == value) return "Landscape"
        if ("portrait" == value) return "Portrait"
        if ("free" == value) return "Free"
        return "Auto"
    }

    private fun updateRotateButton() {
        val rotMode = Prefs.getRotationMode(this)
        val shortLabel = if ("landscape" == rotMode) {
            "Land"
        } else if ("portrait" == rotMode) {
            "Port"
        } else if ("free" == rotMode) {
            "Free"
        } else {
            "Auto"
        }
        btnRotateScreen.text = "⟳  " + shortLabel
    }

    private fun cycleRotationMode() {
        val current = Prefs.getRotationMode(this)
        val next: String
        if ("auto" == current) next = "landscape"
        else if ("landscape" == current) next = "portrait"
        else if ("portrait" == current) next = "free"
        else next = "auto"
        Prefs.setRotationMode(this, next)
        updateRotateButton()
        applyRotationForVideo(videoWidth(), videoHeight())
        Toast.makeText(
            this, "Screen rotation: " + rotationLabel(next),
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun videoWidth(): Int {
        if (useVlcEngine) return vlcVideoWidth()
        val p = player ?: return 0
        return try {
            p.videoSize.width
        } catch (_: Exception) {
            0
        }
    }

    private fun videoHeight(): Int {
        if (useVlcEngine) return vlcVideoHeight()
        val p = player ?: return 0
        return try {
            p.videoSize.height
        } catch (_: Exception) {
            0
        }
    }

    private fun vlcVideoWidth(): Int {
        // LibVLC 3.6 exposes no video size; 0x0 makes Auto rotation pick landscape.
        return 0
    }

    private fun vlcVideoHeight(): Int {
        return 0
    }

    private fun reloadStream() {
        if (playlist.isEmpty()) return
        loadCurrentChannel()
        showOverlay()
        scheduleHideOverlay()
        Toast.makeText(this, "Reloading stream", Toast.LENGTH_SHORT).show()
    }

    private fun shareChannel() {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size) return
        val channel = playlist[index]
        val intent = Intent(Intent.ACTION_SEND)
        intent.type = "text/plain"
        intent.putExtra(Intent.EXTRA_SUBJECT, channel.name)
        intent.putExtra(Intent.EXTRA_TEXT, channel.name + "\n" + channel.url)
        try {
            startActivity(Intent.createChooser(intent, "Share channel"))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No app available to share with", Toast.LENGTH_SHORT).show()
        }
    }

    private fun captureFrame() {
        val source: View = if (useVlcEngine) vlcLayout else playerView
        if (source.width == 0 || source.height == 0) {
            Toast.makeText(this, "Video is not ready to capture yet", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val bitmap = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            source.draw(canvas)
            val dir = File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "LiveTV")
            if (!dir.exists()) dir.mkdirs()
            val out = File(dir, "LiveTV_" + System.currentTimeMillis() + ".png")
            FileOutputStream(out).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
            bitmap.recycle()
            Toast.makeText(
                this, "Frame saved: " + out.absolutePath,
                Toast.LENGTH_LONG
            ).show()
        } catch (error: Exception) {
            Toast.makeText(this, "Capture failed: " + error.message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun toggleAudioOnly() {
        audioOnly = !audioOnly
        val selector = trackSelector
        if (selector != null) {
            try {
                selector.setParameters(
                    selector.buildUponParameters().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly)
                )
            } catch (_: Exception) {
            }
        }
        Toast.makeText(this, if (audioOnly) "Audio only on" else "Audio only off", Toast.LENGTH_SHORT).show()
    }

    private fun enterPictureInPicture() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Toast.makeText(this, "Picture in picture needs Android 8 or later", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9)).build()
            enterPictureInPictureMode(params)
        } catch (_: RuntimeException) {
            Toast.makeText(this, "Picture in picture is unavailable on this device", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        topInfo.visibility = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
        bottomInfo.visibility = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
        scrimTop.visibility = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
        scrimBottom.visibility = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
        val touchLayer = findViewById<View>(R.id.touchLayer)
        touchLayer?.visibility = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
        if (!isInPictureInPictureMode) scheduleHideOverlay()
    }

    private fun showChannelGuide() {
        if (playlist.isEmpty()) return
        val panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        val pad = (16 * resources.displayMetrics.density).roundToInt()
        panel.setPadding(pad, pad / 2, pad, 0)
        val search = EditText(this)
        search.isSingleLine = true
        search.hint = "Search channels"
        search.textSize = 16f
        panel.addView(
            search, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        val list = ListView(this)
        val listParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (520 * resources.displayMetrics.density).roundToInt()
        )
        panel.addView(list, listParams)

        val visibleIndices = mutableListOf<Int>()
        val adapter = ArrayAdapter<String>(
            this,
            android.R.layout.simple_list_item_1, mutableListOf<String>()
        )
        list.adapter = adapter
        val filter = Runnable {
            val queryText = search.text.toString().trim().lowercase(Locale.US)
            adapter.clear()
            visibleIndices.clear()
            for (i in playlist.indices) {
                val channel = playlist[i]
                val searchable = (channel.name + " " + channel.group + " " + channel.sourceName)
                    .lowercase(Locale.US)
                if (queryText.isNotEmpty() && !searchable.contains(queryText)) continue
                visibleIndices.add(i)
                var row = String.format(Locale.US, "%03d  ·  %s", i + 1, channel.name)
                if (channel.group.trim().isNotEmpty()) row += "\n" + channel.group
                if (i == index) row = "▶  " + row
                adapter.add(row)
            }
            adapter.notifyDataSetChanged()
        }
        filter.run()
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filter.run()
            }

            override fun afterTextChanged(s: Editable?) {}
        })
        val guide = AlertDialog.Builder(this)
            .setTitle("Channel guide · " + playlist.size)
            .setView(panel)
            .setNegativeButton("Close", null)
            .create()
        list.setOnItemClickListener { _, _, position, _ ->
            if (position >= 0 && position < visibleIndices.size) {
                index = visibleIndices[position]
                guide.dismiss()
                loadCurrentChannel()
            }
        }
        guide.show()
    }

    private fun showTrackPicker(type: Int, allowOff: Boolean) {
        if (useVlcEngine) {
            showVlcTrackPicker(type, allowOff)
            return
        }
        if (player == null) {
            return
        }
        val selector = trackSelector ?: return
        val currentPlayer = player ?: return
        val labels = mutableListOf<String>()
        val groups = mutableListOf<Tracks.Group>()
        val trackIndices = mutableListOf<Int>()
        if (allowOff) labels.add("Off")
        for (group in currentPlayer.currentTracks.groups) {
            if (group.type != type) continue
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                val format = group.getTrackFormat(i)
                val language = if (format.language.isNullOrEmpty()) {
                    "Unknown language"
                } else {
                    Locale.forLanguageTag(format.language).getDisplayName()
                }
                var codec: String? = format.label
                if (codec.isNullOrEmpty()) codec = format.codecs
                var label = language
                if (type == C.TRACK_TYPE_VIDEO && format.width > 0 && format.height > 0) {
                    label = format.width.toString() + "×" + format.height + " · " + label
                    if (format.frameRate > 0) label += " · " + Math.round(format.frameRate) + " fps"
                }
                if (!codec.isNullOrEmpty()) label += " · " + codec
                if (group.isTrackSelected(i)) label += "  ✓"
                labels.add(label)
                groups.add(group)
                trackIndices.add(i)
            }
        }
        if (labels.isEmpty() || (allowOff && labels.size == 1)) {
            val empty = if (type == C.TRACK_TYPE_AUDIO) {
                "No alternate audio tracks"
            } else if (type == C.TRACK_TYPE_VIDEO) {
                "No alternate video tracks"
            } else {
                "No subtitles available"
            }
            Toast.makeText(this, empty, Toast.LENGTH_SHORT).show()
            return
        }
        val title = if (type == C.TRACK_TYPE_AUDIO) {
            "Audio track"
        } else if (type == C.TRACK_TYPE_VIDEO) {
            "Video track"
        } else {
            "Subtitles"
        }
        AlertDialog.Builder(this).setTitle(title)
            .setItems(labels.toTypedArray()) { _, which ->
                val params = selector.buildUponParameters()
                params.clearOverridesOfType(type)
                if (!(allowOff && which == 0)) {
                    val offset = if (allowOff) 1 else 0
                    val group = groups[which - offset]
                    val trackIndex = trackIndices[which - offset]
                    params.setTrackTypeDisabled(type, false)
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, trackIndex))
                } else {
                    params.setTrackTypeDisabled(type, true)
                }
                selector.setParameters(params.build())
                PlaybackLogger.append(this@PlayerActivity, title + " selection changed to " + labels[which])
            }.show()
    }

    private fun showVlcTrackPicker(type: Int, allowOff: Boolean) {
        val currentVlcPlayer = vlcPlayer
        if (currentVlcPlayer == null) {
            Toast.makeText(this, "VLC is not ready yet", Toast.LENGTH_SHORT).show()
            return
        }
        val tracks: Array<MediaPlayer.TrackDescription>?
        val selected: Int
        if (type == C.TRACK_TYPE_AUDIO) {
            tracks = currentVlcPlayer.audioTracks
            selected = currentVlcPlayer.audioTrack
        } else if (type == C.TRACK_TYPE_VIDEO) {
            tracks = currentVlcPlayer.videoTracks
            selected = currentVlcPlayer.videoTrack
        } else {
            tracks = currentVlcPlayer.spuTracks
            selected = currentVlcPlayer.spuTrack
        }
        val labels = mutableListOf<String>()
        val ids = mutableListOf<Int>()
        if (allowOff) {
            labels.add("Off")
            ids.add(-1)
        }
        if (tracks != null) {
            for (track in tracks) {
                if (track.id < 0) continue
                labels.add(track.name + if (track.id == selected) "  ✓" else "")
                ids.add(track.id)
            }
        }
        if (labels.isEmpty() || (allowOff && labels.size == 1)) {
            Toast.makeText(this, "No alternate tracks available", Toast.LENGTH_SHORT).show()
            return
        }
        val title = if (type == C.TRACK_TYPE_AUDIO) {
            "Audio track"
        } else if (type == C.TRACK_TYPE_VIDEO) {
            "Video track"
        } else {
            "Subtitles"
        }
        AlertDialog.Builder(this).setTitle(title)
            .setItems(labels.toTypedArray()) { _, which ->
                val id = ids[which]
                if (type == C.TRACK_TYPE_AUDIO) currentVlcPlayer.setAudioTrack(id)
                else if (type == C.TRACK_TYPE_VIDEO) currentVlcPlayer.setVideoTrack(id)
                else currentVlcPlayer.setSpuTrack(id)
            }.show()
    }

    private fun showVideoQualityPicker() {
        val labels = arrayOf("Auto · best available", "2160p · 4K", "1080p · Full HD", "720p · HD", "480p · SD", "360p · Data saver")
        val values = arrayOf("auto", "2160", "1080", "720", "480", "360")
        AlertDialog.Builder(this).setTitle("Maximum video quality")
            .setSingleChoiceItems(labels, qualityIndex(Prefs.getVideoQuality(this))) { dialog, which ->
                val value = values[which]
                Prefs.setVideoQuality(this@PlayerActivity, value)
                applyVideoQuality(value, true)
                dialog.dismiss()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun qualityIndex(value: String?): Int {
        if ("2160" == value) return 1
        if ("1080" == value) return 2
        if ("720" == value) return 3
        if ("480" == value) return 4
        if ("360" == value) return 5
        return 0
    }

    private fun applyVideoQuality(value: String?, notify: Boolean) {
        val selector = trackSelector ?: return
        val params: TrackSelectionParameters.Builder = selector.buildUponParameters()
        params.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        if (value == null || "auto" == value) {
            params.clearVideoSizeConstraints()
        } else {
            try {
                val height = value.toInt()
                params.setMaxVideoSize(height * 16 / 9, height)
            } catch (_: NumberFormatException) {
                params.clearVideoSizeConstraints()
            }
        }
        selector.setParameters(params.build())
        if (notify) Toast.makeText(this, "Video quality cap updated", Toast.LENGTH_SHORT).show()
    }

    private fun applyAutoQualityCap(height: String) {
        val selector = trackSelector ?: return
        val params: TrackSelectionParameters.Builder = selector.buildUponParameters()
        params.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        try {
            val h = height.toInt()
            params.setMaxVideoSize(h * 16 / 9, h)
        } catch (_: NumberFormatException) {
            params.clearVideoSizeConstraints()
        }
        selector.setParameters(params.build())
    }

    private fun showAspectRatioPicker() {
        val labels = arrayOf("Fit · show full picture", "Fill · stretch to screen", "Zoom · crop edges")
        val values = arrayOf("fit", "fill", "zoom")
        val selected = if ("fill" == Prefs.getAspectRatio(this)) {
            1
        } else if ("zoom" == Prefs.getAspectRatio(this)) {
            2
        } else {
            0
        }
        AlertDialog.Builder(this).setTitle("Aspect ratio")
            .setSingleChoiceItems(labels, selected) { dialog, which ->
                Prefs.setAspectRatio(this@PlayerActivity, values[which])
                applyAspectRatio(values[which])
                dialog.dismiss()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun showPlaybackSpeedPicker() {
        val current = player?.playbackParameters?.speed ?: 1f
        val labels = arrayOf("0.5×", "0.75×", "Normal · 1×", "1.25×", "1.5×", "1.75×", "2×")
        val speeds = floatArrayOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
        var selected = 2
        for (i in speeds.indices) {
            if (kotlin.math.abs(speeds[i] - current) < 0.01f) selected = i
        }
        AlertDialog.Builder(this).setTitle("Playback speed")
            .setSingleChoiceItems(labels, selected) { dialog, which ->
                val vlc = vlcPlayer
                if (useVlcEngine && vlc != null) vlc.setRate(speeds[which])
                else player?.setPlaybackSpeed(speeds[which])
                dialog.dismiss()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun applyAspectRatio(value: String?) {
        val vlc = vlcPlayer
        if (vlc != null) {
            vlc.setAspectRatio(null)
            if ("fill" == value) {
                vlc.setVideoScale(MediaPlayer.ScaleType.SURFACE_FILL)
            } else if ("zoom" == value) {
                vlc.setVideoScale(MediaPlayer.ScaleType.SURFACE_FIT_SCREEN)
            } else {
                vlc.setVideoScale(MediaPlayer.ScaleType.SURFACE_BEST_FIT)
            }
        }
        val resizeMode = if ("fill" == value) {
            AspectRatioFrameLayout.RESIZE_MODE_FILL
        } else if ("zoom" == value) {
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        } else {
            AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        playerView.resizeMode = resizeMode
    }

    private fun setStatsVisible(visible: Boolean) {
        statsVisible = visible
        playbackStatsText.visibility = if (visible) View.VISIBLE else View.GONE
        handler.removeCallbacks(statsRunnable)
        if (visible) {
            updatePlaybackStats()
            handler.post(statsRunnable)
            showOverlay()
        }
    }

    private fun updatePlaybackStats() {
        var video = "Video: —"
        var audio = "Audio: —"
        var buffered = "Buffer: —"
        val p = player
        if (p != null) {
            val vf: Format? = p.videoFormat
            if (vf != null) {
                val codec: String? = vf.codecs ?: vf.sampleMimeType
                video = "Video: " + (codec ?: "track") +
                    if (vf.width > 0 && vf.height > 0) " · " + vf.width + "×" + vf.height else ""
            }
            val af: Format? = p.audioFormat
            if (af != null) {
                val codec: String? = af.codecs ?: af.sampleMimeType
                audio = "Audio: " + (codec ?: "track") +
                    if (af.channelCount > 0) " · " + af.channelCount + " ch" else ""
            }
            buffered = "Buffer: " + maxOf(0L, p.totalBufferedDuration / 1000L) + " sec"
        } else {
            val vlc = vlcPlayer
            if (vlc != null) {
                video = "Engine: VLC software decoder"
                buffered = "State: " + if (vlc.isPlaying) "playing" else "paused/loading"
            }
        }
        playbackStatsText.text = video + "\n" + audio + "\n" + buffered
    }

    private fun showSleepTimerPicker() {
        val labels = arrayOf("Off", "15 minutes", "30 minutes", "45 minutes", "60 minutes", "90 minutes")
        val minutes = intArrayOf(0, 15, 30, 45, 60, 90)
        AlertDialog.Builder(this).setTitle("Sleep timer")
            .setItems(labels) { _, which ->
                handler.removeCallbacks(sleepTimerRunnable)
                if (minutes[which] == 0) {
                    sleepDeadlineMs = 0L
                    Toast.makeText(this@PlayerActivity, "Sleep timer off", Toast.LENGTH_SHORT).show()
                } else {
                    sleepDeadlineMs = System.currentTimeMillis() + minutes[which] * 60000L
                    handler.postDelayed(sleepTimerRunnable, minutes[which] * 60000L)
                    Toast.makeText(
                        this@PlayerActivity,
                        "Playback will pause in " + minutes[which] + " minutes",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }.show()
    }

    private fun describeTracks(tracks: Tracks): String {
        val details = StringBuilder()
        for (group in tracks.groups) {
            val type: String
            if (group.type == C.TRACK_TYPE_AUDIO) type = "audio"
            else if (group.type == C.TRACK_TYPE_VIDEO) type = "video"
            else if (group.type == C.TRACK_TYPE_TEXT) type = "text"
            else type = "other"
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                if (details.isNotEmpty()) details.append("; ")
                details.append(type).append("=")
                    .append(format.codecs ?: format.sampleMimeType)
                    .append(" selected=").append(group.isTrackSelected(i))
                    .append(" supported=").append(group.isTrackSupported(i))
                if (group.type == C.TRACK_TYPE_VIDEO && format.width > 0 && format.height > 0) {
                    details.append(" ").append(format.width).append("x").append(format.height)
                }
            }
        }
        return if (details.isEmpty()) "no track groups" else details.toString()
    }

    private fun onFirstFrameTimeout() {
        val p = player
        if (isFinishing || p == null || useVlcEngine || hasRenderedFirstFrame ||
            p.playbackState != Player.STATE_READY
        ) return
        val currentTracks = p.currentTracks
        val tracks = describeTracks(currentTracks)
        var selectedVideo = false
        for (group in currentTracks.groups) {
            if (group.type == C.TRACK_TYPE_VIDEO && group.isSelected) {
                selectedVideo = true
                break
            }
        }
        if (!selectedVideo) {
            updateReadyStatus(currentTracks)
            val message = if (tracks == "no track groups") {
                "This playlist entry returned no audio or video tracks. It may be an activation/info entry, not a playable channel. Try Next CH. If other channels show this too, check playlist activation and access with your provider."
            } else {
                "This entry has no selected video track. Try Next CH; the stream may be audio-only."
            }
            errorText.text = message
            errorLayout.visibility = View.VISIBLE
            btnExternalPlayer.visibility = View.VISIBLE
            btnVlcPlayer.visibility = View.VISIBLE
            PlaybackLogger.append(
                this, "No video track selected after READY. " + tracks +
                    "\n" + message
            )
            return
        }
        playbackStatusText.text = "NO VIDEO FRAME · " + MediaSourceFactory.formatName(activeKind)
        PlaybackLogger.append(
            this, "No video frame rendered 10 seconds after READY. " + tracks +
                "\nPossible causes: stream sends no decodable frame, or decoder/surface failed."
        )
    }

    private fun applyTrackDisabling() {
        val selector = trackSelector ?: return
        selector.setParameters(
            selector.buildUponParameters()
                .setRendererDisabled(C.TRACK_TYPE_AUDIO, disabledAudio)
                .setRendererDisabled(C.TRACK_TYPE_VIDEO, disabledVideo)
        )
    }

    private fun tryRecoverFromError(error: PlaybackException): Boolean {
        if (player == null || playlist.isEmpty() || index < 0 || index >= playlist.size) {
            return false
        }
        val channel = playlist[index]

        // If the device has no decoder for this stream's audio/video codec,
        // switch to the VLC software engine which decodes most formats.
        if (isDecoderError(error) && !useVlcEngine &&
            "exo" != Prefs.getPlaybackEngine(this)
        ) {
            try {
                useVlcEngine = true
                startVlcChannel(channel)
                if (vlcPlayer != null) {
                    return true
                }
            } catch (_: Throwable) {
            }
            useVlcEngine = false
            // VLC failed to start; fall through to track-disable retry below.
        }
        if (isDecoderError(error)) {
            val detail = allMessages(error).lowercase(Locale.US)
            val audioPos = detail.indexOf("audio")
            val videoPos = detail.indexOf("video")
            val wantAudio: Boolean
            if (audioPos >= 0 && videoPos >= 0) {
                wantAudio = audioPos < videoPos
            } else {
                wantAudio = audioPos >= 0
            }
            if (wantAudio && !disabledAudio) {
                disabledAudio = true
                applyTrackDisabling()
                restartSource()
                return true
            }
            if (!wantAudio && !disabledVideo) {
                disabledVideo = true
                applyTrackDisabling()
                restartSource()
                return true
            }
            if (!disabledAudio) {
                disabledAudio = true
                applyTrackDisabling()
                restartSource()
                return true
            }
            if (!disabledVideo) {
                disabledVideo = true
                applyTrackDisabling()
                restartSource()
                return true
            }
        }

        return advanceSourceAttempt()
    }

    private fun attemptKinds(channel: Channel): MutableList<Int> {
        val kinds = mutableListOf<Int>()
        val order = intArrayOf(
            initialKind, MediaSourceFactory.alternateKind(initialKind),
            MediaSourceFactory.KIND_PROGRESSIVE, MediaSourceFactory.KIND_HLS,
            MediaSourceFactory.KIND_DASH
        )
        val drm = channel.drmLicenseKey.isNotEmpty() || channel.drmType.isNotEmpty()
        if (drm) {
            // DRM channels can only ever play with their real container;
            // other containers just produce misleading parser errors.
            kinds.add(initialKind)
            return kinds
        }
        for (kind in order) {
            // Encrypted segments can never play as plain progressive media.
            if (drm && kind == MediaSourceFactory.KIND_PROGRESSIVE) continue
            if (!kinds.contains(kind)) kinds.add(kind)
        }
        return kinds
    }

    private fun healBuffering() {
        if (isFinishing() || playlist.isEmpty() || index < 0 || index >= playlist.size) return
        bufferingStartTime = 0L
        Toast.makeText(this, "Stream buffering - switching to better source...", Toast.LENGTH_SHORT).show()
        advanceSourceAttempt()
    }

    private fun advanceSourceAttempt(): Boolean {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size) {
            return false
        }
        val kinds = attemptKinds(playlist[index])
        val next = sourceAttempt + 1
        val maxAttempts = if (kinds.size == 1) 3 else 5
        if (next >= maxAttempts || (next >= kinds.size && kinds.size > 1)) {
            // Try the next failover URL before giving up on this channel.
            if (currentFailovers.isNotEmpty() && failoverIndex < currentFailovers.size - 1) {
                failoverIndex++
                val failoverUrl = currentFailovers[failoverIndex]
                val current = playlist[index]
                val switched = current.copy(url = failoverUrl)
                playlist[index] = switched
                sourceAttempt = 0
                disabledAudio = false
                disabledVideo = false
                applyTrackDisabling()
                restartSource()
                return true
            }
            return false
        }
        sourceAttempt = next
        activeKind = kinds[minOf(next, kinds.size - 1)]
        usePlainHttp = sourceAttempt % 2 == 0
        if (!hasExplicitUserAgent(playlist[index])) {
            if (sourceAttempt == 2) activeUserAgent = defaultUserAgent()
            else if (sourceAttempt == 3) activeUserAgent = tiviMateStyleUserAgent()
            else if (sourceAttempt == 4) activeUserAgent = FALLBACK_UA_2
        }
        restartSource()
        return true
    }

    private fun armLoadWatchdog() {
        handler.removeCallbacks(loadWatchdogRunnable)
        handler.postDelayed(loadWatchdogRunnable, 15000L)
    }

    private fun cancelLoadWatchdog() {
        handler.removeCallbacks(loadWatchdogRunnable)
    }

    private fun onLoadTimeout() {
        if (isFinishing || playlist.isEmpty() || index < 0 || index >= playlist.size) {
            return
        }
        if (useVlcEngine) {
            val message = "VLC loading timed out. This stream may need provider activation, " +
                "or it is not a playable media stream."
            PlaybackLogger.append(this, "VLC load timeout.\n" + message)
            showError(message)
            return
        }
        if (!advanceSourceAttempt()) {
            val message = "Loading timed out after trying all formats/User-Agents.\n" +
                "Tap VLC Engine below, or check provider activation for this playlist."
            PlaybackLogger.append(this, "All playback attempts timed out.\n" + message)
            showError(message)
        }
    }

    private fun restartSource() {
        errorLayout.visibility = View.GONE
        bufferingProgress.visibility = View.VISIBLE
        startCurrentSource()
    }

    private fun describeError(error: PlaybackException): String {
        val detail = allMessages(error)
        val out = StringBuilder()
        out.append("Cannot play this channel.")
        if (detail.isNotEmpty()) {
            val shown = if (detail.length > 220) detail.substring(0, 220) + "…" else detail
            out.append("\n").append(shown)
        }
        val failingUrl = redactedErrorUrl(error)
        if (failingUrl != null) {
            out.append("\nFailing request: ").append(failingUrl)
        }
        if (isDecoderError(error)) {
            out.append("\nThis device appears to have no decoder for this video/audio format.")
        } else if (detail.contains("543")) {
            out.append(
                "\nServer returned custom code 543 (panel refusal - usually player " +
                    "User-Agent identity, connection limit, or device binding). " +
                    "Close OTT Navigator fully, wait 1-2 minutes, then try again."
            )
        } else if (detail.contains("403") || detail.contains("401")) {
            out.append(
                "\nServer blocked this stream (401/403). " +
                    "Provider activation, subscription, or a specific User-Agent may be required."
            )
        } else if (detail.contains("404")) {
            out.append("\nStream link looks expired or wrong on the server.")
        } else if (detail.contains("UnrecognizedMediaFormat") ||
            detail.contains("unrecognized") || detail.contains("None of the available extractors")
        ) {
            out.append("\nStream format was not recognized by the player.")
        }
        return out.toString()
    }

    private fun redactedErrorUrl(error: PlaybackException): String? {
        var cause: Throwable? = error
        while (cause != null) {
            if ("InvalidResponseCodeException" == cause.javaClass.simpleName) {
                var raw = readStringFieldReflectively(cause, "url")
                if (raw == null) {
                    raw = readStringFieldReflectively(cause, "mUrl")
                }
                if (raw != null) {
                    return redactUrl(raw)
                }
            }
            cause = cause.cause
        }
        return null
    }

    private fun readStringFieldReflectively(target: Any, fieldName: String): String? {
        return try {
            val field = target.javaClass.getField(fieldName)
            val value = field.get(target)
            value?.toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun redactUrl(raw: String): String {
        return try {
            val uri = Uri.parse(raw)
            val scheme = uri.scheme ?: "http"
            val host = uri.host ?: "?"
            val port = if (uri.port > 0) ":" + uri.port else ""
            val path = uri.path ?: ""
            var last = ""
            val slash = path.lastIndexOf('/')
            if (slash >= 0 && slash < path.length - 1) {
                last = path.substring(slash + 1)
            }
            val queryKeys = StringBuilder()
            val query = uri.query
            if (query != null) {
                for (pair in query.split("&")) {
                    val eq = pair.indexOf('=')
                    if (eq > 0) {
                        if (queryKeys.isNotEmpty()) {
                            queryKeys.append(",")
                        }
                        queryKeys.append(pair.substring(0, eq))
                    }
                }
            }
            val out = StringBuilder()
            out.append(scheme).append("://").append(host).append(port)
                .append("/•••/").append(last)
            if (queryKeys.isNotEmpty()) {
                out.append("?").append(queryKeys).append("=•••")
            }
            out.toString()
        } catch (_: Exception) {
            "(url unavailable)"
        }
    }

    /* ---------- Playback Notification (TV remote control from notification) ---------- */

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIF_CHANNEL,
                "LiveTV Playback", NotificationManager.IMPORTANCE_LOW
            )
            channel.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun showPlaybackNotification(channel: Channel?) {
        val playPauseIntent = Intent(this, PlayerActivity::class.java)
            .setAction("ACTION_PLAY_PAUSE")
            .putExtra(EXTRA_INDEX, index)
            .putExtra(EXTRA_SOURCE_ID, sourceId)
        val nextIntent = Intent(this, PlayerActivity::class.java)
            .setAction("ACTION_NEXT")
            .putExtra(EXTRA_INDEX, index)
            .putExtra(EXTRA_SOURCE_ID, sourceId)
        val prevIntent = Intent(this, PlayerActivity::class.java)
            .setAction("ACTION_PREV")
            .putExtra(EXTRA_INDEX, index)
            .putExtra(EXTRA_SOURCE_ID, sourceId)

        val piPlayPause = PendingIntent.getActivity(
            this, 1, playPauseIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val piNext = PendingIntent.getActivity(
            this, 2, nextIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val piPrev = PendingIntent.getActivity(
            this, 3, prevIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = Notification.Builder(this, NOTIF_CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(channel?.name ?: "LiveTV")
            .setContentText("Now playing")
            .setOngoing(true)
            .setPriority(Notification.PRIORITY_LOW)
            .addAction(R.drawable.ic_launcher, "Pause", piPlayPause)
            .addAction(R.drawable.ic_launcher, "Next", piNext)
            .addAction(R.drawable.ic_launcher, "Prev", piPrev)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setChannelId(NOTIF_CHANNEL)
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIF_ID, builder.build())
    }

    private fun hidePlaybackNotification() {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.cancel(NOTIF_ID)
    }

    private fun releasePlayer() {
        hidePlaybackNotification()
        cancelLoadWatchdog()
        handler.removeCallbacks(digitJumpRunnable)
        handler.removeCallbacks(hideOverlayRunnable)
        handler.removeCallbacks(statsRunnable)
        val p = player
        if (p != null) {
            p.release()
            player = null
        }
        playerView.player = null
    }

    override fun onDestroy() {
        handler.removeCallbacks(sleepTimerRunnable)
        handler.removeCallbacks(statsRunnable)
        super.onDestroy()
    }

    private fun createMediaSource(channel: Channel, userAgent: String): MediaSource {
        return MediaSourceFactory.create(channel, activeKind, usePlainHttp, userAgent, streamRequestFactory)
    }

    private fun loadCurrentChannel() {
        cancelLoadWatchdog()
        sourceAttempt = 0
        disabledAudio = false
        disabledVideo = false
        applyTrackDisabling()
        if (playlist.isEmpty() || index < 0 || index >= playlist.size) {
            return
        }
        val channel = playlist[index]
        currentFailovers = channel.failoverUrls.toMutableList()
        failoverIndex = 0
        addToZapHistory(index)
        PlaybackLogger.clear(this)
        Prefs.setLastChannel(this, channel.url, channel.name, channel.sourceId)
        if ("vlc" == Prefs.getPlaybackEngine(this)) {
            useVlcEngine = true
        }
        val channelUrlLower = channel.url.lowercase(Locale.US).trim()
        if (channelUrlLower.startsWith("acestream://")) {
            bufferingProgress.visibility = View.GONE
            showError(
                "AceStream streams need the AceStream app/engine to play. " +
                    "Use the external player button below if AceStream is installed."
            )
            return
        }
        if (channelUrlLower.startsWith("rtmp://") || channelUrlLower.startsWith("rtmps://")) {
            if (launchVlcPlayer()) finish()
            return
        }
        if (useVlcEngine) {
            startVlcChannel(channel)
            return
        }
        val containerPref = Prefs.getContainerPref(this)
        if ("ts" == containerPref) {
            initialKind = KIND_PROGRESSIVE
        } else if ("hls" == containerPref) {
            initialKind = KIND_HLS
        } else if ("dash" == containerPref) {
            initialKind = KIND_DASH
        } else {
            initialKind = MediaSourceFactory.inferKind(channel)
        }
        activeKind = initialKind
        activeUserAgent = effectiveUserAgent(channel)
        usePlainHttp = true
        if (needsClearkeyFetch(channel) ||
            ("auto" == containerPref && needsProbe(channel))
        ) {
            val probedChannel = channel
            val probedIndex = index
            bufferingProgress.visibility = View.VISIBLE
            Thread {
                val kind: Int? = if ("auto" == Prefs.getContainerPref(this) &&
                    needsProbe(probedChannel)
                ) probeKind(probedChannel) else null
                val clearkeyWanted = needsClearkeyFetch(probedChannel)
                if (clearkeyWanted) {
                    MediaSourceFactory.fetchClearkeyKeys(
                        this, probedChannel,
                        effectiveUserAgent(probedChannel)
                    )
                }
                handler.post {
                    if (!(isFinishing || probedIndex != index || playlist.isEmpty() ||
                                playlist[index] !== probedChannel)
                    ) {
                        if (kind != null) {
                            initialKind = kind
                            activeKind = kind
                        }
                        logStart(probedChannel)
                        if (clearkeyWanted) {
                            val fetchedOk = probedChannel.drmLicenseKey.isNotEmpty() &&
                                MediaSourceFactory.hasFetchedClearkey(
                                    probedChannel.drmLicenseKey.trim()
                                )
                            PlaybackLogger.append(
                                this@PlayerActivity,
                                "Clearkey fetch: " + if (fetchedOk) "OK" else "FAILED"
                            )
                        }
                        startCurrentSource()
                    }
                }
            }.start()
            return
        }
        logStart(channel)
        startCurrentSource()
    }

    private fun logStart(channel: Channel) {
        PlaybackLogger.write(
            this, "Starting channel: " + channel.name +
                "\nFormat: " + MediaSourceFactory.formatName(activeKind) +
                "\nTransport: Media3 HTTP" +
                "\nUser-Agent source: " + userAgentSource(channel)
        )
    }

    /* ---------- Preload next channel (faster channel change) ---------- */
    private fun preloadNextChannel() {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size) return
        val next = (index + 1) % playlist.size
        val nextCh = playlist[next]
        if (nextCh.url.isEmpty()) return
        Thread {
            try {
                val conn = URL(nextCh.url).openConnection() as HttpURLConnection
                conn.connectTimeout = 5000
                conn.readTimeout = 5000
                conn.instanceFollowRedirects = true
                conn.setRequestProperty("User-Agent", effectiveUserAgent(nextCh))
                conn.requestMethod = "HEAD"
                val code = conn.responseCode
                if (code >= 200 && code < 400) {
                    PlaybackLogger.append(this@PlayerActivity, "Preload OK: " + nextCh.name)
                }
                conn.disconnect()
            } catch (_: Exception) {
            }
        }.start()
    }

    private fun needsClearkeyFetch(channel: Channel?): Boolean {
        if (channel == null) {
            return false
        }
        if (!channel.drmType.lowercase(Locale.US).contains("clearkey")) return false
        val key = channel.drmLicenseKey.trim()
        return key.startsWith("http") && !MediaSourceFactory.hasFetchedClearkey(key) &&
            MediaSourceFactory.getPersistedClearkey(this, key) == null
    }

    private fun needsProbe(channel: Channel?): Boolean {
        if (channel == null) return false
        val lower = channel.url.lowercase(Locale.US).trim()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        if (PROBED_KINDS.containsKey(channel.url)) return false
        return MediaSourceFactory.inferKind(channel) == KIND_PROGRESSIVE
    }

    private fun probeKind(channel: Channel): Int? {
        PROBED_KINDS[channel.url]?.let { return it }
        var connection: HttpURLConnection? = null
        try {
            connection = URL(channel.url).openConnection() as HttpURLConnection
            connection.connectTimeout = 6000
            connection.readTimeout = 6000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", effectiveUserAgent(channel))
            connection.setRequestProperty("Accept-Encoding", "identity")
            for ((key, value) in channel.headers) {
                if (!"User-Agent".equals(key, ignoreCase = true)) {
                    connection.setRequestProperty(key, value)
                }
            }
            if (channel.referer.trim().isNotEmpty()) {
                connection.setRequestProperty("Referer", channel.referer.trim())
            }
            val code = connection.responseCode
            if (code < 200 || code >= 300) return null
            val input = connection.inputStream
            val buffer = ByteArray(8192)
            var read = 0
            while (read < buffer.size) {
                val chunk = input.read(buffer, read, buffer.size - read)
                if (chunk < 0) break
                read += chunk
            }
            val head = String(buffer, 0, read, Charsets.ISO_8859_1)
            var kind: Int? = null
            if (head.trim().startsWith("#EXTM3U")) {
                kind = KIND_HLS
            } else if (head.contains("<MPD")) {
                kind = KIND_DASH
            } else if (head.contains("<SmoothStreamingMedia")) {
                kind = KIND_SS
            } else if (read > 0 && buffer[0].toInt() == 0x47) {
                kind = KIND_PROGRESSIVE
            } else if (read > 8 && buffer[4].toInt() == 'f'.code &&
                buffer[5].toInt() == 't'.code &&
                buffer[6].toInt() == 'y'.code && buffer[7].toInt() == 'p'.code
            ) {
                kind = KIND_PROGRESSIVE
            }
            if (kind != null) PROBED_KINDS[channel.url] = kind
            return kind
        } catch (_: Exception) {
            return null
        } finally {
            connection?.disconnect()
        }
    }

    private fun recordCurrentChannel() {
        if (index >= 0 && index < playlist.size) {
            RecentChannels.record(this, playlist[index])
        }
    }

    private fun userAgentSource(channel: Channel?): String {
        if (channel != null && channel.userAgent.trim().isNotEmpty()) {
            return "playlist setting (value hidden)"
        }
        if (Prefs.getUserAgent(this).trim().isNotEmpty()) {
            return "app setting (value hidden)"
        }
        return "automatic"
    }

    private fun startCurrentSource() {
        val currentPlayer = player
        if (currentPlayer == null || playlist.isEmpty() || index < 0 || index >= playlist.size) {
            return
        }
        val channel = playlist[index]
        hasRenderedFirstFrame = false
        handler.removeCallbacks(firstFrameWatchdogRunnable)
        playbackStatusText.text = "CONNECTING · " + MediaSourceFactory.formatName(activeKind) +
            " · " + (sourceAttempt + 1) + "/5"
        acquireMulticastLockIfNeeded(channel)
        val source: MediaSource = try {
            createMediaSource(channel, activeUserAgent)
        } catch (e: Exception) {
            val message = "Cannot play this channel.\n" + e.message
            PlaybackLogger.write(this, message)
            showError(message)
            return
        }
        errorLayout.visibility = View.GONE
        pausedText.visibility = View.GONE
        bufferingProgress.visibility = View.VISIBLE
        try {
            currentPlayer.stop()
            currentPlayer.setMediaSource(source)
            currentPlayer.prepare()
            currentPlayer.setPlayWhenReady(true)
        } catch (e: Exception) {
            val message = "Cannot play this channel.\n" + e.message
            PlaybackLogger.write(this, message)
            showError(message)
            return
        }
        updateOverlayTexts(channel)
        channelMetaText.text = channelMetaText.text.toString() + "  •  Loading..."
        showOverlay()
        scheduleHideOverlay()
        armLoadWatchdog()
    }

    private fun updateOverlayTexts(channel: Channel) {
        channelNameText.text = channel.name
        channelLogo.visibility = if (channel.logo.isEmpty()) View.GONE else View.VISIBLE
        if (channel.logo.isNotEmpty()) {
            LogoLoader.load(channelLogo.context, channel.logo, channelLogo)
        }
        var meta = (index + 1).toString() + " / " + playlist.size
        if (channel.group.trim().isNotEmpty()) meta += "  •  " + channel.group
        if (channel.sourceName.trim().isNotEmpty()) {
            meta += "  •  " + channel.sourceName
        }
        if (disabledVideo) {
            meta += "  •  Video unsupported (audio only)"
        } else if (disabledAudio) {
            meta += "  •  Audio unsupported (video only)"
        }
        channelMetaText.text = meta
        syncFavoriteButton(channel)
        val nowNext = EpgStore.getNowNext(channel)
        if (nowNext != null) {
            nowNextText.text = nowNext.nowText
        } else {
            nowNextText.text = ""
        }
    }

    private fun toggleCurrentFavorite() {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size) return
        val channel = playlist[index]
        val added = Favorites.toggle(this, channel)
        syncFavoriteButton(channel)
        Toast.makeText(
            this, if (added) "Added to Favorites" else "Removed from Favorites",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun syncFavoriteButton(channel: Channel?) {
        if (channel == null) return
        val favorite = Favorites.isFavorite(this, channel)
        btnFavoriteChannel.text = if (favorite) "★ Favorited" else "☆ Favorite"
        btnFavoriteChannel.setTextColor(if (favorite) getColor(R.color.gold) else 0xFFFFFFFF.toInt())
    }

    private fun showError(message: String) {
        cancelLoadWatchdog()
        bufferingProgress.visibility = View.GONE
        playbackStatusText.text = "STREAM ERROR"
        errorText.text = message
        errorLayout.visibility = View.VISIBLE
        btnExternalPlayer.visibility = if (!playlist.isEmpty()) View.VISIBLE else View.GONE
        btnVlcPlayer.visibility = if (!playlist.isEmpty()) View.VISIBLE else View.GONE
        btnOtherPlaylistCopy.visibility =
            if (PlaylistStore.getSources(this).size > 1) View.VISIBLE else View.GONE
    }

    private fun launchVlcPlayer(): Boolean {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size) {
            return false
        }
        val channel = playlist[index]
        val drmChannel = channel.drmLicenseKey.isNotEmpty() || channel.drmType.isNotEmpty()
        if (drmChannel) {
            showError(
                "This channel is DRM protected (ClearKey/Widevine). " +
                    "VLC cannot decrypt it — use the ExoPlayer engine."
            )
            return false
        }
        val intent = Intent(this, VlcPlayerActivity::class.java)
        intent.putExtra(EXTRA_MODE, mode)
        intent.putExtra(EXTRA_CATEGORY, category)
        intent.putExtra(EXTRA_QUERY, query)
        intent.putExtra(EXTRA_INDEX, index)
        intent.putExtra(EXTRA_SOURCE_ID, sourceId)
        startActivity(intent)
        return true
    }

    private fun openExternalPlayer() {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size) {
            return
        }
        val channel = playlist[index]
        try {
            val intent = Intent(Intent.ACTION_VIEW)
            intent.setDataAndType(Uri.parse(channel.url), "video/*")
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(Intent.createChooser(intent, "Open with player"))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No external player found. Install VLC or MX Player.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Could not open external player: " + e.message, Toast.LENGTH_LONG).show()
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
        if (useVlcEngine) {
            val vlc = vlcPlayer
            if (vlc != null) {
                vlc.setTime(maxOf(0L, vlc.time + deltaMs))
            }
            showOverlay()
            scheduleHideOverlay()
            return
        }
        val p = player ?: return
        val target = maxOf(0L, p.currentPosition + deltaMs)
        p.seekTo(target)
        showOverlay()
        scheduleHideOverlay()
    }

    private fun togglePlayPause() {
        if (useVlcEngine) {
            val vlc = vlcPlayer ?: return
            if (vlc.isPlaying) {
                vlc.pause()
                cancelLoadWatchdog()
                pausedText.visibility = View.VISIBLE
                showOverlay()
                handler.removeCallbacks(hideOverlayRunnable)
            } else {
                vlc.play()
                pausedText.visibility = View.GONE
                showOverlay()
                scheduleHideOverlay()
            }
            syncPlayButton()
            return
        }
        val p = player ?: return
        if (p.isPlaying) {
            p.pause()
            cancelLoadWatchdog()
            pausedText.visibility = View.VISIBLE
            showOverlay()
            handler.removeCallbacks(hideOverlayRunnable)
        } else {
            p.play()
            pausedText.visibility = View.GONE
            showOverlay()
            scheduleHideOverlay()
        }
        syncPlayButton()
    }

    private fun syncPlayButton() {
        if (useVlcEngine) {
            val vlc = vlcPlayer
            if (vlc != null) {
                btnPlayPause.text = if (vlc.isPlaying) "❚❚  Pause" else "▶  Play"
            }
        } else {
            val p = player
            if (p != null) {
                btnPlayPause.text = if (p.isPlaying) "❚❚  Pause" else "▶  Play"
            }
        }
    }

    private fun toggleOverlayVisibility() {
        if (topInfo.visibility == View.VISIBLE) {
            hideOverlay()
        } else {
            showOverlay()
            scheduleHideOverlay()
        }
    }

    private fun showOverlay() {
        topInfo.visibility = View.VISIBLE
        bottomInfo.visibility = View.VISIBLE
        scrimTop.visibility = View.VISIBLE
        scrimBottom.visibility = View.VISIBLE
        val focus = currentFocus
        if (focus == null || focus == bottomInfo || focus == topInfo) {
            btnPlayPause.requestFocus()
        }
    }

    private fun hideOverlay() {
        topInfo.visibility = View.GONE
        bottomInfo.visibility = View.GONE
        scrimTop.visibility = View.GONE
        scrimBottom.visibility = View.GONE
    }

    private fun hideOverlayIfPlaying() {
        val p = player
        if (p != null && (p.isPlaying || p.playbackState == Player.STATE_BUFFERING)) {
            hideOverlay()
        }
    }

    private fun scheduleHideOverlay() {
        handler.removeCallbacks(hideOverlayRunnable)
        handler.postDelayed(hideOverlayRunnable, 3500L)
    }

    private fun jumpToDigitChannel() {
        if (digitBuffer.isEmpty() || playlist.isEmpty()) {
            digitBuffer = ""
            return
        }
        try {
            val number = digitBuffer.toInt()
            digitBuffer = ""
            if (number >= 1 && number <= playlist.size) {
                index = number - 1
                loadCurrentChannel()
            } else {
                channelMetaText.text = "Channel " + number +
                    " not found (1-" + playlist.size + ")"
            }
        } catch (_: Exception) {
            digitBuffer = ""
        }
    }

    /* ---------- Zap History (20-channel stack) ---------- */
    private fun addToZapHistory(newIndex: Int) {
        val existing = zapHistory.indexOf(newIndex)
        if (existing >= 0) zapHistory.removeAt(existing)
        zapHistory.add(0, newIndex)
        if (zapHistory.size > 20) zapHistory.removeAt(zapHistory.size - 1)
        try {
            val arr = JSONArray()
            for (i in zapHistory) arr.put(i)
            Prefs.setZapHistory(this, arr.toString())
        } catch (_: Exception) {
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
            digitBuffer += (keyCode - KeyEvent.KEYCODE_0)
            if (digitBuffer.length > 6) {
                digitBuffer = digitBuffer.substring(digitBuffer.length - 6)
            }
            channelMetaText.text = "Channel: " + digitBuffer + " ..."
            showOverlay()
            handler.removeCallbacks(digitJumpRunnable)
            handler.postDelayed(digitJumpRunnable, 1200L)
            return true
        }
        val focused = currentFocus
        val onDeckControls = focused is Button && bottomInfo.visibility == View.VISIBLE
        if (onDeckControls && (keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                    keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
                    keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                    keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
                    keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                    keyCode == KeyEvent.KEYCODE_ENTER ||
                    keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER)
        ) {
            // Let the framework move focus / activate the focused button.
            return super.onKeyDown(keyCode, event)
        }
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
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A -> {
                togglePlayPause()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                togglePlayPause()
                true
            }
            KeyEvent.KEYCODE_MENU -> {
                toggleOverlayVisibility()
                true
            }
            KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_G -> {
                showChannelGuide()
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }
}
