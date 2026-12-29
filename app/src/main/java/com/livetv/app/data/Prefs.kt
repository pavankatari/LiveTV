package com.livetv.app.data

import android.content.Context
import android.content.SharedPreferences
import java.util.UUID

object Prefs {
    private const val NAME = "livetv_prefs"

    private const val KEY_M3U = "m3u_url"
    private const val KEY_EPG = "epg_url"
    private const val KEY_UA = "user_agent"
    private const val KEY_INSTALL_ID = "install_id"
    private const val KEY_DEVICE_MODE = "device_mode"
    private const val KEY_ENGINE = "playback_engine"
    private const val KEY_CONTAINER = "container_pref"
    private const val KEY_BUFFER = "buffer_size"
    private const val KEY_TUNNELING = "tunneling"
    private const val KEY_LAST_URL = "last_channel_url"
    private const val KEY_LAST_NAME = "last_channel_name"
    private const val KEY_LAST_SOURCE = "last_channel_source"
    private const val KEY_VIDEO_QUALITY = "video_quality_cap"
    private const val KEY_ASPECT_RATIO = "aspect_ratio"
    private const val KEY_ROTATION = "rotation_mode"
    private const val KEY_STARTUP = "startup_mode"
    private const val KEY_STARTUP_CHANNEL_URL = "startup_channel_url"
    private const val KEY_STARTUP_CHANNEL_NAME = "startup_channel_name"
    private const val KEY_STARTUP_CHANNEL_SOURCE = "startup_channel_source"
    private const val KEY_LAST_UPDATE_CHECK = "last_update_check_ms"
    private const val KEY_AUDIO_ONLY_DEFAULT = "audio_only_default"
    private const val KEY_CUSTOM_GROUPS = "custom_groups_json"
    private const val KEY_AUTO_QUALITY = "auto_quality_enabled"
    private const val KEY_PARENTAL_PIN = "parental_pin"
    private const val KEY_PARENTAL_LOCKED = "parental_locked_channels_json"
    private const val KEY_KIDS_MODE = "kids_mode_enabled"
    private const val KEY_KIDS_ALLOWED_GROUPS = "kids_allowed_groups_json"
    private const val KEY_HEALTH_CHECK = "channel_health_json"

    private const val KEY_THEME = "theme"
    private const val KEY_ACCENT_COLOR = "accent_color"
    private const val KEY_LARGE_TEXT = "large_text"
    private const val KEY_HIGH_CONTRAST = "high_contrast"

    private const val KEY_FAMILY_MODE = "family_mode"
    private const val KEY_FAMILY_AUTOPLAY = "family_autoplay"
    private const val KEY_FAMILY_FAV_SHELF = "family_fav_shelf"

    private const val KEY_PIN_ENABLED = "pin_enabled"
    private const val KEY_PIN_CODE = "pin_code"
    private const val PIN_LOCK_SETTINGS = "pin_lock_settings"
    private const val PIN_LOCK_PLAYLISTS = "pin_lock_playlists"

    private const val KEY_ZAP_HISTORY = "zap_history_json"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    // Playlist / EPG
    fun getM3uUrl(context: Context): String = prefs(context).getString(KEY_M3U, "")?.trim() ?: ""
    fun getEpgUrl(context: Context): String = prefs(context).getString(KEY_EPG, "")?.trim() ?: ""
    fun getUserAgent(context: Context): String = prefs(context).getString(KEY_UA, "")?.trim() ?: ""
    fun setUserAgent(context: Context, userAgent: String) {
        prefs(context).edit().putString(KEY_UA, userAgent.trim()).apply()
    }
    fun getInstallationId(context: Context): String {
        val prefs = prefs(context)
        val existing = prefs.getString(KEY_INSTALL_ID, "") ?: ""
        return if (existing.isNotEmpty()) existing else UUID.randomUUID().toString().replace("-", "").also {
            prefs.edit().putString(KEY_INSTALL_ID, it).apply()
        }
    }
    fun getDeviceMode(context: Context): String = prefs(context).getString(KEY_DEVICE_MODE, "")?.trim() ?: ""
    fun setDeviceMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_DEVICE_MODE, mode.trim()).apply()
    }
    fun getPlaybackEngine(context: Context): String =
        prefs(context).getString(KEY_ENGINE, "auto")?.trim() ?: "auto"
    fun setPlaybackEngine(context: Context, value: String) {
        prefs(context).edit().putString(KEY_ENGINE, value.trim()).apply()
    }
    fun getContainerPref(context: Context): String =
        prefs(context).getString(KEY_CONTAINER, "auto")?.trim() ?: "auto"
    fun setContainerPref(context: Context, value: String) {
        prefs(context).edit().putString(KEY_CONTAINER, value.trim()).apply()
    }
    fun getBufferSize(context: Context): String =
        prefs(context).getString(KEY_BUFFER, "normal")?.trim() ?: "normal"
    fun setBufferSize(context: Context, value: String) {
        prefs(context).edit().putString(KEY_BUFFER, value.trim()).apply()
    }
    fun isTunnelingEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_TUNNELING, false)
    fun setTunnelingEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_TUNNELING, enabled).apply()
    }
    fun getVideoQuality(context: Context): String =
        prefs(context).getString(KEY_VIDEO_QUALITY, "auto")?.trim() ?: "auto"
    fun setVideoQuality(context: Context, value: String) {
        prefs(context).edit().putString(KEY_VIDEO_QUALITY, value.trim()).apply()
    }
    fun getAspectRatio(context: Context): String =
        prefs(context).getString(KEY_ASPECT_RATIO, "fit")?.trim() ?: "fit"
    fun setAspectRatio(context: Context, value: String) {
        prefs(context).edit().putString(KEY_ASPECT_RATIO, value.trim()).apply()
    }
    fun getRotationMode(context: Context): String =
        prefs(context).getString(KEY_ROTATION, "auto")?.trim() ?: "auto"
    fun setRotationMode(context: Context, value: String) {
        prefs(context).edit().putString(KEY_ROTATION, value.trim()).apply()
    }
    fun getStartupMode(context: Context): String =
        prefs(context).getString(KEY_STARTUP, "favorites")?.trim() ?: "favorites"
    fun setStartupMode(context: Context, value: String) {
        prefs(context).edit().putString(KEY_STARTUP, value.trim()).apply()
    }
    fun getLastUpdateCheck(context: Context): Long = prefs(context).getLong(KEY_LAST_UPDATE_CHECK, 0L)
    fun setLastUpdateCheck(context: Context, value: Long) {
        prefs(context).edit().putLong(KEY_LAST_UPDATE_CHECK, value).apply()
    }
    fun getAudioOnlyDefault(context: Context): Boolean = prefs(context).getBoolean(KEY_AUDIO_ONLY_DEFAULT, false)
    fun setAudioOnlyDefault(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUDIO_ONLY_DEFAULT, enabled).apply()
    }
    fun getStartupChannelUrl(context: Context): String =
        prefs(context).getString(KEY_STARTUP_CHANNEL_URL, "") ?: ""
    fun getStartupChannelName(context: Context): String =
        prefs(context).getString(KEY_STARTUP_CHANNEL_NAME, "") ?: ""
    fun getStartupChannelSourceId(context: Context): String =
        prefs(context).getString(KEY_STARTUP_CHANNEL_SOURCE, "") ?: ""
    fun setStartupChannel(context: Context, url: String, name: String, sourceId: String) {
        prefs(context).edit()
            .putString(KEY_STARTUP_CHANNEL_URL, url)
            .putString(KEY_STARTUP_CHANNEL_NAME, name)
            .putString(KEY_STARTUP_CHANNEL_SOURCE, sourceId)
            .apply()
    }
    fun setLastChannel(context: Context, url: String, name: String) =
        setLastChannel(context, url, name, "")
    fun setLastChannel(context: Context, url: String, name: String, sourceId: String) {
        prefs(context).edit()
            .putString(KEY_LAST_URL, url)
            .putString(KEY_LAST_NAME, name)
            .putString(KEY_LAST_SOURCE, sourceId)
            .apply()
    }
    fun getLastChannelSourceId(context: Context): String =
        prefs(context).getString(KEY_LAST_SOURCE, "") ?: ""
    fun getLastChannelName(context: Context): String =
        prefs(context).getString(KEY_LAST_NAME, "") ?: ""
    fun getLastChannelUrl(context: Context): String =
        prefs(context).getString(KEY_LAST_URL, "")?.trim() ?: ""
    fun setUrls(context: Context, m3uUrl: String, epgUrl: String) {
        prefs(context).edit()
            .putString(KEY_M3U, m3uUrl.trim())
            .putString(KEY_EPG, epgUrl.trim())
            .apply()
    }

    // Custom Channel Groups
    fun getCustomGroups(context: Context): String = prefs(context).getString(KEY_CUSTOM_GROUPS, "[]") ?: "[]"
    fun setCustomGroups(context: Context, json: String) {
        prefs(context).edit().putString(KEY_CUSTOM_GROUPS, json).apply()
    }

    // Auto Quality
    fun getAutoQuality(context: Context): Boolean = prefs(context).getBoolean(KEY_AUTO_QUALITY, false)
    fun setAutoQuality(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_QUALITY, enabled).apply()
    }

    // Parental Control
    fun getParentalPin(context: Context): String = prefs(context).getString(KEY_PARENTAL_PIN, "") ?: ""
    fun setParentalPin(context: Context, pin: String) {
        prefs(context).edit().putString(KEY_PARENTAL_PIN, pin).apply()
    }
    fun getParentalLocked(context: Context): String =
        prefs(context).getString(KEY_PARENTAL_LOCKED, "[]") ?: "[]"
    fun setParentalLocked(context: Context, json: String) {
        prefs(context).edit().putString(KEY_PARENTAL_LOCKED, json).apply()
    }

    // Kids Mode
    fun getKidsMode(context: Context): Boolean = prefs(context).getBoolean(KEY_KIDS_MODE, false)
    fun setKidsMode(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_KIDS_MODE, enabled).apply()
    }
    fun getKidsAllowedGroups(context: Context): String =
        prefs(context).getString(KEY_KIDS_ALLOWED_GROUPS, "[]") ?: "[]"
    fun setKidsAllowedGroups(context: Context, json: String) {
        prefs(context).edit().putString(KEY_KIDS_ALLOWED_GROUPS, json).apply()
    }

    // Channel Health Check
    fun getChannelHealth(context: Context): String = prefs(context).getString(KEY_HEALTH_CHECK, "{}") ?: "{}"
    fun setChannelHealth(context: Context, json: String) {
        prefs(context).edit().putString(KEY_HEALTH_CHECK, json).apply()
    }

    // Theme / Accent / Accessibility
    fun getTheme(context: Context): String = prefs(context).getString(KEY_THEME, "dark") ?: "dark"
    fun setTheme(context: Context, theme: String) {
        prefs(context).edit().putString(KEY_THEME, theme).apply()
    }
    fun getAccentColor(context: Context): String =
        prefs(context).getString(KEY_ACCENT_COLOR, "#22D3EE") ?: "#22D3EE"
    fun setAccentColor(context: Context, color: String) {
        prefs(context).edit().putString(KEY_ACCENT_COLOR, color).apply()
    }
    fun getLargeText(context: Context): Boolean = prefs(context).getBoolean(KEY_LARGE_TEXT, false)
    fun setLargeText(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_LARGE_TEXT, enabled).apply()
    }
    fun getHighContrast(context: Context): Boolean = prefs(context).getBoolean(KEY_HIGH_CONTRAST, false)
    fun setHighContrast(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HIGH_CONTRAST, enabled).apply()
    }

    // Family / Easy Mode
    fun getFamilyMode(context: Context): Boolean = prefs(context).getBoolean(KEY_FAMILY_MODE, false)
    fun setFamilyMode(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_FAMILY_MODE, enabled).apply()
    }
    fun getFamilyAutoplay(context: Context): Boolean = prefs(context).getBoolean(KEY_FAMILY_AUTOPLAY, false)
    fun setFamilyAutoplay(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_FAMILY_AUTOPLAY, enabled).apply()
    }
    fun getFamilyFavShelf(context: Context): Boolean = prefs(context).getBoolean(KEY_FAMILY_FAV_SHELF, false)
    fun setFamilyFavShelf(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_FAMILY_FAV_SHELF, enabled).apply()
    }

    // PIN Lock
    fun getPinEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_PIN_ENABLED, false)
    fun setPinEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_PIN_ENABLED, enabled).apply()
    }
    fun getPinCode(context: Context): String = prefs(context).getString(KEY_PIN_CODE, "") ?: ""
    fun setPinCode(context: Context, code: String) {
        prefs(context).edit().putString(KEY_PIN_CODE, code).apply()
    }
    fun getPinLockSettings(context: Context): Boolean = prefs(context).getBoolean(PIN_LOCK_SETTINGS, false)
    fun setPinLockSettings(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(PIN_LOCK_SETTINGS, enabled).apply()
    }
    fun getPinLockPlaylists(context: Context): Boolean = prefs(context).getBoolean(PIN_LOCK_PLAYLISTS, false)
    fun setPinLockPlaylists(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(PIN_LOCK_PLAYLISTS, enabled).apply()
    }

    // Zap History
    fun getZapHistory(context: Context): String = prefs(context).getString(KEY_ZAP_HISTORY, "[]") ?: "[]"
    fun setZapHistory(context: Context, json: String) {
        prefs(context).edit().putString(KEY_ZAP_HISTORY, json).apply()
    }
}
