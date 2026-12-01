package com.anbsolution.networkindicator

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat

class SpeedIndicatorService : Service() {
    private lateinit var windowManager: WindowManager
    private lateinit var indicator: LinearLayout
    private lateinit var speedText: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var lastRxBytes = 0L
    private var lastTxBytes = 0L
    private var lastTime = 0L
    private var initialParams: WindowManager.LayoutParams? = null

    private val updateTask = object : Runnable {
        override fun run() {
            updateSpeed()
            handler.postDelayed(this, UPDATE_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createIndicator()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_INDICATOR) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        isRunning = true
        startForeground(NOTIFICATION_ID, buildNotification("Downloading: 0 B/s  •  Uploading: 0 B/s"))
        lastRxBytes = readMobileRxBytes()
        lastTxBytes = readMobileTxBytes()
        lastTime = System.currentTimeMillis()
        handler.removeCallbacks(updateTask)
        handler.post(updateTask)
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        handler.removeCallbacks(updateTask)
        if (::indicator.isInitialized) {
            windowManager.removeView(indicator)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Network indicator",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows network speed monitoring status"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(speedText: String) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Network speed")
            .setContentText(speedText)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .addAction(
                0,
                "Stop",
                PendingIntent.getService(
                    this,
                    1,
                    Intent(this, SpeedIndicatorService::class.java).setAction(ACTION_STOP_INDICATOR),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()

    private fun createIndicator() {
        speedText = TextView(this).apply {
            text = "↓ 0 B/s\n↑ 0 B/s"
            textSize = 12f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(24, 16, 24, 16)
            gravity = Gravity.CENTER
        }

        indicator = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.indicator_background)
            elevation = 12f
            addView(speedText)
            setOnTouchListener(DragTouchListener())
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 180
        }
        initialParams = params
        windowManager.addView(indicator, params)
    }

    private fun updateSpeed() {
        val now = System.currentTimeMillis()
        val elapsedSeconds = ((now - lastTime).coerceAtLeast(1L)).toDouble() / 1000.0
        val rxBytes = readMobileRxBytes()
        val txBytes = readMobileTxBytes()
        val downloadPerSecond = ((rxBytes - lastRxBytes).coerceAtLeast(0).toDouble() / elapsedSeconds).toLong()
        val uploadPerSecond = ((txBytes - lastTxBytes).coerceAtLeast(0).toDouble() / elapsedSeconds).toLong()

        val text = "↓ ${formatBytes(downloadPerSecond)}/s\n↑ ${formatBytes(uploadPerSecond)}/s"
        speedText.text = text

        val notificationText = "Downloading: ${formatBytes(downloadPerSecond)}/s  •  Uploading: ${formatBytes(uploadPerSecond)}/s"
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(notificationText))

        lastRxBytes = rxBytes
        lastTxBytes = txBytes
        lastTime = now
    }

    private fun readMobileRxBytes(): Long {
        val mobileBytes = android.net.TrafficStats.getMobileRxBytes()
        return if (mobileBytes >= 0) mobileBytes else android.net.TrafficStats.getTotalRxBytes()
    }

    private fun readMobileTxBytes(): Long {
        val mobileBytes = android.net.TrafficStats.getMobileTxBytes()
        return if (mobileBytes >= 0) mobileBytes else android.net.TrafficStats.getTotalTxBytes()
    }

    private fun formatBytes(bytesPerSecond: Long): String {
        if (bytesPerSecond < 1024) return "$bytesPerSecond B"
        val kb = bytesPerSecond / 1024.0
        if (kb < 1024) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format("%.1f MB", mb)
        return String.format("%.1f GB", mb / 1024.0)
    }

    private inner class DragTouchListener : View.OnTouchListener {
        private var startX = 0
        private var startY = 0
        private var touchStartX = 0f
        private var touchStartY = 0f

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            val params = initialParams ?: return false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    val display = windowManager.defaultDisplay
                    val width = display.width
                    val height = display.height
                    val indicatorWidth = indicator.width
                    val indicatorHeight = indicator.height
                    val requestedX = startX + (event.rawX - touchStartX).toInt()
                    val requestedY = startY + (event.rawY - touchStartY).toInt()
                    params.x = requestedX.coerceIn(0, (width - indicatorWidth).coerceAtLeast(0))
                    params.y = requestedY.coerceIn(0, (height - indicatorHeight).coerceAtLeast(0))
                    windowManager.updateViewLayout(indicator, params)
                }
            }
            return true
        }
    }

    companion object {
        const val ACTION_STOP_INDICATOR =
            "com.anbsolution.networkindicator.ACTION_STOP_INDICATOR"
        private const val CHANNEL_ID = "network_indicator_channel"
        private const val NOTIFICATION_ID = 4242
        private const val UPDATE_INTERVAL_MS = 1000L
        @Volatile
        var isRunning = false
            private set
    }
}
