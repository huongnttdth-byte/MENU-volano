package com.volano.assist

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.hypot

class EspView(context: Context) : View(context) {

    var detections: List<Detection> = emptyList()
    var thickness: Int = 4
    var showBox = true
    var showHead = true
    var showLine = true
    var showHealth = true
    var showName = true
    var showDistance = true
    var centerX = 0f
    var centerY = 0f
    var fovRadius = 0f
    var drawFov = false

    private val boxP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = 0xFFFF4D4F.toInt()
    }
    private val headP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = 0xFFFFD60A.toInt()
    }
    private val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = 0xFF38BDF8.toInt(); strokeWidth = 2f
        pathEffect = android.graphics.DashPathEffect(floatArrayOf(10f, 8f), 0f)
    }
    private val textP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = 22f
        setShadowLayer(4f, 0f, 0f, Color.BLACK)
    }
    private val nameP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF22C55E.toInt(); textSize = 25f; isFakeBoldText = true
        setShadowLayer(4f, 0f, 0f, Color.BLACK)
    }
    private val distP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF38BDF8.toInt(); textSize = 21f
        setShadowLayer(4f, 0f, 0f, Color.BLACK)
    }
    private val fovP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 2f; color = 0xFF38BDF8.toInt()
        pathEffect = android.graphics.DashPathEffect(floatArrayOf(12f, 10f), 0f)
    }
    private val hpBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL; color = 0xAA000000.toInt()
    }
    private val hpFg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL; color = 0xFF22C55E.toInt()
    }

    override fun onDraw(canvas: Canvas) {
        boxP.strokeWidth = thickness.toFloat()
        headP.strokeWidth = (thickness + 1).toFloat()

        if (drawFov && fovRadius > 0f) {
            canvas.drawCircle(centerX, centerY, fovRadius, fovP)
        }

        for (d in detections) {
            val r = d.bbox
            if (d.isHead) {
                if (showHead) canvas.drawRect(r, headP)
            } else {
                if (showBox) canvas.drawRect(r, boxP)
                if (showHead) {
                    val hh = r.height() * 0.20f
                    canvas.drawRect(RectF(r.left, r.top, r.right, r.top + hh), headP)
                }
            }

            val targetX = r.centerX()
            val targetY = if (d.isHead) r.centerY() else r.top + r.height() * 0.13f
            val dist = hypot((targetX - centerX).toDouble(), (targetY - centerY).toDouble()).toFloat()

            if (showLine) canvas.drawLine(centerX, centerY, targetX, targetY, lineP)

            if (showHealth && !d.isHead) {
                val barW = r.width(); val barH = 7f
                val barX = r.left; val barY = r.top - 14f
                canvas.drawRect(barX, barY, barX + barW, barY + barH, hpBg)
                hpFg.color = when {
                    d.healthPct > 60 -> 0xFF22C55E.toInt()
                    d.healthPct > 30 -> 0xFFF59E0B.toInt()
                    else -> 0xFFEF4444.toInt()
                }
                canvas.drawRect(barX, barY, barX + barW * (d.healthPct / 100f), barY + barH, hpFg)
            }

            if (showName && !d.isHead) {
                canvas.drawText("E${d.index}", r.left, r.top - 22f, nameP)
            }
            if (showDistance) {
                val meters = dist / 40f
                canvas.drawText("%.0fm".format(meters), targetX + 6f, targetY - 6f, distP)
            }
            canvas.drawText("%.0f%%".format(d.confidence * 100f), r.left, r.bottom + 20f, textP)
        }
    }
}

class CrosshairView(context: Context) : View(context) {
    var style = 1
    var color = 0xFF38BDF8.toInt()
    var size = 22
    var centerX = 0f
    var centerY = 0f

    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 3f; this.color = color; style = Paint.Style.STROKE
    }

    override fun onDraw(canvas: Canvas) {
        p.color = color
        val cx = centerX; val cy = centerY; val s = size.toFloat()
        when (style) {
            0 -> canvas.drawCircle(cx, cy, 4f, p)
            1 -> {
                canvas.drawLine(cx - s, cy, cx - 4f, cy, p)
                canvas.drawLine(cx + 4f, cy, cx + s, cy, p)
                canvas.drawLine(cx, cy - s, cx, cy - 4f, p)
                canvas.drawLine(cx, cy + 4f, cx, cy + s, p)
            }
            2 -> canvas.drawCircle(cx, cy, s * 0.5f, p)
            3 -> {
                canvas.drawLine(cx - s, cy, cx + s, cy, p)
                canvas.drawLine(cx, cy, cx, cy + s, p)
            }
        }
    }
}

class FpsOverlay(context: Context) : View(context) {
    var fps = 0
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF8FAFC.toInt(); textSize = 26f
        setShadowLayer(4f, 0f, 0f, Color.BLACK)
    }
    override fun onDraw(canvas: Canvas) { canvas.drawText("FPS $fps", 26f, 52f, p) }
}
