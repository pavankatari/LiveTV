package com.livetv.app.util

import android.content.Context
import android.widget.ImageView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy

object LogoLoader {
    @JvmStatic fun getInstance(): LogoLoader = this

    fun load(context: Context, url: String?, target: ImageView) {
        if (context == null || target == null) return
        if (url.isNullOrEmpty()) {
            Glide.with(context).clear(target)
            target.setImageBitmap(null)
            return
        }
        Glide.with(context)
            .load(url)
            .diskCacheStrategy(DiskCacheStrategy.ALL)
            .skipMemoryCache(false)
            .error(android.R.drawable.ic_menu_report_image)
            .into(target)
    }

    fun clear(context: Context?, target: ImageView?) {
        if (context != null && target != null) Glide.with(context).clear(target)
    }
}
