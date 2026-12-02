package com.anbsolution.networkindicator

import android.app.NotificationChannel
import android.app.NotificationManager
import android.graphics.drawable.GradientDrawable
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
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
    private var refreshIntervalMs = AppPreferences.DEFAULT_INTERVAL_MS
    private var sessionRxBytes = 0L
    private var sessionTxBytes = 0L

    private val updateTask = object : Runnable {
        override fun run() {
            updateSpeed()
            refreshIntervalMs = AppPreferences.get(this@SpeedIndicatorService).getLong(
                AppPreferences.KEY_INTERVAL,
                AppPreferences.DEFAULT_INTERVAL_MS
            ).coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)
            handler.postDelayed(this, refreshIntervalMs)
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
        lastRxBytes = android.net.TrafficStats.getTotalRxBytes()
        lastTxBytes = android.net.TrafficStats.getTotalTxBytes()
        lastTime = System.currentTimeMillis()
        sessionRxBytes = 0L
        sessionTxBytes = 0L
        refreshIntervalMs = AppPreferences.get(this).getLong(
            AppPreferences.KEY_INTERVAL,
            AppPreferences.DEFAULT_INTERVAL_MS
        ).coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)
        handler.removeCallbacks(updateTask)
        handler.postDelayed(updateTask, refreshIntervalMs)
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
            .setContentTitle(speedText)
            .setContentText("Tap to open speed settings")
            .setStyle(NotificationCompat.BigTextStyle().bigText(speedText))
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
        val theme = AppPreferences.get(this).getString(AppPreferences.KEY_THEME, AppPreferences.THEME_DARK)
        val darkTheme = theme == AppPreferences.THEME_DARK
        speedText = TextView(this).apply {
            text = "↓ 0 B/s\n↑ 0 B/s\nWi-Fi"
            textSize = 13f
            typeface = Typeface.create("sans", Typeface.BOLD)
            setTextColor(if (darkTheme) Color.WHITE else Color.parseColor("#17201B"))
            setLineSpacing(3f, 1f)
            setPadding(28, 18, 28, 18)
            gravity = Gravity.START
        }

        indicator = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            if (darkTheme) {
                setBackgroundResource(R.drawable.indicator_background)
            } else {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(Color.parseColor("#F7FBF8"))
                    setStroke(dp(1), Color.parseColor("#BFCBC3"))
                    cornerRadius = dp(14).toFloat()
                }
            }
            elevation = 16f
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
            val preferences = AppPreferences.get(this@SpeedIndicatorService)
            x = preferences.getInt(AppPreferences.KEY_X, 24)
            y = preferences.getInt(AppPreferences.KEY_Y, 180)
        }
        initialParams = params
        windowManager.addView(indicator, params)
        indicator.post {
            if (indicator.isAttachedToWindow) {
                val width = windowManager.defaultDisplay.width
                val height = windowManager.defaultDisplay.height
                params.x = params.x.coerceIn(0, (width - indicator.width).coerceAtLeast(0))
                params.y = params.y.coerceIn(0, (height - indicator.height).coerceAtLeast(0))
                windowManager.updateViewLayout(indicator, params)
            }
        }
    }

    private fun updateSpeed() {
        val now = System.currentTimeMillis()
        val elapsedSeconds = ((now - lastTime).coerceAtLeast(1L)).toDouble() / 1000.0
        val rxBytes = android.net.TrafficStats.getTotalRxBytes()
        val txBytes = android.net.TrafficStats.getTotalTxBytes()
        val downloadPerSecond = ((rxBytes - lastRxBytes).coerceAtLeast(0).toDouble() / elapsedSeconds).toLong()
        val uploadPerSecond = ((txBytes - lastTxBytes).coerceAtLeast(0).toDouble() / elapsedSeconds).toLong()

        sessionRxBytes += (rxBytes - lastRxBytes).coerceAtLeast(0)
        sessionTxBytes += (txBytes - lastTxBytes).coerceAtLeast(0)

        val connection = getConnectionType()
        val text = "↓ ${formatSpeed(downloadPerSecond)}\n↑ ${formatSpeed(uploadPerSecond)}\n$connection"
        speedText.text = text

        val notificationText =
            "↓ ${formatSpeed(downloadPerSecond)}  •  ↑ ${formatSpeed(uploadPerSecond)}"
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(notificationText))

        val preferences = AppPreferences.get(this)
        preferences.edit()
            .putString(AppPreferences.KEY_LIVE_CONNECTION, connection)
            .putLong(AppPreferences.KEY_LIVE_DOWNLOAD, downloadPerSecond)
            .putLong(AppPreferences.KEY_LIVE_UPLOAD, uploadPerSecond)
            .putLong(AppPreferences.KEY_SESSION_RX, sessionRxBytes)
            .putLong(AppPreferences.KEY_SESSION_TX, sessionTxBytes)
            .apply()

        val history = preferences.getString(AppPreferences.KEY_HISTORY, "")
            .orEmpty()
            .split(',')
            .filter { it.isNotBlank() }
            .takeLast(29)
            .toMutableList()
        history.add(downloadPerSecond.toString())
        preferences.edit()
            .putString(AppPreferences.KEY_HISTORY, history.joinToString(","))
            .apply()

        sendBroadcast(Intent(ACTION_LIVE_UPDATE).apply {
            putExtra(EXTRA_CONNECTION, connection)
            putExtra(EXTRA_DOWNLOAD, downloadPerSecond)
            putExtra(EXTRA_UPLOAD, uploadPerSecond)
            putExtra(EXTRA_RX, sessionRxBytes)
            putExtra(EXTRA_TX, sessionTxBytes)
        })

        lastRxBytes = rxBytes
        lastTxBytes = txBytes
        lastTime = now
    }

    private fun getConnectionType(): String {
        val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.activeNetwork ?: return "Offline"
        val capabilities = manager.getNetworkCapabilities(network) ?: return "Offline"
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun formatSpeed(bytesPerSecond: Long): String {
        val unit = AppPreferences.get(this).getString(
            AppPreferences.KEY_UNIT,
            AppPreferences.UNIT_AUTO
        )
        if (unit == AppPreferences.UNIT_MBPS) {
            return String.format("%.2f Mbps", bytesPerSecond * 8.0 / 1_000_000.0)
        }
        if (bytesPerSecond < 1024) return "$bytesPerSecond B/s"
        val kb = bytesPerSecond / 1024.0
        if (kb < 1024) return String.format("%.1f KB/s", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format("%.1f MB/s", mb)
        return String.format("%.1f GB/s", mb / 1024.0)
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
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    AppPreferences.get(this@SpeedIndicatorService).edit()
                        .putInt(AppPreferences.KEY_X, params.x)
                        .putInt(AppPreferences.KEY_Y, params.y)
                        .apply()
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
        const val ACTION_LIVE_UPDATE = "com.anbsolution.networkindicator.LIVE_UPDATE"
        const val EXTRA_CONNECTION = "connection"
        const val EXTRA_DOWNLOAD = "download"
        const val EXTRA_UPLOAD = "upload"
        const val EXTRA_RX = "rx"
        const val EXTRA_TX = "tx"
        private const val MIN_INTERVAL_MS = 500L
        private const val MAX_INTERVAL_MS = 5000L
        @Volatile
        var isRunning = false
            private set
    }
}
