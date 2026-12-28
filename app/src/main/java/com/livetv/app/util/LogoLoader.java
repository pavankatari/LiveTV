package com.livetv.app.util;

import android.content.Context;
import android.widget.ImageView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;

/**
 * Image loader for channel logos backed by Glide.
 * Provides aggressive in-memory + disk caching so logos are not re-downloaded
 * on every app launch. Keeps the same load(Context, url, ImageView) API as before.
 */
public final class LogoLoader {
    private static final LogoLoader INSTANCE = new LogoLoader();

    private LogoLoader() {}

    public static LogoLoader getInstance() {
        return INSTANCE;
    }

    public void load(Context context, String url, ImageView target) {
        if (context == null || target == null) {
            return;
        }
        if (url == null || url.isEmpty()) {
            Glide.with(context).clear(target);
            target.setImageBitmap(null);
            return;
        }
        Glide.with(context)
                .load(url)
                .diskCacheStrategy(DiskCacheStrategy.ALL)
                .skipMemoryCache(false)
                .error(android.R.drawable.ic_menu_report_image)
                .into(target);
    }

    public void clear(Context context, ImageView target) {
        if (context != null && target != null) {
            Glide.with(context).clear(target);
        }
    }
}
