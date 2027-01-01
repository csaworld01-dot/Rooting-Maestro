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
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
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
    @Volatile
    private var isShowing: Boolean = false
    private var onCloseCallback: (() -> Unit)? = null

    private var frameCount = 0
    private var fpsWindowStartNs = 0L
    @Volatile
    private var latestFpsEstimate: Int? = null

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
    @Volatile
    private var telemetryExecutor: ExecutorService? = null
    private var lastSavedX: Int? = null
    private var lastSavedY: Int? = null
    @Volatile
    private var lastThermalPollMs: Long = 0L
    @Volatile
    private var cachedCpuTempC: Float? = null
    @Volatile
    private var cachedGpuTempC: Float? = null
    @Volatile
    private var activeExecPrivileged: ((String) -> String?)? = null

    val active: Boolean
        get() = isShowing

    fun restoreSavedPosition(x: Int, y: Int) {
        if (x >= 0) lastSavedX = x
        if (y >= 0) lastSavedY = y
    }

    @SuppressLint("ClickableViewAccessibility")
    fun show(
        context: Context,
        tierShortLabel: String,
        topOffsetDp: Int = 56,
        execPrivileged: ((String) -> String?)? = null,
        onPositionChanged: ((Int, Int) -> Unit)? = null,
        onClosedByUser: (() -> Unit)? = null
    ): Boolean {
        val appCtx = context.applicationContext
        if (!Settings.canDrawOverlays(appCtx)) {
            return false
        }
        onCloseCallback = onClosedByUser
        activeExecPrivileged = execPrivileged
        if (isShowing) return true

        val started = AtomicBoolean(false)
        val latch = CountDownLatch(1)
        val startAction = Runnable {
            try {
                runCatching {
                    val wm = appCtx.getSystemService(WindowManager::class.java) ?: return@runCatching
                    val density = appCtx.resources.displayMetrics.density
                    val dm = appCtx.resources.displayMetrics
                    val padH = (10 * density).roundToInt()
                    val padV = (6 * density).roundToInt()

                    val container = LinearLayout(appCtx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(padH, padV, padH, padV)
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = 14 * density
                            setColor(Color.argb(220, 14, 20, 30))
                            setStroke((1 * density).roundToInt().coerceAtLeast(1), Color.argb(190, 96, 165, 250))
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

                    val statusBarResId = appCtx.resources.getIdentifier("status_bar_height", "dimen", "android")
                    val statusBarPx = if (statusBarResId > 0) {
                        appCtx.resources.getDimensionPixelSize(statusBarResId)
                    } else {
                        (24 * density).roundToInt()
                    }
                    val safeTopOffsetPx = statusBarPx + (topOffsetDp.coerceIn(0, 180) * density).roundToInt()
                    val maxX = (dm.widthPixels - (80 * density).roundToInt()).coerceAtLeast(0)
                    val maxY = (dm.heightPixels - (60 * density).roundToInt()).coerceAtLeast(0)

                    val params = WindowManager.LayoutParams(
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        layoutType,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = Gravity.TOP or Gravity.START
                        x = (lastSavedX ?: (16 * density).roundToInt()).coerceIn(0, maxX)
                        y = (lastSavedY ?: safeTopOffsetPx).coerceIn(statusBarPx, maxY)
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
                                val curMaxX = (appCtx.resources.displayMetrics.widthPixels - (60 * density).roundToInt()).coerceAtLeast(0)
                                val curMaxY = (appCtx.resources.displayMetrics.heightPixels - (48 * density).roundToInt()).coerceAtLeast(0)
                                params.x = (initialX + (event.rawX - touchX).roundToInt()).coerceIn(0, curMaxX)
                                params.y = (initialY + (event.rawY - touchY).roundToInt()).coerceIn(0, curMaxY)
                                lastSavedX = params.x
                                lastSavedY = params.y
                                runCatching { wm.updateViewLayout(container, params) }
                                true
                            }
                            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                onPositionChanged?.invoke(params.x, params.y)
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
                    started.set(true)
                    fpsWindowStartNs = 0L
                    frameCount = 0
                    latestFpsEstimate = null
                    lastThermalPollMs = 0L
                    cachedCpuTempC = null
                    cachedGpuTempC = null

                    telemetryExecutor?.shutdownNow()
                    val executor = Executors.newSingleThreadExecutor { r ->
                        Thread(r, "maestro-hud-telemetry").apply { isDaemon = true }
                    }
                    telemetryExecutor = executor

                    Choreographer.getInstance().postFrameCallback(frameCallback)

                    val ticker = object : Runnable {
                        override fun run() {
                            if (!isShowing) return
                            val exec = telemetryExecutor
                            if (exec != null && !exec.isShutdown) {
                                runCatching {
                                    exec.execute {
                                        if (!isShowing) return@execute
                                        val line = buildReadOnlyHudLine(appCtx, tierShortLabel)
                                        mainHandler.post {
                                            if (isShowing) statsTextView?.text = line
                                        }
                                    }
                                }
                            }
                            mainHandler.postDelayed(this, 1000L)
                        }
                    }
                    updateRunnable = ticker
                    mainHandler.post(ticker)
                }
            } finally {
                latch.countDown()
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            startAction.run()
        } else {
            mainHandler.post(startAction)
            runCatching { latch.await(1500L, TimeUnit.MILLISECONDS) }
        }
        return started.get()
    }

    fun applyTopOffsetDp(context: Context, topOffsetDp: Int) {
        lastSavedY = null
        val appCtx = context.applicationContext
        mainHandler.post {
            val view = overlayView ?: return@post
            val wm = windowManager ?: return@post
            val params = view.layoutParams as? WindowManager.LayoutParams ?: return@post
            val density = appCtx.resources.displayMetrics.density
            val statusBarResId = appCtx.resources.getIdentifier("status_bar_height", "dimen", "android")
            val statusBarPx = if (statusBarResId > 0) {
                appCtx.resources.getDimensionPixelSize(statusBarResId)
            } else {
                (24 * density).roundToInt()
            }
            val maxY = (appCtx.resources.displayMetrics.heightPixels - (60 * density).roundToInt()).coerceAtLeast(0)
            params.y = (statusBarPx + (topOffsetDp.coerceIn(0, 180) * density).roundToInt()).coerceIn(0, maxY)
            lastSavedY = params.y
            runCatching { wm.updateViewLayout(view, params) }
        }
    }

    fun stop(context: Context? = null) {
        val stopAction = Runnable {
            isShowing = false
            activeExecPrivileged = null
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
            telemetryExecutor?.shutdownNow()
            telemetryExecutor = null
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

    internal fun formatHudLine(
        tierShortLabel: String,
        fpsEstimate: Int?,
        ramText: String?,
        cpuTempC: Float?,
        gpuTempC: Float?,
        batteryTempC: Float?,
        batteryPercent: Int?,
        isChargingOrPlugged: Boolean
    ): String {
        val parts = mutableListOf<String>()
        parts += tierShortLabel
        parts += fpsEstimate?.let { "${it}fps*" } ?: "--fps*"
        if (!ramText.isNullOrBlank()) {
            parts += "RAM $ramText"
        }
        // Only render CPU/GPU temperature tags when valid sensor readings exist (no "N/A" clutter)
        cpuTempC?.takeIf { it > 0f && it <= 130f }?.let {
            parts += String.format(Locale.US, "CPU %.0f°C", it)
        }
        gpuTempC?.takeIf { it > 0f && it <= 130f }?.let {
            parts += String.format(Locale.US, "GPU %.0f°C", it)
        }
        batteryTempC?.takeIf { it > 0f && it <= 130f }?.let {
            parts += String.format(Locale.US, "BAT %.1f°C", it)
        }
        batteryPercent?.let { pct ->
            val bolt = if (isChargingOrPlugged) "⚡" else ""
            parts += "$bolt$pct%"
        }
        return parts.joinToString(" | ")
    }

    internal fun buildReadOnlyHudLine(context: Context, tierShortLabel: String): String {
        val ramText = runCatching {
            val am = context.getSystemService(ActivityManager::class.java)
            val mi = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            val totalMb = (mi.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
            val usedMb = ((mi.totalMem - mi.availMem).coerceAtLeast(0L)) / (1024L * 1024L)
            String.format(Locale.US, "%.1f/%.1fG", usedMb / 1024.0, totalMb / 1024.0)
        }.getOrNull()

        val now = System.currentTimeMillis()
        val snap = runCatching {
            if (now - lastThermalPollMs >= 2_000L) {
                lastThermalPollMs = now
                val full = PowerThermalTelemetryEngine.sample(context, activeExecPrivileged)
                cachedCpuTempC = full.cpuTempC
                cachedGpuTempC = full.gpuTempC
                full
            } else {
                PowerThermalTelemetryEngine.sample(context, execPrivileged = null)
            }
        }.getOrNull()

        return formatHudLine(
            tierShortLabel = tierShortLabel,
            fpsEstimate = latestFpsEstimate,
            ramText = ramText,
            cpuTempC = cachedCpuTempC ?: snap?.cpuTempC,
            gpuTempC = cachedGpuTempC ?: snap?.gpuTempC,
            batteryTempC = snap?.batteryTempC,
            batteryPercent = snap?.batteryPercent,
            isChargingOrPlugged = snap?.let { it.isCharging || it.isPluggedIn } ?: false
        )
    }
}
