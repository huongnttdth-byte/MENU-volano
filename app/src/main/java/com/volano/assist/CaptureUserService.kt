package com.volano.assist

import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PixelFormat
import android.media.ImageReader
import android.os.Build
import android.os.IBinder
import android.view.Surface
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.io.ByteArrayOutputStream
import java.io.File
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

class CaptureUserService : Service() {

    private var imageReader: ImageReader? = null
    private var lastBitmap: Bitmap? = null

    private data class TouchPt(var x: Int = 0, var y: Int = 0, var active: Boolean = false)
    private val touchSlots = ConcurrentHashMap<Int, TouchPt>()
    @Volatile private var curSlot = 0
    @Volatile private var rawMaxX = 0
    @Volatile private var rawMaxY = 0
    @Volatile private var inputReady = false
    private var inputStarted = false

    private var fzLeft = 0; private var fzTop = 0; private var fzRight = 0; private var fzBottom = 0
    @Volatile private var lastFireTouchMs = 0L
    @Volatile private var wasInside = false
    @Volatile private var listener: ITouchListener? = null

    @Volatile private var lastMicroMs = 0L
    private val cbExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "volano-cb").apply { isDaemon = true }
    }

    @Volatile private var lastFgPkg = ""
    private var fgPollingStarted = false
    private val fgExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "volano-fg").apply { isDaemon = true }
    }

    private val binder = object : ICaptureService.Stub() {
        override fun destroy() { cleanup(); System.exit(0) }
        override fun isReady(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

        override fun captureScreenJpeg(quality: Int, maxWidth: Int): ByteArray? {
            return try {
                val dm = resources.displayMetrics
                val sw = dm.widthPixels; val sh = dm.heightPixels
                val scale = if (sw > maxWidth && maxWidth > 0) maxWidth.toFloat() / sw else 1f
                val cw = (sw * scale).toInt().coerceAtLeast(64)
                val ch = (sh * scale).toInt().coerceAtLeast(64)
                val bmp = captureWithSurfaceControl(cw, ch) ?: captureWithScreencap()
                if (bmp == null) return null
                val out = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
                if (bmp !== lastBitmap) bmp.recycle()
                out.toByteArray()
            } catch (_: Throwable) { null }
        }

        override fun getForegroundPackage(): String = queryForegroundPackage()

        override fun isInputAvailable(): Boolean = inputReady

        override fun isTouchInScreenRect(left: Int, top: Int, right: Int, bottom: Int): Boolean {
            if (!inputReady || rawMaxX < 100 || rawMaxY < 100) return false
            val dm = resources.displayMetrics
            val kx = rawMaxX.toFloat() / dm.widthPixels
            val ky = rawMaxY.toFloat() / dm.heightPixels
            val rl = (left * kx).toInt(); val rr = (right * kx).toInt()
            val rt = (top * ky).toInt(); val rb = (bottom * ky).toInt()
            return touchSlots.values.any { it.active && it.x in rl..rr && it.y in rt..rb }
        }

        override fun setFireZone(left: Int, top: Int, right: Int, bottom: Int) {
            fzLeft = left; fzTop = top; fzRight = right; fzBottom = bottom
        }

        override fun setTouchListener(l: ITouchListener?) { listener = l }

        override fun hasRecentTouchInFireZone(withinMs: Long): Boolean =
            System.currentTimeMillis() - lastFireTouchMs <= withinMs
    }

    override fun onBind(intent: Intent?): IBinder {
        if (!inputStarted) { inputStarted = true; startInputTracking() }
        if (!fgPollingStarted) { fgPollingStarted = true; startForegroundPolling() }
        return binder
    }

    override fun onDestroy() {
        cleanup()
        cbExecutor.shutdownNow()
        fgExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun cleanup() {
        try { imageReader?.close() } catch (_: Throwable) {}
        imageReader = null
        try { lastBitmap?.recycle() } catch (_: Throwable) {}
        lastBitmap = null
    }

    private fun captureWithSurfaceControl(w: Int, h: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return try {
            HiddenApiBypass.addHiddenApiExemptions("L")
            val sc = Class.forName("android.view.SurfaceControl")
            val token = sc.getMethod("getInternalDisplayToken").invoke(null) as IBinder
            val builderCls = Class.forName("android.view.SurfaceControl\$DisplayCaptureArgs\$Builder")
            val builder = builderCls.getConstructor(IBinder::class.java).newInstance(token)
            builderCls.getMethod("setSize", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                .invoke(builder, w, h)
            val args = builderCls.getMethod("build").invoke(builder)

            if (imageReader == null || imageReader?.width != w || imageReader?.height != h) {
                imageReader?.close()
                imageReader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
            }
            val surface: Surface = imageReader!!.surface
            val capMethod: Method = sc.getMethod("captureDisplay",
                Class.forName("android.view.SurfaceControl\$DisplayCaptureArgs"),
                Surface::class.java)
            capMethod.invoke(null, args, surface)

            val img = imageReader!!.acquireLatestImage() ?: return null
            try {
                val plane = img.planes[0]
                val buf = plane.buffer
                val ps = plane.pixelStride; val rs = plane.rowStride
                val pad = rs - ps * w
                val full = Bitmap.createBitmap(w + pad / ps, h, Bitmap.Config.ARGB_8888)
                full.copyPixelsFromBuffer(buf)
                val out = if (pad > 0) Bitmap.createBitmap(full, 0, 0, w, h) else full
                if (pad > 0) try { full.recycle() } catch (_: Throwable) {}
                try { lastBitmap?.recycle() } catch (_: Throwable) {}
                lastBitmap = out
                out
            } finally { img.close() }
        } catch (_: Throwable) { null }
    }

    private fun captureWithScreencap(): Bitmap? {
        return try {
            val tmp = File(cacheDir, "volano_cap.png")
            val p = Runtime.getRuntime().exec(arrayOf("screencap", "-p", tmp.absolutePath))
            p.waitFor()
            val bmp = BitmapFactory.decodeFile(tmp.absolutePath)
            tmp.delete()
            try { lastBitmap?.recycle() } catch (_: Throwable) {}
            lastBitmap = bmp
            bmp
        } catch (_: Throwable) { null }
    }

    private fun startInputTracking() {
        Thread {
            try {
                val p = Runtime.getRuntime().exec(arrayOf("sh", "-c", "getevent -p"))
                val out = p.inputStream.bufferedReader().readText()
                p.waitFor()
                rawMaxX = Regex("""ABS_MT_POSITION_X.*?max\s+(\d+)""").find(out)
                    ?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                rawMaxY = Regex("""ABS_MT_POSITION_Y.*?max\s+(\d+)""").find(out)
                    ?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            } catch (_: Throwable) {}

            try {
                val proc = Runtime.getRuntime().exec(arrayOf("sh", "-c", "getevent -lt"))
                val reader = proc.inputStream.bufferedReader()
                inputReady = true
                while (true) {
                    val line = reader.readLine() ?: break
                    onEventLine(line)
                }
            } catch (_: Throwable) {}
            inputReady = false
        }.apply { isDaemon = true; name = "volano-input" }.start()
    }

    private fun onEventLine(line: String) {
        var touched = false
        try {
            when {
                line.contains("ABS_MT_SLOT") -> { curSlot = lastHex(line); touched = true }
                line.contains("ABS_MT_TRACKING_ID") -> {
                    val id = lastHex(line)
                    val pt = touchSlots.getOrPut(curSlot) { TouchPt() }
                    pt.active = id in 0..0x7FFFFFFF
                    touched = true
                }
                line.contains("ABS_MT_POSITION_X") -> {
                    touchSlots.getOrPut(curSlot) { TouchPt() }.x = lastHex(line); touched = true
                }
                line.contains("ABS_MT_POSITION_Y") -> {
                    touchSlots.getOrPut(curSlot) { TouchPt() }.y = lastHex(line); touched = true
                }
            }
        } catch (_: Throwable) {}
        if (touched) evaluateFireEdge()
    }

    private fun evaluateFireEdge() {
        if (!inputReady || rawMaxX < 100 || rawMaxY < 100) return
        val inside = isInsideFireZone()
        if (inside) {
            lastFireTouchMs = System.currentTimeMillis()
            if (!wasInside) {
                wasInside = true
                val l = listener
                cbExecutor.execute { try { l?.onFireDown() } catch (_: Throwable) {} }
            } else {
                val now = System.currentTimeMillis()
                if (now - lastMicroMs >= 20L) {
                    lastMicroMs = now
                    val l = listener
                    cbExecutor.execute { try { l?.onFireTick() } catch (_: Throwable) {} }
                }
            }
        } else if (wasInside) {
            wasInside = false
            val l = listener
            cbExecutor.execute { try { l?.onFireUp() } catch (_: Throwable) {} }
        }
    }

    private fun isInsideFireZone(): Boolean {
        val dm = resources.displayMetrics
        val kx = rawMaxX.toFloat() / dm.widthPixels
        val ky = rawMaxY.toFloat() / dm.heightPixels
        val rl = (fzLeft * kx).toInt(); val rr = (fzRight * kx).toInt()
        val rt = (fzTop * ky).toInt(); val rb = (fzBottom * ky).toInt()
        return touchSlots.values.any { it.active && it.x in rl..rr && it.y in rt..rb }
    }

    private fun lastHex(line: String): Int {
        val parts = line.trim().split(Regex("\\s+"))
        val s = parts.lastOrNull() ?: return 0
        return s.toLongOrNull(16)?.toInt() ?: 0
    }

    private fun queryForegroundPackage(): String {
        return try {
            val p = Runtime.getRuntime().exec(arrayOf("sh", "-c",
                "dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | head -n 1"))
            val text = p.inputStream.bufferedReader().readText()
            Regex("(?:u\\d+\\s+)?([a-zA-Z0-9_.]+)/").find(text)?.groupValues?.getOrNull(1) ?: ""
        } catch (_: Throwable) { "" }
    }

    private fun startForegroundPolling() {
        fgExecutor.execute {
            while (true) {
                try {
                    val pkg = queryForegroundPackage()
                    if (pkg.isNotEmpty() && pkg != lastFgPkg) {
                        lastFgPkg = pkg
                        val l = listener
                        try { l?.onForegroundChanged(pkg) } catch (_: Throwable) {}
                    }
                } catch (_: Throwable) {}
                try { Thread.sleep(400L) } catch (_: InterruptedException) { break }
            }
        }
    }
}
