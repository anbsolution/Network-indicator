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

        root.addView(title)
        root.addView(statusText)
        root.addView(startButton)
        root.addView(stopButton)
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (::statusText.isInitialized) {
            statusText.text =
                if (SpeedIndicatorService.isRunning) "Indicator running."
                else "Enable permissions, then start the indicator."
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
