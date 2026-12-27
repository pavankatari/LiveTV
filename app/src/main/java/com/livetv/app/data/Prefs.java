package com.livetv.app.data;

import android.content.Context;
import android.content.SharedPreferences;

public final class Prefs {
    private static final String NAME = "livetv_prefs";
    private static final String KEY_M3U = "m3u_url";
    private static final String KEY_EPG = "epg_url";
    private static final String KEY_UA = "user_agent";
    private static final String KEY_INSTALL_ID = "install_id";

    private Prefs() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public static String getM3uUrl(Context context) {
        String v = prefs(context).getString(KEY_M3U, "");
        return v == null ? "" : v.trim();
    }

    public static String getEpgUrl(Context context) {
        String v = prefs(context).getString(KEY_EPG, "");
        return v == null ? "" : v.trim();
    }

    public static String getUserAgent(Context context) {
        String v = prefs(context).getString(KEY_UA, "");
        return v == null ? "" : v.trim();
    }

    public static void setUserAgent(Context context, String userAgent) {
        prefs(context).edit()
                .putString(KEY_UA, userAgent == null ? "" : userAgent.trim())
                .apply();
    }

    public static String getInstallationId(Context context) {
        SharedPreferences prefs = prefs(context);
        String existing = prefs.getString(KEY_INSTALL_ID, "");
        if (existing != null && !existing.isEmpty()) {
            return existing;
        }
        String created = java.util.UUID.randomUUID().toString().replace("-", "");
        prefs.edit().putString(KEY_INSTALL_ID, created).apply();
        return created;
    }

    public static void setUrls(Context context, String m3uUrl, String epgUrl) {
        prefs(context).edit()
                .putString(KEY_M3U, m3uUrl == null ? "" : m3uUrl.trim())
                .putString(KEY_EPG, epgUrl == null ? "" : epgUrl.trim())
                .apply();
    }
}
