package com.anbsolution.networkindicator

import android.app.PendingIntent
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class NetworkIndicatorTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        val enabled = AppPreferences.get(this)
            .getBoolean(AppPreferences.KEY_ENABLED, false) || SpeedIndicatorService.isRunning

        if (enabled) {
            AppPreferences.get(this).edit()
                .putBoolean(AppPreferences.KEY_ENABLED, false)
                .apply()
            stopService(Intent(this, SpeedIndicatorService::class.java))
            updateTileState(enabledOverride = false)
            return
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_START_FROM_TILE, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_CODE,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        startActivityAndCollapse(pendingIntent)
    }

    private fun updateTileState(enabledOverride: Boolean? = null) {
        val tile = qsTile ?: return
        val enabled = enabledOverride ?: (AppPreferences.get(this)
            .getBoolean(AppPreferences.KEY_ENABLED, false) || SpeedIndicatorService.isRunning)
        tile.label = "Network Indicator"
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    companion object {
        const val EXTRA_START_FROM_TILE = "start_indicator_from_tile"
        private const val REQUEST_CODE = 1002
    }
}