package com.example.data.repository

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Choreographer
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import java.io.RandomAccessFile
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Lightweight read-only Live HUD overlay for Game Booster sessions.
 * Uses only public Android APIs (SYSTEM_ALERT_WINDOW when granted).
 * Never claims fake FPS boosts or modifies hardware limits.
 */
object GameHudOverlayController {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var statsTextView: TextView? = null
    private var isShowing: Boolean = false
    private var onCloseCallback: (() -> Unit)? = null

    private var frameCount = 0
    private var fpsWindowStartNs = 0L
    private var latestFpsEstimate: Int? = null
    private var prevCpuTotal = -1L
    private var prevCpuIdle = -1L

    private var wifiLock: WifiManager.WifiLock? = null

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isShowing) return
            if (fpsWindowStartNs == 0L) {
                fpsWindowStartNs = frameTimeNanos
                frameCount = 0
            }
            frameCount++
            val elapsedNs = frameTimeNanos - fpsWindowStartNs
            if (elapsedNs >= 1_000_000_000L) {
                val fps = ((frameCount * 1_000_000_000.0) / elapsedNs).roundToInt()
                latestFpsEstimate = fps.coerceIn(1, 240)
                fpsWindowStartNs = frameTimeNanos
                frameCount = 0
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private var updateRunnable: Runnable? = null

    val active: Boolean
        get() = isShowing

    @SuppressLint("ClickableViewAccessibility")
    fun show(
        context: Context,
        tierShortLabel: String,
        onClosedByUser: (() -> Unit)? = null
    ): Boolean {
        val appCtx = context.applicationContext
        if (!Settings.canDrawOverlays(appCtx)) {
            return false
        }
        onCloseCallback = onClosedByUser
        if (isShowing) return true

        var started = false
        val startAction = Runnable {
            runCatching {
                val wm = appCtx.getSystemService(WindowManager::class.java) ?: return@runCatching
                val density = appCtx.resources.displayMetrics.density
                val padH = (10 * density).roundToInt()
                val padV = (6 * density).roundToInt()

                val container = LinearLayout(appCtx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(padH, padV, padH, padV)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 14 * density
                        setColor(Color.argb(215, 16, 22, 32))
                        setStroke((1 * density).roundToInt().coerceAtLeast(1), Color.argb(180, 96, 165, 250))
                    }
                }

                val tv = TextView(appCtx).apply {
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                    typeface = Typeface.MONOSPACE
                    text = "[$tierShortLabel] Reading telemetry..."
                }

                val closeBtn = TextView(appCtx).apply {
                    setTextColor(Color.rgb(252, 165, 165))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    typeface = Typeface.DEFAULT_BOLD
                    text = " × "
                    contentDescription = "Close Game Booster HUD"
                    setPadding((8 * density).roundToInt(), 0, 0, 0)
                    setOnClickListener {
                        stop(appCtx)
                        onCloseCallback?.invoke()
                    }
                }

                container.addView(tv)
                container.addView(closeBtn)

                val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    layoutType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    x = (16 * density).roundToInt()
                    y = (96 * density).roundToInt()
                }

                var initialX = 0
                var initialY = 0
                var touchX = 0f
                var touchY = 0f
                container.setOnTouchListener { _, event ->
                    when (event.action) {
                        MotionEvent.ACTION_DOWN -> {
                            initialX = params.x
                            initialY = params.y
                            touchX = event.rawX
                            touchY = event.rawY
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            params.x = initialX + (event.rawX - touchX).roundToInt()
                            params.y = initialY + (event.rawY - touchY).roundToInt()
                            runCatching { wm.updateViewLayout(container, params) }
                            true
                        }
                        else -> false
                    }
                }

                wm.addView(container, params)
                windowManager = wm
                overlayView = container
                statsTextView = tv
                isShowing = true
                started = true
                fpsWindowStartNs = 0L
                frameCount = 0
                latestFpsEstimate = null
                prevCpuTotal = -1L
                prevCpuIdle = -1L

                Choreographer.getInstance().postFrameCallback(frameCallback)

                val ticker = object : Runnable {
                    override fun run() {
                        if (!isShowing) return
                        val line = buildReadOnlyHudLine(appCtx, tierShortLabel)
                        statsTextView?.text = line
                        mainHandler.postDelayed(this, 1000L)
                    }
                }
                updateRunnable = ticker
                mainHandler.post(ticker)
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            startAction.run()
        } else {
            mainHandler.post(startAction)
            started = true
        }
        return started
    }

    fun stop(context: Context? = null) {
        val stopAction = Runnable {
            isShowing = false
            updateRunnable?.let { mainHandler.removeCallbacks(it) }
            updateRunnable = null
            runCatching { Choreographer.getInstance().removeFrameCallback(frameCallback) }
            val view = overlayView
            val wm = windowManager
            if (view != null && wm != null) {
                runCatching { wm.removeView(view) }
            }
            overlayView = null
            statsTextView = null
            windowManager = null
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            stopAction.run()
        } else {
            mainHandler.post(stopAction)
        }
        releaseWifiLock()
    }

    fun acquireWifiLock(context: Context): Boolean {
        return runCatching {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                ?: return false
            if (wifiLock?.isHeld == true) return true
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            val lock = wm.createWifiLock(mode, "RootingMaestro:GameBoostWifiLock").apply {
                setReferenceCounted(false)
                acquire()
            }
            wifiLock = lock
            lock.isHeld
        }.getOrDefault(false)
    }

    fun releaseWifiLock() {
        runCatching {
            wifiLock?.let { lock ->
                if (lock.isHeld) lock.release()
            }
        }
        wifiLock = null
    }

    internal fun buildReadOnlyHudLine(context: Context, tierShortLabel: String): String {
        val fpsText = latestFpsEstimate?.let { "${it}fps*" } ?: "--fps*"
        val cpuPct = readCpuUsagePercent()
        val cpuText = cpuPct?.let { "${it}%" } ?: "N/A"
        val ramText = runCatching {
            val am = context.getSystemService(ActivityManager::class.java)
            val mi = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            val totalMb = (mi.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
            val usedMb = ((mi.totalMem - mi.availMem).coerceAtLeast(0L)) / (1024L * 1024L)
            String.format(Locale.US, "%.1f/%.1fG", usedMb / 1024.0, totalMb / 1024.0)
        }.getOrDefault("N/A")

        val battery = runCatching { BatteryDiagnosticsEngine.inspect(context) }.getOrNull()
        val tempText = battery?.temperatureC?.let { String.format(Locale.US, "%.1f°C", it) } ?: "N/A"
        val batText = battery?.levelPercent?.let { "$it%" } ?: "N/A"

        return "$tierShortLabel | $fpsText | CPU $cpuText | RAM $ramText | $tempText | BAT $batText"
    }

    private fun readCpuUsagePercent(): Int? {
        return runCatching {
            RandomAccessFile("/proc/stat", "r").use { raf ->
                val line = raf.readLine() ?: return null
                val parts = line.trim().split(Regex("\\s+"))
                if (parts.size < 5 || parts[0] != "cpu") return null
                val user = parts[1].toLongOrNull() ?: return null
                val nice = parts[2].toLongOrNull() ?: 0L
                val sys = parts[3].toLongOrNull() ?: 0L
                val idle = parts[4].toLongOrNull() ?: return null
                val iowait = parts.getOrNull(5)?.toLongOrNull() ?: 0L
                val irq = parts.getOrNull(6)?.toLongOrNull() ?: 0L
                val softirq = parts.getOrNull(7)?.toLongOrNull() ?: 0L
                val total = user + nice + sys + idle + iowait + irq + softirq
                val totalIdle = idle + iowait

                val pct = if (prevCpuTotal >= 0 && total > prevCpuTotal) {
                    val dTotal = total - prevCpuTotal
                    val dIdle = (totalIdle - prevCpuIdle).coerceAtLeast(0L)
                    (((dTotal - dIdle) * 100.0) / dTotal).roundToInt().coerceIn(0, 100)
                } else {
                    null
                }
                prevCpuTotal = total
                prevCpuIdle = totalIdle
                pct
            }
        }.getOrNull()
    }
}
