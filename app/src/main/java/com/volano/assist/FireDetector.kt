package com.volano.assist

import android.graphics.Bitmap
import kotlin.math.abs

class FireDetector {
    private val gw = 64; private val gh = 36
    private var prev: IntArray? = null

    @Volatile var lastFireMs: Long = 0L; private set
    @Volatile var lastFrameMs: Long = 0L; private set
    @Volatile var lastScore: Float = 0f; private set

    fun onFrame(bmp: Bitmap, sensitivity: Float) {
        lastFrameMs = System.currentTimeMillis()
        val cur = IntArray(gw * gh)
        val sx = (bmp.width / gw).coerceAtLeast(1)
        val sy = (bmp.height / gh).coerceAtLeast(1)
        for (gy in 0 until gh) for (gx in 0 until gw) {
            val px = (gx * sx + sx / 2).coerceIn(0, bmp.width - 1)
            val py = (gy * sy + sy / 2).coerceIn(0, bmp.height - 1)
            val c = bmp.getPixel(px, py)
            cur[gy * gw + gx] = (0.299f * ((c shr 16) and 0xFF) +
                    0.587f * ((c shr 8) and 0xFF) + 0.114f * (c and 0xFF)).toInt()
        }
        val p = prev
        if (p != null) {
            var sum = 0f; var cnt = 0; var bright = 0
            for (gy in 10..27) for (gx in 16..47) {
                val i = gy * gw + gx
                sum += abs(cur[i] - p[i]); cnt++
                if (cur[i] > 190) bright++
            }
            val score = sum / cnt.coerceAtLeast(1) + (bright.toFloat() / cnt) * 130f
            lastScore = score
            if (score > 70f - sensitivity.coerceIn(0f, 1f) * 40f) {
                lastFireMs = System.currentTimeMillis()
            }
        }
        prev = cur
    }

    fun isFiring(holdMs: Long): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastFrameMs > 300L) return false
        return now - lastFireMs <= holdMs
    }
}
