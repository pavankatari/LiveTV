package com.livetv.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.content.ActivityNotFoundException;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.util.Rational;
import android.widget.Button;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.Format;
import androidx.media3.common.C;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.LoadControl;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.ui.PlayerView;

import com.livetv.app.data.ChannelFilter;
import com.livetv.app.data.EpgStore;
import com.livetv.app.data.Favorites;
import com.livetv.app.data.PlaylistStore;
import com.livetv.app.data.Prefs;
import com.livetv.app.data.RecentChannels;
import com.livetv.app.model.Channel;
import com.livetv.app.playback.MediaSourceFactory;
import com.livetv.app.playback.StreamRequestFactory;
import com.livetv.app.util.PlaybackLogger;
import com.livetv.app.util.LogoLoader;

import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.Media;
import org.videolan.libvlc.MediaPlayer;
import org.videolan.libvlc.util.VLCVideoLayout;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class PlayerActivity extends Activity {
    public static final String EXTRA_MODE = "mode";
    public static final String EXTRA_CATEGORY = "category";
    public static final String EXTRA_QUERY = "query";
    public static final String EXTRA_INDEX = "index";
    public static final String EXTRA_SOURCE_ID = "source_id";

    private static final String FALLBACK_UA_2 = "Lavf/57.83.100";
    private static final java.util.concurrent.ConcurrentHashMap<String, Integer> PROBED_KINDS =
            new java.util.concurrent.ConcurrentHashMap<>();

    private String defaultUserAgent() {
        return "LiveTV/1.8 (Linux;Android " + Build.VERSION.SDK_INT + "; "
                + Prefs.getInstallationId(this) + ") ExoPlayerLib/2.19.1";
    }

    private String ottStyleUserAgent() {
        return "OTT Navigator/1.7.6.1 (Linux;Android " + Build.VERSION.SDK_INT + "; "
                + Prefs.getInstallationId(this) + ") ExoPlayerLib/2.15.1";
    }

    private String tiviMateStyleUserAgent() {
        return "TiviMate/5.0 (Linux;Android " + Build.VERSION.SDK_INT + "; "
                + Prefs.getInstallationId(this) + ") ExoPlayerLib/2.19.1";
    }

    private static final int KIND_HLS = 1;
    private static final int KIND_DASH = 2;
    private static final int KIND_PROGRESSIVE = 3;
    private static final int KIND_SS = 4;

    private PlayerView playerView;
    private ProgressBar bufferingProgress;
    private View errorLayout;
    private TextView errorText;
    private TextView pausedText;
    private View topInfo;
    private View bottomInfo;
    private View scrimTop;
    private View scrimBottom;
    private TextView channelNameText;
    private ImageView channelLogo;
    private TextView channelMetaText;
    private TextView playbackStatusText;
    private TextView nowNextText;
    private Button btnPlayPause;
    private Button btnFavoriteChannel;
    private Button btnPlayerOptions;
    private TextView playbackStatsText;
    private Button btnExternalPlayer;
    private VLCVideoLayout vlcLayout;
    private LibVLC libVlc;
    private MediaPlayer vlcPlayer;
    private boolean useVlcEngine = false;
    private WifiManager.MulticastLock multicastLock;
    private Button btnVlcPlayer;
    private Button btnOtherPlaylistCopy;
    private Button btnQuickPip;
    private Button btnRotateScreen;
    private Button btnReloadStream;
    private Button btnCaptureFrame;
    private Button btnShareChannel;


    private ExoPlayer player;
    private final StreamRequestFactory streamRequestFactory = new StreamRequestFactory();
    private DefaultTrackSelector trackSelector;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideOverlayRunnable = this::hideOverlayIfPlaying;
    private final Runnable loadWatchdogRunnable = () -> onLoadTimeout();
    private boolean hasRenderedFirstFrame;
    private final Runnable firstFrameWatchdogRunnable = this::onFirstFrameTimeout;
    private String digitBuffer = "";
    private final Runnable digitJumpRunnable = () -> jumpToDigitChannel();
    private boolean statsVisible;
    private long sleepDeadlineMs;
    private final Runnable sleepTimerRunnable = () -> {
        if (player != null) player.pause();
        if (vlcPlayer != null && vlcPlayer.isPlaying()) vlcPlayer.pause();
        syncPlayButton();
        pausedText.setText("Sleep timer finished");
        pausedText.setVisibility(View.VISIBLE);
        showOverlay();
        Toast.makeText(this, "Sleep timer finished", Toast.LENGTH_LONG).show();
        sleepDeadlineMs = 0L;
    };
    private final Runnable statsRunnable = new Runnable() {
        @Override public void run() {
            if (!statsVisible || playbackStatsText == null) return;
            updatePlaybackStats();
            handler.postDelayed(this, 1000L);
        }
    };

    private final List<Channel> playlist = new ArrayList<>();
    private int index = -1;
    private String mode = ChannelFilter.MODE_ALL;
    private String category = "";
    private String query = "";
    private String sourceId = "";
    private List<String> currentFailovers = new ArrayList<>();
    private int failoverIndex = 0;
    private final List<Integer> zapHistory = new ArrayList<>();

    private int sourceAttempt = 0;
    private String activeUserAgent = "";
    private boolean usePlainHttp = true;
    private int initialKind = KIND_PROGRESSIVE;
    private int activeKind = KIND_PROGRESSIVE;
    private boolean disabledAudio = false;
    private boolean disabledVideo = false;
    private boolean audioOnly;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.activity_player);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        createNotificationChannel();

        playerView = findViewById(R.id.playerView);
        bufferingProgress = findViewById(R.id.bufferingProgress);
        errorLayout = findViewById(R.id.errorLayout);
        errorText = findViewById(R.id.errorText);
        pausedText = findViewById(R.id.pausedText);
        topInfo = findViewById(R.id.topInfo);
        bottomInfo = findViewById(R.id.bottomInfo);
        scrimTop = findViewById(R.id.scrimTop);
        scrimBottom = findViewById(R.id.scrimBottom);
        channelNameText = findViewById(R.id.channelNameText);
        channelLogo = findViewById(R.id.channelLogo);
        channelMetaText = findViewById(R.id.channelMetaText);
        playbackStatusText = findViewById(R.id.playbackStatusText);
        playbackStatsText = findViewById(R.id.playbackStatsText);
        nowNextText = findViewById(R.id.nowNextText);
        btnPlayPause = findViewById(R.id.btnPlayPause);
        btnFavoriteChannel = findViewById(R.id.btnFavoriteChannel);
        btnPlayerOptions = findViewById(R.id.btnPlayerOptions);
        btnPlayerOptions.setOnClickListener(v -> showPlayerOptions());
        btnQuickPip = findViewById(R.id.btnQuickPip);
        if (btnQuickPip != null) btnQuickPip.setOnClickListener(v -> enterPictureInPicture());
        btnRotateScreen = findViewById(R.id.btnRotateScreen);
        if (btnRotateScreen != null) btnRotateScreen.setOnClickListener(v -> cycleRotationMode());
        updateRotateButton();
        btnExternalPlayer = findViewById(R.id.btnExternalPlayer);
        btnExternalPlayer.setOnClickListener(v -> openExternalPlayer());
        vlcLayout = findViewById(R.id.vlcLayout);
        // VLC/Exo engine toggle moved to the More options menu.
        btnVlcPlayer = findViewById(R.id.btnVlcPlayer);
        btnVlcPlayer.setOnClickListener(v -> launchVlcPlayer());
        btnOtherPlaylistCopy = findViewById(R.id.btnOtherPlaylistCopy);
        if (btnOtherPlaylistCopy != null) btnOtherPlaylistCopy.setOnClickListener(v -> showOtherPlaylistCopies());

        Button btnPrevChannel = findViewById(R.id.btnPrevChannel);
        Button btnNextChannel = findViewById(R.id.btnNextChannel);
        btnPrevChannel.setOnClickListener(v -> previousChannel());
        btnNextChannel.setOnClickListener(v -> nextChannel());
        btnPlayPause.setOnClickListener(v -> togglePlayPause());
        btnFavoriteChannel.setOnClickListener(v -> toggleCurrentFavorite());
        applyAspectRatio(Prefs.getAspectRatio(this));

        final View touchLayer = findViewById(R.id.touchLayer);
        final GestureDetector detector = new GestureDetector(this,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onSingleTapUp(MotionEvent e) {
                        toggleOverlayVisibility();
                        return true;
                    }

                    @Override
                    public boolean onDoubleTap(MotionEvent e) {
                        float x = e.getX();
                        int width = touchLayer.getWidth();
                        if (width > 0 && x < width / 3f) {
                            seekBy(-10000L);
                        } else if (width > 0 && x > 2f * width / 3f) {
                            seekBy(10000L);
                        } else {
                            togglePlayPause();
                        }
                        return true;
                    }
                });
        touchLayer.setOnTouchListener((v, event) -> detector.onTouchEvent(event));

        mode = getIntent().getStringExtra(EXTRA_MODE);
        if (mode == null || mode.isEmpty()) mode = ChannelFilter.MODE_ALL;
        category = getIntent().getStringExtra(EXTRA_CATEGORY);
        if (category == null) category = "";
        query = getIntent().getStringExtra(EXTRA_QUERY);
        if (query == null) query = "";
        sourceId = getIntent().getStringExtra(EXTRA_SOURCE_ID);
        if (sourceId == null) sourceId = "";
        index = getIntent().getIntExtra(EXTRA_INDEX, -1);
        String notifAction = getIntent().getAction();

        bufferingProgress.setVisibility(View.VISIBLE);
        new Thread(() -> {
            final List<Channel> all = PlaylistStore.loadChannels(this);
            final Set<String> favorites = Favorites.get(this);
            List<Channel> sourceFiltered = new ArrayList<>();
            for (Channel channel : all) {
                if (sourceId.isEmpty() || sourceId.equals(channel.sourceId)) sourceFiltered.add(channel);
            }
            final List<Channel> filtered = ChannelFilter.filter(sourceFiltered, mode, category, query, favorites);
            handler.post(() -> {
                if (isFinishing()) return;
                playlist.clear();
                playlist.addAll(filtered);
                if (playlist.isEmpty()) {
                    bufferingProgress.setVisibility(View.GONE);
                    showError("No channels found in this playlist.");
                    return;
                }
                if (index < 0 || index >= playlist.size()) {
                    index = 0;
                }
                initPlayer();
                loadCurrentChannel();
                if ("ACTION_PLAY_PAUSE".equals(notifAction)) {
                    togglePlayPause();
                } else if ("ACTION_NEXT".equals(notifAction)) {
                    nextChannel();
                } else if ("ACTION_PREV".equals(notifAction)) {
                    previousChannel();
                }
            });
        }).start();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!playlist.isEmpty() && player == null) {
            initPlayer();
            loadCurrentChannel();
        }
        if (statsVisible) handler.post(statsRunnable);
    }

    @Override
    protected void onStop() {
        releasePlayer();
        releaseVlc();
        releaseMulticastLock();
        useVlcEngine = false;
        super.onStop();
    }

    private final MediaPlayer.EventListener vlcEventListener = event -> {
        int type = event.type;
        if (type == MediaPlayer.Event.Playing) {
            applyRotationForVideo(vlcVideoWidth(), vlcVideoHeight());
            recordCurrentChannel();
            cancelLoadWatchdog();
            playbackStatusText.setText("LIVE · PLAYING");
            bufferingProgress.setVisibility(View.GONE);
            errorLayout.setVisibility(View.GONE);
            pausedText.setVisibility(View.GONE);
            syncPlayButton();
            if (!playlist.isEmpty() && index >= 0 && index < playlist.size()) {
                updateOverlayTexts(playlist.get(index));
            }
        } else if (type == MediaPlayer.Event.Buffering) {
            playbackStatusText.setText(event.getBuffering() >= 100f
                    ? "LIVE · READY" : "BUFFERING · VLC");
            bufferingProgress.setVisibility(event.getBuffering() >= 100f ? View.GONE : View.VISIBLE);
        } else if (type == MediaPlayer.Event.Paused) {
            pausedText.setVisibility(View.VISIBLE);
            syncPlayButton();
            showOverlay();
            handler.removeCallbacks(hideOverlayRunnable);
        } else if (type == MediaPlayer.Event.EncounteredError) {
            bufferingProgress.setVisibility(View.GONE);
            playbackStatusText.setText("VLC ERROR");
            String message = "VLC engine also could not play this stream.\n"
                    + "The stream may need provider activation, or it is not a playable media stream.";
            PlaybackLogger.write(this, message);
            showError(message);
        }
    };

    private void ensureVlc() {
        if (libVlc != null && vlcPlayer != null) {
            return;
        }
        try {
            ArrayList<String> options = new ArrayList<>();
            options.add("--network-caching=1500");
            options.add("--http-reconnect");
            libVlc = new LibVLC(this, options);
            vlcPlayer = new MediaPlayer(libVlc);
            vlcPlayer.attachViews(vlcLayout, null, false, false);
            vlcPlayer.setEventListener(vlcEventListener);
        } catch (Throwable t) {
            try {
                if (vlcPlayer != null) {
                    vlcPlayer.release();
                }
            } catch (Throwable ignored) {
            }
            try {
                if (libVlc != null) {
                    libVlc.release();
                }
            } catch (Throwable ignored) {
            }
            vlcPlayer = null;
            libVlc = null;
        }
    }

    private void releaseVlc() {
        if (vlcPlayer != null) {
            try {
                vlcPlayer.stop();
            vlcPlayer.detachViews();
            } catch (Exception ignored) {
            }
            vlcPlayer.release();
            vlcPlayer = null;
        }
        if (libVlc != null) {
            libVlc.release();
            libVlc = null;
        }
        if (vlcLayout != null) {
            vlcLayout.setVisibility(View.GONE);
        }
        if (playerView != null) {
            playerView.setVisibility(View.VISIBLE);
        }
    }

    private void acquireMulticastLockIfNeeded(Channel channel) {
        String lower = channel.url == null ? "" : channel.url.toLowerCase(Locale.US);
        if (!lower.startsWith("udp://") && !lower.startsWith("rtp://")) {
            return;
        }
        try {
            if (multicastLock == null) {
                WifiManager wifi = (WifiManager) getApplicationContext()
                        .getSystemService(WIFI_SERVICE);
                if (wifi != null) {
                    multicastLock = wifi.createMulticastLock("LiveTV");
                    multicastLock.setReferenceCounted(false);
                }
            }
            if (multicastLock != null && !multicastLock.isHeld()) {
                multicastLock.acquire();
            }
        } catch (Exception ignored) {
        }
    }

    private void releaseMulticastLock() {
        try {
            if (multicastLock != null && multicastLock.isHeld()) {
                multicastLock.release();
            }
        } catch (Exception ignored) {
        }
    }

    private String effectiveUserAgent(Channel channel) {
        if (channel.userAgent != null && !channel.userAgent.isEmpty()) {
            return channel.userAgent;
        }
        String settingsUa = Prefs.getUserAgent(this);
        return settingsUa.isEmpty() ? ottStyleUserAgent() : settingsUa;
    }

    private boolean hasExplicitUserAgent(Channel channel) {
        return (channel.userAgent != null && !channel.userAgent.trim().isEmpty())
                || !Prefs.getUserAgent(this).trim().isEmpty();
    }

    private void startVlcChannel(Channel channel) {
        boolean drmChannel = (channel.drmLicenseKey != null && !channel.drmLicenseKey.isEmpty())
                || (channel.drmType != null && !channel.drmType.isEmpty());
        if (drmChannel) {
            // VLC/FFmpeg here has no ClearKey/Widevine keys for this channel;
            // feeding it encrypted segments only shows green scrambled video.
            useVlcEngine = false;
            bufferingProgress.setVisibility(View.GONE);
            showError("This channel is DRM protected (ClearKey/Widevine). "
                    + "VLC cannot decrypt it — use the ExoPlayer engine "
                    + "(More options → ExoPlayer engine).");
            return;
        }
        ensureVlc();
        if (vlcPlayer == null || libVlc == null) {
            showError("VLC engine is unavailable on this device.");
            return;
        }
        if (player != null) {
            player.stop();
        }
        applyAspectRatio(Prefs.getAspectRatio(this));
        playerView.setVisibility(View.GONE);
        vlcLayout.setVisibility(View.VISIBLE);
        errorLayout.setVisibility(View.GONE);
        pausedText.setVisibility(View.GONE);
        bufferingProgress.setVisibility(View.VISIBLE);
        playbackStatusText.setText("CONNECTING · VLC");
        acquireMulticastLockIfNeeded(channel);
        try {
            Media media = new Media(libVlc, Uri.parse(channel.url));
            media.addOption(":http-user-agent=" + effectiveUserAgent(channel));
            if (channel.referer != null && !channel.referer.trim().isEmpty()) {
                media.addOption(":http-referrer=" + channel.referer.trim());
            }
            vlcPlayer.setMedia(media);
            media.release();
            vlcPlayer.play();
        } catch (Throwable e) {
            showError("VLC engine failed: " + e.getMessage());
            return;
        }
        updateOverlayTexts(channel);
        channelMetaText.setText(channelMetaText.getText() + "  •  Loading (VLC)...");
        showOverlay();
        scheduleHideOverlay();
        armLoadWatchdog();
    }

    private void initPlayer() {
        if (player != null) {
            return;
        }
        trackSelector = new DefaultTrackSelector(this);
        try {
            trackSelector.setParameters(trackSelector.buildUponParameters()
                    .setTunnelingEnabled(false));
        } catch (Exception ignored) {
        }
        applyVideoQuality(Prefs.getVideoQuality(this), false);
        DefaultLoadControl.Builder loadControlBuilder = new DefaultLoadControl.Builder();
        String bufferSize = Prefs.getBufferSize(this);
        if ("low".equals(bufferSize)) {
            loadControlBuilder.setBufferDurationsMs(1500, 8000, 1000, 1500);
        } else if ("high".equals(bufferSize)) {
            loadControlBuilder.setBufferDurationsMs(10000, 120000, 5000, 10000);
        } else {
            loadControlBuilder.setBufferDurationsMs(2500, 50000, 1500, 2500);
        }
        LoadControl loadControl = loadControlBuilder.build();
        player = new ExoPlayer.Builder(this)
                .setTrackSelector(trackSelector)
                .setLoadControl(loadControl)
                .build();
        playerView.setPlayer(player);
        player.addListener(new Player.Listener() {
            @Override
            public void onRenderedFirstFrame() {
                hasRenderedFirstFrame = true;
                applyRotationForVideo(videoWidth(), videoHeight());
                recordCurrentChannel();
                showPlaybackNotification(playlist.isEmpty() || index < 0 || index >= playlist.size()
                        ? null : playlist.get(index));
                preloadNextChannel();
                handler.removeCallbacks(firstFrameWatchdogRunnable);
                if (player != null) {
                    playbackStatusText.setText(player.isPlaying()
                            ? "LIVE · PLAYING" : "VIDEO READY · PAUSED");
                }
                PlaybackLogger.append(PlayerActivity.this, "Player.Listener confirmed rendered video frame.");
            }

            @Override
            public void onVideoSizeChanged(VideoSize videoSize) {
                applyRotationForVideo(videoSize.width, videoSize.height);
            }

            @Override
            public void onTracksChanged(Tracks tracks) {
                PlaybackLogger.append(PlayerActivity.this, "Tracks: " + describeTracks(tracks));
                if (player != null && player.getPlaybackState() == Player.STATE_READY
                        && !hasRenderedFirstFrame) {
                    updateReadyStatus(tracks);
                }
            }

            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                if (player == null || player.getPlaybackState() != Player.STATE_READY) {
                    return;
                }
                if (hasRenderedFirstFrame) {
                    playbackStatusText.setText(isPlaying ? "LIVE · VIDEO" : "VIDEO READY · PAUSED");
                } else {
                    updateReadyStatus(player.getCurrentTracks());
                }
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_BUFFERING) {
                    handler.removeCallbacks(firstFrameWatchdogRunnable);
                    hasRenderedFirstFrame = false;
                    bufferingProgress.setVisibility(View.VISIBLE);
                    playbackStatusText.setText("CONNECTING · "
                            + MediaSourceFactory.formatName(activeKind)
                            + " · " + (sourceAttempt + 1) + "/5"
                            + (player != null ? " · " + player.getBufferedPercentage() + "%" : ""));
                    if (Prefs.getAutoQuality(PlayerActivity.this)) {
                        int buffered = player.getBufferedPercentage();
                        if (buffered < 30) {
                            applyAutoQualityCap("480");
                        } else if (buffered < 60) {
                            applyAutoQualityCap("720");
                        } else {
                            applyAutoQualityCap("1080");
                        }
                    }
                } else {
                    bufferingProgress.setVisibility(View.GONE);
                }
                if (state == Player.STATE_READY) {
                    cancelLoadWatchdog();
                    hasRenderedFirstFrame = false;
                    updateReadyStatus(player.getCurrentTracks());
                    handler.removeCallbacks(firstFrameWatchdogRunnable);
                    handler.postDelayed(firstFrameWatchdogRunnable, 10000L);
                    PlaybackLogger.append(PlayerActivity.this,
                            "Playback ready (this does not confirm video output). Format="
                                    + MediaSourceFactory.formatName(activeKind)
                                    + "\nTracks: " + describeTracks(player.getCurrentTracks()));
                    errorLayout.setVisibility(View.GONE);
                    syncPlayButton();
                    if (!playlist.isEmpty() && index >= 0 && index < playlist.size()) {
                        updateOverlayTexts(playlist.get(index));
                    }
                }
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                handler.removeCallbacks(firstFrameWatchdogRunnable);
                bufferingProgress.setVisibility(View.GONE);
                Channel channel = playlist.isEmpty() || index < 0 || index >= playlist.size()
                        ? null : playlist.get(index);
                String diagnostics = "ExoPlayer attempt " + (sourceAttempt + 1) + "/5"
                        + "\nFormat: " + MediaSourceFactory.formatName(activeKind)
                        + "\nTransport: " + (usePlainHttp ? "Media3 HTTP" : "OkHttp")
                        + "\nUser-Agent source: " + userAgentSource(channel)
                        + "\n" + describeError(error);
                PlaybackLogger.append(PlayerActivity.this, diagnostics);
                if (tryRecoverFromError(error)) {
                    playbackStatusText.setText("RETRYING · " + (sourceAttempt + 1) + "/5");
                    return;
                }
                playbackStatusText.setText("STREAM ERROR");
                boolean drmChannel = channel != null
                        && ((channel.drmLicenseKey != null && !channel.drmLicenseKey.isEmpty())
                        || (channel.drmType != null && !channel.drmType.isEmpty()));
                String message = describeError(error) + (drmChannel
                        ? "\n\nThis channel needs ExoPlayer DRM. Close OTT Navigator fully, "
                        + "wait 1-2 minutes, then tap Reload."
                        : "\n\nTap More options → VLC Engine to try the VLC decoder "
                        + "(other formats/codecs, RTMP, UDP).");
                PlaybackLogger.write(PlayerActivity.this, message);
                showError(message);
            }
        });
    }

    private void updateReadyStatus(Tracks tracks) {
        boolean selectedVideo = false;
        boolean selectedAudio = false;
        boolean hasVideoTrack = false;
        boolean hasSupportedVideoTrack = false;
        for (Tracks.Group group : tracks.getGroups()) {
            if (group.getType() == C.TRACK_TYPE_VIDEO) {
                hasVideoTrack = true;
                for (int i = 0; i < group.length; i++) {
                    if (group.isTrackSupported(i)) hasSupportedVideoTrack = true;
                }
            }
            if (!group.isSelected()) continue;
            if (group.getType() == C.TRACK_TYPE_VIDEO) selectedVideo = true;
            if (group.getType() == C.TRACK_TYPE_AUDIO) selectedAudio = true;
        }
        if (!selectedVideo) {
            if (selectedAudio) playbackStatusText.setText("AUDIO ONLY · NO VIDEO TRACK");
            else if (hasVideoTrack && !hasSupportedVideoTrack) playbackStatusText.setText("VIDEO TRACK UNSUPPORTED");
            else if (hasVideoTrack) playbackStatusText.setText("VIDEO TRACK NOT SELECTED");
            else playbackStatusText.setText("READY · NO TRACK");
        } else {
            playbackStatusText.setText(player != null && player.isPlaying()
                    ? "LIVE · PLAYING" : "VIDEO READY · PAUSED");
        }
    }

    private void showPlayerOptions() {
        String timer = sleepDeadlineMs > System.currentTimeMillis()
                ? "Sleep timer · " + Math.max(1, (sleepDeadlineMs - System.currentTimeMillis() + 59999) / 60000) + " min left"
                : "Sleep timer";
        String speed = String.format(Locale.getDefault(), "%.2g×",
                player == null ? 1f : player.getPlaybackParameters().speed);
        String[] labels = {"Guide", "Audio track", "Video track", "Subtitles", "Video quality", "Aspect ratio",
                "Playback speed", statsVisible ? "Playback stats · On" : "Playback stats · Off", timer,
                "Picture in picture", "Screen rotation", "Reload stream", "Capture frame", "Share channel",
                useVlcEngine ? "Engine · VLC" : "Engine · ExoPlayer", audioOnly ? "Audio only · On" : "Audio only · Off",
                "Other playlist copy"};
        String[] details = {playlist.size() + " channels", "Choose language", "Choose resolution",
                "Choose or disable", Prefs.getVideoQuality(this).toUpperCase(Locale.US),
                Prefs.getAspectRatio(this).toUpperCase(Locale.US), speed,
                "Codec and buffer details", "Power-off timer", "Mini player", rotationLabel(Prefs.getRotationMode(this)),
                "Reconnect current channel", "Save current frame", "Send channel link", "Switch decoder",
                "Disable video playback", "Find same channel elsewhere"};

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setLayoutParams(new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, dp(490)));
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(dp(10), dp(4), dp(10), dp(4));
        for (int start = 0; start < labels.length; start += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowParams.bottomMargin = dp(7);
            for (int column = 0; column < 2 && start + column < labels.length; column++) {
                final int option = start + column;
                Button tile = new Button(this);
                tile.setText(labels[option] + "\n" + details[option]);
                tile.setAllCaps(false);
                tile.setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.START);
                tile.setPadding(dp(14), dp(8), dp(10), dp(8));
                tile.setTextColor(getColor(R.color.focus_text));
                tile.setTextSize(13);
                tile.setSingleLine(false);
                tile.setMaxLines(2);
                tile.setEllipsize(android.text.TextUtils.TruncateAt.END);
                tile.setBackgroundResource(R.drawable.bg_card);
                tile.setFocusable(true);
                LinearLayout.LayoutParams tileParams = new LinearLayout.LayoutParams(0, dp(66), 1f);
                tileParams.setMarginEnd(dp(5));
                row.addView(tile, tileParams);
                tile.setOnClickListener(v -> {
                    if (playerOptionsDialog != null) playerOptionsDialog.dismiss();
                    handlePlayerOption(option);
                });
            }
            rows.addView(row, rowParams);
        }
        scroll.addView(rows);
        playerOptionsDialog = new AlertDialog.Builder(this)
                .setTitle("Player options")
                .setView(scroll)
                .setNegativeButton("Close", null)
                .create();
        playerOptionsDialog.show();
    }

    private AlertDialog playerOptionsDialog;

    private void handlePlayerOption(int which) {
        if (which == 0) showChannelGuide();
        else if (which == 1) showTrackPicker(C.TRACK_TYPE_AUDIO, false);
        else if (which == 2) showTrackPicker(C.TRACK_TYPE_VIDEO, false);
        else if (which == 3) showTrackPicker(C.TRACK_TYPE_TEXT, true);
        else if (which == 4) showVideoQualityPicker();
        else if (which == 5) showAspectRatioPicker();
        else if (which == 6) showPlaybackSpeedPicker();
        else if (which == 7) setStatsVisible(!statsVisible);
        else if (which == 8) showSleepTimerPicker();
        else if (which == 9) enterPictureInPicture();
        else if (which == 10) cycleRotationMode();
        else if (which == 11) reloadStream();
        else if (which == 12) captureFrame();
        else if (which == 13) shareChannel();
        else if (which == 14) {
            useVlcEngine = !useVlcEngine;
            if (!playlist.isEmpty()) loadCurrentChannel();
        } else if (which == 15) toggleAudioOnly();
        else showOtherPlaylistCopies();
    }

    private void showOtherPlaylistCopies() {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size()) return;
        Channel current = playlist.get(index);
        Toast.makeText(this, "Checking your other playlists…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            List<Channel> all = PlaylistStore.loadChannels(this);
            ArrayList<Channel> matches = new ArrayList<>();
            String normalizedName = normalizeChannelName(current.name);
            for (Channel candidate : all) {
                if (candidate.url.equals(current.url)) continue;
                if (candidate.sourceId.equals(current.sourceId)) continue;
                boolean sameId = !current.tvgId.isEmpty() && current.tvgId.equalsIgnoreCase(candidate.tvgId);
                boolean sameName = !normalizedName.isEmpty()
                        && normalizedName.equals(normalizeChannelName(candidate.name));
                if (sameId || sameName) matches.add(candidate);
            }
            matches.sort((left, right) -> {
                int sourceOrder = left.sourceName.compareToIgnoreCase(right.sourceName);
                return sourceOrder != 0 ? sourceOrder : left.name.compareToIgnoreCase(right.name);
            });
            handler.post(() -> {
                if (isFinishing()) return;
                if (matches.isEmpty()) {
                    Toast.makeText(this, "No matching channel copy found in other playlists",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                String[] labels = new String[matches.size()];
                for (int i = 0; i < matches.size(); i++) {
                    Channel candidate = matches.get(i);
                    String source = candidate.sourceName.isEmpty() ? "Other playlist" : candidate.sourceName;
                    String group = candidate.group.isEmpty() ? "" : " · " + candidate.group;
                    labels[i] = candidate.name + "\n" + source + group;
                }
                new AlertDialog.Builder(this).setTitle("Try another playlist copy")
                        .setItems(labels, (dialog, which) -> playPlaylistCopy(matches.get(which), all))
                        .setNegativeButton("Cancel", null).show();
            });
        }).start();
    }

    private String normalizeChannelName(String name) {
        if (name == null) return "";
        return name.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private void playPlaylistCopy(Channel channel, List<Channel> all) {
        int sourceIndex = 0;
        boolean found = false;
        for (Channel candidate : all) {
            if (!channel.sourceId.equals(candidate.sourceId)) continue;
            if (channel.url.equals(candidate.url)) { found = true; break; }
            sourceIndex++;
        }
        if (!found) {
            Toast.makeText(this, "That playlist copy is no longer available", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra(EXTRA_MODE, ChannelFilter.MODE_ALL);
        intent.putExtra(EXTRA_INDEX, sourceIndex);
        intent.putExtra(EXTRA_SOURCE_ID, channel.sourceId);
        startActivity(intent);
        finish();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private boolean isTvMode() {
        return "tv".equals(Prefs.getDeviceMode(this));
    }

    private void applyRotationForVideo(int width, int height) {
        if (isInPictureInPictureMode()) {
            return;
        }
        if (isTvMode()) {
            try {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
            } catch (Exception ignored) {
            }
            return;
        }
        String rotationMode = Prefs.getRotationMode(this);
        int orientation;
        if ("landscape".equals(rotationMode)) {
            orientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
        } else if ("portrait".equals(rotationMode)) {
            orientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT;
        } else if ("free".equals(rotationMode)) {
            orientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        } else {
            orientation = height > width
                    ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
        }
        try {
            setRequestedOrientation(orientation);
        } catch (Exception ignored) {
        }
    }

    private String rotationLabel(String value) {
        if ("landscape".equals(value)) return "Landscape";
        if ("portrait".equals(value)) return "Portrait";
        if ("free".equals(value)) return "Free";
        return "Auto";
    }

    private void updateRotateButton() {
        if (btnRotateScreen == null) return;
        String mode = Prefs.getRotationMode(this);
        String shortLabel = "landscape".equals(mode) ? "Land"
                : "portrait".equals(mode) ? "Port"
                : "free".equals(mode) ? "Free" : "Auto";
        btnRotateScreen.setText("⟳  " + shortLabel);
    }

    private void cycleRotationMode() {
        String current = Prefs.getRotationMode(this);
        String next;
        if ("auto".equals(current)) next = "landscape";
        else if ("landscape".equals(current)) next = "portrait";
        else if ("portrait".equals(current)) next = "free";
        else next = "auto";
        Prefs.setRotationMode(this, next);
        updateRotateButton();
        applyRotationForVideo(videoWidth(), videoHeight());
        Toast.makeText(this, "Screen rotation: " + rotationLabel(next),
                Toast.LENGTH_SHORT).show();
    }

    private int videoWidth() {
        if (useVlcEngine) return vlcVideoWidth();
        if (player == null) return 0;
        try {
            return player.getVideoSize().width;
        } catch (Exception ignored) {
            return 0;
        }
    }

    private int videoHeight() {
        if (useVlcEngine) return vlcVideoHeight();
        if (player == null) return 0;
        try {
            return player.getVideoSize().height;
        } catch (Exception ignored) {
            return 0;
        }
    }

    private int vlcVideoWidth() {
        // LibVLC 3.6 exposes no video size; 0x0 makes Auto rotation pick landscape.
        return 0;
    }

    private int vlcVideoHeight() {
        return 0;
    }

    private void reloadStream() {
        if (playlist.isEmpty()) return;
        loadCurrentChannel();
        showOverlay();
        scheduleHideOverlay();
        Toast.makeText(this, "Reloading stream", Toast.LENGTH_SHORT).show();
    }

    private void shareChannel() {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size()) return;
        Channel channel = playlist.get(index);
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_SUBJECT, channel.name);
        intent.putExtra(Intent.EXTRA_TEXT, channel.name + "\n" + channel.url);
        try {
            startActivity(Intent.createChooser(intent, "Share channel"));
        } catch (ActivityNotFoundException error) {
            Toast.makeText(this, "No app available to share with", Toast.LENGTH_SHORT).show();
        }
    }

    private void captureFrame() {
        View source = useVlcEngine ? vlcLayout : playerView;
        if (source == null || source.getWidth() == 0 || source.getHeight() == 0) {
            Toast.makeText(this, "Video is not ready to capture yet", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Bitmap bitmap = Bitmap.createBitmap(source.getWidth(), source.getHeight(),
                    Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            source.draw(canvas);
            File dir = new File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "LiveTV");
            if (!dir.exists()) dir.mkdirs();
            File out = new File(dir, "LiveTV_" + System.currentTimeMillis() + ".png");
            FileOutputStream stream = new FileOutputStream(out);
            try {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
            } finally {
                stream.close();
            }
            bitmap.recycle();
            Toast.makeText(this, "Frame saved: " + out.getAbsolutePath(),
                    Toast.LENGTH_LONG).show();
        } catch (Exception error) {
            Toast.makeText(this, "Capture failed: " + error.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void toggleAudioOnly() {
        audioOnly = !audioOnly;
        if (trackSelector != null) {
            try {
                trackSelector.setParameters(trackSelector.buildUponParameters()
                        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly));
            } catch (Exception ignored) {
            }
        }
        Toast.makeText(this, audioOnly ? "Audio only on" : "Audio only off",
                Toast.LENGTH_SHORT).show();
    }

    private void enterPictureInPicture() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Toast.makeText(this, "Picture in picture needs Android 8 or later", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            PictureInPictureParams params = new PictureInPictureParams.Builder()
                    .setAspectRatio(new Rational(16, 9)).build();
            enterPictureInPictureMode(params);
        } catch (RuntimeException error) {
            Toast.makeText(this, "Picture in picture is unavailable on this device", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean inPip, Configuration newConfig) {
        super.onPictureInPictureModeChanged(inPip, newConfig);
        if (topInfo != null) topInfo.setVisibility(inPip ? View.GONE : View.VISIBLE);
        if (bottomInfo != null) bottomInfo.setVisibility(inPip ? View.GONE : View.VISIBLE);
        if (scrimTop != null) scrimTop.setVisibility(inPip ? View.GONE : View.VISIBLE);
        if (scrimBottom != null) scrimBottom.setVisibility(inPip ? View.GONE : View.VISIBLE);
        View touchLayer = findViewById(R.id.touchLayer);
        if (touchLayer != null) touchLayer.setVisibility(inPip ? View.GONE : View.VISIBLE);
        if (!inPip) scheduleHideOverlay();
    }

    private void showChannelGuide() {
        if (playlist.isEmpty()) return;
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        panel.setPadding(pad, pad / 2, pad, 0);
        EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setHint("Search channels");
        search.setTextSize(16f);
        panel.addView(search, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        ListView list = new ListView(this);
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                Math.round(520 * getResources().getDisplayMetrics().density));
        panel.addView(list, listParams);

        ArrayList<Integer> visibleIndices = new ArrayList<>();
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, new ArrayList<>());
        list.setAdapter(adapter);
        Runnable filter = () -> {
            String queryText = search.getText().toString().trim().toLowerCase(Locale.US);
            adapter.clear();
            visibleIndices.clear();
            for (int i = 0; i < playlist.size(); i++) {
                Channel channel = playlist.get(i);
                String searchable = (channel.name + " " + channel.group + " " + channel.sourceName)
                        .toLowerCase(Locale.US);
                if (!queryText.isEmpty() && !searchable.contains(queryText)) continue;
                visibleIndices.add(i);
                String row = String.format(Locale.US, "%03d  ·  %s", i + 1, channel.name);
                if (channel.group != null && !channel.group.trim().isEmpty()) row += "\n" + channel.group;
                if (i == index) row = "▶  " + row;
                adapter.add(row);
            }
            adapter.notifyDataSetChanged();
        };
        filter.run();
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { filter.run(); }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });
        AlertDialog guide = new AlertDialog.Builder(this)
                .setTitle("Channel guide · " + playlist.size())
                .setView(panel)
                .setNegativeButton("Close", null)
                .create();
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= visibleIndices.size()) return;
            index = visibleIndices.get(position);
            guide.dismiss();
            loadCurrentChannel();
        });
        guide.show();
    }

    private void showTrackPicker(int type, boolean allowOff) {
        if (useVlcEngine) {
            showVlcTrackPicker(type, allowOff);
            return;
        }
        if (player == null) {
            return;
        }
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Tracks.Group> groups = new ArrayList<>();
        ArrayList<Integer> trackIndices = new ArrayList<>();
        if (allowOff) labels.add("Off");
        for (Tracks.Group group : player.getCurrentTracks().getGroups()) {
            if (group.getType() != type) continue;
            for (int i = 0; i < group.length; i++) {
                if (!group.isTrackSupported(i)) continue;
                Format format = group.getTrackFormat(i);
                String language = format.language == null || format.language.isEmpty()
                        ? "Unknown language" : Locale.forLanguageTag(format.language).getDisplayName();
                String codec = format.label;
                if (codec == null || codec.isEmpty()) codec = format.codecs;
                String label = language;
                if (type == C.TRACK_TYPE_VIDEO && format.width > 0 && format.height > 0) {
                    label = format.width + "×" + format.height + " · " + label;
                    if (format.frameRate > 0) label += " · " + Math.round(format.frameRate) + " fps";
                }
                if (codec != null && !codec.isEmpty()) label += " · " + codec;
                if (group.isTrackSelected(i)) label += "  ✓";
                labels.add(label);
                groups.add(group);
                trackIndices.add(i);
            }
        }
        if (labels.isEmpty() || (allowOff && labels.size() == 1)) {
            String empty = type == C.TRACK_TYPE_AUDIO ? "No alternate audio tracks"
                    : type == C.TRACK_TYPE_VIDEO ? "No alternate video tracks" : "No subtitles available";
            Toast.makeText(this, empty,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        String title = type == C.TRACK_TYPE_AUDIO ? "Audio track"
                : type == C.TRACK_TYPE_VIDEO ? "Video track" : "Subtitles";
        new AlertDialog.Builder(this).setTitle(title)
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    TrackSelectionParameters.Builder params = trackSelector.buildUponParameters();
                    params.clearOverridesOfType(type);
                    if (!(allowOff && which == 0)) {
                        int offset = allowOff ? 1 : 0;
                        Tracks.Group group = groups.get(which - offset);
                        int trackIndex = trackIndices.get(which - offset);
                        params.setTrackTypeDisabled(type, false)
                                .setOverrideForType(new TrackSelectionOverride(
                                        group.getMediaTrackGroup(), trackIndex));
                    } else {
                        params.setTrackTypeDisabled(type, true);
                    }
                    trackSelector.setParameters(params.build());
                    PlaybackLogger.append(this, title + " selection changed to " + labels.get(which));
                }).show();
    }

    private void showVlcTrackPicker(int type, boolean allowOff) {
        if (vlcPlayer == null) {
            Toast.makeText(this, "VLC is not ready yet", Toast.LENGTH_SHORT).show();
            return;
        }
        MediaPlayer.TrackDescription[] tracks;
        int selected;
        if (type == C.TRACK_TYPE_AUDIO) {
            tracks = vlcPlayer.getAudioTracks();
            selected = vlcPlayer.getAudioTrack();
        } else if (type == C.TRACK_TYPE_VIDEO) {
            tracks = vlcPlayer.getVideoTracks();
            selected = vlcPlayer.getVideoTrack();
        } else {
            tracks = vlcPlayer.getSpuTracks();
            selected = vlcPlayer.getSpuTrack();
        }
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Integer> ids = new ArrayList<>();
        if (allowOff) { labels.add("Off"); ids.add(-1); }
        if (tracks != null) {
            for (MediaPlayer.TrackDescription track : tracks) {
                if (track.id < 0) continue;
                labels.add(track.name + (track.id == selected ? "  ✓" : ""));
                ids.add(track.id);
            }
        }
        if (labels.isEmpty() || (allowOff && labels.size() == 1)) {
            Toast.makeText(this, "No alternate tracks available", Toast.LENGTH_SHORT).show();
            return;
        }
        String title = type == C.TRACK_TYPE_AUDIO ? "Audio track"
                : type == C.TRACK_TYPE_VIDEO ? "Video track" : "Subtitles";
        new AlertDialog.Builder(this).setTitle(title)
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    int id = ids.get(which);
                    if (type == C.TRACK_TYPE_AUDIO) vlcPlayer.setAudioTrack(id);
                    else if (type == C.TRACK_TYPE_VIDEO) vlcPlayer.setVideoTrack(id);
                    else vlcPlayer.setSpuTrack(id);
                }).show();
    }

    private void showVideoQualityPicker() {
        String[] labels = {"Auto · best available", "2160p · 4K", "1080p · Full HD",
                "720p · HD", "480p · SD", "360p · Data saver"};
        String[] values = {"auto", "2160", "1080", "720", "480", "360"};
        new AlertDialog.Builder(this).setTitle("Maximum video quality")
                .setSingleChoiceItems(labels, qualityIndex(Prefs.getVideoQuality(this)), (dialog, which) -> {
                    String value = values[which];
                    Prefs.setVideoQuality(this, value);
                    applyVideoQuality(value, true);
                    dialog.dismiss();
                }).setNegativeButton("Cancel", null).show();
    }

    private int qualityIndex(String value) {
        if ("2160".equals(value)) return 1;
        if ("1080".equals(value)) return 2;
        if ("720".equals(value)) return 3;
        if ("480".equals(value)) return 4;
        if ("360".equals(value)) return 5;
        return 0;
    }

    private void applyVideoQuality(String value, boolean notify) {
        if (trackSelector == null) return;
        TrackSelectionParameters.Builder params = trackSelector.buildUponParameters();
        params.clearOverridesOfType(C.TRACK_TYPE_VIDEO);
        if (value == null || "auto".equals(value)) {
            params.clearVideoSizeConstraints();
        } else {
            try {
                int height = Integer.parseInt(value);
                params.setMaxVideoSize(height * 16 / 9, height);
            } catch (NumberFormatException ignored) {
                params.clearVideoSizeConstraints();
            }
        }
        trackSelector.setParameters(params.build());
        if (notify) Toast.makeText(this, "Video quality cap updated", Toast.LENGTH_SHORT).show();
    }

    private void applyAutoQualityCap(String height) {
        if (trackSelector == null) return;
        TrackSelectionParameters.Builder params = trackSelector.buildUponParameters();
        params.clearOverridesOfType(C.TRACK_TYPE_VIDEO);
        try {
            int h = Integer.parseInt(height);
            params.setMaxVideoSize(h * 16 / 9, h);
        } catch (NumberFormatException ignored) {
            params.clearVideoSizeConstraints();
        }
        trackSelector.setParameters(params.build());
    }

    private void showAspectRatioPicker() {
        String[] labels = {"Fit · show full picture", "Fill · stretch to screen", "Zoom · crop edges"};
        String[] values = {"fit", "fill", "zoom"};
        int selected = "fill".equals(Prefs.getAspectRatio(this)) ? 1
                : "zoom".equals(Prefs.getAspectRatio(this)) ? 2 : 0;
        new AlertDialog.Builder(this).setTitle("Aspect ratio")
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    Prefs.setAspectRatio(this, values[which]);
                    applyAspectRatio(values[which]);
                    dialog.dismiss();
                }).setNegativeButton("Cancel", null).show();
    }

    private void showPlaybackSpeedPicker() {
        float current = player != null ? player.getPlaybackParameters().speed : 1f;
        String[] labels = {"0.5×", "0.75×", "Normal · 1×", "1.25×", "1.5×", "1.75×", "2×"};
        float[] speeds = {0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f};
        int selected = 2;
        for (int i = 0; i < speeds.length; i++) {
            if (Math.abs(speeds[i] - current) < 0.01f) selected = i;
        }
        new AlertDialog.Builder(this).setTitle("Playback speed")
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    if (useVlcEngine && vlcPlayer != null) vlcPlayer.setRate(speeds[which]);
                    else if (player != null) player.setPlaybackSpeed(speeds[which]);
                    dialog.dismiss();
                }).setNegativeButton("Cancel", null).show();
    }

    private void applyAspectRatio(String value) {
        if (vlcPlayer != null) {
            vlcPlayer.setAspectRatio(null);
            if ("fill".equals(value)) {
                vlcPlayer.setVideoScale(MediaPlayer.ScaleType.SURFACE_FILL);
            } else if ("zoom".equals(value)) {
                vlcPlayer.setVideoScale(MediaPlayer.ScaleType.SURFACE_FIT_SCREEN);
            } else {
                vlcPlayer.setVideoScale(MediaPlayer.ScaleType.SURFACE_BEST_FIT);
            }
        }
        if (playerView == null) return;
        int resizeMode = "fill".equals(value) ? AspectRatioFrameLayout.RESIZE_MODE_FILL
                : "zoom".equals(value) ? AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                : AspectRatioFrameLayout.RESIZE_MODE_FIT;
        playerView.setResizeMode(resizeMode);
    }

    private void setStatsVisible(boolean visible) {
        statsVisible = visible;
        playbackStatsText.setVisibility(visible ? View.VISIBLE : View.GONE);
        handler.removeCallbacks(statsRunnable);
        if (visible) {
            updatePlaybackStats();
            handler.post(statsRunnable);
            showOverlay();
        }
    }

    private void updatePlaybackStats() {
        String video = "Video: —";
        String audio = "Audio: —";
        String buffered = "Buffer: —";
        if (player != null) {
            Format vf = player.getVideoFormat();
            if (vf != null) {
                String codec = vf.codecs == null ? vf.sampleMimeType : vf.codecs;
                video = "Video: " + (codec == null ? "track" : codec)
                        + (vf.width > 0 && vf.height > 0 ? " · " + vf.width + "×" + vf.height : "");
            }
            Format af = player.getAudioFormat();
            if (af != null) {
                String codec = af.codecs == null ? af.sampleMimeType : af.codecs;
                audio = "Audio: " + (codec == null ? "track" : codec)
                        + (af.channelCount > 0 ? " · " + af.channelCount + " ch" : "");
            }
            buffered = "Buffer: " + Math.max(0L, player.getTotalBufferedDuration() / 1000L) + " sec";
        } else if (vlcPlayer != null) {
            video = "Engine: VLC software decoder";
            buffered = "State: " + (vlcPlayer.isPlaying() ? "playing" : "paused/loading");
        }
        playbackStatsText.setText(video + "\n" + audio + "\n" + buffered);
    }

    private void showSleepTimerPicker() {
        String[] labels = {"Off", "15 minutes", "30 minutes", "45 minutes", "60 minutes", "90 minutes"};
        int[] minutes = {0, 15, 30, 45, 60, 90};
        new AlertDialog.Builder(this).setTitle("Sleep timer")
                .setItems(labels, (dialog, which) -> {
                    handler.removeCallbacks(sleepTimerRunnable);
                    if (minutes[which] == 0) {
                        sleepDeadlineMs = 0L;
                        Toast.makeText(this, "Sleep timer off", Toast.LENGTH_SHORT).show();
                    } else {
                        sleepDeadlineMs = System.currentTimeMillis() + minutes[which] * 60000L;
                        handler.postDelayed(sleepTimerRunnable, minutes[which] * 60000L);
                        Toast.makeText(this, "Playback will pause in " + minutes[which] + " minutes",
                                Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    private String describeTracks(Tracks tracks) {
        StringBuilder details = new StringBuilder();
        for (Tracks.Group group : tracks.getGroups()) {
            String type;
            if (group.getType() == C.TRACK_TYPE_AUDIO) type = "audio";
            else if (group.getType() == C.TRACK_TYPE_VIDEO) type = "video";
            else if (group.getType() == C.TRACK_TYPE_TEXT) type = "text";
            else type = "other";
            for (int i = 0; i < group.length; i++) {
                Format format = group.getTrackFormat(i);
                if (details.length() > 0) details.append("; ");
                details.append(type).append("=")
                        .append(format.codecs == null ? format.sampleMimeType : format.codecs)
                        .append(" selected=").append(group.isTrackSelected(i))
                        .append(" supported=").append(group.isTrackSupported(i));
                if (group.getType() == C.TRACK_TYPE_VIDEO && format.width > 0 && format.height > 0) {
                    details.append(" ").append(format.width).append("x").append(format.height);
                }
            }
        }
        return details.length() == 0 ? "no track groups" : details.toString();
    }

    private void onFirstFrameTimeout() {
        if (isFinishing() || player == null || useVlcEngine || hasRenderedFirstFrame
                || player.getPlaybackState() != Player.STATE_READY) return;
        Tracks currentTracks = player.getCurrentTracks();
        String tracks = describeTracks(currentTracks);
        boolean selectedVideo = false;
        for (Tracks.Group group : currentTracks.getGroups()) {
            if (group.getType() == C.TRACK_TYPE_VIDEO && group.isSelected()) {
                selectedVideo = true;
                break;
            }
        }
        if (!selectedVideo) {
            updateReadyStatus(currentTracks);
            String message = tracks.equals("no track groups")
                    ? "This playlist entry returned no audio or video tracks. It may be an activation/info entry, not a playable channel. Try Next CH. If other channels show this too, check playlist activation and access with your provider."
                    : "This entry has no selected video track. Try Next CH; the stream may be audio-only.";
            errorText.setText(message);
            errorLayout.setVisibility(View.VISIBLE);
            if (btnExternalPlayer != null) btnExternalPlayer.setVisibility(View.VISIBLE);
            if (btnVlcPlayer != null) btnVlcPlayer.setVisibility(View.VISIBLE);
            PlaybackLogger.append(this, "No video track selected after READY. " + tracks
                    + "\n" + message);
            return;
        }
        playbackStatusText.setText("NO VIDEO FRAME · " + MediaSourceFactory.formatName(activeKind));
        PlaybackLogger.append(this, "No video frame rendered 10 seconds after READY. " + tracks
                + "\nPossible causes: stream sends no decodable frame, or decoder/surface failed.");
    }

    private void applyTrackDisabling() {
        if (trackSelector == null) {
            return;
        }
        trackSelector.setParameters(trackSelector.buildUponParameters()
                .setRendererDisabled(C.TRACK_TYPE_AUDIO, disabledAudio)
                .setRendererDisabled(C.TRACK_TYPE_VIDEO, disabledVideo));
    }

    private static String allMessages(Throwable error) {
        StringBuilder messages = new StringBuilder();
        Throwable cause = error;
        while (cause != null) {
            String message = cause.getMessage();
            if (message != null && !message.isEmpty()) {
                if (messages.length() > 0) {
                    messages.append(" | ");
                }
                messages.append(message);
            }
            String className = cause.getClass().getSimpleName();
            if (messages.length() > 0) {
                messages.append(" [").append(className).append("]");
            }
            cause = cause.getCause();
        }
        return messages.toString();
    }

    private static boolean isDecoderError(PlaybackException error) {
        Throwable cause = error;
        while (cause != null) {
            String className = cause.getClass().getSimpleName();
            if (className.contains("DecoderInit") || className.contains("DecoderException")) {
                return true;
            }
            String message = cause.getMessage();
            if (message != null && (message.contains("No suitable decoders")
                    || message.contains("Decoder init failed"))) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private boolean tryRecoverFromError(PlaybackException error) {
        if (player == null || playlist.isEmpty() || index < 0 || index >= playlist.size()) {
            return false;
        }
        Channel channel = playlist.get(index);

        // If the device has no decoder for this stream's audio/video codec,
        // switch to the VLC software engine which decodes most formats.
        if (isDecoderError(error) && !useVlcEngine
                && !"exo".equals(Prefs.getPlaybackEngine(this))) {
            try {
                useVlcEngine = true;
                startVlcChannel(channel);
                if (vlcPlayer != null) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
            useVlcEngine = false;
            // VLC failed to start; fall through to track-disable retry below.
        }
        if (isDecoderError(error)) {
            String detail = allMessages(error).toLowerCase(Locale.US);
            int audioPos = detail.indexOf("audio");
            int videoPos = detail.indexOf("video");
            boolean wantAudio;
            if (audioPos >= 0 && videoPos >= 0) {
                wantAudio = audioPos < videoPos;
            } else {
                wantAudio = audioPos >= 0;
            }
            if (wantAudio && !disabledAudio) {
                disabledAudio = true;
                applyTrackDisabling();
                restartSource();
                return true;
            }
            if (!wantAudio && !disabledVideo) {
                disabledVideo = true;
                applyTrackDisabling();
                restartSource();
                return true;
            }
            if (!disabledAudio) {
                disabledAudio = true;
                applyTrackDisabling();
                restartSource();
                return true;
            }
            if (!disabledVideo) {
                disabledVideo = true;
                applyTrackDisabling();
                restartSource();
                return true;
            }
        }

        return advanceSourceAttempt();
    }

    private List<Integer> attemptKinds(Channel channel) {
        List<Integer> kinds = new ArrayList<>();
        int[] order = {initialKind, MediaSourceFactory.alternateKind(initialKind),
                MediaSourceFactory.KIND_PROGRESSIVE, MediaSourceFactory.KIND_HLS,
                MediaSourceFactory.KIND_DASH};
        boolean drm = channel != null
                && ((channel.drmLicenseKey != null && !channel.drmLicenseKey.isEmpty())
                || (channel.drmType != null && !channel.drmType.isEmpty()));
        if (drm) {
            // DRM channels can only ever play with their real container;
            // other containers just produce misleading parser errors.
            kinds.add(initialKind);
            return kinds;
        }
        for (int kind : order) {
            // Encrypted segments can never play as plain progressive media.
            if (drm && kind == MediaSourceFactory.KIND_PROGRESSIVE) continue;
            if (!kinds.contains(kind)) kinds.add(kind);
        }
        return kinds;
    }

    private boolean advanceSourceAttempt() {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size()) {
            return false;
        }
        List<Integer> kinds = attemptKinds(playlist.get(index));
        int next = sourceAttempt + 1;
        int maxAttempts = kinds.size() == 1 ? 3 : 5;
        if (next >= maxAttempts || (next >= kinds.size() && kinds.size() > 1)) {
            // Try the next failover URL before giving up on this channel.
            if (currentFailovers != null && !currentFailovers.isEmpty()
                    && failoverIndex < currentFailovers.size() - 1) {
                failoverIndex++;
                String failoverUrl = currentFailovers.get(failoverIndex);
                Channel current = playlist.get(index);
                Channel switched = new Channel(current.name, failoverUrl, current.logo,
                        current.group, current.tvgId, current.userAgent, current.referer,
                        current.headers, current.manifestType, current.drmType,
                        current.drmLicenseKey, current.drmLicenseData, current.drmHeaders,
                        current.sourceId, current.sourceName, current.failoverUrls);
                playlist.set(index, switched);
                sourceAttempt = 0;
                disabledAudio = false;
                disabledVideo = false;
                applyTrackDisabling();
                restartSource();
                return true;
            }
            return false;
        }
        sourceAttempt = next;
        activeKind = kinds.get(Math.min(next, kinds.size() - 1));
        usePlainHttp = sourceAttempt % 2 == 0;
        if (!hasExplicitUserAgent(playlist.get(index))) {
            if (sourceAttempt == 2) activeUserAgent = defaultUserAgent();
            else if (sourceAttempt == 3) activeUserAgent = tiviMateStyleUserAgent();
            else if (sourceAttempt == 4) activeUserAgent = FALLBACK_UA_2;
        }
        restartSource();
        return true;
    }

    private void armLoadWatchdog() {
        handler.removeCallbacks(loadWatchdogRunnable);
        handler.postDelayed(loadWatchdogRunnable, 15000L);
    }

    private void cancelLoadWatchdog() {
        handler.removeCallbacks(loadWatchdogRunnable);
    }

    private void onLoadTimeout() {
        if (isFinishing() || playlist.isEmpty() || index < 0 || index >= playlist.size()) {
            return;
        }
        if (useVlcEngine) {
            String message = "VLC loading timed out. This stream may need provider activation, "
                    + "or it is not a playable media stream.";
            PlaybackLogger.append(this, "VLC load timeout.\n" + message);
            showError(message);
            return;
        }
        if (!advanceSourceAttempt()) {
            String message = "Loading timed out after trying all formats/User-Agents.\n"
                    + "Tap VLC Engine below, or check provider activation for this playlist.";
            PlaybackLogger.append(this, "All playback attempts timed out.\n" + message);
            showError(message);
        }
    }

    private void restartSource() {
        errorLayout.setVisibility(View.GONE);
        bufferingProgress.setVisibility(View.VISIBLE);
        startCurrentSource();
    }

    private String describeError(PlaybackException error) {
        String detail = allMessages(error);
        StringBuilder out = new StringBuilder();
        out.append("Cannot play this channel.");
        if (!detail.isEmpty()) {
            String shown = detail.length() > 220 ? detail.substring(0, 220) + "…" : detail;
            out.append("\n").append(shown);
        }
        String failingUrl = redactedErrorUrl(error);
        if (failingUrl != null) {
            out.append("\nFailing request: ").append(failingUrl);
        }
        if (isDecoderError(error)) {
            out.append("\nThis device appears to have no decoder for this video/audio format.");
        } else if (detail.contains("543")) {
            out.append("\nServer returned custom code 543 (panel refusal - usually player "
                    + "User-Agent identity, connection limit, or device binding). "
                    + "Close OTT Navigator fully, wait 1-2 minutes, then try again.");
        } else if (detail.contains("403") || detail.contains("401")) {
            out.append("\nServer blocked this stream (401/403). "
                    + "Provider activation, subscription, or a specific User-Agent may be required.");
        } else if (detail.contains("404")) {
            out.append("\nStream link looks expired or wrong on the server.");
        } else if (detail.contains("UnrecognizedMediaFormat")
                || detail.contains("unrecognized") || detail.contains("None of the available extractors")) {
            out.append("\nStream format was not recognized by the player.");
        }
        return out.toString();
    }

    private String redactedErrorUrl(PlaybackException error) {
        Throwable cause = error;
        while (cause != null) {
            if ("InvalidResponseCodeException".equals(cause.getClass().getSimpleName())) {
                String raw = readStringFieldReflectively(cause, "url");
                if (raw == null) {
                    raw = readStringFieldReflectively(cause, "mUrl");
                }
                if (raw != null) {
                    return redactUrl(raw);
                }
            }
            cause = cause.getCause();
        }
        return null;
    }

    private String readStringFieldReflectively(Object target, String fieldName) {
        try {
            java.lang.reflect.Field field = target.getClass().getField(fieldName);
            Object value = field.get(target);
            return value == null ? null : value.toString();
        } catch (Exception ignored) {
            return null;
        }
    }

    private String redactUrl(String raw) {
        try {
            Uri uri = Uri.parse(raw);
            String scheme = uri.getScheme() == null ? "http" : uri.getScheme();
            String host = uri.getHost() == null ? "?" : uri.getHost();
            String port = uri.getPort() > 0 ? ":" + uri.getPort() : "";
            String path = uri.getPath() == null ? "" : uri.getPath();
            String last = "";
            int slash = path.lastIndexOf('/');
            if (slash >= 0 && slash < path.length() - 1) {
                last = path.substring(slash + 1);
            }
            StringBuilder queryKeys = new StringBuilder();
            if (uri.getQuery() != null) {
                for (String pair : uri.getQuery().split("&")) {
                    int eq = pair.indexOf('=');
                    if (eq > 0) {
                        if (queryKeys.length() > 0) {
                            queryKeys.append(",");
                        }
                        queryKeys.append(pair.substring(0, eq));
                    }
                }
            }
            StringBuilder out = new StringBuilder();
            out.append(scheme).append("://").append(host).append(port)
                    .append("/•••/").append(last);
            if (queryKeys.length() > 0) {
                out.append("?").append(queryKeys).append("=•••");
            }
            return out.toString();
        } catch (Exception e) {
            return "(url unavailable)";
        }
    }

    /* ---------- Playback Notification (TV remote control from notification) ---------- */
    private static final String NOTIF_CHANNEL = "livetv_playback";
    private static final int NOTIF_ID = 1001;

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(NOTIF_CHANNEL,
                    "LiveTV Playback", NotificationManager.IMPORTANCE_LOW);
            channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(channel);
        }
    }

    private void showPlaybackNotification(Channel channel) {
        Intent playPauseIntent = new Intent(this, PlayerActivity.class)
                .setAction("ACTION_PLAY_PAUSE")
                .putExtra(PlayerActivity.EXTRA_INDEX, index)
                .putExtra(PlayerActivity.EXTRA_SOURCE_ID, sourceId);
        Intent nextIntent = new Intent(this, PlayerActivity.class)
                .setAction("ACTION_NEXT")
                .putExtra(PlayerActivity.EXTRA_INDEX, index)
                .putExtra(PlayerActivity.EXTRA_SOURCE_ID, sourceId);
        Intent prevIntent = new Intent(this, PlayerActivity.class)
                .setAction("ACTION_PREV")
                .putExtra(PlayerActivity.EXTRA_INDEX, index)
                .putExtra(PlayerActivity.EXTRA_SOURCE_ID, sourceId);

        PendingIntent piPlayPause = PendingIntent.getActivity(this, 1, playPauseIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent piNext = PendingIntent.getActivity(this, 2, nextIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent piPrev = PendingIntent.getActivity(this, 3, prevIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification.Builder builder = new Notification.Builder(this, NOTIF_CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle(channel == null ? "LiveTV" : channel.name)
                .setContentText("Now playing")
                .setOngoing(true)
                .setPriority(Notification.PRIORITY_LOW)
                .addAction(R.drawable.ic_launcher, "Pause", piPlayPause)
                .addAction(R.drawable.ic_launcher, "Next", piNext)
                .addAction(R.drawable.ic_launcher, "Prev", piPrev);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setChannelId(NOTIF_CHANNEL);
        }
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(NOTIF_ID, builder.build());
    }

    private void hidePlaybackNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(NOTIF_ID);
    }

    private void releasePlayer() {
        hidePlaybackNotification();
        cancelLoadWatchdog();
        handler.removeCallbacks(digitJumpRunnable);
        handler.removeCallbacks(hideOverlayRunnable);
        handler.removeCallbacks(statsRunnable);
        if (player != null) {
            player.release();
            player = null;
        }
        if (playerView != null) {
            playerView.setPlayer(null);
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(sleepTimerRunnable);
        handler.removeCallbacks(statsRunnable);
        super.onDestroy();
    }

    private MediaSource createMediaSource(Channel channel, String userAgent) {
        return MediaSourceFactory.create(channel, activeKind, usePlainHttp,
                userAgent, streamRequestFactory);
    }

    private void loadCurrentChannel() {
        cancelLoadWatchdog();
        sourceAttempt = 0;
        disabledAudio = false;
        disabledVideo = false;
        applyTrackDisabling();
        if (playlist.isEmpty() || index < 0 || index >= playlist.size()) {
            return;
        }
        Channel channel = playlist.get(index);
        currentFailovers = new ArrayList<>(channel.failoverUrls);
        failoverIndex = 0;
        addToZapHistory(index);
        PlaybackLogger.clear(this);
        Prefs.setLastChannel(this, channel.url, channel.name, channel.sourceId);
        if ("vlc".equals(Prefs.getPlaybackEngine(this))) {
            useVlcEngine = true;
        }
        String channelUrlLower = channel.url == null ? ""
                : channel.url.toLowerCase(Locale.US).trim();
        if (channelUrlLower.startsWith("acestream://")) {
            bufferingProgress.setVisibility(View.GONE);
            showError("AceStream streams need the AceStream app/engine to play. "
                    + "Use the external player button below if AceStream is installed.");
            return;
        }
        if (channelUrlLower.startsWith("rtmp://") || channelUrlLower.startsWith("rtmps://")) {
            if (launchVlcPlayer()) finish();
            return;
        }
        if (useVlcEngine) {
            startVlcChannel(channel);
            return;
        }
        String containerPref = Prefs.getContainerPref(this);
        if ("ts".equals(containerPref)) {
            initialKind = KIND_PROGRESSIVE;
        } else if ("hls".equals(containerPref)) {
            initialKind = KIND_HLS;
        } else if ("dash".equals(containerPref)) {
            initialKind = KIND_DASH;
        } else {
            initialKind = MediaSourceFactory.inferKind(channel);
        }
        activeKind = initialKind;
        activeUserAgent = effectiveUserAgent(channel);
        usePlainHttp = true;
        if (needsClearkeyFetch(channel)
                || ("auto".equals(containerPref) && needsProbe(channel))) {
            final Channel probedChannel = channel;
            final int probedIndex = index;
            bufferingProgress.setVisibility(View.VISIBLE);
            new Thread(() -> {
                Integer kind = "auto".equals(Prefs.getContainerPref(this))
                        && needsProbe(probedChannel) ? probeKind(probedChannel) : null;
                boolean clearkeyWanted = needsClearkeyFetch(probedChannel);
                if (clearkeyWanted) {
                    MediaSourceFactory.fetchClearkeyKeys(this, probedChannel,
                            effectiveUserAgent(probedChannel));
                }
                handler.post(() -> {
                    if (isFinishing() || probedIndex != index || playlist.isEmpty()
                            || playlist.get(index) != probedChannel) {
                        return;
                    }
                    if (kind != null) {
                        initialKind = kind;
                        activeKind = kind;
                    }
                    logStart(probedChannel);
                    if (clearkeyWanted) {
                        boolean fetchedOk = probedChannel.drmLicenseKey != null
                                && MediaSourceFactory.hasFetchedClearkey(
                                        probedChannel.drmLicenseKey.trim());
                        PlaybackLogger.append(this,
                                "Clearkey fetch: " + (fetchedOk ? "OK" : "FAILED"));
                    }
                    startCurrentSource();
                });
            }).start();
            return;
        }
        logStart(channel);
        startCurrentSource();
    }

    private void logStart(Channel channel) {
        PlaybackLogger.write(this, "Starting channel: " + channel.name
                + "\nFormat: " + MediaSourceFactory.formatName(activeKind)
                + "\nTransport: Media3 HTTP"
                + "\nUser-Agent source: " + userAgentSource(channel));
    }

    /* ---------- Preload next channel (faster channel change) ---------- */
    private void preloadNextChannel() {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size()) return;
        int next = (index + 1) % playlist.size();
        Channel nextCh = playlist.get(next);
        if (nextCh.url == null || nextCh.url.isEmpty()) return;
        new Thread(() -> {
            try {
                java.net.HttpURLConnection conn = (java.net.HttpURLConnection) new java.net.URL(nextCh.url).openConnection();
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", effectiveUserAgent(nextCh));
                conn.setRequestMethod("HEAD");
                int code = conn.getResponseCode();
                if (code >= 200 && code < 400) {
                    PlaybackLogger.append(PlayerActivity.this, "Preload OK: " + nextCh.name);
                }
                conn.disconnect();
            } catch (Exception ignored) {}
        }).start();
    }

    private boolean needsClearkeyFetch(Channel channel) {
        if (channel == null || channel.drmType == null || channel.drmLicenseKey == null) {
            return false;
        }
        if (!channel.drmType.toLowerCase(Locale.US).contains("clearkey")) return false;
        String key = channel.drmLicenseKey.trim();
        return key.startsWith("http") && !MediaSourceFactory.hasFetchedClearkey(key)
                && MediaSourceFactory.getPersistedClearkey(this, key) == null;
    }

    private boolean needsProbe(Channel channel) {
        if (channel == null || channel.url == null) return false;
        String lower = channel.url.toLowerCase(Locale.US).trim();
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false;
        if (PROBED_KINDS.containsKey(channel.url)) return false;
        return MediaSourceFactory.inferKind(channel) == KIND_PROGRESSIVE;
    }

    private Integer probeKind(Channel channel) {
        Integer cached = PROBED_KINDS.get(channel.url);
        if (cached != null) return cached;
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(channel.url).openConnection();
            connection.setConnectTimeout(6000);
            connection.setReadTimeout(6000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", effectiveUserAgent(channel));
            connection.setRequestProperty("Accept-Encoding", "identity");
            if (channel.headers != null) {
                for (java.util.Map.Entry<String, String> entry : channel.headers.entrySet()) {
                    if (!"User-Agent".equalsIgnoreCase(entry.getKey())) {
                        connection.setRequestProperty(entry.getKey(), entry.getValue());
                    }
                }
            }
            if (channel.referer != null && !channel.referer.trim().isEmpty()) {
                connection.setRequestProperty("Referer", channel.referer.trim());
            }
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) return null;
            InputStream input = connection.getInputStream();
            byte[] buffer = new byte[8192];
            int read = 0;
            while (read < buffer.length) {
                int chunk = input.read(buffer, read, buffer.length - read);
                if (chunk < 0) break;
                read += chunk;
            }
            String head = new String(buffer, 0, read, StandardCharsets.ISO_8859_1);
            Integer kind = null;
            if (head.trim().startsWith("#EXTM3U")) {
                kind = KIND_HLS;
            } else if (head.contains("<MPD")) {
                kind = KIND_DASH;
            } else if (head.contains("<SmoothStreamingMedia")) {
                kind = KIND_SS;
            } else if (read > 0 && buffer[0] == 0x47) {
                kind = KIND_PROGRESSIVE;
            } else if (read > 8 && buffer[4] == 'f' && buffer[5] == 't'
                    && buffer[6] == 'y' && buffer[7] == 'p') {
                kind = KIND_PROGRESSIVE;
            }
            if (kind != null) PROBED_KINDS.put(channel.url, kind);
            return kind;
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private void recordCurrentChannel() {
        if (index >= 0 && index < playlist.size()) {
            RecentChannels.record(this, playlist.get(index));
        }
    }

    private String userAgentSource(Channel channel) {
        if (channel != null && channel.userAgent != null && !channel.userAgent.trim().isEmpty()) {
            return "playlist setting (value hidden)";
        }
        if (!Prefs.getUserAgent(this).trim().isEmpty()) {
            return "app setting (value hidden)";
        }
        return "automatic";
    }

    private void startCurrentSource() {
        if (player == null || playlist.isEmpty() || index < 0 || index >= playlist.size()) {
            return;
        }
        Channel channel = playlist.get(index);
        hasRenderedFirstFrame = false;
        handler.removeCallbacks(firstFrameWatchdogRunnable);
        playbackStatusText.setText("CONNECTING · " + MediaSourceFactory.formatName(activeKind)
                + " · " + (sourceAttempt + 1) + "/5");
        acquireMulticastLockIfNeeded(channel);
        MediaSource source;
        try {
            source = createMediaSource(channel, activeUserAgent);
        } catch (Exception e) {
            String message = "Cannot play this channel.\n" + e.getMessage();
            PlaybackLogger.write(this, message);
            showError(message);
            return;
        }
        errorLayout.setVisibility(View.GONE);
        pausedText.setVisibility(View.GONE);
        bufferingProgress.setVisibility(View.VISIBLE);
        try {
            player.stop();
            player.setMediaSource(source);
            player.prepare();
            player.setPlayWhenReady(true);
        } catch (Exception e) {
            String message = "Cannot play this channel.\n" + e.getMessage();
            PlaybackLogger.write(this, message);
            showError(message);
            return;
        }
        updateOverlayTexts(channel);
        channelMetaText.setText(channelMetaText.getText() + "  •  Loading...");
        showOverlay();
        scheduleHideOverlay();
        armLoadWatchdog();
    }

    private void updateOverlayTexts(Channel channel) {
        channelNameText.setText(channel.name);
        if (channelLogo != null) {
            channelLogo.setVisibility(channel.logo == null || channel.logo.isEmpty() ? View.GONE : View.VISIBLE);
            if (channel.logo != null && !channel.logo.isEmpty()) LogoLoader.getInstance().load(channelLogo.getContext(), channel.logo, channelLogo);
        }
        String meta = (index + 1) + " / " + playlist.size();
        if (channel.group != null && !channel.group.trim().isEmpty()) meta += "  •  " + channel.group;
        if (channel.sourceName != null && !channel.sourceName.trim().isEmpty()) {
            meta += "  •  " + channel.sourceName;
        }
        if (disabledVideo) {
            meta += "  •  Video unsupported (audio only)";
        } else if (disabledAudio) {
            meta += "  •  Audio unsupported (video only)";
        }
        channelMetaText.setText(meta);
        syncFavoriteButton(channel);
        EpgStore.NowNext nowNext = EpgStore.getInstance().getNowNext(channel);
        if (nowNext != null) {
            nowNextText.setText(nowNext.nowText);
        } else {
            nowNextText.setText("");
        }
    }

    private void toggleCurrentFavorite() {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size()) return;
        Channel channel = playlist.get(index);
        boolean added = Favorites.toggle(this, channel);
        syncFavoriteButton(channel);
        Toast.makeText(this, added ? "Added to Favorites" : "Removed from Favorites",
                Toast.LENGTH_SHORT).show();
    }

    private void syncFavoriteButton(Channel channel) {
        if (btnFavoriteChannel == null || channel == null) return;
        boolean favorite = Favorites.isFavorite(this, channel);
        btnFavoriteChannel.setText(favorite ? "★ Favorited" : "☆ Favorite");
        btnFavoriteChannel.setTextColor(favorite ? getColor(R.color.gold) : 0xFFFFFFFF);
    }

    private void showError(String message) {
        cancelLoadWatchdog();
        bufferingProgress.setVisibility(View.GONE);
        playbackStatusText.setText("STREAM ERROR");
        errorText.setText(message);
        errorLayout.setVisibility(View.VISIBLE);
        if (btnExternalPlayer != null) {
            btnExternalPlayer.setVisibility(!playlist.isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (btnVlcPlayer != null) {
            btnVlcPlayer.setVisibility(!playlist.isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (btnOtherPlaylistCopy != null) {
            btnOtherPlaylistCopy.setVisibility(PlaylistStore.getSources(this).size() > 1
                    ? View.VISIBLE : View.GONE);
        }
    }

    private boolean launchVlcPlayer() {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size()) {
            return false;
        }
        Channel channel = playlist.get(index);
        boolean drmChannel = (channel.drmLicenseKey != null && !channel.drmLicenseKey.isEmpty())
                || (channel.drmType != null && !channel.drmType.isEmpty());
        if (drmChannel) {
            showError("This channel is DRM protected (ClearKey/Widevine). "
                    + "VLC cannot decrypt it — use the ExoPlayer engine.");
            return false;
        }
        Intent intent = new Intent(this, VlcPlayerActivity.class);
        intent.putExtra(EXTRA_MODE, mode);
        intent.putExtra(EXTRA_CATEGORY, category);
        intent.putExtra(EXTRA_QUERY, query);
        intent.putExtra(EXTRA_INDEX, index);
        intent.putExtra(EXTRA_SOURCE_ID, sourceId);
        startActivity(intent);
        return true;
    }

    private void openExternalPlayer() {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size()) {
            return;
        }
        Channel channel = playlist.get(index);
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(Uri.parse(channel.url), "video/*");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(Intent.createChooser(intent, "Open with player"));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No external player found. Install VLC or MX Player.",
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Could not open external player: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void nextChannel() {
        if (playlist.isEmpty()) return;
        index = (index + 1) % playlist.size();
        loadCurrentChannel();
    }

    private void previousChannel() {
        if (playlist.isEmpty()) return;
        index = (index - 1 + playlist.size()) % playlist.size();
        loadCurrentChannel();
    }

    private void seekBy(long deltaMs) {
        if (useVlcEngine) {
            if (vlcPlayer != null) {
                vlcPlayer.setTime(Math.max(0L, vlcPlayer.getTime() + deltaMs));
            }
            showOverlay();
            scheduleHideOverlay();
            return;
        }
        if (player == null) return;
        long target = Math.max(0L, player.getCurrentPosition() + deltaMs);
        player.seekTo(target);
        showOverlay();
        scheduleHideOverlay();
    }

    private void togglePlayPause() {
        if (useVlcEngine) {
            if (vlcPlayer == null) return;
            if (vlcPlayer.isPlaying()) {
                vlcPlayer.pause();
                cancelLoadWatchdog();
                pausedText.setVisibility(View.VISIBLE);
                showOverlay();
                handler.removeCallbacks(hideOverlayRunnable);
            } else {
                vlcPlayer.play();
                pausedText.setVisibility(View.GONE);
                showOverlay();
                scheduleHideOverlay();
            }
            syncPlayButton();
            return;
        }
        if (player == null) return;
        if (player.isPlaying()) {
            player.pause();
            cancelLoadWatchdog();
            pausedText.setVisibility(View.VISIBLE);
            showOverlay();
            handler.removeCallbacks(hideOverlayRunnable);
        } else {
            player.play();
            pausedText.setVisibility(View.GONE);
            showOverlay();
            scheduleHideOverlay();
        }
        syncPlayButton();
    }

    private void syncPlayButton() {
        if (btnPlayPause == null) {
            return;
        }
        if (useVlcEngine) {
            if (vlcPlayer != null) {
                btnPlayPause.setText(vlcPlayer.isPlaying() ? "❚❚  Pause" : "▶  Play");
            }
        } else if (player != null) {
            btnPlayPause.setText(player.isPlaying() ? "❚❚  Pause" : "▶  Play");
        }
    }

    private void toggleOverlayVisibility() {
        if (topInfo.getVisibility() == View.VISIBLE) {
            hideOverlay();
        } else {
            showOverlay();
            scheduleHideOverlay();
        }
    }

    private void showOverlay() {
        topInfo.setVisibility(View.VISIBLE);
        bottomInfo.setVisibility(View.VISIBLE);
        if (scrimTop != null) scrimTop.setVisibility(View.VISIBLE);
        if (scrimBottom != null) scrimBottom.setVisibility(View.VISIBLE);
        if (btnPlayPause != null) {
            View focus = getCurrentFocus();
            if (focus == null || focus == bottomInfo || focus == topInfo) {
                btnPlayPause.requestFocus();
            }
        }
    }

    private void hideOverlay() {
        topInfo.setVisibility(View.GONE);
        bottomInfo.setVisibility(View.GONE);
        if (scrimTop != null) scrimTop.setVisibility(View.GONE);
        if (scrimBottom != null) scrimBottom.setVisibility(View.GONE);
    }

    private void hideOverlayIfPlaying() {
        if (player != null && (player.isPlaying()
                || player.getPlaybackState() == Player.STATE_BUFFERING)) {
            hideOverlay();
        }
    }

    private void scheduleHideOverlay() {
        handler.removeCallbacks(hideOverlayRunnable);
        handler.postDelayed(hideOverlayRunnable, 3500L);
    }

    private void jumpToDigitChannel() {
        if (digitBuffer.isEmpty() || playlist.isEmpty()) {
            digitBuffer = "";
            return;
        }
        try {
            int number = Integer.parseInt(digitBuffer);
            digitBuffer = "";
            if (number >= 1 && number <= playlist.size()) {
                index = number - 1;
                loadCurrentChannel();
            } else {
                channelMetaText.setText("Channel " + number
                        + " not found (1-" + playlist.size() + ")");
            }
        } catch (Exception e) {
            digitBuffer = "";
        }
    }

    /* ---------- Zap History (20-channel stack) ---------- */
    private void addToZapHistory(int newIndex) {
        zapHistory.remove(Integer.valueOf(newIndex));
        zapHistory.add(0, newIndex);
        if (zapHistory.size() > 20) zapHistory.remove(zapHistory.size() - 1);
        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (int i : zapHistory) arr.put(i);
            Prefs.setZapHistory(this, arr.toString());
        } catch (Exception ignored) {}
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
            digitBuffer += (keyCode - KeyEvent.KEYCODE_0);
            if (digitBuffer.length() > 6) {
                digitBuffer = digitBuffer.substring(digitBuffer.length() - 6);
            }
            channelMetaText.setText("Channel: " + digitBuffer + " ...");
            showOverlay();
            handler.removeCallbacks(digitJumpRunnable);
            handler.postDelayed(digitJumpRunnable, 1200L);
            return true;
        }
        View focused = getCurrentFocus();
        boolean onDeckControls = focused != null && focused instanceof Button
                && bottomInfo != null && bottomInfo.getVisibility() == View.VISIBLE;
        if (onDeckControls && (keyCode == KeyEvent.KEYCODE_DPAD_UP
                || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                || keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                || keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER)) {
            // Let the framework move focus / activate the focused button.
            return super.onKeyDown(keyCode, event);
        }
        switch (keyCode) {
            case KeyEvent.KEYCODE_CHANNEL_UP:
            case KeyEvent.KEYCODE_DPAD_UP:
                nextChannel();
                return true;
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                previousChannel();
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                seekBy(-10000L);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                seekBy(10000L);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
                togglePlayPause();
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                togglePlayPause();
                return true;
            case KeyEvent.KEYCODE_MENU:
                toggleOverlayVisibility();
                return true;
            case KeyEvent.KEYCODE_GUIDE:
            case KeyEvent.KEYCODE_G:
                showChannelGuide();
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }
}
