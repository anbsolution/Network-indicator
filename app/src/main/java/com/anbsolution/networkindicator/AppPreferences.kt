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
    const val KEY_LIVE_CONNECTION = "live_connection"
    const val KEY_LIVE_DOWNLOAD = "live_download_bps"
    const val KEY_LIVE_UPLOAD = "live_upload_bps"
    const val KEY_SESSION_RX = "session_rx_bytes"
    const val KEY_SESSION_TX = "session_tx_bytes"
    const val KEY_HISTORY = "speed_history"
    const val KEY_TOP_POSITION_VERSION = "indicator_top_position_version"

    const val THEME_DARK = "dark"
    const val THEME_LIGHT = "light"
    const val DEFAULT_TEXT_SIZE_SP = 13

    const val UNIT_AUTO = "auto"
    const val UNIT_MBPS = "mbps"
    const val DEFAULT_INTERVAL_MS = 1000L

    fun get(context: Context) =
        context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
}
