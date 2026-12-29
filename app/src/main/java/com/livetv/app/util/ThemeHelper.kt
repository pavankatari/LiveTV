package com.livetv.app.util

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Window
import android.view.WindowManager
import android.widget.Button
import com.livetv.app.R
import com.livetv.app.data.Prefs

object ThemeHelper {
    fun getAccentHex(context: Context): String = Prefs.getAccentColor(context)

    fun getAccentInt(context: Context): Int {
        return try {
            Color.parseColor(Prefs.getAccentColor(context))
        } catch (_: Exception) {
            context.getColor(R.color.accent)
        }
    }

    fun applyWindow(activity: Activity) {
        val w = activity.window
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        w.clearFlags(
            WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or
                WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION
        )
        w.statusBarColor = Color.TRANSPARENT
        w.navigationBarColor = Color.parseColor("#05070A")
    }

    fun applyAccentToButton(button: Button, context: Context) {
        val accent = getAccentInt(context)
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.cornerRadius = 14f
        d.setStroke(2, accent)
        d.setColor(0xFF12182A.toInt())
        button.background = d
        button.setTextColor(Color.WHITE)
    }

    fun dimAccent(context: Context, alpha: Float): Int {
        val c = getAccentInt(context)
        return Color.argb((255 * alpha).toInt(), Color.red(c), Color.green(c), Color.blue(c))
    }
}
