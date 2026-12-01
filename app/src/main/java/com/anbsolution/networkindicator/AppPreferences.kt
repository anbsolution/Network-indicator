package com.anbsolution.networkindicator

import android.content.Context

internal object AppPreferences {
    private const val FILE_NAME = "network_indicator_settings"
    const val KEY_UNIT = "speed_unit"
    const val KEY_INTERVAL = "refresh_interval_ms"
    const val KEY_X = "indicator_x"
    const val KEY_Y = "indicator_y"

    const val UNIT_AUTO = "auto"
    const val UNIT_MBPS = "mbps"
    const val DEFAULT_INTERVAL_MS = 1000L

    fun get(context: Context) =
        context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
}
