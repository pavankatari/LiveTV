package com.livetv.app.util;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.InputStream;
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
            if (bitmap != null && (bitmap.getWidth() > 480 || bitmap.getHeight() > 480)) {
                float scale = Math.min(480f / bitmap.getWidth(), 480f / bitmap.getHeight());
                int w = Math.max(1, Math.round(bitmap.getWidth() * scale));
                int h = Math.max(1, Math.round(bitmap.getHeight() * scale));
                bitmap = Bitmap.createScaledBitmap(bitmap, w, h, true);
            }
            final Bitmap result = bitmap;
            if (result != null) {
                cache.put(url, result);
                main.post(() -> {
                    if (url.equals(target.getTag())) {
                        target.setImageBitmap(result);
                    }
                });
            }
        });
    }
}
