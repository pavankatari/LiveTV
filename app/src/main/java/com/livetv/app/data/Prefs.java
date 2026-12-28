package com.livetv.app.data;

import android.content.Context;
import android.content.SharedPreferences;

public final class Prefs {
    private static final String NAME = "livetv_prefs";
    private static final String KEY_M3U = "m3u_url";
    private static final String KEY_EPG = "epg_url";
    private static final String KEY_UA = "user_agent";
    private static final String KEY_INSTALL_ID = "install_id";
    private static final String KEY_DEVICE_MODE = "device_mode";
    private static final String KEY_ENGINE = "playback_engine";
    private static final String KEY_CONTAINER = "container_pref";
    private static final String KEY_BUFFER = "buffer_size";
    private static final String KEY_TUNNELING = "tunneling";
    private static final String KEY_LAST_URL = "last_channel_url";
    private static final String KEY_LAST_NAME = "last_channel_name";
    private static final String KEY_LAST_SOURCE = "last_channel_source";
    private static final String KEY_VIDEO_QUALITY = "video_quality_cap";
    private static final String KEY_ASPECT_RATIO = "aspect_ratio";
    private static final String KEY_ROTATION = "rotation_mode";
    private static final String KEY_STARTUP = "startup_mode";
    private static final String KEY_STARTUP_CHANNEL_URL = "startup_channel_url";
    private static final String KEY_STARTUP_CHANNEL_NAME = "startup_channel_name";
    private static final String KEY_STARTUP_CHANNEL_SOURCE = "startup_channel_source";
    private static final String KEY_LAST_UPDATE_CHECK = "last_update_check_ms";
    private static final String KEY_AUDIO_ONLY_DEFAULT = "audio_only_default";
    private static final String KEY_CUSTOM_GROUPS = "custom_groups_json";
    private static final String KEY_AUTO_QUALITY = "auto_quality_enabled";
    private static final String KEY_PARENTAL_PIN = "parental_pin";
    private static final String KEY_PARENTAL_LOCKED = "parental_locked_channels_json";
    private static final String KEY_KIDS_MODE = "kids_mode_enabled";
    private static final String KEY_KIDS_ALLOWED_GROUPS = "kids_allowed_groups_json";
    private static final String KEY_HEALTH_CHECK = "channel_health_json";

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

    public static String getDeviceMode(Context context) {
        String v = prefs(context).getString(KEY_DEVICE_MODE, "");
        return v == null ? "" : v.trim();
    }

    public static void setDeviceMode(Context context, String mode) {
        prefs(context).edit()
                .putString(KEY_DEVICE_MODE, mode == null ? "" : mode.trim())
                .apply();
    }

    public static String getPlaybackEngine(Context context) {
        String v = prefs(context).getString(KEY_ENGINE, "auto");
        return v == null || v.isEmpty() ? "auto" : v.trim();
    }

    public static void setPlaybackEngine(Context context, String value) {
        prefs(context).edit()
                .putString(KEY_ENGINE, value == null ? "auto" : value.trim())
                .apply();
    }

    public static String getContainerPref(Context context) {
        String v = prefs(context).getString(KEY_CONTAINER, "auto");
        return v == null || v.isEmpty() ? "auto" : v.trim();
    }

    public static void setContainerPref(Context context, String value) {
        prefs(context).edit()
                .putString(KEY_CONTAINER, value == null ? "auto" : value.trim())
                .apply();
    }

    public static String getBufferSize(Context context) {
        String v = prefs(context).getString(KEY_BUFFER, "normal");
        return v == null || v.isEmpty() ? "normal" : v.trim();
    }

    public static void setBufferSize(Context context, String value) {
        prefs(context).edit()
                .putString(KEY_BUFFER, value == null ? "normal" : value.trim())
                .apply();
    }

    public static boolean isTunnelingEnabled(Context context) {
        return prefs(context).getBoolean(KEY_TUNNELING, false);
    }

    public static void setTunnelingEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_TUNNELING, enabled).apply();
    }

    public static String getVideoQuality(Context context) {
        String value = prefs(context).getString(KEY_VIDEO_QUALITY, "auto");
        return value == null || value.isEmpty() ? "auto" : value;
    }

    public static void setVideoQuality(Context context, String value) {
        prefs(context).edit().putString(KEY_VIDEO_QUALITY,
                value == null || value.isEmpty() ? "auto" : value).apply();
    }

    public static String getAspectRatio(Context context) {
        String value = prefs(context).getString(KEY_ASPECT_RATIO, "fit");
        return value == null || value.isEmpty() ? "fit" : value;
    }

    public static void setAspectRatio(Context context, String value) {
        prefs(context).edit().putString(KEY_ASPECT_RATIO,
                value == null || value.isEmpty() ? "fit" : value).apply();
    }

    public static String getRotationMode(Context context) {
        String value = prefs(context).getString(KEY_ROTATION, "auto");
        return value == null || value.isEmpty() ? "auto" : value;
    }

    public static void setRotationMode(Context context, String value) {
        prefs(context).edit()
                .putString(KEY_ROTATION, value == null ? "auto" : value).apply();
    }

    public static String getStartupMode(Context context) {
        String value = prefs(context).getString(KEY_STARTUP, "favorites");
        return value == null || value.isEmpty() ? "favorites" : value;
    }

    public static void setStartupMode(Context context, String value) {
        prefs(context).edit()
                .putString(KEY_STARTUP, value == null ? "favorites" : value).apply();
    }

    public static long getLastUpdateCheck(Context context) {
        return prefs(context).getLong(KEY_LAST_UPDATE_CHECK, 0L);
    }

    public static void setLastUpdateCheck(Context context, long value) {
        prefs(context).edit().putLong(KEY_LAST_UPDATE_CHECK, value).apply();
    }

    public static boolean getAudioOnlyDefault(Context context) {
        return prefs(context).getBoolean(KEY_AUDIO_ONLY_DEFAULT, false);
    }

    public static void setAudioOnlyDefault(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_AUDIO_ONLY_DEFAULT, enabled).apply();
    }

    public static String getStartupChannelUrl(Context context) {
        String value = prefs(context).getString(KEY_STARTUP_CHANNEL_URL, "");
        return value == null ? "" : value;
    }

    public static String getStartupChannelName(Context context) {
        String value = prefs(context).getString(KEY_STARTUP_CHANNEL_NAME, "");
        return value == null ? "" : value;
    }

    public static String getStartupChannelSourceId(Context context) {
        String value = prefs(context).getString(KEY_STARTUP_CHANNEL_SOURCE, "");
        return value == null ? "" : value;
    }

    public static void setStartupChannel(Context context, String url, String name, String sourceId) {
        prefs(context).edit()
                .putString(KEY_STARTUP_CHANNEL_URL, url == null ? "" : url)
                .putString(KEY_STARTUP_CHANNEL_NAME, name == null ? "" : name)
                .putString(KEY_STARTUP_CHANNEL_SOURCE, sourceId == null ? "" : sourceId)
                .apply();
    }

    public static void setLastChannel(Context context, String url, String name) {
        setLastChannel(context, url, name, "");
    }

    public static void setLastChannel(Context context, String url, String name, String sourceId) {
        prefs(context).edit()
                .putString(KEY_LAST_URL, url == null ? "" : url)
                .putString(KEY_LAST_NAME, name == null ? "" : name)
                .putString(KEY_LAST_SOURCE, sourceId == null ? "" : sourceId)
                .apply();
    }

    public static String getLastChannelSourceId(Context context) {
        String value = prefs(context).getString(KEY_LAST_SOURCE, "");
        return value == null ? "" : value;
    }

    public static String getLastChannelName(Context context) {
        String value = prefs(context).getString(KEY_LAST_NAME, "");
        return value == null ? "" : value;
    }

    public static String getLastChannelUrl(Context context) {
        String v = prefs(context).getString(KEY_LAST_URL, "");
        return v == null ? "" : v.trim();
    }

    public static void setUrls(Context context, String m3uUrl, String epgUrl) {
        prefs(context).edit()
                .putString(KEY_M3U, m3uUrl == null ? "" : m3uUrl.trim())
                .putString(KEY_EPG, epgUrl == null ? "" : epgUrl.trim())
                .apply();
    }

    /* --- Custom Channel Groups --- */
    public static String getCustomGroups(Context context) {
        return prefs(context).getString(KEY_CUSTOM_GROUPS, "[]");
    }
    public static void setCustomGroups(Context context, String json) {
        prefs(context).edit().putString(KEY_CUSTOM_GROUPS, json).apply();
    }

    /* --- Auto Quality --- */
    public static boolean getAutoQuality(Context context) {
        return prefs(context).getBoolean(KEY_AUTO_QUALITY, false);
    }
    public static void setAutoQuality(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_AUTO_QUALITY, enabled).apply();
    }

    /* --- Parental Control --- */
    public static String getParentalPin(Context context) {
        return prefs(context).getString(KEY_PARENTAL_PIN, "");
    }
    public static void setParentalPin(Context context, String pin) {
        prefs(context).edit().putString(KEY_PARENTAL_PIN, pin == null ? "" : pin).apply();
    }
    public static String getParentalLocked(Context context) {
        return prefs(context).getString(KEY_PARENTAL_LOCKED, "[]");
    }
    public static void setParentalLocked(Context context, String json) {
        prefs(context).edit().putString(KEY_PARENTAL_LOCKED, json).apply();
    }

    /* --- Kids Mode --- */
    public static boolean getKidsMode(Context context) {
        return prefs(context).getBoolean(KEY_KIDS_MODE, false);
    }
    public static void setKidsMode(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_KIDS_MODE, enabled).apply();
    }
    public static String getKidsAllowedGroups(Context context) {
        return prefs(context).getString(KEY_KIDS_ALLOWED_GROUPS, "[]");
    }
    public static void setKidsAllowedGroups(Context context, String json) {
        prefs(context).edit().putString(KEY_KIDS_ALLOWED_GROUPS, json).apply();
    }

    /* --- Channel Health Check --- */
    public static String getChannelHealth(Context context) {
        return prefs(context).getString(KEY_HEALTH_CHECK, "{}");
    }
    public static void setChannelHealth(Context context, String json) {
        prefs(context).edit().putString(KEY_HEALTH_CHECK, json).apply();
    }

    /* --- Theme / Accent / Accessibility --- */
    private static final String KEY_THEME = "theme";
    private static final String KEY_ACCENT_COLOR = "accent_color";
    private static final String KEY_LARGE_TEXT = "large_text";
    private static final String KEY_HIGH_CONTRAST = "high_contrast";

    public static String getTheme(Context context) {
        return prefs(context).getString(KEY_THEME, "dark");
    }
    public static void setTheme(Context context, String theme) {
        prefs(context).edit().putString(KEY_THEME, theme == null ? "dark" : theme).apply();
    }
    public static String getAccentColor(Context context) {
        return prefs(context).getString(KEY_ACCENT_COLOR, "#22D3EE");
    }
    public static void setAccentColor(Context context, String color) {
        prefs(context).edit().putString(KEY_ACCENT_COLOR, color == null ? "#22D3EE" : color).apply();
    }
    public static boolean getLargeText(Context context) {
        return prefs(context).getBoolean(KEY_LARGE_TEXT, false);
    }
    public static void setLargeText(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_LARGE_TEXT, enabled).apply();
    }
    public static boolean getHighContrast(Context context) {
        return prefs(context).getBoolean(KEY_HIGH_CONTRAST, false);
    }
    public static void setHighContrast(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_HIGH_CONTRAST, enabled).apply();
    }

    /* --- Family / Easy Mode --- */
    private static final String KEY_FAMILY_MODE = "family_mode";
    private static final String KEY_FAMILY_AUTOPLAY = "family_autoplay";
    private static final String KEY_FAMILY_FAV_SHELF = "family_fav_shelf";

    public static boolean getFamilyMode(Context context) {
        return prefs(context).getBoolean(KEY_FAMILY_MODE, false);
    }
    public static void setFamilyMode(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_FAMILY_MODE, enabled).apply();
    }
    public static boolean getFamilyAutoplay(Context context) {
        return prefs(context).getBoolean(KEY_FAMILY_AUTOPLAY, false);
    }
    public static void setFamilyAutoplay(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_FAMILY_AUTOPLAY, enabled).apply();
    }
    public static boolean getFamilyFavShelf(Context context) {
        return prefs(context).getBoolean(KEY_FAMILY_FAV_SHELF, false);
    }
    public static void setFamilyFavShelf(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_FAMILY_FAV_SHELF, enabled).apply();
    }

    /* --- PIN Lock --- */
    private static final String KEY_PIN_ENABLED = "pin_enabled";
    private static final String KEY_PIN_CODE = "pin_code";
    private static final String PIN_LOCK_SETTINGS = "pin_lock_settings";
    private static final String PIN_LOCK_PLAYLISTS = "pin_lock_playlists";

    public static boolean getPinEnabled(Context context) {
        return prefs(context).getBoolean(KEY_PIN_ENABLED, false);
    }
    public static void setPinEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_PIN_ENABLED, enabled).apply();
    }
    public static String getPinCode(Context context) {
        return prefs(context).getString(KEY_PIN_CODE, "");
    }
    public static void setPinCode(Context context, String code) {
        prefs(context).edit().putString(KEY_PIN_CODE, code == null ? "" : code).apply();
    }
    public static boolean getPinLockSettings(Context context) {
        return prefs(context).getBoolean(PIN_LOCK_SETTINGS, false);
    }
    public static void setPinLockSettings(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(PIN_LOCK_SETTINGS, enabled).apply();
    }
    public static boolean getPinLockPlaylists(Context context) {
        return prefs(context).getBoolean(PIN_LOCK_PLAYLISTS, false);
    }
    public static void setPinLockPlaylists(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(PIN_LOCK_PLAYLISTS, enabled).apply();
    }

    /* --- Zap History --- */
    private static final String KEY_ZAP_HISTORY = "zap_history_json";

    public static String getZapHistory(Context context) {
        return prefs(context).getString(KEY_ZAP_HISTORY, "[]");
    }
    public static void setZapHistory(Context context, String json) {
        prefs(context).edit().putString(KEY_ZAP_HISTORY, json).apply();
    }
}
