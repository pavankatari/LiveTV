package com.livetv.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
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

import com.livetv.app.data.ChannelFilter;
import com.livetv.app.data.EpgStore;
import com.livetv.app.data.Favorites;
import com.livetv.app.data.PlaylistStore;
import com.livetv.app.data.Prefs;
import com.livetv.app.model.Channel;

import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.Media;
import org.videolan.libvlc.MediaPlayer;
import org.videolan.libvlc.util.VLCVideoLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class VlcPlayerActivity extends Activity {
    private String defaultUserAgent() {
        return "OTT Navigator/1.7.6.1 (Linux;Android " + Build.VERSION.SDK_INT + "; "
                + Prefs.getInstallationId(this) + ") ExoPlayerLib/2.15.1";
    }

    private VLCVideoLayout vlcVideoLayout;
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

    private LibVLC libVlc;
    private MediaPlayer mediaPlayer;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideOverlayRunnable = this::hideOverlayIfPlaying;

    private final List<Channel> playlist = new ArrayList<>();
    private int index = -1;
    private String mode = ChannelFilter.MODE_ALL;
    private String category = "";
    private String query = "";
    private String sourceId = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_vlc_player);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);

        vlcVideoLayout = findViewById(R.id.vlcVideoLayout);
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

        Button btnPrevChannel = findViewById(R.id.btnPrevChannel);
        Button btnNextChannel = findViewById(R.id.btnNextChannel);
        btnPrevChannel.setOnClickListener(v -> previousChannel());
        btnNextChannel.setOnClickListener(v -> nextChannel());
        btnPlayPause.setOnClickListener(v -> togglePlayPause());
        btnExternalPlayer.setOnClickListener(v -> openExternalPlayer());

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

        mode = getIntent().getStringExtra(PlayerActivity.EXTRA_MODE);
        if (mode == null || mode.isEmpty()) mode = ChannelFilter.MODE_ALL;
        category = getIntent().getStringExtra(PlayerActivity.EXTRA_CATEGORY);
        if (category == null) category = "";
        query = getIntent().getStringExtra(PlayerActivity.EXTRA_QUERY);
        if (query == null) query = "";
        sourceId = getIntent().getStringExtra(PlayerActivity.EXTRA_SOURCE_ID);
        if (sourceId == null) sourceId = "";
        index = getIntent().getIntExtra(PlayerActivity.EXTRA_INDEX, -1);

        initVlc();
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
                loadCurrentChannel();
            });
        }).start();
    }

    private void initVlc() {
        if (mediaPlayer != null) {
            return;
        }
        try {
            ArrayList<String> options = new ArrayList<>();
            options.add("--network-caching=1500");
            options.add("--http-reconnect");
            options.add("--no-video-title-show");
            libVlc = new LibVLC(this, options);
            mediaPlayer = new MediaPlayer(libVlc);
            mediaPlayer.setEventListener(event -> handleVlcEvent(event));
            mediaPlayer.attachViews(vlcVideoLayout, null, false, false);
        } catch (Throwable t) {
            try {
                if (mediaPlayer != null) {
                    mediaPlayer.release();
                }
            } catch (Throwable ignored) {
            }
            try {
                if (libVlc != null) {
                    libVlc.release();
                }
            } catch (Throwable ignored) {
            }
            mediaPlayer = null;
            libVlc = null;
            showError("VLC engine failed to start: " + t.getMessage());
        }
    }

    private void handleVlcEvent(final MediaPlayer.Event event) {
        runOnUiThread(() -> {
            if (isFinishing()) return;
            switch (event.type) {
                case MediaPlayer.Event.Playing:
                    bufferingProgress.setVisibility(View.GONE);
                    errorLayout.setVisibility(View.GONE);
                    pausedText.setVisibility(View.GONE);
                    syncPlayButton();
                    break;
                case MediaPlayer.Event.Paused:
                    pausedText.setVisibility(View.VISIBLE);
                    syncPlayButton();
                    break;
                case MediaPlayer.Event.Buffering:
                    bufferingProgress.setVisibility(
                            event.getBuffering() < 100f ? View.VISIBLE : View.GONE);
                    break;
                case MediaPlayer.Event.EncounteredError:
                    bufferingProgress.setVisibility(View.GONE);
                    showError("VLC could not play this channel either.\n"
                            + "Please share a screenshot of this message.");
                    syncPlayButton();
                    break;
                default:
                    break;
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!playlist.isEmpty() && mediaPlayer != null) {
            loadCurrentChannel();
        }
    }

    @Override
    protected void onStop() {
        if (mediaPlayer != null) {
            try {
                mediaPlayer.stop();
            } catch (Exception ignored) {
            }
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(hideOverlayRunnable);
        if (mediaPlayer != null) {
            try {
                mediaPlayer.stop();
                mediaPlayer.detachViews();
                mediaPlayer.release();
            } catch (Exception ignored) {
            }
            mediaPlayer = null;
        }
        if (libVlc != null) {
            try {
                libVlc.release();
            } catch (Exception ignored) {
            }
            libVlc = null;
        }
        super.onDestroy();
    }

    private void loadCurrentChannel() {
        if (mediaPlayer == null || libVlc == null || playlist.isEmpty()
                || index < 0 || index >= playlist.size()) {
            return;
        }
        Channel channel = playlist.get(index);
        Prefs.setLastChannel(this, channel.url, channel.name, channel.sourceId);
        String url = channel.url == null ? "" : channel.url;
        String userAgent;
        if (channel.userAgent != null && !channel.userAgent.isEmpty()) {
            userAgent = channel.userAgent;
        } else {
            String settingsUa = Prefs.getUserAgent(this);
            userAgent = settingsUa.isEmpty() ? defaultUserAgent() : settingsUa;
        }
        try {
            Media media = new Media(libVlc, Uri.parse(url));
            media.addOption(":http-user-agent=" + userAgent);
            if (channel.referer != null && !channel.referer.trim().isEmpty()) {
                media.addOption(":http-referrer=" + channel.referer.trim());
            }
            if (url.toLowerCase(Locale.US).startsWith("rtmp://")) {
                media.addOption(":rtmp-live=1");
            }
            mediaPlayer.stop();
            mediaPlayer.setMedia(media);
            media.release();
            mediaPlayer.play();
        } catch (Throwable e) {
            showError("VLC could not play this channel.\n" + e.getMessage());
            return;
        }
        errorLayout.setVisibility(View.GONE);
        pausedText.setVisibility(View.GONE);
        bufferingProgress.setVisibility(View.VISIBLE);
        updateOverlayTexts(channel);
        showOverlay();
        scheduleHideOverlay();
        syncPlayButton();
    }

    private void updateOverlayTexts(Channel channel) {
        channelNameText.setText(channel.name);
        String meta = (index + 1) + " / " + playlist.size() + "  •  VLC Player";
        if (channel.group != null && !channel.group.trim().isEmpty()) {
            meta += "  •  " + channel.group;
        }
        channelMetaText.setText(meta);
        EpgStore.NowNext nowNext = EpgStore.getInstance().getNowNext(channel);
        nowNextText.setText(nowNext != null ? nowNext.nowText + "\n" + nowNext.nextText : "");
    }

    private void showError(String message) {
        errorText.setText(message);
        errorLayout.setVisibility(View.VISIBLE);
        btnExternalPlayer.setVisibility(!playlist.isEmpty() ? View.VISIBLE : View.GONE);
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
        if (mediaPlayer == null) return;
        try {
            long target = Math.max(0L, mediaPlayer.getTime() + deltaMs);
            mediaPlayer.setTime(target);
        } catch (Exception ignored) {
        }
        showOverlay();
        scheduleHideOverlay();
    }

    private void togglePlayPause() {
        if (mediaPlayer == null) return;
        if (mediaPlayer.isPlaying()) {
            mediaPlayer.pause();
        } else {
            mediaPlayer.play();
        }
        syncPlayButton();
    }

    private void syncPlayButton() {
        if (btnPlayPause != null && mediaPlayer != null) {
            btnPlayPause.setText(mediaPlayer.isPlaying() ? "Pause" : "Play");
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
        if (mediaPlayer != null && mediaPlayer.isPlaying()) {
            hideOverlay();
        }
    }

    private void scheduleHideOverlay() {
        handler.removeCallbacks(hideOverlayRunnable);
        handler.postDelayed(hideOverlayRunnable, 5000L);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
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
