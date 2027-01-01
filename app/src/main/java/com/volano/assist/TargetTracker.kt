package com.volano.assist

import android.graphics.RectF

data class TrackedTarget(
    var id: Int,
    var bbox: RectF,
    var isHead: Boolean,
    var healthPct: Int,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var lastSeenMs: Long = 0L,
    var confidence: Float = 0f
)

class TargetTracker(private val maxAgeMs: Long = 400L) {

    private val targets = ArrayList<TrackedTarget>()
    private var nextId = 1

    fun update(dets: List<Detection>, now: Long) {
        targets.removeAll { now - it.lastSeenMs > maxAgeMs }
        val used = BooleanArray(dets.size)

        for (t in targets) {
            var bestIdx = -1; var bestIou = 0.25f
            for (i in dets.indices) {
                if (used[i]) continue
                val d = dets[i]
                if (d.isHead != t.isHead) continue
                val iou = iou(t.bbox, d.bbox)
                if (iou > bestIou) { bestIou = iou; bestIdx = i }
            }
            if (bestIdx >= 0) {
                used[bestIdx] = true
                val d = dets[bestIdx]
                val dt = (now - t.lastSeenMs).coerceAtLeast(1L).toFloat()
                val ncx = d.bbox.centerX(); val ncy = d.bbox.centerY()
                val ocx = t.bbox.centerX(); val ocy = t.bbox.centerY()
                t.vx = t.vx * 0.5f + ((ncx - ocx) / dt) * 0.5f
                t.vy = t.vy * 0.5f + ((ncy - ocy) / dt) * 0.5f
                t.bbox = d.bbox
                t.healthPct = d.healthPct
                t.confidence = d.confidence
                t.lastSeenMs = now
            }
        }
        for (i in dets.indices) {
            if (used[i]) continue
            val d = dets[i]
            targets.add(TrackedTarget(nextId++, d.bbox, d.isHead, d.healthPct,
                lastSeenMs = now, confidence = d.confidence))
        }
    }

    fun predict(t: TrackedTarget, leadMs: Long, gain: Float): Pair<Float, Float> {
        val cx = t.bbox.centerX() + t.vx * leadMs * gain
        val cy = t.bbox.centerY() + t.vy * leadMs * gain
        return cx to cy
    }

    fun all(): List<TrackedTarget> = targets.toList()
    fun clear() = targets.clear()

    private fun iou(a: RectF, b: RectF): Float {
        val ix1 = maxOf(a.left, b.left); val iy1 = maxOf(a.top, b.top)
        val ix2 = minOf(a.right, b.right); val iy2 = minOf(a.bottom, b.bottom)
        val iw = (ix2 - ix1).coerceAtLeast(0f)
        val ih = (iy2 - iy1).coerceAtLeast(0f)
        val inter = iw * ih
        if (inter <= 0f) return 0f
        val ua = a.width() * a.height() + b.width() * b.height() - inter
        return inter / ua
    }
}
