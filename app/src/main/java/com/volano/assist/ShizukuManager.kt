package com.volano.assist

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import dev.rikka.shizuku.Shizuku
import dev.rikka.shizuku.ShizukuProvider

object ShizukuManager {

    @Volatile var captureService: ICaptureService? = null
        private set

    var onServiceReady: ((ICaptureService) -> Unit)? = null
    var onForegroundChanged: ((String) -> Unit)? = null

    private var bound = false
    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
        ShizukuProvider.enableMultiProcessSupport(false)
        Shizuku.addRequestPermissionResultListener(requestListener)
        Shizuku.addBinderReceivedListenerSticky(binderListener)
        Shizuku.addBinderDeadListener {
            captureService = null
            bound = false
        }
    }

    private val requestListener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
        if (grantResult == PackageManager.PERMISSION_GRANTED) bindService()
    }

    private val binderListener = Shizuku.OnBinderReceivedListener {
        if (Shizuku.isPreV11() || Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            bindService()
        }
    }

    fun isAlive(): Boolean = try { Shizuku.pingBinder() } catch (_: Throwable) { false }

    fun hasPermission(): Boolean {
        if (!isAlive()) return false
        return try {
            if (Shizuku.isPreV11()) false
            else Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) { false }
    }

    fun requestPermission() {
        if (!isAlive()) return
        if (hasPermission()) bindService() else Shizuku.requestPermission(1001)
    }

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val s = ICaptureService.Stub.asInterface(service)
            captureService = s
            bound = true
            try { onServiceReady?.invoke(s) } catch (_: Throwable) {}
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            captureService = null
            bound = false
        }
    }

    fun bindService() {
        if (!isAlive() || !hasPermission() || bound) return
        try {
            val args = Shizuku.UserServiceArgs(
                ComponentName(appContext.packageName, CaptureUserService::class.java.name)
            ).daemon(false).processNameSuffix("capture").debuggable(false).version(1)
            Shizuku.bindUserService(args, conn)
        } catch (_: Throwable) {}
    }

    fun ensureBound() {
        if (captureService == null && isAlive() && hasPermission()) bindService()
    }
}
