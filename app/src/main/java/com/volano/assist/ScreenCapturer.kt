package com.volano.assist

import android.graphics.Bitmap
import android.graphics.BitmapFactory

object ScreenCapturer {

    fun capture(): Bitmap? {
        val svc = ShizukuManager.captureService ?: run {
            ShizukuManager.ensureBound()
            return null
        }
        return try {
            val bytes = svc.captureScreenJpeg(72, 960) ?: return null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Throwable) { null }
    }

    fun foregroundPackage(): String {
        val svc = ShizukuManager.captureService ?: return ""
        return try { svc.getForegroundPackage() } catch (_: Throwable) { "" }
    }
}
