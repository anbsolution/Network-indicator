package com.anbsolution.networkindicator

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 48)
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val title = TextView(this).apply {
            text = "Network Speed Indicator"
            textSize = 24f
            gravity = Gravity.CENTER
        }

        statusText = TextView(this).apply {
            text = "Enable permissions, then start the indicator."
            textSize = 16f
            setPadding(0, 32, 0, 32)
            gravity = Gravity.CENTER
        }

        val startButton = Button(this).apply {
            text = "Start indicator"
            setOnClickListener { requestPermissionsAndStart(statusText) }
        }

        val stopButton = Button(this).apply {
            text = "Stop indicator"
            setOnClickListener {
                stopService(Intent(this@MainActivity, SpeedIndicatorService::class.java))
                statusText.text = "Indicator stopped."
            }
        }

        val settingsButton = Button(this).apply {
            text = "Display and background settings"
            setOnClickListener { showSettings() }
        }

        root.addView(title)
        root.addView(statusText)
        root.addView(startButton)
        root.addView(stopButton)
        root.addView(settingsButton)
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (::statusText.isInitialized) {
            statusText.text =
                if (SpeedIndicatorService.isRunning) "Indicator running."
                else "Enable overlay permission, then start the indicator."
        }
    }

    private fun showSettings() {
        val preferences = AppPreferences.get(this)
        val unit = preferences.getString(AppPreferences.KEY_UNIT, AppPreferences.UNIT_AUTO)
        val interval = preferences.getLong(
            AppPreferences.KEY_INTERVAL,
            AppPreferences.DEFAULT_INTERVAL_MS
        )
        val options = arrayOf(
            "Speed unit: Auto (B/s, KB/s, MB/s)${if (unit == AppPreferences.UNIT_AUTO) " ✓" else ""}",
            "Speed unit: Mbps${if (unit == AppPreferences.UNIT_MBPS) " ✓" else ""}",
            "Refresh interval: 0.5 seconds${if (interval == 500L) " ✓" else ""}",
            "Refresh interval: 1 second${if (interval == 1000L) " ✓" else ""}",
            "Refresh interval: 2 seconds${if (interval == 2000L) " ✓" else ""}",
            "Refresh interval: 5 seconds${if (interval == 5000L) " ✓" else ""}",
            "Open battery optimization settings"
        )

        AlertDialog.Builder(this)
            .setTitle("Indicator settings")
            .setItems(options) { _, selected ->
                when (selected) {
                    0 -> preferences.edit().putString(AppPreferences.KEY_UNIT, AppPreferences.UNIT_AUTO).apply()
                    1 -> preferences.edit().putString(AppPreferences.KEY_UNIT, AppPreferences.UNIT_MBPS).apply()
                    2 -> preferences.edit().putLong(AppPreferences.KEY_INTERVAL, 500L).apply()
                    3 -> preferences.edit().putLong(AppPreferences.KEY_INTERVAL, 1000L).apply()
                    4 -> preferences.edit().putLong(AppPreferences.KEY_INTERVAL, 2000L).apply()
                    5 -> preferences.edit().putLong(AppPreferences.KEY_INTERVAL, 5000L).apply()
                    6 -> openBatteryOptimizationSettings()
                }
                if (selected in 0..5) showSettings()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun openBatteryOptimizationSettings() {
        val settingsIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        if (settingsIntent.resolveActivity(packageManager) != null) {
            startActivity(settingsIntent)
            Toast.makeText(
                this,
                "Find Network Indicator and allow unrestricted background use.",
                Toast.LENGTH_LONG
            ).show()
        } else {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")
                )
            )
        }
    }

    private fun requestPermissionsAndStart(status: TextView) {
        if (!Settings.canDrawOverlays(this)) {
            AlertDialog.Builder(this)
                .setTitle("Overlay permission")
                .setMessage("Choose this app and enable \"Allow display over other apps\".")
                .setPositiveButton("Open settings") { _, _ ->
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                }
                .setNegativeButton("Cancel", null)
                .show()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                NOTIFICATION_PERMISSION_REQUEST
            )
            return
        }

        startIndicator(status)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == NOTIFICATION_PERMISSION_REQUEST &&
            grantResults.isNotEmpty() &&
            grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(this, "Notification permission granted", Toast.LENGTH_SHORT).show()
            startIndicator(statusText)
        } else if (requestCode == NOTIFICATION_PERMISSION_REQUEST) {
            Toast.makeText(this, "Notification permission is required", Toast.LENGTH_LONG).show()
        }
    }

    private fun startIndicator(status: TextView) {
        val intent = Intent(this, SpeedIndicatorService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        status.text = "Indicator running."
    }

    companion object {
        private const val NOTIFICATION_PERMISSION_REQUEST = 1001
    }
}
