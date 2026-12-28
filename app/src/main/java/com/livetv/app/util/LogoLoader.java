package com.livetv.app.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class LogoLoader {
    private static final LogoLoader INSTANCE = new LogoLoader();

    private final LruCache<String, Bitmap> cache;
    private final ExecutorService executor = Executors.newFixedThreadPool(3);
    private final Set<String> inFlight = Collections.synchronizedSet(new HashSet<String>());
    private volatile File diskDir;
    private final Handler main = new Handler(Looper.getMainLooper());

    private LogoLoader() {
        int maxKb = (int) (Runtime.getRuntime().maxMemory() / 1024);
        int capacityKb = Math.max(4 * 1024, maxKb / 8);
        cache = new LruCache<String, Bitmap>(capacityKb) {
            @Override
            protected int sizeOf(String key, Bitmap bitmap) {
                return Math.max(1, bitmap.getByteCount() / 1024);
            }
        };
    }

    public static LogoLoader getInstance() {
        return INSTANCE;
    }

    public void load(final String url, final ImageView target) {
        load(null, url, target);
    }

    public void load(final Context context, final String url, final ImageView target) {
        initDisk(context);
        if (target == null) {
            return;
        }
        if (url == null || url.isEmpty()) {
            target.setTag(null);
            target.setImageBitmap(null);
            return;
        }
        target.setTag(url);
        Bitmap cached = cache.get(url);
        if (cached != null) {
            target.setImageBitmap(cached);
            return;
        }
        target.setImageBitmap(null);
        synchronized (inFlight) {
            if (!inFlight.add(url)) {
                return;
            }
        }
        executor.execute(() -> {
            Bitmap bitmap = null;
            File diskFile = fileFor(url);
            if (diskFile != null && diskFile.exists()) {
                bitmap = BitmapFactory.decodeFile(diskFile.getAbsolutePath());
            }
            if (bitmap == null) {
                HttpURLConnection connection = null;
                try {
                    URL targetUrl = new URL(url);
                    connection = (HttpURLConnection) targetUrl.openConnection();
                    connection.setInstanceFollowRedirects(true);
                    connection.setConnectTimeout(8000);
                    connection.setReadTimeout(8000);
                    connection.setRequestProperty("User-Agent", "LiveTV/1.0 Android");
                    if (connection.getResponseCode() == 200) {
                        try (InputStream in = connection.getInputStream()) {
                            bitmap = BitmapFactory.decodeStream(in);
                        }
                    }
                } catch (Exception ignored) {
                    bitmap = null;
                } finally {
                    if (connection != null) connection.disconnect();
                    inFlight.remove(url);
                }
            } else {
                inFlight.remove(url);
            }
            if (bitmap != null && (bitmap.getWidth() > 480 || bitmap.getHeight() > 480)) {
                float scale = Math.min(480f / bitmap.getWidth(), 480f / bitmap.getHeight());
                int w = Math.max(1, Math.round(bitmap.getWidth() * scale));
                int h = Math.max(1, Math.round(bitmap.getHeight() * scale));
                bitmap = Bitmap.createScaledBitmap(bitmap, w, h, true);
            }
            final Bitmap result = bitmap;
            if (result != null) {
                cache.put(url, result);
                if (diskFile != null && !diskFile.exists()) {
                    try {
                        FileOutputStream out = new FileOutputStream(diskFile);
                        result.compress(Bitmap.CompressFormat.PNG, 90, out);
                        out.close();
                    } catch (Exception ignored) {
                    }
                }
                main.post(() -> {
                    if (url.equals(target.getTag())) {
                        target.setImageBitmap(result);
                    }
                });
            }
        });
    }

    private void initDisk(Context context) {
        if (diskDir != null || context == null) return;
        try {
            File dir = new File(context.getFilesDir(), "logos");
            if (!dir.exists()) dir.mkdirs();
            diskDir = dir;
        } catch (Exception ignored) {
        }
    }

    private File fileFor(String url) {
        if (diskDir == null) return null;
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            byte[] hash = digest.digest(url.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder name = new StringBuilder();
            for (byte b : hash) name.append(String.format("%02x", b & 0xff));
            return new File(diskDir, name.toString() + ".png");
        } catch (Exception ignored) {
            return null;
        }
    }
}
