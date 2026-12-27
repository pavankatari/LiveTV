package com.livetv.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.pm.ActivityInfo;
import android.content.Intent;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.util.Base64;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.okhttp.OkHttpDataSource;
import androidx.media3.datasource.UdpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.LoadControl;
import androidx.media3.exoplayer.dash.DashMediaSource;
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager;
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider;
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.rtsp.RtspMediaSource;
import androidx.media3.exoplayer.smoothstreaming.SsMediaSource;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.ui.PlayerView;

import com.livetv.app.data.ChannelFilter;
import com.livetv.app.data.EpgStore;
import com.livetv.app.data.Favorites;
import com.livetv.app.data.PlaylistStore;
import com.livetv.app.data.CookieStore;
import com.livetv.app.data.Prefs;
import com.livetv.app.model.Channel;

import okhttp3.OkHttpClient;
import okhttp3.Request;

import org.json.JSONObject;

import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.Media;
import org.videolan.libvlc.MediaPlayer;
import org.videolan.libvlc.util.VLCVideoLayout;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

public class PlayerActivity extends Activity {
    public static final String EXTRA_MODE = "mode";
    public static final String EXTRA_CATEGORY = "category";
    public static final String EXTRA_QUERY = "query";
    public static final String EXTRA_INDEX = "index";

    private static final String FALLBACK_UA_2 = "Lavf/57.83.100";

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
    private LinearLayout topInfo;
    private LinearLayout bottomInfo;
    private TextView channelNameText;
    private TextView channelMetaText;
    private TextView nowNextText;
    private Button btnPlayPause;
    private Button btnExternalPlayer;
    private VLCVideoLayout vlcLayout;
    private LibVLC libVlc;
    private MediaPlayer vlcPlayer;
    private boolean useVlcEngine = false;
    private WifiManager.MulticastLock multicastLock;
    private Button btnVlcPlayer;


    private ExoPlayer player;
    private DefaultTrackSelector trackSelector;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideOverlayRunnable = this::hideOverlayIfPlaying;
    private final Runnable loadWatchdogRunnable = () -> onLoadTimeout();
    private String digitBuffer = "";
    private final Runnable digitJumpRunnable = () -> jumpToDigitChannel();

    private final List<Channel> playlist = new ArrayList<>();
    private int index = -1;
    private String mode = ChannelFilter.MODE_ALL;
    private String category = "";
    private String query = "";

    private int sourceAttempt = 0;
    private String activeUserAgent = "";
    private boolean usePlainHttp = true;
    private int initialKind = KIND_PROGRESSIVE;
    private int activeKind = KIND_PROGRESSIVE;
    private boolean disabledAudio = false;
    private boolean disabledVideo = false;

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

        playerView = findViewById(R.id.playerView);
        bufferingProgress = findViewById(R.id.bufferingProgress);
        errorLayout = findViewById(R.id.errorLayout);
        errorText = findViewById(R.id.errorText);
        pausedText = findViewById(R.id.pausedText);
        topInfo = findViewById(R.id.topInfo);
        bottomInfo = findViewById(R.id.bottomInfo);
        channelNameText = findViewById(R.id.channelNameText);
        channelMetaText = findViewById(R.id.channelMetaText);
        nowNextText = findViewById(R.id.nowNextText);
        btnPlayPause = findViewById(R.id.btnPlayPause);
        btnExternalPlayer = findViewById(R.id.btnExternalPlayer);
        btnExternalPlayer.setOnClickListener(v -> openExternalPlayer());
        vlcLayout = findViewById(R.id.vlcLayout);
        Button btnVlcEngine = findViewById(R.id.btnVlcEngine);
        btnVlcEngine.setOnClickListener(v -> {
            useVlcEngine = true;
            if (!playlist.isEmpty()) {
                loadCurrentChannel();
            }
        });
        btnVlcPlayer = findViewById(R.id.btnVlcPlayer);
        btnVlcPlayer.setOnClickListener(v -> launchVlcPlayer());

        Button btnPrevChannel = findViewById(R.id.btnPrevChannel);
        Button btnNextChannel = findViewById(R.id.btnNextChannel);
        btnPrevChannel.setOnClickListener(v -> previousChannel());
        btnNextChannel.setOnClickListener(v -> nextChannel());
        btnPlayPause.setOnClickListener(v -> togglePlayPause());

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
        index = getIntent().getIntExtra(EXTRA_INDEX, -1);

        bufferingProgress.setVisibility(View.VISIBLE);
        new Thread(() -> {
            final List<Channel> all = PlaylistStore.loadChannels(this);
            final Set<String> favorites = Favorites.get(this);
            final List<Channel> filtered = ChannelFilter.filter(all, mode, category, query, favorites);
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
            cancelLoadWatchdog();
            bufferingProgress.setVisibility(View.GONE);
            errorLayout.setVisibility(View.GONE);
            pausedText.setVisibility(View.GONE);
            syncPlayButton();
            if (!playlist.isEmpty() && index >= 0 && index < playlist.size()) {
                updateOverlayTexts(playlist.get(index));
            }
        } else if (type == MediaPlayer.Event.Buffering) {
            bufferingProgress.setVisibility(event.getBuffering() >= 100f ? View.GONE : View.VISIBLE);
        } else if (type == MediaPlayer.Event.Paused) {
            pausedText.setVisibility(View.VISIBLE);
            syncPlayButton();
            showOverlay();
            handler.removeCallbacks(hideOverlayRunnable);
        } else if (type == MediaPlayer.Event.EncounteredError) {
            bufferingProgress.setVisibility(View.GONE);
            showError("VLC engine also could not play this stream.\n"
                    + "The stream may need provider activation, or it is not a playable media stream.");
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

    private void startVlcChannel(Channel channel) {
        ensureVlc();
        if (vlcPlayer == null || libVlc == null) {
            showError("VLC engine is unavailable on this device.");
            return;
        }
        if (player != null) {
            player.stop();
        }
        playerView.setVisibility(View.GONE);
        vlcLayout.setVisibility(View.VISIBLE);
        errorLayout.setVisibility(View.GONE);
        pausedText.setVisibility(View.GONE);
        bufferingProgress.setVisibility(View.VISIBLE);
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
                    .setTunnelingEnabled(Prefs.isTunnelingEnabled(this)));
        } catch (Exception ignored) {
        }
        DefaultLoadControl.Builder loadControlBuilder = new DefaultLoadControl.Builder();
        String bufferSize = Prefs.getBufferSize(this);
        if ("low".equals(bufferSize)) {
            loadControlBuilder.setBufferDurationsMs(1000, 8000, 1500, 1500);
        } else if ("high".equals(bufferSize)) {
            loadControlBuilder.setBufferDurationsMs(5000, 120000, 10000, 10000);
        } else {
            loadControlBuilder.setBufferDurationsMs(2500, 50000, 5000, 5000);
        }
        LoadControl loadControl = loadControlBuilder.build();
        player = new ExoPlayer.Builder(this)
                .setTrackSelector(trackSelector)
                .setLoadControl(loadControl)
                .build();
        playerView.setPlayer(player);
        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_BUFFERING) {
                    bufferingProgress.setVisibility(View.VISIBLE);
                } else {
                    bufferingProgress.setVisibility(View.GONE);
                }
                if (state == Player.STATE_READY) {
                    cancelLoadWatchdog();
                    errorLayout.setVisibility(View.GONE);
                    syncPlayButton();
                    if (!playlist.isEmpty() && index >= 0 && index < playlist.size()) {
                        updateOverlayTexts(playlist.get(index));
                    }
                }
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                bufferingProgress.setVisibility(View.GONE);
                if (tryRecoverFromError(error)) {
                    return;
                }
                showError(describeError(error)
                        + "\n\nTap the VLC Engine button below to try the VLC decoder "
                        + "(other formats/codecs, RTMP, UDP).");
            }
        });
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

    private boolean advanceSourceAttempt() {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size()) {
            return false;
        }
        if (sourceAttempt == 0) {
            // Other container, OkHttp datasource (with cookies).
            sourceAttempt = 1;
            activeKind = otherKind(initialKind);
            usePlainHttp = false;
        } else if (sourceAttempt == 1) {
            // Original container, plain HttpURLConnection datasource, own-brand UA.
            sourceAttempt = 2;
            activeKind = initialKind;
            usePlainHttp = true;
            activeUserAgent = defaultUserAgent();
        } else if (sourceAttempt == 2) {
            // Alternate container, TiviMate-style UA, OkHttp.
            sourceAttempt = 3;
            activeKind = otherKind(initialKind);
            usePlainHttp = false;
            activeUserAgent = tiviMateStyleUserAgent();
        } else if (sourceAttempt == 3) {
            // Last try: original container, ffmpeg-style UA, plain datasource.
            sourceAttempt = 4;
            activeKind = initialKind;
            usePlainHttp = true;
            activeUserAgent = FALLBACK_UA_2;
        } else {
            return false;
        }
        restartSource();
        return true;
    }

    private void armLoadWatchdog() {
        handler.removeCallbacks(loadWatchdogRunnable);
        handler.postDelayed(loadWatchdogRunnable, 20000L);
    }

    private void cancelLoadWatchdog() {
        handler.removeCallbacks(loadWatchdogRunnable);
    }

    private void onLoadTimeout() {
        if (isFinishing() || playlist.isEmpty() || index < 0 || index >= playlist.size()) {
            return;
        }
        if (useVlcEngine) {
            showError("VLC loading timed out. This stream may need provider activation, "
                    + "or it is not a playable media stream.");
            return;
        }
        if (!advanceSourceAttempt()) {
            showError("Loading timed out after trying all formats/User-Agents.\n"
                    + "Tap VLC Engine below, or check provider activation for this playlist.");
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
            out.append("\n").append(detail);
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

    private void releasePlayer() {
        cancelLoadWatchdog();
        handler.removeCallbacks(digitJumpRunnable);
        handler.removeCallbacks(hideOverlayRunnable);
        if (player != null) {
            player.release();
            player = null;
        }
        if (playerView != null) {
            playerView.setPlayer(null);
        }
    }

    private Map<String, String> extraHeadersFor(Channel channel) {
        Map<String, String> extraHeaders = new HashMap<>();
        if (channel.headers != null) {
            for (Map.Entry<String, String> entry : channel.headers.entrySet()) {
                if (!"User-Agent".equalsIgnoreCase(entry.getKey())) {
                    extraHeaders.put(entry.getKey(), entry.getValue());
                }
            }
        }
        if (channel.referer != null && !channel.referer.trim().isEmpty()
                && !extraHeaders.containsKey("Referer")) {
            extraHeaders.put("Referer", channel.referer.trim());
        }
        return extraHeaders;
    }

    private DataSource.Factory buildPlainHttpFactory(Channel channel, String userAgent) {
        DefaultHttpDataSource.Factory factory = new DefaultHttpDataSource.Factory()
                .setUserAgent(userAgent == null || userAgent.isEmpty()
                        ? ottStyleUserAgent() : userAgent)
                .setConnectTimeoutMs(10000)
                .setReadTimeoutMs(20000)
                .setAllowCrossProtocolRedirects(true);
        Map<String, String> headers = extraHeadersFor(channel);
        if (!headers.isEmpty()) {
            factory.setDefaultRequestProperties(headers);
        }
        return factory;
    }

    private DataSource.Factory buildDataSourceFactory(Channel channel, String userAgent) {
        final Map<String, String> extraHeaders = extraHeadersFor(channel);
        OkHttpClient client = new OkHttpClient.Builder()
                .cookieJar(CookieStore.getInstance())
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .addInterceptor(chain -> {
                    Request.Builder builder = chain.request().newBuilder();
                    for (Map.Entry<String, String> entry : extraHeaders.entrySet()) {
                        builder.header(entry.getKey(), entry.getValue());
                    }
                    return chain.proceed(builder.build());
                })
                .build();
        return new OkHttpDataSource.Factory(client)
                .setUserAgent(userAgent == null || userAgent.isEmpty() ? defaultUserAgent() : userAgent);
    }

    private static int inferKind(Channel channel) {
        String manifestType = channel.manifestType == null ? ""
                : channel.manifestType.toLowerCase(Locale.US);
        if (manifestType.contains("mpd") || manifestType.contains("dash")) {
            return KIND_DASH;
        }
        if (manifestType.contains("hls")) {
            return KIND_HLS;
        }
        if (manifestType.contains("ism")) {
            return KIND_SS;
        }
        String lower = channel.url == null ? "" : channel.url.toLowerCase(Locale.US);
        if (lower.contains(".mpd")) {
            return KIND_DASH;
        }
        if (lower.contains(".m3u8")) {
            return KIND_HLS;
        }
        if (lower.contains(".ism")) {
            return KIND_SS;
        }
        return KIND_PROGRESSIVE;
    }

    private static int otherKind(int kind) {
        if (kind == KIND_HLS) {
            return KIND_PROGRESSIVE;
        }
        if (kind == KIND_DASH) {
            return KIND_PROGRESSIVE;
        }
        if (kind == KIND_SS) {
            return KIND_HLS;
        }
        return KIND_HLS;
    }

    private MediaSource createMediaSource(Channel channel, String userAgent) {
        String url = channel.url == null ? "" : channel.url;
        String lower = url.toLowerCase(Locale.US);
        Uri uri = Uri.parse(url);
        MediaItem mediaItem = buildMediaItem(channel, uri);
        if (lower.startsWith("rtsp://") || lower.startsWith("rtsps://")) {
            return applyDrmProvider(new RtspMediaSource.Factory(), channel)
                    .createMediaSource(mediaItem);
        }
        if (lower.startsWith("udp://") || lower.startsWith("rtp://")) {
            return new ProgressiveMediaSource.Factory(() -> new UdpDataSource())
                    .createMediaSource(mediaItem);
        }
        DataSource.Factory httpFactory = usePlainHttp
                ? buildPlainHttpFactory(channel, userAgent)
                : buildDataSourceFactory(channel, userAgent);
        if (activeKind == KIND_HLS) {
            return applyDrmProvider(new HlsMediaSource.Factory(httpFactory), channel)
                    .createMediaSource(mediaItem);
        }
        if (activeKind == KIND_DASH) {
            return applyDrmProvider(new DashMediaSource.Factory(httpFactory), channel)
                    .createMediaSource(mediaItem);
        }
        if (activeKind == KIND_SS) {
            return applyDrmProvider(new SsMediaSource.Factory(httpFactory), channel)
                    .createMediaSource(mediaItem);
        }
        return applyDrmProvider(new ProgressiveMediaSource.Factory(httpFactory), channel)
                .createMediaSource(mediaItem);
    }

    private MediaItem buildMediaItem(Channel channel, Uri uri) {
        MediaItem.Builder builder = new MediaItem.Builder().setUri(uri);
        String type = channel.drmType == null ? "" : channel.drmType.toLowerCase(Locale.US);
        String key = channel.drmLicenseKey == null ? "" : channel.drmLicenseKey.trim();
        UUID scheme = null;
        if (type.contains("widevine")) {
            scheme = C.WIDEVINE_UUID;
        } else if (type.contains("playready")) {
            scheme = C.PLAYREADY_UUID;
        } else if (type.contains("clearkey")) {
            scheme = C.CLEARKEY_UUID;
        } else if (!key.isEmpty()) {
            scheme = staticClearKeyResponseBytes(channel) != null
                    ? C.CLEARKEY_UUID : C.WIDEVINE_UUID;
        }
        if (scheme != null) {
            try {
                MediaItem.DrmConfiguration.Builder drm =
                        new MediaItem.DrmConfiguration.Builder(scheme);
                boolean staticClearKey = C.CLEARKEY_UUID.equals(scheme)
                        && staticClearKeyResponseBytes(channel) != null;
                if (!staticClearKey && !key.isEmpty()) {
                    drm.setLicenseUri(key);
                }
                if (channel.drmHeaders != null && !channel.drmHeaders.isEmpty()) {
                    drm.setLicenseRequestHeaders(new HashMap<>(channel.drmHeaders));
                }
                builder.setDrmConfiguration(drm.build());
            } catch (Exception ignored) {
            }
        }
        return builder.build();
    }

    private MediaSource.Factory applyDrmProvider(MediaSource.Factory factory, Channel channel) {
        byte[] response = staticClearKeyResponseBytes(channel);
        if (response == null) {
            return factory;
        }
        DefaultDrmSessionManager sessionManager = new DefaultDrmSessionManager.Builder()
                .build(new LocalMediaDrmCallback(response));
        DrmSessionManagerProvider provider = item -> sessionManager;
        return factory.setDrmSessionManagerProvider(provider);
    }

    private byte[] staticClearKeyResponseBytes(Channel channel) {
        String type = channel.drmType == null ? "" : channel.drmType.toLowerCase(Locale.US);
        String key = channel.drmLicenseKey == null ? "" : channel.drmLicenseKey.trim();
        boolean isClearKey = type.contains("clearkey")
                || (type.isEmpty() && looksLikeStaticClearKey(key));
        if (!isClearKey || key.isEmpty()) {
            return null;
        }
        try {
            List<String[]> pairs = new ArrayList<>();
            if (key.startsWith("{")) {
                JSONObject obj = new JSONObject(key);
                if (obj.has("keys")) {
                    return key.getBytes(StandardCharsets.UTF_8);
                }
                Iterator<String> keys = obj.keys();
                while (keys.hasNext()) {
                    String kidHex = keys.next();
                    pairs.add(new String[]{kidHex, obj.optString(kidHex, "")});
                }
            } else {
                String[] parts = key.split(",");
                for (String part : parts) {
                    String trimmed = part.trim();
                    int colon = trimmed.indexOf(':');
                    if (colon <= 0) {
                        return null;
                    }
                    pairs.add(new String[]{
                            trimmed.substring(0, colon).trim(),
                            trimmed.substring(colon + 1).trim()});
                }
            }
            return buildClearKeyJwk(pairs);
        } catch (Exception e) {
            return null;
        }
    }

    private byte[] buildClearKeyJwk(List<String[]> hexPairs) {
        StringBuilder sb = new StringBuilder("{\"keys\":[");
        boolean first = true;
        for (String[] pair : hexPairs) {
            byte[] kid = hexToBytes(pair[0]);
            byte[] keyBytes = hexToBytes(pair[1]);
            if (kid == null || keyBytes == null) {
                return null;
            }
            if (!first) {
                sb.append(",");
            }
            first = false;
            sb.append("{\"kty\":\"oct\",\"kid\":\"").append(base64Url(kid))
                    .append("\",\"k\":\"").append(base64Url(keyBytes)).append("\"}");
        }
        sb.append("],\"type\":\"temporary\"}");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private boolean looksLikeStaticClearKey(String key) {
        if (key == null) {
            return false;
        }
        String value = key.trim();
        if (value.startsWith("{")) {
            return true;
        }
        int colon = value.indexOf(':');
        if (colon <= 0) {
            return false;
        }
        return isHex(value.substring(0, colon)) && isHex(value.substring(colon + 1).trim());
    }

    private boolean isHex(String s) {
        if (s == null || s.length() < 16 || s.length() % 2 != 0) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            if (Character.digit(s.charAt(i), 16) < 0) {
                return false;
            }
        }
        return true;
    }

    private byte[] hexToBytes(String hex) {
        if (hex == null || hex.length() < 2 || hex.length() % 2 != 0) {
            return null;
        }
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) {
            int hi = Character.digit(hex.charAt(i * 2), 16);
            int lo = Character.digit(hex.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0) {
                return null;
            }
            out[i] = (byte) ((hi << 4) + lo);
        }
        return out;
    }

    private String base64Url(byte[] bytes) {
        return Base64.encodeToString(bytes,
                Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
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
        Prefs.setLastChannel(this, channel.url, channel.name);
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
            launchVlcPlayer();
            finish();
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
            initialKind = inferKind(channel);
        }
        activeKind = initialKind;
        activeUserAgent = effectiveUserAgent(channel);
        usePlainHttp = true;
        startCurrentSource();
    }

    private void startCurrentSource() {
        if (player == null || playlist.isEmpty() || index < 0 || index >= playlist.size()) {
            return;
        }
        Channel channel = playlist.get(index);
        acquireMulticastLockIfNeeded(channel);
        MediaSource source;
        try {
            source = createMediaSource(channel, activeUserAgent);
        } catch (Exception e) {
            showError("Cannot play this channel.\n" + e.getMessage());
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
            showError("Cannot play this channel.\n" + e.getMessage());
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
        String meta = (index + 1) + " / " + playlist.size();
        if (channel.group != null && !channel.group.trim().isEmpty()) {
            meta += "  •  " + channel.group;
        }
        if (disabledVideo) {
            meta += "  •  Video unsupported (audio only)";
        } else if (disabledAudio) {
            meta += "  •  Audio unsupported (video only)";
        }
        try {
            if (player != null) {
                Format videoFormat = player.getVideoFormat();
                if (videoFormat != null && videoFormat.sampleMimeType != null) {
                    meta += "  •  " + videoFormat.sampleMimeType;
                    if (videoFormat.width > 0 && videoFormat.height > 0) {
                        meta += " " + videoFormat.width + "x" + videoFormat.height;
                    }
                }
                Format audioFormat = player.getAudioFormat();
                if (audioFormat != null && audioFormat.sampleMimeType != null) {
                    meta += "  •  " + audioFormat.sampleMimeType;
                }
            }
        } catch (Exception ignored) {
        }
        channelMetaText.setText(meta);
        EpgStore.NowNext nowNext = EpgStore.getInstance().getNowNext(channel);
        if (nowNext != null) {
            nowNextText.setText(nowNext.nowText + "\n" + nowNext.nextText);
        } else {
            nowNextText.setText("");
        }
    }

    private void showError(String message) {
        cancelLoadWatchdog();
        bufferingProgress.setVisibility(View.GONE);
        errorText.setText(message);
        errorLayout.setVisibility(View.VISIBLE);
        if (btnExternalPlayer != null) {
            btnExternalPlayer.setVisibility(!playlist.isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (btnVlcPlayer != null) {
            btnVlcPlayer.setVisibility(!playlist.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private void launchVlcPlayer() {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size()) {
            return;
        }
        Intent intent = new Intent(this, VlcPlayerActivity.class);
        intent.putExtra(EXTRA_MODE, mode);
        intent.putExtra(EXTRA_CATEGORY, category);
        intent.putExtra(EXTRA_QUERY, query);
        intent.putExtra(EXTRA_INDEX, index);
        startActivity(intent);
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
                btnPlayPause.setText(vlcPlayer.isPlaying() ? "Pause" : "Play");
            }
        } else if (player != null) {
            btnPlayPause.setText(player.isPlaying() ? "Pause" : "Play");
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
    }

    private void hideOverlay() {
        topInfo.setVisibility(View.GONE);
        bottomInfo.setVisibility(View.GONE);
    }

    private void hideOverlayIfPlaying() {
        if (player != null && (player.isPlaying()
                || player.getPlaybackState() == Player.STATE_BUFFERING)) {
            hideOverlay();
        }
    }

    private void scheduleHideOverlay() {
        handler.removeCallbacks(hideOverlayRunnable);
        handler.postDelayed(hideOverlayRunnable, 5000L);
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
            default:
                return super.onKeyDown(keyCode, event);
        }
    }
}
