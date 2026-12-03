package com.anbsolution.networkindicator

import android.content.Context

internal object AppPreferences {
    private const val FILE_NAME = "network_indicator_settings"
    const val KEY_UNIT = "speed_unit"
    const val KEY_INTERVAL = "refresh_interval_ms"
    const val KEY_X = "indicator_x"
    const val KEY_Y = "indicator_y"
    const val KEY_THEME = "indicator_theme"
    const val KEY_ENABLED = "indicator_enabled"
    const val KEY_TEXT_SIZE = "indicator_text_size_sp"
    const val KEY_COMPACT = "indicator_compact"
    const val KEY_CIRCLE_MODE_VERSION = "indicator_circle_mode_version"
    const val KEY_INDICATOR_OPACITY = "indicator_opacity_percent"
    const val KEY_CIRCLE_SIZE_DP = "indicator_circle_size_dp"
    const val KEY_DISPLAY_MODE = "indicator_display_mode"
    const val KEY_LIVE_CONNECTION = "live_connection"
    const val KEY_LIVE_DOWNLOAD = "live_download_bps"
    const val KEY_LIVE_UPLOAD = "live_upload_bps"
    const val KEY_SESSION_RX = "session_rx_bytes"
    const val KEY_SESSION_TX = "session_tx_bytes"
    const val KEY_DAILY_DATE = "daily_traffic_date"
    const val KEY_DAILY_RX = "daily_download_bytes"
    const val KEY_DAILY_TX = "daily_upload_bytes"
    const val KEY_DAILY_HISTORY = "daily_traffic_history"
    const val KEY_HISTORY = "speed_history"
    const val KEY_UPLOAD_HISTORY = "upload_speed_history"
    const val KEY_TOP_POSITION_VERSION = "indicator_top_position_version"

    const val THEME_DARK = "dark"
    const val THEME_LIGHT = "light"
    const val DEFAULT_TEXT_SIZE_SP = 13
    const val DEFAULT_INDICATOR_OPACITY = 100
    const val DEFAULT_CIRCLE_SIZE_DP = 92
    const val DISPLAY_BOTH = "both"
    const val DISPLAY_DOWNLOAD = "download"
    const val DISPLAY_UPLOAD = "upload"

    const val UNIT_AUTO = "auto"
    const val UNIT_MBPS = "mbps"
    const val DEFAULT_INTERVAL_MS = 1000L

    fun get(context: Context) =
        context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
}
