package com.livetv.app.data;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

import com.livetv.app.model.Channel;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class PlaylistStore {
    private static final String FILE_NAME = "playlist.m3u";
    private static final int MAX_BYTES = 25 * 1024 * 1024;

    public interface Callback {
        void onSuccess(int channelCount);
        void onError(String message);
    }

    private PlaylistStore() {}

    public static File playlistFile(Context context) {
        return new File(context.getFilesDir(), FILE_NAME);
    }

    public static boolean hasPlaylist(Context context) {
        File f = playlistFile(context);
        return f.exists() && f.length() > 0;
    }

    public static long playlistLastModified(Context context) {
        File f = playlistFile(context);
        return f.exists() ? f.lastModified() : 0L;
    }

    public static List<Channel> loadChannels(Context context) {
        try {
            if (hasPlaylist(context)) {
                try (FileInputStream in = new FileInputStream(playlistFile(context))) {
                    return PlaylistParser.parse(in);
                }
            }
            try (InputStream in = context.getAssets().open("sample.m3u")) {
                return PlaylistParser.parse(in);
            }
        } catch (IOException e) {
            return new ArrayList<>();
        }
    }

    public static int loadSampleToFile(Context context) throws IOException {
        String text;
        try (InputStream in = context.getAssets().open("sample.m3u")) {
            text = new String(readAll(in, MAX_BYTES), StandardCharsets.UTF_8);
        }
        saveText(context, text);
        return PlaylistParser.parseString(text).size();
    }

    public static void saveText(Context context, String text) throws IOException {
        File file = playlistFile(context);
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write((text == null ? "" : text).getBytes(StandardCharsets.UTF_8));
        }
    }

    public static void downloadToFile(final Context context, final String url, final Callback callback) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            try {
                String userAgent = Prefs.getUserAgent(context);
                if (userAgent.isEmpty()) {
                    userAgent = "OTT Navigator/1.7.6.1 (Linux;Android " + Build.VERSION.SDK_INT + "; "
                            + Prefs.getInstallationId(context) + ") ExoPlayerLib/2.15.1";
                }
                OkHttpClient client = new OkHttpClient.Builder()
                        .cookieJar(CookieStore.getInstance())
                        .connectTimeout(15, TimeUnit.SECONDS)
                        .readTimeout(30, TimeUnit.SECONDS)
                        .followRedirects(true)
                        .followSslRedirects(true)
                        .build();
                Request request = new Request.Builder()
                        .url(url)
                        .header("User-Agent", userAgent)
                        .get()
                        .build();
                try (Response response = client.newCall(request).execute()) {
                    if (!response.isSuccessful()) {
                        throw new IOException("Server returned HTTP " + response.code());
                    }
                    if (response.body() == null) {
                        throw new IOException("Empty response from server");
                    }
                    byte[] bytes = readAll(response.body().byteStream(), MAX_BYTES);
                    String text = new String(bytes, StandardCharsets.UTF_8);
                    List<Channel> channels = PlaylistParser.parseString(text);
                    if (channels.isEmpty()) {
                        throw new IOException("No channels found in this playlist. Check the M3U URL.");
                    }
                    saveText(context, text);
                    final int count = channels.size();
                    main.post(() -> callback.onSuccess(count));
                }
            } catch (final Exception e) {
                main.post(() -> callback.onError(e.getMessage() == null ? "Download failed" : e.getMessage()));
            }
        }).start();
    }

    private static byte[] readAll(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
            if (out.size() > maxBytes) {
                throw new IOException("Playlist is too large");
            }
        }
        return out.toByteArray();
    }
}
