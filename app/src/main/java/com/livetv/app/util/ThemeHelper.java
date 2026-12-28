package com.livetv.app.util;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;

import com.livetv.app.R;
import com.livetv.app.data.Prefs;

/**
 * Premium design-system helper.
 * Applies dynamic accent color, glass surfaces, and window transitions
 * derived from the user's theme choice (Dark / Light / Black).
 */
public final class ThemeHelper {
    private ThemeHelper() {}

    public static String getAccentHex(Context context) {
        return Prefs.getAccentColor(context);
    }

    public static int getAccentInt(Context context) {
        try {
            return Color.parseColor(Prefs.getAccentColor(context));
        } catch (Exception e) {
            return context.getColor(R.color.accent);
        }
    }

    public static void applyWindow(Activity activity) {
        Window w = activity.getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.parseColor("#05070A"));
    }

    public static void applyAccentToButton(Button button, Context context) {
        int accent = getAccentInt(context);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(14f);
        d.setStroke(2, accent);
        d.setColor(0xFF12182A);
        button.setBackground(d);
        button.setTextColor(Color.WHITE);
    }

    public static int dimAccent(Context context, float alpha) {
        int c = getAccentInt(context);
        return Color.argb((int) (255 * alpha), Color.red(c), Color.green(c), Color.blue(c));
    }
}
