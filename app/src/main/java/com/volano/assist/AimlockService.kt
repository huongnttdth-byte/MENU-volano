package com.volano.assist

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class AimlockService : Service(), LifecycleOwner, SavedStateRegistryOwner {

    private lateinit var windowManager: WindowManager
    private var configStore: ConfigStore? = null
    private var cfg = Config()
    private val cfgState = mutableStateOf(Config())

    private var espView: EspView? = null
    private var crosshair: CrosshairView? = null
    private var fpsOverlay: FpsOverlay? = null
    private var menuView: ComposeView? = null

    private var detector: YoloDetector? = null
    private var modelReady = false
    private val fireDetector = FireDetector()
    private val tracker = TargetTracker()

    private val main = Handler(Looper.getMainLooper())
    private val latestDetections = AtomicReference<List<Detection>>(emptyList())
    @Volatile private var lastDetectionMs = 0L
    @Volatile private var screenW = 1080
    @Volatile private var screenH = 2340
    @Volatile private var inFF = false
    private val frameTimes = ArrayDeque<Long>()

    private var lastFireZoneKey = ""
    private var touchListenerRegistered = false

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    private val captureRunnable = object : Runnable {
        override fun run() {
            val needCapture = cfg.espEnabled ||
                (cfg.fireTriggerEnabled && (cfg.fireTriggerMode == 1 || cfg.fireTriggerMode == 2))
            if (needCapture) {
                val bmp = ScreenCapturer.capture()
                val now = System.currentTimeMillis()
                if (bmp != null) {
                    if (cfg.fireTriggerEnabled && (cfg.fireTriggerMode == 1 || cfg.fireTriggerMode == 2)) {
                        val wasFiring = fireDetector.isFiring(cfg.fireHoldMs)
                        fireDetector.onFrame(bmp, cfg.fireSensitivity)
                        if (!wasFiring && fireDetector.isFiring(cfg.fireHoldMs)) {
                            main.post { snapAim() }
                        }
                    }

                    if (cfg.espEnabled && modelReady) {
                        frameTimes.addLast(now)
                        Thread {
                            try {
                                val dets = detector?.detect(bmp, screenW, screenH) ?: emptyList()
                                latestDetections.set(dets)
                                lastDetectionMs = System.currentTimeMillis()
                                tracker.update(dets, System.currentTimeMillis())
                            } catch (_: Throwable) {
                            } finally {
                                try { bmp.recycle() } catch (_: Throwable) {}
                            }
                        }.start()
                    } else {
                        try { bmp.recycle() } catch (_: Throwable) {}
                    }
                }
            } else {
                latestDetections.set(emptyList())
            }
            main.postDelayed(this, if (needCapture) 45L else 500L)
        }
    }

    private val aimRunnable = object : Runnable {
        override fun run() {
            if (cfg.aimEnabled && inFF && !cfg.fireTriggerEnabled) {
                continuousAimTick()
            }
            main.postDelayed(this, intervalForMode() + Random.nextLong(-5, 10))
        }
    }

    private val uiRefresh = object : Runnable {
        override fun run() {
            val showFov = cfg.fovAim && !cfg.silentAim && cfg.aimEnabled && inFF
            espView?.apply {
                detections = if (cfg.espEnabled && inFF) latestDetections.get() else emptyList()
                thickness = cfg.espThickness
                showBox = cfg.espBox
                showHead = cfg.espHead
                showLine = cfg.espLine
                showHealth = cfg.espHealth
                showName = cfg.espName
                showDistance = cfg.espDistance
                fovRadius = cfg.fovRadius
                drawFov = showFov
                invalidate()
            }
            crosshair?.apply {
                visibility = if (cfg.crosshairEnabled && !cfg.silentAim) VISIBLE else GONE
                style = cfg.crosshairStyle
                size = cfg.crosshairSize
                invalidate()
            }
            fpsOverlay?.apply {
                visibility = if (cfg.fpsMeter) VISIBLE else GONE
                val now = System.currentTimeMillis()
                while (frameTimes.isNotEmpty() && now - frameTimes.first() > 1000L)
                    frameTimes.removeFirst()
                fps = frameTimes.size
                invalidate()
            }
            main.postDelayed(this, 33L)
        }
    }

    private val VISIBLE = android.view.View.VISIBLE
    private val GONE = android.view.View.GONE

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val m = resources.displayMetrics; screenW = m.widthPixels; screenH = m.heightPixels

        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        lifecycleRegistry.currentState = Lifecycle.State.STARTED
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED

        ShizukuManager.init(this)
        ShizukuManager.onServiceReady = { svc -> registerTouchListener(svc) }
        ShizukuManager.ensureBound()

        configStore = ConfigStore(this)
        cfg = configStore!!.load()
        cfgState.value = cfg

        val initPkg = ScreenCapturer.foregroundPackage()
        if (initPkg.isNotEmpty()) {
            inFF = initPkg.contains("freefire", true) || initPkg.contains("garena", true)
        }

        startForegroundWithNotification()
        detector = YoloDetector(applicationContext)
        modelReady = detector?.init() == true

        createEspOverlay()
        createCrosshairOverlay()
        createFpsOverlay()
        createMenuOverlay()

        main.post(uiRefresh)
        main.post(captureRunnable)
        main.post(aimRunnable)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundWithNotification() {
        val chId = "volano_chan"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(chId, "Volano Engine", NotificationManager.IMPORTANCE_LOW))
        }
        val notif: Notification = Notification.Builder(this, chId)
            .setContentTitle("Volano").setContentText("Precision Engine Active")
            .setSmallIcon(android.R.drawable.ic_menu_compass).build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else startForeground(1, notif)
    }

    private fun createEspOverlay() {
        espView = EspView(this).apply { centerX = screenW / 2f; centerY = screenH / 2f }
        var p = WindowManager.LayoutParams(
            screenW, screenH, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START }
        if (cfg.streamerMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            p = WindowManager.LayoutParams(
                screenW, screenH, overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_SECURE,
                PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START }
        }
        windowManager.addView(espView, p)
    }

    private fun createCrosshairOverlay() {
        crosshair = CrosshairView(this).apply { centerX = screenW / 2f; centerY = screenH / 2f }
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT)
        windowManager.addView(crosshair, p)
    }

    private fun createFpsOverlay() {
        fpsOverlay = FpsOverlay(this)
        val p = WindowManager.LayoutParams(280, 90, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.END; x = 20; y = 20
        }
        windowManager.addView(fpsOverlay, p)
    }

    private fun createMenuOverlay() {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24; y = 70
        }

        val compose = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@AimlockService)
            setViewTreeSavedStateRegistryOwner(this@AimlockService)
            setContent {
                val currentCfg = cfgState.value
                MaterialTheme {
                    VolanoMenu(
                        cfg = currentCfg,
                        status = buildStatusLine(),
                        onCfgChange = { newCfg ->
                            cfgState.value = newCfg
                            cfg = newCfg
                            persist()
                            ShizukuManager.captureService?.let { registerTouchListener(it) }
                        },
                        onDrag = { dx, dy ->
                            params.x += dx.toInt()
                            params.y += dy.toInt()
                            windowManager.updateViewLayout(this, params)
                        },
                        onClose = { stopSelf() }
                    )
                }
            }
        }
        menuView = compose
        windowManager.addView(compose, params)
    }

    private fun buildStatusLine(): String {
        val sh = if (ShizukuManager.captureService != null) "SHIZUKU OK" else "NO SHIZUKU"
        val md = if (modelReady) "MODEL OK" else "NO MODEL"
        val ff = if (inFF) "FF ACTIVE" else "OUT OF FF"
        return "$sh  •  $md  •  $ff"
    }

    private fun persist() { configStore?.save(cfg) }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

    private fun registerTouchListener(svc: ICaptureService) {
        try {
            val r = cfg.fireRadius.toInt()
            val cx = (screenW * cfg.fireZoneX).toInt()
            val cy = (screenH * cfg.fireZoneY).toInt()
            val key = "$cx-$cy-$r"
            if (key == lastFireZoneKey && touchListenerRegistered) return
            lastFireZoneKey = key
            svc.setFireZone(cx - r, cy - r, cx + r, cy + r)
            svc.setTouchListener(object : ITouchListener.Stub() {
                override fun onFireDown() { main.post { snapAim() } }
                override fun onFireTick() { main.post { microAimTick() } }
                override fun onFireUp() {}
                override fun onForegroundChanged(pkg: String?) {
                    if (pkg != null) main.post {
                        inFF = pkg.contains("freefire", true) || pkg.contains("garena", true)
                    }
                }
            })
            touchListenerRegistered = true
        } catch (_: Throwable) {}
    }

    private fun intervalForMode(): Long = when {
        cfg.aimbot -> min(cfg.aimIntervalMs, 42L)
        cfg.headLock -> min(cfg.aimIntervalMs, 55L)
        cfg.silentAim -> max(cfg.aimIntervalMs, 100L)
        else -> cfg.aimIntervalMs
    }

    private fun snapAim() {
        if (!cfg.aimEnabled) return
        if (!inFF && cfg.autoPauseOutsideFF) return
        val dets = latestDetections.get()
        if (dets.isEmpty()) return
        val target = pickTarget(dets) ?: return
        val (tx, ty) = resolveAimPoint(target)

        val cx = screenW / 2f; val cy = screenH / 2f
        val dist = hypot((tx - cx).toDouble(), (ty - cy).toDouble()).toFloat()
        if (cfg.fovAim && dist > cfg.fovRadius) return
        if (dist < 6f) return

        val (ax, ay) = if (cfg.velocityLead) {
            val tr = tracker.all().minByOrNull {
                hypot((it.bbox.centerX() - tx).toDouble(),
                       (it.bbox.centerY() - ty).toDouble())
            }
            if (tr != null) tracker.predict(tr, cfg.leadMs, cfg.leadGain) else (tx to ty)
        } else (tx to ty)

        val a11y = AimAccessibilityService.instance ?: return
        val strength = cfg.snapStrength.coerceIn(0.2f, 1.5f)
        val burst = cfg.burstCount.coerceIn(1, 4)
        val dur = cfg.snapDurationMs.coerceIn(4L, 40L)

        val jx = Random.nextFloat() * 4f - 2f
        val jy = Random.nextFloat() * 4f - 2f
        val dxFull = (ax - cx) * strength + jx
        val dyFull = (ay - cy) * strength + jy

        val partDx = dxFull / burst
        val partDy = dyFull / burst
        for (i in 0 until burst) a11y.nudgeToward(cx, cy, partDx, partDy, dur)

        if (cfg.autoTrigger && dist < 15f) {
            val fx = screenW * cfg.fireZoneX
            val fy = screenH * cfg.fireZoneY
            a11y.tap(fx, fy)
        }
    }

    private fun microAimTick() {
        if (!cfg.aimEnabled) return
        if (!inFF && cfg.autoPauseOutsideFF) return
        if (System.currentTimeMillis() - lastDetectionMs > 250L) return
        val dets = latestDetections.get()
        if (dets.isEmpty()) return
        val target = pickTarget(dets) ?: return
        val (tx, ty) = resolveAimPoint(target)
        val cx = screenW / 2f; val cy = screenH / 2f
        val dist = hypot((tx - cx).toDouble(), (ty - cy).toDouble()).toFloat()
        if (cfg.fovAim && dist > cfg.fovRadius) return
        if (dist < 4f) return

        val factor = 0.85f
        val dx = (tx - cx) * factor
        val dy = (ty - cy) * factor
        AimAccessibilityService.instance?.nudgeToward(cx, cy, dx, dy, 10L)
    }

    private fun continuousAimTick() {
        val dets = latestDetections.get()
        if (dets.isEmpty()) return
        val target = pickTarget(dets) ?: return
        val (tx, ty) = resolveAimPoint(target)
        val cx = screenW / 2f; val cy = screenH / 2f
        val dist = hypot((tx - cx).toDouble(), (ty - cy).toDouble()).toFloat()
        if (cfg.fovAim && dist > cfg.fovRadius) return
        if (dist < 8f) return

        var strength = cfg.aimStrength
        var smooth = cfg.aimSmooth
        when {
            cfg.aimbot -> { strength = max(strength, 0.85f); smooth = min(smooth, 0.15f) }
            cfg.headLock -> { strength = max(strength, 0.70f); smooth = min(smooth, 0.30f) }
            cfg.silentAim -> { strength = min(strength, 0.18f); smooth = max(smooth, 0.80f) }
            cfg.fovAim && dist > cfg.fovRadius * 0.6f -> { strength *= 0.7f }
        }
        val factor = strength * (1f - smooth * 0.7f)
        val dx = (tx - cx) * factor
        val dy = (ty - cy) * factor
        AimAccessibilityService.instance?.nudgeToward(cx, cy, dx, dy, 12L)
    }

    private fun pickTarget(dets: List<Detection>): Detection? {
        val cx = screenW / 2f; val cy = screenH / 2f
        val bodies = dets.filter { !it.isHead }
        val heads = dets.filter { it.isHead }
        val pool = when {
            cfg.aimChest || cfg.aimNeck -> if (bodies.isNotEmpty()) bodies else dets
            heads.isNotEmpty() -> heads
            else -> dets
        }
        return pool.minByOrNull {
            val ty = if (it.isHead) it.bbox.centerY() else it.bbox.top + it.bbox.height() * 0.13f
            hypot((it.bbox.centerX() - cx).toDouble(), (ty - cy).toDouble())
        }
    }

    private fun resolveAimPoint(d: Detection): Pair<Float, Float> {
        val cx = d.bbox.centerX()
        val cy = when {
            cfg.aimChest -> if (d.isHead) d.bbox.bottom + d.bbox.height() * 1.2f
                            else d.bbox.top + d.bbox.height() * 0.42f
            cfg.aimNeck -> if (d.isHead) d.bbox.bottom + d.bbox.height() * 0.4f
                           else d.bbox.top + d.bbox.height() * 0.28f
            else -> if (d.isHead) d.bbox.centerY()
                    else d.bbox.top + d.bbox.height() * 0.13f
        }
        return cx to cy
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        try { ShizukuManager.captureService?.setTouchListener(null) } catch (_: Throwable) {}
        ShizukuManager.onServiceReady = null
        ShizukuManager.onForegroundChanged = null
        detector?.close()
        tracker.clear()
        listOfNotNull(espView, crosshair, fpsOverlay, menuView)
            .forEach { runCatching { windowManager.removeView(it) } }
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }
}
