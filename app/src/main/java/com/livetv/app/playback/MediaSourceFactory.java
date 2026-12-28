package com.livetv.app.playback;

import android.net.Uri;
import android.util.Base64;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.UdpDataSource;
import androidx.media3.exoplayer.dash.DashMediaSource;
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager;
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider;
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.rtsp.RtspMediaSource;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.exoplayer.smoothstreaming.SsMediaSource;

import com.livetv.app.model.Channel;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/** Interprets a channel's stream description and creates its Media3 source. */
public final class MediaSourceFactory {
    public static final int KIND_HLS = 1;
    public static final int KIND_DASH = 2;
    public static final int KIND_PROGRESSIVE = 3;
    public static final int KIND_SS = 4;

    private MediaSourceFactory() {}

    public static MediaSource create(Channel channel, int kind, boolean plainHttp,
                                     String userAgent, StreamRequestFactory requests) {
        String url = channel.url == null ? "" : channel.url;
        String lower = url.toLowerCase(Locale.US);
        Uri uri = Uri.parse(url);
        MediaItem item = buildMediaItem(channel, uri);
        if (lower.startsWith("rtsp://") || lower.startsWith("rtsps://")) {
            return applyDrm(new RtspMediaSource.Factory(), channel).createMediaSource(item);
        }
        if (lower.startsWith("udp://") || lower.startsWith("rtp://")) {
            return new ProgressiveMediaSource.Factory(() -> new UdpDataSource())
                    .createMediaSource(item);
        }

        DataSource.Factory dataSource = requests.create(channel, userAgent, plainHttp);
        if (kind == KIND_HLS) {
            return applyDrm(new HlsMediaSource.Factory(dataSource), channel)
                    .createMediaSource(item);
        }
        if (kind == KIND_DASH) {
            DataSource.Factory dashSource = dataSource;
            if (isClearkey(channel)) {
                dashSource = new ManifestRewriteFactory(dashSource);
            }
            return applyDrm(new DashMediaSource.Factory(dashSource), channel)
                    .createMediaSource(item);
        }
        if (kind == KIND_SS) {
            return applyDrm(new SsMediaSource.Factory(dataSource), channel)
                    .createMediaSource(item);
        }
        return applyDrm(new ProgressiveMediaSource.Factory(dataSource), channel)
                .createMediaSource(item);
    }

    public static int inferKind(Channel channel) {
        String type = channel.manifestType == null ? ""
                : channel.manifestType.toLowerCase(Locale.US);
        if (type.contains("mpd") || type.contains("dash")) return KIND_DASH;
        if (type.contains("hls")) return KIND_HLS;
        if (type.contains("ism")) return KIND_SS;
        String url = channel.url == null ? "" : channel.url.toLowerCase(Locale.US);
        if (url.contains(".mpd")) return KIND_DASH;
        if (url.contains(".m3u8")) return KIND_HLS;
        if (url.contains(".ism")) return KIND_SS;
        return KIND_PROGRESSIVE;
    }

    public static int alternateKind(int kind) {
        if (kind == KIND_HLS || kind == KIND_DASH) return KIND_PROGRESSIVE;
        if (kind == KIND_SS) return KIND_HLS;
        return KIND_HLS;
    }

    public static String formatName(int kind) {
        if (kind == KIND_HLS) return "HLS";
        if (kind == KIND_DASH) return "DASH";
        if (kind == KIND_SS) return "SmoothStreaming";
        return "progressive";
    }

    private static MediaItem buildMediaItem(Channel channel, Uri uri) {
        MediaItem.Builder builder = new MediaItem.Builder().setUri(uri);
        String type = channel.drmType == null ? "" : channel.drmType.toLowerCase(Locale.US);
        String key = channel.drmLicenseKey == null ? "" : channel.drmLicenseKey.trim();
        java.util.UUID scheme = null;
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
                if (!staticClearKey && !key.isEmpty()) drm.setLicenseUri(key);
                if (channel.drmHeaders != null && !channel.drmHeaders.isEmpty()) {
                    drm.setLicenseRequestHeaders(new java.util.HashMap<>(channel.drmHeaders));
                }
                builder.setDrmConfiguration(drm.build());
            } catch (Exception ignored) {
            }
        }
        return builder.build();
    }

    private static MediaSource.Factory applyDrm(MediaSource.Factory factory, Channel channel) {
        byte[] response = staticClearKeyResponseBytes(channel);
        if (response == null) return factory;
        DefaultDrmSessionManager manager = new DefaultDrmSessionManager.Builder()
                .build(new LocalMediaDrmCallback(response));
        DrmSessionManagerProvider provider = item -> manager;
        return factory.setDrmSessionManagerProvider(provider);
    }

    private static byte[] staticClearKeyResponseBytes(Channel channel) {
        String type = channel.drmType == null ? "" : channel.drmType.toLowerCase(Locale.US);
        String key = channel.drmLicenseKey == null ? "" : channel.drmLicenseKey.trim();
        boolean clearKey = type.contains("clearkey") || (type.isEmpty() && looksLikeStaticClearKey(key));
        if (!clearKey || key.isEmpty()) return null;
        try {
            List<String[]> pairs = new ArrayList<>();
            if (key.startsWith("{")) {
                JSONObject object = new JSONObject(key);
                if (object.has("keys")) return key.getBytes(StandardCharsets.UTF_8);
                Iterator<String> keys = object.keys();
                while (keys.hasNext()) {
                    String kid = keys.next();
                    pairs.add(new String[]{kid, object.optString(kid, "")});
                }
            } else {
                for (String part : key.split(",")) {
                    String pair = part.trim();
                    int colon = pair.indexOf(':');
                    if (colon <= 0) return null;
                    pairs.add(new String[]{pair.substring(0, colon).trim(),
                            pair.substring(colon + 1).trim()});
                }
            }
            return buildClearKeyJwk(pairs);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static byte[] buildClearKeyJwk(List<String[]> pairs) {
        StringBuilder json = new StringBuilder("{\"keys\":[");
        for (int i = 0; i < pairs.size(); i++) {
            byte[] kid = hexToBytes(pairs.get(i)[0]);
            byte[] key = hexToBytes(pairs.get(i)[1]);
            if (kid == null || key == null) return null;
            if (i > 0) json.append(',');
            json.append("{\"kty\":\"oct\",\"kid\":\"").append(base64Url(kid))
                    .append("\",\"k\":\"").append(base64Url(key)).append("\"}");
        }
        json.append("],\"type\":\"temporary\"}");
        return json.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static boolean looksLikeStaticClearKey(String key) {
        if (key == null) return false;
        String value = key.trim();
        if (value.startsWith("{")) return true;
        int colon = value.indexOf(':');
        return colon > 0 && isHex(value.substring(0, colon))
                && isHex(value.substring(colon + 1).trim());
    }

    private static boolean isHex(String value) {
        if (value == null || value.length() < 16 || value.length() % 2 != 0) return false;
        for (int i = 0; i < value.length(); i++) {
            if (Character.digit(value.charAt(i), 16) < 0) return false;
        }
        return true;
    }

    private static byte[] hexToBytes(String value) {
        if (value == null || value.length() < 2 || value.length() % 2 != 0) return null;
        byte[] bytes = new byte[value.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            int high = Character.digit(value.charAt(i * 2), 16);
            int low = Character.digit(value.charAt(i * 2 + 1), 16);
            if (high < 0 || low < 0) return null;
            bytes[i] = (byte) ((high << 4) + low);
        }
        return bytes;
    }

    private static String base64Url(byte[] bytes) {
        return Base64.encodeToString(bytes,
                Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    private static boolean isClearkey(Channel channel) {
        String type = channel.drmType == null ? "" : channel.drmType.toLowerCase(Locale.US);
        return type.contains("clearkey");
    }

    private static byte[] readAllBytes(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) != -1) {
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    /**
     * Some providers (e.g. Broadpeak/Jio) pack DASH with a Widevine
     * ContentProtection scheme but serve ClearKey licenses whose keys decrypt
     * the same CENC segments. Rewriting the scheme UUID in the manifest to
     * ClearKey lets Media3 match it with the playlist's ClearKey license URL
     * (the same trick FFmpeg-based players effectively use).
     */
    private static final class ManifestRewriteFactory implements DataSource.Factory {
        private final DataSource.Factory delegate;

        ManifestRewriteFactory(DataSource.Factory delegate) {
            this.delegate = delegate;
        }

        @Override
        public DataSource createDataSource() {
            return new ManifestRewriteDataSource(delegate.createDataSource());
        }
    }

    private static final class ManifestRewriteDataSource implements DataSource {
        private final DataSource delegate;
        private InputStream stream;
        private Uri uri;

        ManifestRewriteDataSource(DataSource delegate) {
            this.delegate = delegate;
        }

        @Override
        public long open(DataSpec dataSpec) throws IOException {
            long opened = delegate.open(dataSpec);
            uri = dataSpec.uri;
            String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.US);
            if (dataSpec.position == 0 && path.contains(".mpd")) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = delegate.read(buffer, 0, buffer.length)) != -1) {
                    output.write(buffer, 0, read);
                }
                delegate.close();
                String text = new String(output.toByteArray(), StandardCharsets.UTF_8);
                String rewritten = text
                        .replaceAll("(?i)EDEF8BA9-79D6-4ACE-A3C8-27DCD51D21ED",
                                "1077efec-c0b2-4d02-ace3-3c1e52e2fb4b")
                        .replaceAll("(?i)9A04F079-9840-4286-AB92-E65BE0885F5E",
                                "1077efec-c0b2-4d02-ace3-3c1e52e2fb4b");
                byte[] rewrittenBytes = rewritten.getBytes(StandardCharsets.UTF_8);
                stream = new ByteArrayInputStream(rewrittenBytes);
                return rewrittenBytes.length;
            }
            return opened;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            if (stream != null) return stream.read(buffer, offset, length);
            return delegate.read(buffer, offset, length);
        }

        @Override
        public void addTransferListener(androidx.media3.datasource.TransferListener transferListener) {
            delegate.addTransferListener(transferListener);
        }

        @Override
        public Uri getUri() {
            return uri;
        }

        @Override
        public void close() throws IOException {
            try {
                if (stream != null) stream.close();
            } finally {
                stream = null;
                delegate.close();
            }
        }
    }
}
