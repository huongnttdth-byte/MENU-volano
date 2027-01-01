package com.volano.assist

import android.content.Context
import org.json.JSONObject

data class Config(
    // AIM
    var aimEnabled: Boolean = false,
    var aimLock: Boolean = true,
    var headLock: Boolean = false,
    var aimbot: Boolean = false,
    var aimNeck: Boolean = false,
    var aimChest: Boolean = false,
    var fovAim: Boolean = true,
    var silentAim: Boolean = false,
    var aimStrength: Float = 0.45f,
    var aimSmooth: Float = 0.55f,
    var fovRadius: Float = 200f,
    var aimIntervalMs: Long = 70L,

    // AIM SNAP
    var snapStrength: Float = 1.0f,
    var snapDurationMs: Long = 12L,
    var burstCount: Int = 2,

    // FIRE TRIGGER
    var fireTriggerEnabled: Boolean = true,
    var fireTriggerMode: Int = 0,
    var fireRadius: Float = 80f,
    var fireZoneX: Float = 0.80f,
    var fireZoneY: Float = 0.78f,
    var fireHoldMs: Long = 250L,
    var fireSensitivity: Float = 0.55f,

    // PREDICTION
    var velocityLead: Boolean = true,
    var leadMs: Long = 45L,
    var leadGain: Float = 1.0f,

    // ESP
    var espEnabled: Boolean = true,
    var espBox: Boolean = true,
    var espHead: Boolean = true,
    var espLine: Boolean = true,
    var espHealth: Boolean = true,
    var espName: Boolean = true,
    var espDistance: Boolean = true,
    var espThickness: Int = 4,

    // HUD
    var crosshairEnabled: Boolean = true,
    var crosshairStyle: Int = 1,
    var crosshairSize: Int = 22,
    var fpsMeter: Boolean = false,

    // MISC
    var streamerMode: Boolean = false,
    var autoPauseOutsideFF: Boolean = true,
    var autoTrigger: Boolean = false
)

class ConfigStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("volano_cfg", Context.MODE_PRIVATE)

    fun load(): Config {
        val raw = prefs.getString("cfg", null) ?: return Config()
        return runCatching {
            val j = JSONObject(raw)
            Config(
                aimEnabled = j.optBoolean("aimEnabled", false),
                aimLock = j.optBoolean("aimLock", true),
                headLock = j.optBoolean("headLock", false),
                aimbot = j.optBoolean("aimbot", false),
                aimNeck = j.optBoolean("aimNeck", false),
                aimChest = j.optBoolean("aimChest", false),
                fovAim = j.optBoolean("fovAim", true),
                silentAim = j.optBoolean("silentAim", false),
                aimStrength = j.optDouble("aimStrength", 0.45).toFloat(),
                aimSmooth = j.optDouble("aimSmooth", 0.55).toFloat(),
                fovRadius = j.optDouble("fovRadius", 200.0).toFloat(),
                aimIntervalMs = j.optLong("aimIntervalMs", 70L),
                snapStrength = j.optDouble("snapStrength", 1.0).toFloat(),
                snapDurationMs = j.optLong("snapDurationMs", 12L),
                burstCount = j.optInt("burstCount", 2),
                fireTriggerEnabled = j.optBoolean("fireTriggerEnabled", true),
                fireTriggerMode = j.optInt("fireTriggerMode", 0),
                fireRadius = j.optDouble("fireRadius", 80.0).toFloat(),
                fireZoneX = j.optDouble("fireZoneX", 0.80).toFloat(),
                fireZoneY = j.optDouble("fireZoneY", 0.78).toFloat(),
                fireHoldMs = j.optLong("fireHoldMs", 250L),
                fireSensitivity = j.optDouble("fireSensitivity", 0.55).toFloat(),
                velocityLead = j.optBoolean("velocityLead", true),
                leadMs = j.optLong("leadMs", 45L),
                leadGain = j.optDouble("leadGain", 1.0).toFloat(),
                espEnabled = j.optBoolean("espEnabled", true),
                espBox = j.optBoolean("espBox", true),
                espHead = j.optBoolean("espHead", true),
                espLine = j.optBoolean("espLine", true),
                espHealth = j.optBoolean("espHealth", true),
                espName = j.optBoolean("espName", true),
                espDistance = j.optBoolean("espDistance", true),
                espThickness = j.optInt("espThickness", 4),
                crosshairEnabled = j.optBoolean("crosshairEnabled", true),
                crosshairStyle = j.optInt("crosshairStyle", 1),
                crosshairSize = j.optInt("crosshairSize", 22),
                fpsMeter = j.optBoolean("fpsMeter", false),
                streamerMode = j.optBoolean("streamerMode", false),
                autoPauseOutsideFF = j.optBoolean("autoPauseOutsideFF", true),
                autoTrigger = j.optBoolean("autoTrigger", false)
            )
        }.getOrElse { Config() }
    }

    fun save(c: Config) {
        val j = JSONObject().apply {
            put("aimEnabled", c.aimEnabled); put("aimLock", c.aimLock)
            put("headLock", c.headLock); put("aimbot", c.aimbot)
            put("aimNeck", c.aimNeck); put("aimChest", c.aimChest)
            put("fovAim", c.fovAim); put("silentAim", c.silentAim)
            put("aimStrength", c.aimStrength.toDouble()); put("aimSmooth", c.aimSmooth.toDouble())
            put("fovRadius", c.fovRadius.toDouble()); put("aimIntervalMs", c.aimIntervalMs)
            put("snapStrength", c.snapStrength.toDouble())
            put("snapDurationMs", c.snapDurationMs)
            put("burstCount", c.burstCount)
            put("fireTriggerEnabled", c.fireTriggerEnabled)
            put("fireTriggerMode", c.fireTriggerMode)
            put("fireRadius", c.fireRadius.toDouble())
            put("fireZoneX", c.fireZoneX.toDouble())
            put("fireZoneY", c.fireZoneY.toDouble())
            put("fireHoldMs", c.fireHoldMs)
            put("fireSensitivity", c.fireSensitivity.toDouble())
            put("velocityLead", c.velocityLead)
            put("leadMs", c.leadMs)
            put("leadGain", c.leadGain.toDouble())
            put("espEnabled", c.espEnabled); put("espBox", c.espBox)
            put("espHead", c.espHead); put("espLine", c.espLine)
            put("espHealth", c.espHealth); put("espName", c.espName)
            put("espDistance", c.espDistance); put("espThickness", c.espThickness)
            put("crosshairEnabled", c.crosshairEnabled); put("crosshairStyle", c.crosshairStyle)
            put("crosshairSize", c.crosshairSize); put("fpsMeter", c.fpsMeter)
            put("streamerMode", c.streamerMode)
            put("autoPauseOutsideFF", c.autoPauseOutsideFF)
            put("autoTrigger", c.autoTrigger)
        }
        prefs.edit().putString("cfg", j.toString()).apply()
    }
}
