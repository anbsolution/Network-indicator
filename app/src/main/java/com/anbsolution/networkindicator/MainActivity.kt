package com.anbsolution.networkindicator

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var statusTitle: TextView
    private lateinit var statusDetail: TextView
    private lateinit var indicatorSwitch: Switch
    private lateinit var statusDot: View
    private lateinit var liveDownload: TextView
    private lateinit var liveUpload: TextView
    private lateinit var liveConnection: TextView
    private lateinit var sessionDownload: TextView
    private lateinit var sessionUpload: TextView
    private lateinit var historyView: SpeedHistoryView
    private var updatingSwitch = false
    private var pendingStart = false

    private val liveReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != SpeedIndicatorService.ACTION_LIVE_UPDATE) return
            liveDownload.text = formatBytesPerSecond(intent.getLongExtra(SpeedIndicatorService.EXTRA_DOWNLOAD, 0L))
            liveUpload.text = formatBytesPerSecond(intent.getLongExtra(SpeedIndicatorService.EXTRA_UPLOAD, 0L))
            liveConnection.text = intent.getStringExtra(SpeedIndicatorService.EXTRA_CONNECTION) ?: "Connected"
            sessionDownload.text = formatBytes(intent.getLongExtra(SpeedIndicatorService.EXTRA_RX, 0L))
            sessionUpload.text = formatBytes(intent.getLongExtra(SpeedIndicatorService.EXTRA_TX, 0L))
            refreshHistory()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#F3F7F5")
        window.navigationBarColor = Color.parseColor("#F3F7F5")

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(28))
        }

        val header = TextView(this).apply {
            text = "Network Indicator"
            textSize = 24f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.parseColor("#17201B"))
        }

        val subtitle = TextView(this).apply {
            text = "Live speed and session activity"
            textSize = 13f
            setPadding(0, dp(4), 0, dp(18))
            setTextColor(Color.parseColor("#66736C"))
        }

        val statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = roundedBackground("#172820", 8f)
            minimumHeight = dp(82)
        }

        statusDot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply {
                marginEnd = dp(12)
            }
            background = roundedBackground("#B7EF72", 5f)
        }

        val statusCopy = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        statusTitle = TextView(this).apply {
            text = "Indicator off"
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.WHITE)
        }
        statusDetail = TextView(this).apply {
            text = "Start to monitor download and upload speed"
            textSize = 13f
            setPadding(0, dp(3), 0, 0)
            setTextColor(Color.parseColor("#C2D0C7"))
        }
        statusCopy.addView(statusTitle)
        statusCopy.addView(statusDetail)
        statusCard.addView(statusDot)
        statusCard.addView(statusCopy)

        indicatorSwitch = Switch(this).apply {
            text = "Floating indicator"
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.parseColor("#17201B"))
            setPadding(dp(4), dp(8), dp(4), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
            setOnCheckedChangeListener { _, enabled ->
                if (updatingSwitch) return@setOnCheckedChangeListener
                if (enabled) {
                    requestPermissionsAndStart()
                } else {
                    pendingStart = false
                    if (SpeedIndicatorService.isRunning) stopIndicator()
                    else AppPreferences.get(this@MainActivity).edit()
                        .putBoolean(AppPreferences.KEY_ENABLED, false)
                        .apply()
                    updateRunningState()
                }
            }
        }

        val liveCard = buildLiveCard()
        val historyCard = buildHistoryCard()
        val preferencesCard = buildPreferencesCard()

        val batteryCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
            background = roundedBackground("#FFFFFF", 8f)
            elevation = dp(2).toFloat()
            setOnClickListener { openBatteryOptimizationSettings() }
        }
        batteryCard.addView(sectionTitle("Background reliability"))
        batteryCard.addView(TextView(this).apply {
            text = "Allow unrestricted use for stable monitoring"
            textSize = 13f
            setPadding(0, dp(4), 0, 0)
            setTextColor(Color.parseColor("#66736C"))
        })

        content.addView(header)
        content.addView(subtitle)
        content.addView(statusCard)
        content.addView(indicatorSwitch)
        content.addView(liveCard)
        content.addView(historyCard)
        content.addView(preferencesCard)
        content.addView(batteryCard)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.parseColor("#F3F7F5"))
            addView(content)
        }
        setContentView(scroll)
        updateRunningState()
    }

    private fun buildLiveCard(): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
            background = roundedBackground("#FFFFFF", 8f)
            elevation = dp(2).toFloat()
        }
        val liveHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        liveConnection = TextView(this).apply {
            text = "Detecting"
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(5), dp(10), dp(5))
            setTextColor(Color.parseColor("#176B45"))
            background = roundedBackground("#E8F4EA", 8f)
        }
        liveHeader.addView(sectionTitle("Live traffic"), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        liveHeader.addView(liveConnection)
        card.addView(liveHeader)

        val metrics = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        liveDownload = metricValue("0 B/s")
        liveUpload = metricValue("0 B/s")
        metrics.addView(metricColumn("DOWNLOAD", liveDownload))
        metrics.addView(metricColumn("UPLOAD", liveUpload))
        card.addView(metrics)

        card.addView(View(this).apply {
            setBackgroundColor(Color.parseColor("#E8EDE9"))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
                topMargin = dp(14)
            }
        })

        val totals = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        sessionDownload = TextView(this).apply { text = "0 B" }
        sessionUpload = TextView(this).apply { text = "0 B" }
        totals.addView(metricColumn("DOWNLOADED", sessionDownload))
        totals.addView(metricColumn("UPLOADED", sessionUpload))
        card.addView(totals)
        refreshLivePreferences()
        return card
    }

    private fun buildHistoryCard(): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
            background = roundedBackground("#FFFFFF", 8f)
            elevation = dp(2).toFloat()
        }
        card.addView(sectionTitle("Download activity"))
        historyView = SpeedHistoryView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(72)
            ).apply { topMargin = dp(10) }
        }
        card.addView(historyView)
        refreshHistory()
        return card
    }

    private fun buildPreferencesCard(): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
            background = roundedBackground("#FFFFFF", 8f)
            elevation = dp(2).toFloat()
        }
        card.addView(sectionTitle("Display"))
        card.addView(label("Speed unit"))

        val preferences = AppPreferences.get(this)
        val unitRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        val auto = unitButton("Auto", preferences.getString(AppPreferences.KEY_UNIT, AppPreferences.UNIT_AUTO) == AppPreferences.UNIT_AUTO)
        val mbps = unitButton("Mbps", preferences.getString(AppPreferences.KEY_UNIT, AppPreferences.UNIT_AUTO) == AppPreferences.UNIT_MBPS)
        auto.setOnClickListener {
            preferences.edit().putString(AppPreferences.KEY_UNIT, AppPreferences.UNIT_AUTO).apply()
            refreshUnitButtons(unitRow, AppPreferences.UNIT_AUTO)
        }
        mbps.setOnClickListener {
            preferences.edit().putString(AppPreferences.KEY_UNIT, AppPreferences.UNIT_MBPS).apply()
            refreshUnitButtons(unitRow, AppPreferences.UNIT_MBPS)
        }
        unitRow.addView(auto)
        unitRow.addView(mbps)
        card.addView(unitRow)

        card.addView(label("Refresh interval").apply {
            (layoutParams as? LinearLayout.LayoutParams)?.topMargin = dp(16)
        })
        val intervalRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        val intervals = listOf(500L to "0.5s", 1000L to "1s", 2000L to "2s", 5000L to "5s")
        val currentInterval = preferences.getLong(AppPreferences.KEY_INTERVAL, AppPreferences.DEFAULT_INTERVAL_MS)
        intervals.forEach { (milliseconds, name) ->
            val button = intervalButton(name, milliseconds == currentInterval)
            button.setOnClickListener {
                preferences.edit().putLong(AppPreferences.KEY_INTERVAL, milliseconds).apply()
                refreshIntervalButtons(intervalRow, milliseconds)
            }
            intervalRow.addView(button)
        }
        card.addView(intervalRow)

        card.addView(label("Indicator theme").apply {
            (layoutParams as? LinearLayout.LayoutParams)?.topMargin = dp(16)
        })
        val themeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        val currentTheme = preferences.getString(AppPreferences.KEY_THEME, AppPreferences.THEME_DARK)
        val darkTheme = unitButton("Dark", currentTheme == AppPreferences.THEME_DARK)
        val lightTheme = unitButton("Light", currentTheme == AppPreferences.THEME_LIGHT)
        darkTheme.setOnClickListener {
            preferences.edit().putString(AppPreferences.KEY_THEME, AppPreferences.THEME_DARK).apply()
            refreshThemeButtons(themeRow, AppPreferences.THEME_DARK)
        }
        lightTheme.setOnClickListener {
            preferences.edit().putString(AppPreferences.KEY_THEME, AppPreferences.THEME_LIGHT).apply()
            refreshThemeButtons(themeRow, AppPreferences.THEME_LIGHT)
        }
        themeRow.addView(darkTheme)
        themeRow.addView(lightTheme)
        card.addView(themeRow)

        card.addView(label("Text size").apply {
            (layoutParams as? LinearLayout.LayoutParams)?.topMargin = dp(16)
        })
        val textSizeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        val textSizes = listOf(11 to "Small", 13 to "Medium", 16 to "Large")
        val selectedTextSize = preferences.getInt(
            AppPreferences.KEY_TEXT_SIZE,
            AppPreferences.DEFAULT_TEXT_SIZE_SP
        )
        textSizes.forEach { (size, title) ->
            val button = unitButton(title, selectedTextSize == size)
            button.setOnClickListener {
                preferences.edit().putInt(AppPreferences.KEY_TEXT_SIZE, size).apply()
                refreshTextSizeButtons(textSizeRow, size)
            }
            textSizeRow.addView(button)
        }
        card.addView(textSizeRow)
        return card
    }

    private fun refreshUnitButtons(row: LinearLayout, unit: String) {
        for (index in 0 until row.childCount) {
            val button = row.getChildAt(index) as Button
            val selected = (unit == AppPreferences.UNIT_AUTO && index == 0) ||
                (unit == AppPreferences.UNIT_MBPS && index == 1)
            styleSegment(button, selected)
        }
    }

    private fun refreshIntervalButtons(row: LinearLayout, interval: Long) {
        val intervals = listOf(500L, 1000L, 2000L, 5000L)
        for (index in 0 until row.childCount) {
            styleSegment(row.getChildAt(index) as Button, intervals[index] == interval)
        }
    }

    private fun unitButton(text: String, selected: Boolean) = Button(this).apply {
        this.text = text
        textSize = 13f
        isAllCaps = false
        styleSegment(this, selected)
        layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply {
            if (parent == null) marginEnd = dp(8)
        }
    }

    private fun intervalButton(text: String, selected: Boolean) = Button(this).apply {
        this.text = text
        textSize = 13f
        isAllCaps = false
        styleSegment(this, selected)
        layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply {
            marginEnd = dp(6)
        }
    }

    private fun styleSegment(button: Button, selected: Boolean) {
        button.background = roundedBackground(if (selected) "#DDEEE4" else "#F1F4F2", 8f)
        button.setTextColor(Color.parseColor(if (selected) "#176B45" else "#66736C"))
        button.typeface = Typeface.create("sans", if (selected) Typeface.BOLD else Typeface.NORMAL)
        button.stateListAnimator = null
    }

    private fun sectionTitle(text: String) = TextView(this).apply {
        this.text = text
        textSize = 16f
        typeface = Typeface.create("sans", Typeface.BOLD)
        setTextColor(Color.parseColor("#17201B"))
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        textSize = 12f
        setPadding(0, dp(12), 0, 0)
        setTextColor(Color.parseColor("#66736C"))
    }

    override fun onResume() {
        super.onResume()
        if (pendingStart) {
            pendingStart = false
            if (Settings.canDrawOverlays(this)) {
                requestNotificationPermissionOrStart()
            } else {
                setSwitchChecked(false)
                Toast.makeText(this, "Overlay permission is required", Toast.LENGTH_LONG).show()
            }
        }
        if (intent?.getBooleanExtra(NetworkIndicatorTileService.EXTRA_START_FROM_TILE, false) == true) {
            intent.removeExtra(NetworkIndicatorTileService.EXTRA_START_FROM_TILE)
            if (!SpeedIndicatorService.isRunning) {
                setSwitchChecked(true)
                requestPermissionsAndStart()
            }
        }
        updateRunningState()
        refreshLivePreferences()
        refreshHistory()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    private fun updateRunningState() {
        if (!::indicatorSwitch.isInitialized) return
        val enabled = pendingStart || SpeedIndicatorService.isRunning || AppPreferences.get(this)
            .getBoolean(AppPreferences.KEY_ENABLED, false)
        setSwitchChecked(enabled)
        if (enabled) {
            statusTitle.text = if (pendingStart) "Indicator starting" else "Indicator running"
            statusDetail.text = if (pendingStart) "Allow the requested permission to continue"
                else "Top-edge overlay is active below the system status bar"
            statusDot.background = roundedBackground("#B7EF72", 5f)
        } else {
            statusTitle.text = "Indicator off"
            statusDetail.text = "Start to monitor download and upload speed"
            statusDot.background = roundedBackground("#65766D", 5f)
        }
    }

    private fun setSwitchChecked(checked: Boolean) {
        updatingSwitch = true
        indicatorSwitch.isChecked = checked
        updatingSwitch = false
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(SpeedIndicatorService.ACTION_LIVE_UPDATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(liveReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(liveReceiver, filter)
        }
    }

    override fun onStop() {
        unregisterReceiver(liveReceiver)
        super.onStop()
    }

    private fun metricColumn(labelText: String, value: TextView): LinearLayout {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        column.addView(TextView(this).apply {
            text = labelText
            textSize = 10f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.parseColor("#8A968F"))
        })
        column.addView(value.apply { setPadding(0, dp(4), 0, 0) })
        return column
    }

    private fun metricValue(text: String) = TextView(this).apply {
        this.text = text
        textSize = 22f
        setAutoSizeTextTypeUniformWithConfiguration(16, 22, 1, TypedValue.COMPLEX_UNIT_SP)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(Color.parseColor("#17201B"))
    }

    private fun refreshThemeButtons(row: LinearLayout, theme: String) {
        for (index in 0 until row.childCount) {
            val selected = (theme == AppPreferences.THEME_DARK && index == 0) ||
                (theme == AppPreferences.THEME_LIGHT && index == 1)
            styleSegment(row.getChildAt(index) as Button, selected)
        }
    }

    private fun refreshTextSizeButtons(row: LinearLayout, size: Int) {
        val sizes = listOf(11, 13, 16)
        for (index in 0 until row.childCount) {
            styleSegment(row.getChildAt(index) as Button, sizes[index] == size)
        }
    }

    private fun refreshLivePreferences() {
        if (!::liveDownload.isInitialized) return
        val preferences = AppPreferences.get(this)
        liveDownload.text = formatBytesPerSecond(preferences.getLong(AppPreferences.KEY_LIVE_DOWNLOAD, 0L))
        liveUpload.text = formatBytesPerSecond(preferences.getLong(AppPreferences.KEY_LIVE_UPLOAD, 0L))
        liveConnection.text = preferences.getString(AppPreferences.KEY_LIVE_CONNECTION, "Detecting")
        sessionDownload.text = formatBytes(preferences.getLong(AppPreferences.KEY_SESSION_RX, 0L))
        sessionUpload.text = formatBytes(preferences.getLong(AppPreferences.KEY_SESSION_TX, 0L))
    }

    private fun refreshHistory() {
        if (!::historyView.isInitialized) return
        val history = AppPreferences.get(this)
            .getString(AppPreferences.KEY_HISTORY, "")
            .orEmpty()
            .split(',')
            .mapNotNull { it.toLongOrNull() }
        historyView.setSamples(history)
    }

    private fun formatBytesPerSecond(bytes: Long): String {
        val unit = AppPreferences.get(this).getString(AppPreferences.KEY_UNIT, AppPreferences.UNIT_AUTO)
        if (unit == AppPreferences.UNIT_MBPS) return String.format("%.2f Mbps", bytes * 8.0 / 1_000_000.0)
        return formatBytes(bytes) + "/s"
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format("%.1f MB", mb)
        return String.format("%.1f GB", mb / 1024.0)
    }

    private fun stopIndicator() {
        stopService(Intent(this, SpeedIndicatorService::class.java))
        AppPreferences.get(this).edit().putBoolean(AppPreferences.KEY_ENABLED, false).apply()
        Toast.makeText(this, "Indicator stopped", Toast.LENGTH_SHORT).show()
        updateRunningState()
    }

    private fun openBatteryOptimizationSettings() {
        val settingsIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        if (settingsIntent.resolveActivity(packageManager) != null) {
            startActivity(settingsIntent)
            Toast.makeText(this, "Allow unrestricted use for better background monitoring", Toast.LENGTH_LONG).show()
        } else {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    private fun requestPermissionsAndStart() {
        if (!Settings.canDrawOverlays(this)) {
            pendingStart = true
            AlertDialog.Builder(this)
                .setTitle("Show over other apps")
                .setMessage("Choose Network Indicator and enable \"Allow display over other apps\".")
                .setPositiveButton("Open settings") { _, _ ->
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                }
                .setNegativeButton("Cancel") { _, _ ->
                    pendingStart = false
                    setSwitchChecked(false)
                }
                .show()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            pendingStart = true
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), NOTIFICATION_PERMISSION_REQUEST)
            return
        }
        startIndicator()
    }

    private fun requestNotificationPermissionOrStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            pendingStart = true
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), NOTIFICATION_PERMISSION_REQUEST)
        } else {
            startIndicator()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == NOTIFICATION_PERMISSION_REQUEST) pendingStart = false
        if (requestCode == NOTIFICATION_PERMISSION_REQUEST && grantResults.isNotEmpty() &&
            grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) startIndicator()
        else if (requestCode == NOTIFICATION_PERMISSION_REQUEST) {
            setSwitchChecked(false)
            Toast.makeText(this, "Notification permission is needed for background monitoring", Toast.LENGTH_LONG).show()
        }
    }

    private fun startIndicator() {
        AppPreferences.get(this).edit().putBoolean(AppPreferences.KEY_ENABLED, true).apply()
        val intent = Intent(this, SpeedIndicatorService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
        else startService(intent)
        updateRunningState()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun roundedBackground(color: String, radiusDp: Float): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.parseColor(color))
            cornerRadius = dp(radiusDp.toInt()).toFloat()
        }

    companion object {
        private const val NOTIFICATION_PERMISSION_REQUEST = 1001
    }
}

private class SpeedHistoryView(context: Context) : View(context) {
    private var samples = listOf<Long>()
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#27A267")
        style = Paint.Style.FILL
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E5EBE7")
        strokeWidth = 1f
    }

    fun setSamples(values: List<Long>) {
        samples = values
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val width = width.toFloat()
        val height = height.toFloat()
        if (width <= 0f || height <= 0f) return

        for (line in 1..3) {
            val y = height * line / 4f
            canvas.drawLine(0f, y, width, y, gridPaint)
        }

        if (samples.isEmpty()) {
            barPaint.alpha = 80
            canvas.drawRoundRect(0f, height - 8f, width, height, 8f, 8f, barPaint)
            barPaint.alpha = 255
            return
        }

        val max = samples.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        val slotWidth = width / samples.size.coerceAtLeast(1)
        val barWidth = (slotWidth * 0.58f).coerceAtLeast(2f)
        samples.forEachIndexed { index, sample ->
            val barHeight = (sample.toFloat() / max * height * 0.92f).coerceAtLeast(3f)
            val left = index * slotWidth + (slotWidth - barWidth) / 2f
            val top = height - barHeight
            canvas.drawRoundRect(left, top, left + barWidth, height, 4f, 4f, barPaint)
        }
    }
}
