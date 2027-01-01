package com.volano.assist

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.min

data class Detection(
    val bbox: RectF,
    val confidence: Float,
    val classId: Int,
    val isHead: Boolean,
    val healthPct: Int = 100,
    val index: Int = 0
)

class YoloDetector(
    private val context: Context,
    private val modelFile: String = "yolov8n_custom.tflite",
    private var inputSize: Int = 640,
    private var numClasses: Int = 2,
    private val confThreshold: Float = 0.35f,
    private val iouThreshold: Float = 0.45f
) {
    private var interpreter: Interpreter? = null
    private var anchors = 8400
    private var outCh = 4 + numClasses
    private var isCoco = false

    fun init(): Boolean = try {
        interpreter = Interpreter(loadMappedFile(modelFile), Interpreter.Options().apply {
            setNumThreads(4)
            setUseXNNPACK(true)
        })

        // Tự đọc shape input/output để nhận diện COCO 80 lớp hay custom 2 lớp
        val inp = interpreter?.getInputTensor(0)
        val out = interpreter?.getOutputTensor(0)
        val inShape = inp?.shape()
        val outShape = out?.shape()

        if (inShape != null && inShape.size >= 3) {
            inputSize = inShape[1]
        }
        if (outShape != null && outShape.size >= 3) {
            outCh = outShape[1]
            anchors = outShape[2]
            numClasses = outCh - 4
            isCoco = (numClasses == 80)
        }
        true
    } catch (_: Throwable) {
        interpreter = null
        false
    }

    private fun loadMappedFile(name: String): MappedByteBuffer {
        val fd = context.assets.openFd(name)
        FileInputStream(fd.fileDescriptor).channel.use { ch ->
            return ch.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
        }
    }

    fun detect(source: Bitmap, targetW: Int, targetH: Int): List<Detection> {
        val interp = interpreter ?: return emptyList()
        val resized = Bitmap.createScaledBitmap(source, inputSize, inputSize, true)

        val input = ByteBuffer.allocateDirect(inputSize * inputSize * 3 * 4)
            .order(ByteOrder.nativeOrder())
        val px = IntArray(inputSize * inputSize)
        resized.getPixels(px, 0, inputSize, 0, 0, inputSize, inputSize)
        for (p in px) {
            input.putFloat((p shr 16 and 0xFF) / 255f)
            input.putFloat((p shr 8 and 0xFF) / 255f)
            input.putFloat((p and 0xFF) / 255f)
        }
        input.rewind()

        val out = Array(1) { Array(outCh) { FloatArray(anchors) } }
        interp.run(input, out)
        try { resized.recycle() } catch (_: Throwable) {}
        val o = out[0]

        val sx = targetW.toFloat() / inputSize
        val sy = targetH.toFloat() / inputSize

        val raw = ArrayList<Detection>()
        for (a in 0 until anchors) {
            var bestCls = -1
            var bestScore = 0f

            if (isCoco) {
                // COCO: chỉ lấy class 0 = person
                val s = o[4][a]
                if (s < confThreshold) continue
                bestCls = 0
                bestScore = s
            } else {
                for (c in 0 until numClasses) {
                    val s = o[4 + c][a]
                    if (s > bestScore) {
                        bestScore = s
                        bestCls = c
                    }
                }
                if (bestScore < confThreshold) continue
            }

            val cx = o[0][a] * sx
            val cy = o[1][a] * sy
            val w = o[2][a] * sx
            val h = o[3][a] * sy
            val rect = RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)

            // COCO: person là toàn thân → isHead = false (đỉnh hộp tự làm head proxy)
            // Custom 2 lớp: class 0 = head, class 1 = body
            val isHead = if (isCoco) false else (numClasses >= 2 && bestCls == 0)
            raw.add(Detection(rect, bestScore, bestCls, isHead))
        }

        val nmsed = nms(raw)
        return nmsed.mapIndexed { i, d ->
            d.copy(
                healthPct = if (d.isHead) 100 else estimateHealth(source, d.bbox, targetW, targetH),
                index = i + 1
            )
        }
    }

    private fun estimateHealth(bmp: Bitmap, boxScreen: RectF, tw: Int, th: Int): Int {
        val kx = bmp.width.toFloat() / tw
        val ky = bmp.height.toFloat() / th
        val left = max(0, (boxScreen.left * kx).toInt())
        val right = min(bmp.width - 1, (boxScreen.right * kx).toInt())
        val topBand = max(0, ((boxScreen.top - boxScreen.height() * 0.55f) * ky).toInt())
        val bottomBand = max(0, ((boxScreen.top - boxScreen.height() * 0.08f) * ky).toInt())
        if (right <= left || bottomBand <= topBand) return 100

        var red = 0
        var total = 0
        for (y in topBand..bottomBand step 2) {
            for (x in left..right step 2) {
                val p = bmp.getPixel(x, y)
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                total++
                if ((r > 160 && g < 90 && b < 90) || (r > 220 && g > 220 && b > 220)) red++
            }
        }
        if (total == 0) return 100
        val ratio = red.toFloat() / total
        return (ratio * 300f).coerceIn(0f, 100f).toInt()
    }

    private fun nms(list: List<Detection>): List<Detection> {
        val s = list.sortedByDescending { it.confidence }.toMutableList()
        val keep = ArrayList<Detection>()
        while (s.isNotEmpty()) {
            val b = s.removeAt(0)
            keep.add(b)
            s.removeAll { iou(b.bbox, it.bbox) > iouThreshold }
        }
        return keep
    }

    private fun iou(a: RectF, b: RectF): Float {
        val ix1 = max(a.left, b.left)
        val iy1 = max(a.top, b.top)
        val ix2 = min(a.right, b.right)
        val iy2 = min(a.bottom, b.bottom)
        val iw = max(0f, ix2 - ix1)
        val ih = max(0f, iy2 - iy1)
        val inter = iw * ih
        if (inter <= 0f) return 0f
        val ua = a.width() * a.height() + b.width() * b.height() - inter
        return inter / ua
    }

    fun close() {
        interpreter?.close()
        interpreter = null
    }
}
