package com.volano.assist

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var tvOverlay: TextView
    private lateinit var tvA11y: TextView
    private lateinit var tvShizuku: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        ShizukuManager.init(applicationContext)

        tvOverlay = findViewById(R.id.tvOverlayStatus)
        tvA11y = findViewById(R.id.tvA11yStatus)
        tvShizuku = findViewById(R.id.tvShizukuStatus)

        findViewById<Button>(R.id.btnOverlay).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")))
            }
        }

        findViewById<Button>(R.id.btnA11y).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<Button>(R.id.btnShizuku).setOnClickListener {
            if (!ShizukuManager.isAlive()) {
                packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                    ?.let { startActivity(it) }
            } else ShizukuManager.requestPermission()
        }

        findViewById<Button>(R.id.btnStart).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) return@setOnClickListener
            val i = Intent(this, AimlockService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i)
            else startService(i)
            finish()
        }
    }

    override fun onResume() { super.onResume(); refresh() }

    private fun refresh() {
        val ov = Settings.canDrawOverlays(this)
        tvOverlay.text = if (ov) "READY" else "WAIT"
        tvOverlay.setTextColor(if (ov) 0xFF22C55E.toInt() else 0xFFF59E0B.toInt())

        val a11y = isAccessibilityEnabled()
        tvA11y.text = if (a11y) "READY" else "OFF"
        tvA11y.setTextColor(if (a11y) 0xFF22C55E.toInt() else 0xFFF59E0B.toInt())

        val sh = ShizukuManager.isAlive() && ShizukuManager.hasPermission()
        tvShizuku.text = if (sh) "READY" else if (ShizukuManager.isAlive()) "GRANT" else "OFF"
        tvShizuku.setTextColor(when {
            sh -> 0xFF22C55E.toInt()
            ShizukuManager.isAlive() -> 0xFFF59E0B.toInt()
            else -> 0xFFEF4444.toInt()
        })
        if (sh) ShizukuManager.ensureBound()
    }

    private fun isAccessibilityEnabled(): Boolean {
        val exp = "$packageName/${AimAccessibilityService::class.java.name}"
        val s = Settings.Secure.getString(contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return s.split(':').any { it.equals(exp, ignoreCase = true) }
    }
}
