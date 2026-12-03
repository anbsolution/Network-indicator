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
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.FrameLayout
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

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
    private lateinit var todayDownload: TextView
    private lateinit var todayUpload: TextView
    private lateinit var dailyUsageView: DailyUsageHistoryView
    private lateinit var historyView: SpeedHistoryView
    private lateinit var previewCircle: TextView
    private lateinit var previewArea: FrameLayout
    private var updatingSwitch = false
    private var pendingStart = false
    private val styleRefreshHandler = Handler(Looper.getMainLooper())
    private val refreshIndicatorStyleTask = Runnable {
        if (SpeedIndicatorService.isRunning) {
            startService(
                Intent(this, SpeedIndicatorService::class.java)
                    .setAction(SpeedIndicatorService.ACTION_REFRESH_STYLE)
            )
        }
    }

    private val liveReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != SpeedIndicatorService.ACTION_LIVE_UPDATE) return
            liveDownload.text = formatBytesPerSecond(intent.getLongExtra(SpeedIndicatorService.EXTRA_DOWNLOAD, 0L))
            liveUpload.text = formatBytesPerSecond(intent.getLongExtra(SpeedIndicatorService.EXTRA_UPLOAD, 0L))
            liveConnection.text = intent.getStringExtra(SpeedIndicatorService.EXTRA_CONNECTION) ?: "Connected"
            sessionDownload.text = formatBytes(intent.getLongExtra(SpeedIndicatorService.EXTRA_RX, 0L))
            sessionUpload.text = formatBytes(intent.getLongExtra(SpeedIndicatorService.EXTRA_TX, 0L))
            todayDownload.text = formatBytes(intent.getLongExtra(SpeedIndicatorService.EXTRA_DAILY_RX, 0L))
            todayUpload.text = formatBytes(intent.getLongExtra(SpeedIndicatorService.EXTRA_DAILY_TX, 0L))
            refreshAppearancePreview()
            refreshDailyUsageHistory()
            refreshHistory()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#F3F7F5")
        window.navigationBarColor = Color.parseColor("#F3F7F5")

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(28))
        }

        val header = TextView(this).apply {
            text = "Network Indicator"
            textSize = 25f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.parseColor("#17201B"))
        }

        val eyebrow = TextView(this).apply {
            text = "LIVE NETWORK MONITOR"
            textSize = 10f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.parseColor("#176B45"))
            setPadding(0, 0, 0, dp(4))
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
        val dailyUsageCard = buildDailyUsageCard()
        val historyCard = buildHistoryCard()
        val appearancePreviewCard = buildAppearancePreviewCard()
        val preferencesCard = buildPreferencesCard()

        val monitorPage = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val customizePage = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        monitorPage.addView(statusCard)
        monitorPage.addView(indicatorSwitch)
        monitorPage.addView(liveCard)
        monitorPage.addView(dailyUsageCard)
        monitorPage.addView(historyCard)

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

        customizePage.addView(appearancePreviewCard)
        customizePage.addView(preferencesCard)
        customizePage.addView(batteryCard)

        val pageTabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
                bottomMargin = dp(12)
            }
        }
        val monitorTab = unitButton("Monitor", selected = true)
        val customizeTab = unitButton("Customize", selected = false)
        pageTabs.addView(monitorTab)
        pageTabs.addView(customizeTab)

        val pages = FrameLayout(this).apply {
            addView(
                monitorPage,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
            addView(
                customizePage,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }

        content.addView(pages)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.parseColor("#F3F7F5"))
            addView(content)
        }
        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), 0)
            setBackgroundColor(Color.parseColor("#F3F7F5"))
            addView(eyebrow)
            addView(header)
            addView(subtitle)
            addView(pageTabs)
            addView(scroll, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            ))
        }
        setContentView(screen)
        monitorTab.setOnClickListener {
            monitorPage.visibility = View.VISIBLE
            customizePage.visibility = View.GONE
            refreshPageTabs(pageTabs, monitorSelected = true)
            scroll.smoothScrollTo(0, 0)
        }
        customizeTab.setOnClickListener {
            monitorPage.visibility = View.GONE
            customizePage.visibility = View.VISIBLE
            refreshPageTabs(pageTabs, monitorSelected = false)
            scroll.smoothScrollTo(0, 0)
        }
        updateRunningState()
    }

    private fun buildAppearancePreviewCard(): LinearLayout {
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
        card.addView(sectionTitle("Circle preview"))
        card.addView(TextView(this).apply {
            text = "Updates with your display settings"
            textSize = 12f
            setPadding(0, dp(3), 0, dp(10))
            setTextColor(Color.parseColor("#66736C"))
        })
        previewArea = FrameLayout(this).apply {
            minimumHeight = dp(MAX_CIRCLE_SIZE_DP + 16)
            background = roundedBackground("#E8EFEA", 8f)
        }
        previewCircle = TextView(this).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans", Typeface.BOLD)
            setLineSpacing(3f, 1f)
            elevation = dp(6).toFloat()
        }
        previewArea.addView(previewCircle)
        card.addView(previewArea)
        refreshAppearancePreview()
        return card
    }

    private fun refreshAppearancePreview() {
        if (!::previewCircle.isInitialized || !::previewArea.isInitialized) return
        val preferences = AppPreferences.get(this)
        val theme = preferences.getString(AppPreferences.KEY_THEME, AppPreferences.THEME_DARK)
        val size = preferences.getInt(
            AppPreferences.KEY_CIRCLE_SIZE_DP,
            AppPreferences.DEFAULT_CIRCLE_SIZE_DP
        ).coerceIn(MIN_CIRCLE_SIZE_DP, MAX_CIRCLE_SIZE_DP)
        val opacity = preferences.getInt(
            AppPreferences.KEY_INDICATOR_OPACITY,
            AppPreferences.DEFAULT_INDICATOR_OPACITY
        ).coerceIn(MIN_INDICATOR_OPACITY, MAX_INDICATOR_OPACITY)
        val textSize = preferences.getInt(
            AppPreferences.KEY_TEXT_SIZE,
            AppPreferences.DEFAULT_TEXT_SIZE_SP
        ).coerceIn(10, 11)
        val downloadText = formatBytesPerSecond(preferences.getLong(AppPreferences.KEY_LIVE_DOWNLOAD, 0L))
        val uploadText = formatBytesPerSecond(preferences.getLong(AppPreferences.KEY_LIVE_UPLOAD, 0L))
        val displayMode = preferences.getString(
            AppPreferences.KEY_DISPLAY_MODE,
            AppPreferences.DISPLAY_BOTH
        )
        previewCircle.text = when (displayMode) {
            AppPreferences.DISPLAY_DOWNLOAD -> "↓ $downloadText"
            AppPreferences.DISPLAY_UPLOAD -> "↑ $uploadText"
            else -> "↓ $downloadText\n↑ $uploadText"
        }
        previewCircle.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize.toFloat())
        previewCircle.setTextColor(
            if (theme == AppPreferences.THEME_LIGHT) Color.parseColor("#17201B") else Color.WHITE
        )
        previewCircle.alpha = opacity / 100f
        previewCircle.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (theme == AppPreferences.THEME_LIGHT) {
                Color.parseColor("#F7FBF8")
            } else {
                Color.parseColor("#F21A211D")
            })
            setStroke(dp(1), if (theme == AppPreferences.THEME_LIGHT) {
                Color.parseColor("#BFCBC3")
            } else {
                Color.parseColor("#334F5B52")
            })
        }
        previewCircle.layoutParams = FrameLayout.LayoutParams(dp(size), dp(size), Gravity.CENTER)
    }

    private fun refreshPageTabs(row: LinearLayout, monitorSelected: Boolean) {
        for (index in 0 until row.childCount) {
            styleSegment(row.getChildAt(index) as Button, (index == 0) == monitorSelected)
        }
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
        card.addView(Button(this).apply {
            text = "Reset session"
            textSize = 12f
            isAllCaps = false
            styleSegment(this, selected = false)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(38)
            ).apply {
                topMargin = dp(4)
                gravity = Gravity.END
            }
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Reset session totals?")
                    .setMessage("Today’s usage and history will stay unchanged.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Reset") { _, _ -> resetSessionTotals() }
                    .show()
            }
        })

        val dailyTotals = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        todayDownload = TextView(this).apply { text = "0 B" }
        todayUpload = TextView(this).apply { text = "0 B" }
        dailyTotals.addView(metricColumn("TODAY DOWN", todayDownload))
        dailyTotals.addView(metricColumn("TODAY UP", todayUpload))
        card.addView(dailyTotals)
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
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(sectionTitle("Speed activity"), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(speedLegendItem("Download", "#27A267"))
        header.addView(speedLegendItem("Upload", "#D77343"))
        card.addView(header)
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

    private fun buildDailyUsageCard(): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
            background = roundedBackground("#FFFFFF", 8f)
            elevation = dp(2).toFloat()
        }
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        heading.addView(sectionTitle("Tracked usage · 7 days"), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        heading.addView(speedLegendItem("Down", "#27A267"))
        heading.addView(speedLegendItem("Up", "#D77343"))
        card.addView(heading)
        card.addView(TextView(this).apply {
            text = "Only traffic recorded while monitoring was on"
            textSize = 11f
            setPadding(0, dp(3), 0, 0)
            setTextColor(Color.parseColor("#8A968F"))
        })
        dailyUsageView = DailyUsageHistoryView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(112)
            ).apply { topMargin = dp(8) }
        }
        card.addView(dailyUsageView)
        card.addView(Button(this).apply {
            text = "Export CSV"
            textSize = 12f
            isAllCaps = false
            styleSegment(this, selected = false)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(40)
            ).apply {
                topMargin = dp(4)
                gravity = Gravity.END
            }
            setOnClickListener { exportWeeklyUsage() }
        })
        refreshDailyUsageHistory()
        return card
    }

    private fun exportWeeklyUsage() {
        val preferences = AppPreferences.get(this)
        val history = runCatching {
            JSONObject(preferences.getString(AppPreferences.KEY_DAILY_HISTORY, "{}") ?: "{}")
        }.getOrElse { JSONObject() }
        val today = LocalDate.now()
        val todayKey = today.toString()
        val hasTodayData = preferences.getString(AppPreferences.KEY_DAILY_DATE, "") == todayKey
        val rows = (6L downTo 0L).mapNotNull { daysAgo ->
            val date = today.minusDays(daysAgo)
            val totals = if (date.toString() == todayKey && hasTodayData) {
                JSONObject()
                    .put("download", preferences.getLong(AppPreferences.KEY_DAILY_RX, 0L))
                    .put("upload", preferences.getLong(AppPreferences.KEY_DAILY_TX, 0L))
            } else {
                history.optJSONObject(date.toString())
            } ?: return@mapNotNull null
            "$date,${totals.optLong("download")},${totals.optLong("upload")}"
        }
        if (rows.isEmpty()) {
            Toast.makeText(this, "No tracked usage to export yet", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val exportDirectory = File(cacheDir, "exports")
            if (!exportDirectory.exists() && !exportDirectory.mkdirs()) {
                throw IllegalStateException("Could not create export directory")
            }
            val csvFile = File(exportDirectory, "network-usage-${System.currentTimeMillis()}.csv")
            csvFile.writeText((listOf("date,download_bytes,upload_bytes") + rows).joinToString("\n"))
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", csvFile)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_SUBJECT, "Network usage - last 7 days")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, "Export usage report"))
        } catch (_: Exception) {
            Toast.makeText(this, "Could not export usage report", Toast.LENGTH_SHORT).show()
        }
    }

    private fun speedLegendItem(title: String, color: String) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val swatch = View(this@MainActivity).apply {
            layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply { marginEnd = dp(4) }
            background = roundedBackground(color, 4f)
        }
        addView(swatch)
        addView(TextView(this@MainActivity).apply {
            text = title
            textSize = 10f
            setTextColor(Color.parseColor("#66736C"))
        })
        setPadding(dp(4), 0, dp(4), 0)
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
            refreshAppearancePreview()
        }
        mbps.setOnClickListener {
            preferences.edit().putString(AppPreferences.KEY_UNIT, AppPreferences.UNIT_MBPS).apply()
            refreshUnitButtons(unitRow, AppPreferences.UNIT_MBPS)
            refreshAppearancePreview()
        }
        unitRow.addView(auto)
        unitRow.addView(mbps)
        card.addView(unitRow)

        card.addView(label("Traffic shown").apply {
            (layoutParams as? LinearLayout.LayoutParams)?.topMargin = dp(8)
        })
        val displayModeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        val displayModes = listOf(
            AppPreferences.DISPLAY_BOTH to "Both",
            AppPreferences.DISPLAY_DOWNLOAD to "Download",
            AppPreferences.DISPLAY_UPLOAD to "Upload"
        )
        val currentDisplayMode = preferences.getString(
            AppPreferences.KEY_DISPLAY_MODE,
            AppPreferences.DISPLAY_BOTH
        ) ?: AppPreferences.DISPLAY_BOTH
        displayModes.forEach { (mode, title) ->
            val button = unitButton(title, mode == currentDisplayMode)
            button.setOnClickListener {
                preferences.edit().putString(AppPreferences.KEY_DISPLAY_MODE, mode).apply()
                refreshDisplayModeButtons(displayModeRow, mode)
                refreshAppearancePreview()
                scheduleIndicatorStyleRefresh()
            }
            displayModeRow.addView(button)
        }
        card.addView(displayModeRow)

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
            refreshAppearancePreview()
        }
        lightTheme.setOnClickListener {
            preferences.edit().putString(AppPreferences.KEY_THEME, AppPreferences.THEME_LIGHT).apply()
            refreshThemeButtons(themeRow, AppPreferences.THEME_LIGHT)
            refreshAppearancePreview()
        }
        themeRow.addView(darkTheme)
        themeRow.addView(lightTheme)
        card.addView(themeRow)

        val circleSize = preferences.getInt(
            AppPreferences.KEY_CIRCLE_SIZE_DP,
            AppPreferences.DEFAULT_CIRCLE_SIZE_DP
        ).coerceIn(MIN_CIRCLE_SIZE_DP, MAX_CIRCLE_SIZE_DP)
        card.addView(buildSliderControl(
            title = "Circle size",
            initialValue = circleSize,
            minimum = MIN_CIRCLE_SIZE_DP,
            maximum = MAX_CIRCLE_SIZE_DP,
            valueText = { "$it dp" }
        ) { value ->
            preferences.edit().putInt(AppPreferences.KEY_CIRCLE_SIZE_DP, value).apply()
            refreshAppearancePreview()
            scheduleIndicatorStyleRefresh()
        })

        val opacity = preferences.getInt(
            AppPreferences.KEY_INDICATOR_OPACITY,
            AppPreferences.DEFAULT_INDICATOR_OPACITY
        ).coerceIn(MIN_INDICATOR_OPACITY, MAX_INDICATOR_OPACITY)
        card.addView(buildSliderControl(
            title = "Opacity",
            initialValue = opacity,
            minimum = MIN_INDICATOR_OPACITY,
            maximum = MAX_INDICATOR_OPACITY,
            valueText = { "$it%" }
        ) { value ->
            preferences.edit().putInt(AppPreferences.KEY_INDICATOR_OPACITY, value).apply()
            refreshAppearancePreview()
            scheduleIndicatorStyleRefresh()
        })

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
                refreshAppearancePreview()
            }
            textSizeRow.addView(button)
        }
        card.addView(textSizeRow)
        return card
    }

    private fun buildSliderControl(
        title: String,
        initialValue: Int,
        minimum: Int,
        maximum: Int,
        valueText: (Int) -> String,
        onValueChanged: (Int) -> Unit
    ): LinearLayout {
        val control = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        val value = TextView(this).apply {
            text = valueText(initialValue)
            textSize = 12f
            setTextColor(Color.parseColor("#66736C"))
        }
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(label(title), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(value)
        }
        val slider = SeekBar(this).apply {
            max = maximum - minimum
            progress = initialValue - minimum
            contentDescription = title
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val selectedValue = minimum + progress
                    value.text = valueText(selectedValue)
                    onValueChanged(selectedValue)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit

                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        control.addView(heading)
        control.addView(slider)
        return control
    }

    private fun scheduleIndicatorStyleRefresh() {
        styleRefreshHandler.removeCallbacks(refreshIndicatorStyleTask)
        styleRefreshHandler.postDelayed(refreshIndicatorStyleTask, STYLE_REFRESH_DEBOUNCE_MS)
    }

    private fun refreshUnitButtons(row: LinearLayout, unit: String) {
        for (index in 0 until row.childCount) {
            val button = row.getChildAt(index) as Button
            val selected = (unit == AppPreferences.UNIT_AUTO && index == 0) ||
                (unit == AppPreferences.UNIT_MBPS && index == 1)
            styleSegment(button, selected)
        }
    }

    private fun refreshDisplayModeButtons(row: LinearLayout, mode: String) {
        val modes = listOf(
            AppPreferences.DISPLAY_BOTH,
            AppPreferences.DISPLAY_DOWNLOAD,
            AppPreferences.DISPLAY_UPLOAD
        )
        for (index in 0 until row.childCount) {
            styleSegment(row.getChildAt(index) as Button, modes[index] == mode)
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
        refreshAppearancePreview()
        refreshDailyUsageHistory()
        refreshHistory()
    }

    private fun refreshDailyUsageHistory() {
        if (!::dailyUsageView.isInitialized) return
        val preferences = AppPreferences.get(this)
        val history = runCatching {
            JSONObject(preferences.getString(AppPreferences.KEY_DAILY_HISTORY, "{}") ?: "{}")
        }.getOrElse { JSONObject() }
        val today = LocalDate.now()
        val todayKey = today.toString()
        val hasTodayData = preferences.getString(AppPreferences.KEY_DAILY_DATE, "") == todayKey
        val samples = (6L downTo 0L).map { daysAgo ->
            val date = today.minusDays(daysAgo)
            val totals = if (date.toString() == todayKey && hasTodayData) {
                JSONObject()
                    .put("download", preferences.getLong(AppPreferences.KEY_DAILY_RX, 0L))
                    .put("upload", preferences.getLong(AppPreferences.KEY_DAILY_TX, 0L))
            } else {
                history.optJSONObject(date.toString())
            }
            DailyUsageSample(
                date = date,
                downloadBytes = totals?.optLong("download"),
                uploadBytes = totals?.optLong("upload")
            )
        }
        dailyUsageView.setSamples(samples)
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
        val dailyIsCurrent = preferences.getString(AppPreferences.KEY_DAILY_DATE, "") == LocalDate.now().toString()
        todayDownload.text = formatBytes(
            if (dailyIsCurrent) preferences.getLong(AppPreferences.KEY_DAILY_RX, 0L) else 0L
        )
        todayUpload.text = formatBytes(
            if (dailyIsCurrent) preferences.getLong(AppPreferences.KEY_DAILY_TX, 0L) else 0L
        )
    }

    private fun refreshHistory() {
        if (!::historyView.isInitialized) return
        val preferences = AppPreferences.get(this)
        val downloadHistory = preferences
            .getString(AppPreferences.KEY_HISTORY, "")
            .orEmpty()
            .split(',')
            .mapNotNull { it.toLongOrNull() }
        val uploadHistory = preferences
            .getString(AppPreferences.KEY_UPLOAD_HISTORY, "")
            .orEmpty()
            .split(',')
            .mapNotNull { it.toLongOrNull() }
        historyView.setSamples(downloadHistory, uploadHistory)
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

    private fun resetSessionTotals() {
        if (SpeedIndicatorService.isRunning) {
            startService(
                Intent(this, SpeedIndicatorService::class.java)
                    .setAction(SpeedIndicatorService.ACTION_RESET_SESSION)
            )
        } else {
            AppPreferences.get(this).edit()
                .putLong(AppPreferences.KEY_SESSION_RX, 0L)
                .putLong(AppPreferences.KEY_SESSION_TX, 0L)
                .apply()
        }
        sessionDownload.text = "0 B"
        sessionUpload.text = "0 B"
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
        private const val MIN_CIRCLE_SIZE_DP = 72
        private const val MAX_CIRCLE_SIZE_DP = 132
        private const val MIN_INDICATOR_OPACITY = 20
        private const val MAX_INDICATOR_OPACITY = 100
        private const val STYLE_REFRESH_DEBOUNCE_MS = 100L
    }
}

private data class DailyUsageSample(
    val date: LocalDate,
    val downloadBytes: Long?,
    val uploadBytes: Long?
)

private class DailyUsageHistoryView(context: Context) : View(context) {
    private var samples = emptyList<DailyUsageSample>()
    private val downloadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#27A267")
        style = Paint.Style.FILL
    }
    private val uploadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D77343")
        style = Paint.Style.FILL
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E5EBE7")
        strokeWidth = resources.displayMetrics.density
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#66736C")
        textSize = 10f * resources.displayMetrics.scaledDensity
        textAlign = Paint.Align.CENTER
    }

    fun setSamples(values: List<DailyUsageSample>) {
        samples = values
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0 || samples.isEmpty()) return

        val plotBottom = height - 20f * resources.displayMetrics.density
        val plotHeight = plotBottom.coerceAtLeast(1f)
        for (line in 1..3) {
            val y = plotHeight * line / 4f
            canvas.drawLine(0f, y, width.toFloat(), y, gridPaint)
        }

        val maximum = samples.maxOfOrNull {
            maxOf(it.downloadBytes ?: 0L, it.uploadBytes ?: 0L)
        }?.coerceAtLeast(1L) ?: 1L
        val slotWidth = width.toFloat() / samples.size
        val barWidth = (slotWidth * 0.25f).coerceAtLeast(2f)
        val gap = (slotWidth * 0.06f).coerceAtLeast(1f)
        samples.forEachIndexed { index, sample ->
            val center = (index + 0.5f) * slotWidth
            val pairWidth = barWidth * 2f + gap
            sample.downloadBytes?.let { value ->
                val barHeight = (value.toFloat() / maximum * plotHeight * 0.9f).coerceAtLeast(2f)
                val left = center - pairWidth / 2f
                canvas.drawRoundRect(left, plotBottom - barHeight, left + barWidth, plotBottom, 3f, 3f, downloadPaint)
            }
            sample.uploadBytes?.let { value ->
                val barHeight = (value.toFloat() / maximum * plotHeight * 0.9f).coerceAtLeast(2f)
                val left = center - pairWidth / 2f + barWidth + gap
                canvas.drawRoundRect(left, plotBottom - barHeight, left + barWidth, plotBottom, 3f, 3f, uploadPaint)
            }
            val dayLabel = sample.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
            canvas.drawText(dayLabel, center, height - 2f, labelPaint)
        }
    }
}

private class SpeedHistoryView(context: Context) : View(context) {
    private var downloadSamples = listOf<Long>()
    private var uploadSamples = listOf<Long>()
    private val downloadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#27A267")
        style = Paint.Style.FILL
    }
    private val uploadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D77343")
        style = Paint.Style.FILL
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E5EBE7")
        strokeWidth = 1f
    }

    fun setSamples(download: List<Long>, upload: List<Long>) {
        downloadSamples = download.takeLast(MAX_SAMPLES)
        uploadSamples = upload.takeLast(MAX_SAMPLES)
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

        if (downloadSamples.isEmpty() && uploadSamples.isEmpty()) {
            downloadPaint.alpha = 80
            uploadPaint.alpha = 80
            canvas.drawRoundRect(0f, height - 8f, width * 0.52f, height, 4f, 4f, downloadPaint)
            canvas.drawRoundRect(width * 0.54f, height - 8f, width, height, 4f, 4f, uploadPaint)
            downloadPaint.alpha = 255
            uploadPaint.alpha = 255
            return
        }

        val sampleCount = maxOf(downloadSamples.size, uploadSamples.size).coerceAtLeast(1)
        val maxSample = maxOf(
            downloadSamples.maxOrNull() ?: 0L,
            uploadSamples.maxOrNull() ?: 0L
        ).coerceAtLeast(1L)
        val slotWidth = width / sampleCount
        val barWidth = (slotWidth * 0.32f).coerceAtLeast(2f)
        val gap = (slotWidth * 0.06f).coerceAtLeast(1f)

        fun drawSeries(samples: List<Long>, paint: Paint, seriesIndex: Int) {
            val startIndex = sampleCount - samples.size
            samples.forEachIndexed { index, sample ->
                val barHeight = (sample.toFloat() / maxSample * height * 0.92f).coerceAtLeast(2f)
                val center = (startIndex + index + 0.5f) * slotWidth
                val pairWidth = barWidth * 2f + gap
                val left = center - pairWidth / 2f + seriesIndex * (barWidth + gap)
                canvas.drawRoundRect(left, height - barHeight, left + barWidth, height, 3f, 3f, paint)
            }
        }

        drawSeries(downloadSamples, downloadPaint, 0)
        drawSeries(uploadSamples, uploadPaint, 1)
    }

    companion object {
        private const val MAX_SAMPLES = 30
    }
}
