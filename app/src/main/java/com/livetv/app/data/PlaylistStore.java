package com.livetv.app.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import com.livetv.app.model.Channel;
import com.livetv.app.model.PlaylistSource;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Persists named playlists and keeps an independent M3U cache for each source. */
public final class PlaylistStore {
    private static final String LEGACY_FILE = "playlist.m3u";
    private static final String CATALOG_PREFS = "livetv_playlists";
    private static final String KEY_SOURCES = "sources_json";
    private static final String KEY_ACTIVE = "active_source";
    private static final int MAX_BYTES = 25 * 1024 * 1024;

    public interface Callback {
        void onSuccess(int channelCount);
        void onError(String message);
    }

    private PlaylistStore() {}

    public static synchronized List<PlaylistSource> getSources(Context context) {
        SharedPreferences prefs = catalog(context);
        String stored = prefs.getString(KEY_SOURCES, null);
        if (stored != null) return decodeSources(stored);

        List<PlaylistSource> migrated = new ArrayList<>();
        String oldUrl = Prefs.getM3uUrl(context);
        File oldFile = new File(context.getFilesDir(), LEGACY_FILE);
        if (!oldUrl.isEmpty() || (oldFile.exists() && oldFile.length() > 0)) {
            migrated.add(new PlaylistSource("legacy", "Playlist 1", oldUrl,
                    Prefs.getEpgUrl(context), LEGACY_FILE));
            writeCatalog(context, migrated);
            prefs.edit().putString(KEY_ACTIVE, "legacy").apply();
        }
        return migrated;
    }

    public static PlaylistSource getActiveSource(Context context) {
        List<PlaylistSource> sources = getSources(context);
        String activeId = catalog(context).getString(KEY_ACTIVE, "");
        for (PlaylistSource source : sources) {
            if (source.id.equals(activeId)) return source;
        }
        return sources.isEmpty() ? null : sources.get(0);
    }

    public static synchronized PlaylistSource addOrUpdateSource(Context context, String name,
                                                                 String url, String epgUrl) {
        String cleanUrl = url == null ? "" : url.trim();
        if (cleanUrl.isEmpty()) throw new IllegalArgumentException("Playlist URL is required.");
        List<PlaylistSource> sources = getSources(context);
        PlaylistSource match = null;
        for (PlaylistSource source : sources) {
            if (source.url.equals(cleanUrl)) { match = source; break; }
        }
        if (match != null) {
            PlaylistSource updated = new PlaylistSource(match.id,
                    name == null || name.trim().isEmpty() ? match.name : name,
                    cleanUrl, epgUrl, match.cacheFile);
            sources.set(sources.indexOf(match), updated);
            writeCatalog(context, sources);
            setActiveSource(context, updated.id);
            return updated;
        }
        String id = sourceId(cleanUrl);
        String file = "playlist_" + id + ".m3u";
        PlaylistSource created = new PlaylistSource(id,
                name == null || name.trim().isEmpty() ? defaultName(cleanUrl) : name,
                cleanUrl, epgUrl, file);
        sources.add(created);
        writeCatalog(context, sources);
        setActiveSource(context, id);
        return created;
    }

    /** Imports a user-selected M3U file into the same managed playlist catalog. */
    public static synchronized int importLocalM3u(Context context, String name, String identity,
                                                   InputStream input) throws IOException {
        byte[] bytes = readAll(input, MAX_BYTES);
        String text = new String(bytes, StandardCharsets.UTF_8);
        List<Channel> channels = PlaylistParser.parseString(text);
        if (channels.isEmpty()) throw new IOException("No channels found in this M3U file.");
        String sourceKey = "file:" + (identity == null ? "local" : identity);
        String id = sourceId(sourceKey);
        List<PlaylistSource> sources = getSources(context);
        PlaylistSource found = null;
        for (PlaylistSource source : sources) if (source.id.equals(id)) { found = source; break; }
        String cache = found == null ? "playlist_" + id + ".m3u" : found.cacheFile;
        PlaylistSource source = new PlaylistSource(id,
                name == null || name.trim().isEmpty() ? "Local Playlist" : name,
                "", "", cache);
        if (found == null) sources.add(source); else sources.set(sources.indexOf(found), source);
        writeText(new File(context.getFilesDir(), cache), text);
        writeCatalog(context, sources);
        setActiveSource(context, id);
        return channels.size();
    }

    /** Builds the standard Xtream M3U and XMLTV endpoints from provider credentials. */
    public static PlaylistSource addXtreamSource(Context context, String name, String server,
                                                  String username, String password) {
        Uri base = Uri.parse(server == null ? "" : server.trim());
        String scheme = base.getScheme();
        if ((scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https")))
                || base.getHost() == null) {
            throw new IllegalArgumentException("Enter a valid server URL, including http:// or https://");
        }
        String cleanUser = username == null ? "" : username.trim();
        String cleanPass = password == null ? "" : password.trim();
        if (cleanUser.isEmpty() || cleanPass.isEmpty()) {
            throw new IllegalArgumentException("Username and password are required.");
        }
        Uri.Builder playlist = base.buildUpon().encodedPath("/get.php")
                .clearQuery().appendQueryParameter("username", cleanUser)
                .appendQueryParameter("password", cleanPass)
                .appendQueryParameter("type", "m3u_plus").appendQueryParameter("output", "ts");
        Uri.Builder epg = base.buildUpon().encodedPath("/xmltv.php")
                .clearQuery().appendQueryParameter("username", cleanUser)
                .appendQueryParameter("password", cleanPass);
        return addOrUpdateSource(context, name, playlist.build().toString(), epg.build().toString());
    }

    public static synchronized void setActiveSource(Context context, String sourceId) {
        for (PlaylistSource source : getSources(context)) {
            if (source.id.equals(sourceId)) {
                catalog(context).edit().putString(KEY_ACTIVE, source.id).apply();
                Prefs.setUrls(context, source.url, source.epgUrl);
                return;
            }
        }
    }

    public static synchronized void removeSource(Context context, String sourceId) {
        List<PlaylistSource> sources = getSources(context);
        String activeId = catalog(context).getString(KEY_ACTIVE, "");
        PlaylistSource removed = null;
        for (PlaylistSource source : new ArrayList<>(sources)) {
            if (source.id.equals(sourceId)) { removed = source; sources.remove(source); break; }
        }
        if (removed == null) return;
        new File(context.getFilesDir(), removed.cacheFile).delete();
        writeCatalog(context, sources);
        if (sourceId.equals(activeId)) {
            if (sources.isEmpty()) {
                catalog(context).edit().remove(KEY_ACTIVE).apply();
                Prefs.setUrls(context, "", "");
            } else {
                setActiveSource(context, sources.get(0).id);
            }
        }
    }

    public static File playlistFile(Context context) {
        PlaylistSource active = getActiveSource(context);
        return new File(context.getFilesDir(), active == null ? LEGACY_FILE : active.cacheFile);
    }

    public static boolean hasPlaylist(Context context) {
        for (PlaylistSource source : getSources(context)) {
            File file = new File(context.getFilesDir(), source.cacheFile);
            if (file.exists() && file.length() > 0) return true;
        }
        File legacy = new File(context.getFilesDir(), LEGACY_FILE);
        return legacy.exists() && legacy.length() > 0;
    }

    public static long playlistLastModified(Context context) {
        File f = playlistFile(context);
        return f.exists() ? f.lastModified() : 0L;
    }

    public static long allPlaylistsLastModified(Context context) {
        long latest = 0L;
        for (PlaylistSource source : getSources(context)) {
            File file = new File(context.getFilesDir(), source.cacheFile);
            latest = Math.max(latest, file.exists() ? file.lastModified() : 0L);
        }
        return latest;
    }

    public static long catalogSignature(Context context) {
        long value = 17L;
        for (PlaylistSource source : getSources(context)) {
            File file = new File(context.getFilesDir(), source.cacheFile);
            value = value * 31 + source.id.hashCode();
            value = value * 31 + source.name.hashCode();
            value = value * 31 + source.url.hashCode();
            value = value * 31 + (file.exists() ? file.lastModified() : 0L);
            value = value * 31 + (file.exists() ? file.length() : 0L);
        }
        return value;
    }

    /** Returns the combined catalog so search, guide, favorites and playback span all sources. */
    public static List<Channel> loadChannels(Context context) {
        List<PlaylistSource> sources = getSources(context);
        if (sources.isEmpty()) return loadSampleAsset(context);
        List<Channel> all = new ArrayList<>();
        for (PlaylistSource source : sources) all.addAll(loadSourceChannels(context, source.id));
        return all;
    }

    public static List<Channel> loadSourceChannels(Context context, String sourceId) {
        for (PlaylistSource source : getSources(context)) {
            if (!source.id.equals(sourceId)) continue;
            File file = new File(context.getFilesDir(), source.cacheFile);
            if (!file.exists()) return new ArrayList<>();
            try (FileInputStream in = new FileInputStream(file)) {
                List<Channel> parsed = PlaylistParser.parse(in);
                List<Channel> tagged = new ArrayList<>(parsed.size());
                for (Channel channel : parsed) tagged.add(channel.withSource(source.id, source.name));
                return tagged;
            } catch (IOException ignored) {
                return new ArrayList<>();
            }
        }
        return new ArrayList<>();
    }

    private static List<Channel> loadSampleAsset(Context context) {
        try (InputStream in = context.getAssets().open("sample.m3u")) {
            return PlaylistParser.parse(in);
        } catch (IOException ignored) {
            return new ArrayList<>();
        }
    }

    public static int loadSampleToFile(Context context) throws IOException {
        String text;
        try (InputStream in = context.getAssets().open("sample.m3u")) {
            text = new String(readAll(in, MAX_BYTES), StandardCharsets.UTF_8);
        }
        List<PlaylistSource> sources = getSources(context);
        PlaylistSource active = null;
        for (PlaylistSource source : sources) if ("sample".equals(source.id)) active = source;
        if (active == null) {
            active = new PlaylistSource("sample", "Sample Playlist", "", "", "playlist_sample.m3u");
            sources.add(active);
            writeCatalog(context, sources);
        }
        catalog(context).edit().putString(KEY_ACTIVE, active.id).apply();
        Prefs.setUrls(context, "", "");
        writeText(new File(context.getFilesDir(), active.cacheFile), text);
        return PlaylistParser.parseString(text).size();
    }

    public static void saveText(Context context, String text) throws IOException {
        writeText(playlistFile(context), text);
    }

    public static void downloadToFile(final Context context, final String url, final Callback callback) {
        final Handler main = new Handler(Looper.getMainLooper());
        final PlaylistSource source;
        try {
            PlaylistSource known = findSource(context, url);
            source = known == null ? addOrUpdateSource(context, defaultName(url), url, "") : known;
        } catch (Exception e) {
            main.post(() -> callback.onError(e.getMessage()));
            return;
        }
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
                Request request = new Request.Builder().url(source.url)
                        .header("User-Agent", userAgent).get().build();
                try (Response response = client.newCall(request).execute()) {
                    if (!response.isSuccessful()) throw new IOException("Server returned HTTP " + response.code());
                    if (response.body() == null) throw new IOException("Empty response from server");
                    byte[] bytes = readAll(response.body().byteStream(), MAX_BYTES);
                    String text = new String(bytes, StandardCharsets.UTF_8);
                    List<Channel> channels = PlaylistParser.parseString(text);
                    if (channels.isEmpty()) throw new IOException("No channels found. Check the M3U URL.");
                    writeText(new File(context.getFilesDir(), source.cacheFile), text);
                    final int count = channels.size();
                    main.post(() -> callback.onSuccess(count));
                }
            } catch (final Exception e) {
                main.post(() -> callback.onError(e.getMessage() == null ? "Download failed" : e.getMessage()));
            }
        }).start();
    }

    private static PlaylistSource findSource(Context context, String url) {
        String clean = url == null ? "" : url.trim();
        for (PlaylistSource source : getSources(context)) if (source.url.equals(clean)) return source;
        return null;
    }

    private static SharedPreferences catalog(Context context) {
        return context.getApplicationContext().getSharedPreferences(CATALOG_PREFS, Context.MODE_PRIVATE);
    }

    private static void writeCatalog(Context context, List<PlaylistSource> sources) {
        JSONArray array = new JSONArray();
        for (PlaylistSource source : sources) {
            JSONObject item = new JSONObject();
            try {
                item.put("id", source.id);
                item.put("name", source.name);
                item.put("url", source.url);
                item.put("epg", source.epgUrl);
                item.put("cache", source.cacheFile);
                array.put(item);
            } catch (Exception ignored) {}
        }
        catalog(context).edit().putString(KEY_SOURCES, array.toString()).apply();
    }

    private static List<PlaylistSource> decodeSources(String json) {
        List<PlaylistSource> result = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.getJSONObject(i);
                result.add(new PlaylistSource(item.optString("id"), item.optString("name"),
                        item.optString("url"), item.optString("epg"), item.optString("cache")));
            }
        } catch (Exception ignored) {}
        return result;
    }

    private static String sourceId(String url) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder("p");
            for (int i = 0; i < 7; i++) hex.append(String.format(java.util.Locale.US, "%02x", digest[i]));
            return hex.toString();
        } catch (Exception ignored) {
            return "p" + Integer.toHexString(url.hashCode());
        }
    }

    private static String defaultName(String url) {
        try {
            String host = android.net.Uri.parse(url).getHost();
            if (host != null && !host.isEmpty()) return host;
        } catch (Exception ignored) {}
        return "Playlist";
    }

    private static void writeText(File file, String text) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write((text == null ? "" : text).getBytes(StandardCharsets.UTF_8));
        }
    }

    private static byte[] readAll(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
            if (out.size() > maxBytes) throw new IOException("Playlist is too large");
        }
        return out.toByteArray();
    }
}
