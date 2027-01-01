package com.volano.assist

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicBoolean

class AimAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var instance: AimAccessibilityService? = null
            private set
    }

    private data class Nudge(val x: Float, val y: Float, val dx: Float, val dy: Float, val dur: Long)

    private val queue = ArrayDeque<Nudge>()
    private val busy = AtomicBoolean(false)

    override fun onServiceConnected() { super.onServiceConnected(); instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() { instance = null; super.onDestroy() }

    fun nudgeToward(cx: Float, cy: Float, dx: Float, dy: Float, durationMs: Long) {
        if (cx < 0 || cy < 0) return
        synchronized(queue) {
            queue.addLast(Nudge(cx, cy, dx, dy, durationMs.coerceAtLeast(1L)))
            while (queue.size > 2) queue.removeFirst()
        }
        pump()
    }

    fun tap(x: Float, y: Float) {
        if (x <= 0f || y <= 0f) return
        val p = Path().apply { moveTo(x, y); lineTo(x + 1f, y + 1f) }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p, 0, 20L))
            .build()
        dispatchGesture(g, null, null)
    }

    private fun pump() {
        if (!busy.compareAndSet(false, true)) return
        val n: Nudge = synchronized(queue) {
            if (queue.isEmpty()) null else queue.removeFirst()
        } ?: run { busy.set(false); return }

        val path = Path().apply { moveTo(n.x, n.y); lineTo(n.x + n.dx, n.y + n.dy) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, n.dur))
            .build()

        val cb = object : GestureResultCallback() {
            override fun onCompleted(g: GestureDescription?) { busy.set(false); pump() }
            override fun onCancelled(g: GestureDescription?) { busy.set(false); pump() }
        }
        dispatchGesture(gesture, cb, null)
    }
}
