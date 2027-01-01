package com.volano.assist

import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun VolanoMenu(
    cfg: Config,
    status: String,
    onCfgChange: (Config) -> Unit,
    onDrag: (Float, Float) -> Unit,
    onClose: () -> Unit
) {
    Surface(
        modifier = Modifier
            .width(320.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, Color(0xFF1F2937), RoundedCornerShape(20.dp)),
        color = Color(0xF20B1220),
        shadowElevation = 12.dp
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectDragGestures { _, dragAmount ->
                            onDrag(dragAmount.x, dragAmount.y)
                        }
                    }
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "VOLANO",
                        color = Color(0xFFF8FAFC),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                    Text(status, color = Color(0xFF38BDF8), fontSize = 10.sp)
                }
                IconButton(onClick = onClose) {
                    Text("✕", color = Color(0xFFF8FAFC), fontSize = 18.sp)
                }
            }

            HorizontalDivider(color = Color(0xFF1F2937), modifier = Modifier.padding(vertical = 8.dp))

            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                SectionTitle("AIM ENGINE")
                ToggleRow("AIM Master", cfg.aimEnabled) { onCfgChange(cfg.copy(aimEnabled = it)) }
                ToggleRow("Aimlock", cfg.aimLock) { onCfgChange(cfg.copy(aimLock = it)) }
                ToggleRow("Headlock", cfg.headLock) { onCfgChange(cfg.copy(headLock = it)) }
                ToggleRow("Aimbot", cfg.aimbot) { onCfgChange(cfg.copy(aimbot = it)) }
                ToggleRow("Aim cổ", cfg.aimNeck) { onCfgChange(cfg.copy(aimNeck = it)) }
                ToggleRow("Aim ngực", cfg.aimChest) { onCfgChange(cfg.copy(aimChest = it)) }
                ToggleRow("AIM FOV", cfg.fovAim) { onCfgChange(cfg.copy(fovAim = it)) }
                ToggleRow("Silent aim", cfg.silentAim) { onCfgChange(cfg.copy(silentAim = it)) }
                SliderRow("Strength", cfg.aimStrength, 0f..1f) {
                    onCfgChange(cfg.copy(aimStrength = it))
                }
                SliderRow("Smooth", cfg.aimSmooth, 0f..1f) {
                    onCfgChange(cfg.copy(aimSmooth = it))
                }
                SliderRow("FOV radius", cfg.fovRadius, 80f..500f) {
                    onCfgChange(cfg.copy(fovRadius = it))
                }
                SliderRow("Interval (ms)", cfg.aimIntervalMs.toFloat(), 30f..200f) {
                    onCfgChange(cfg.copy(aimIntervalMs = it.toLong()))
                }

                SectionTitle("AIM SNAP")
                SliderRow("Snap strength", cfg.snapStrength, 0.5f..1.5f) {
                    onCfgChange(cfg.copy(snapStrength = it))
                }
                SliderRow("Snap duration (ms)", cfg.snapDurationMs.toFloat(), 4f..40f) {
                    onCfgChange(cfg.copy(snapDurationMs = it.toLong()))
                }
                SliderRow("Burst (1-4)", cfg.burstCount.toFloat(), 1f..4f, steps = 2) {
                    onCfgChange(cfg.copy(burstCount = it.roundToInt()))
                }

                SectionTitle("FIRE TRIGGER")
                ToggleRow("Chỉ kéo khi đang bắn", cfg.fireTriggerEnabled) {
                    onCfgChange(cfg.copy(fireTriggerEnabled = it))
                }
                SliderRow("Mode 0=nút / 1=vision / 2=cả hai",
                    cfg.fireTriggerMode.toFloat(), 0f..2f, steps = 1) {
                    onCfgChange(cfg.copy(fireTriggerMode = it.roundToInt()))
                }
                SliderRow("Vị trí X (%)", cfg.fireZoneX * 100f, 50f..100f) {
                    onCfgChange(cfg.copy(fireZoneX = it / 100f))
                }
                SliderRow("Vị trí Y (%)", cfg.fireZoneY * 100f, 40f..100f) {
                    onCfgChange(cfg.copy(fireZoneY = it / 100f))
                }
                SliderRow("Bán kính (px)", cfg.fireRadius, 40f..200f) {
                    onCfgChange(cfg.copy(fireRadius = it))
                }
                SliderRow("Vision hold (ms)", cfg.fireHoldMs.toFloat(), 100f..500f) {
                    onCfgChange(cfg.copy(fireHoldMs = it.toLong()))
                }
                SliderRow("Vision sensitivity", cfg.fireSensitivity, 0.2f..1f) {
                    onCfgChange(cfg.copy(fireSensitivity = it))
                }

                SectionTitle("PREDICTION")
                ToggleRow("Velocity lead", cfg.velocityLead) {
                    onCfgChange(cfg.copy(velocityLead = it))
                }
                SliderRow("Lead ms", cfg.leadMs.toFloat(), 0f..120f) {
                    onCfgChange(cfg.copy(leadMs = it.toLong()))
                }
                SliderRow("Lead gain", cfg.leadGain, 0.5f..1.5f) {
                    onCfgChange(cfg.copy(leadGain = it))
                }

                SectionTitle("ESP • SHIZUKU")
                ToggleRow("ESP enabled", cfg.espEnabled) { onCfgChange(cfg.copy(espEnabled = it)) }
                ToggleRow("Box body", cfg.espBox) { onCfgChange(cfg.copy(espBox = it)) }
                ToggleRow("Box head", cfg.espHead) { onCfgChange(cfg.copy(espHead = it)) }
                ToggleRow("Line", cfg.espLine) { onCfgChange(cfg.copy(espLine = it)) }
                ToggleRow("Máu", cfg.espHealth) { onCfgChange(cfg.copy(espHealth = it)) }
                ToggleRow("Tên E1..", cfg.espName) { onCfgChange(cfg.copy(espName = it)) }
                ToggleRow("Distance", cfg.espDistance) { onCfgChange(cfg.copy(espDistance = it)) }
                SliderRow("Thickness", cfg.espThickness.toFloat(), 2f..10f) {
                    onCfgChange(cfg.copy(espThickness = it.roundToInt()))
                }

                SectionTitle("HUD")
                ToggleRow("Crosshair", cfg.crosshairEnabled) {
                    onCfgChange(cfg.copy(crosshairEnabled = it))
                }
                SliderRow("Crosshair style", cfg.crosshairStyle.toFloat(), 0f..3f, steps = 2) {
                    onCfgChange(cfg.copy(crosshairStyle = it.roundToInt()))
                }
                SliderRow("Crosshair size", cfg.crosshairSize.toFloat(), 8f..60f) {
                    onCfgChange(cfg.copy(crosshairSize = it.roundToInt()))
                }
                ToggleRow("FPS meter", cfg.fpsMeter) { onCfgChange(cfg.copy(fpsMeter = it)) }

                SectionTitle("SYSTEM")
                ToggleRow("Auto pause ngoài FF", cfg.autoPauseOutsideFF) {
                    onCfgChange(cfg.copy(autoPauseOutsideFF = it))
                }
                ToggleRow("Streamer mode (FLAG_SECURE)", cfg.streamerMode) {
                    onCfgChange(cfg.copy(streamerMode = it))
                }
                ToggleRow("Auto trigger (tap khi tâm trúng đầu)", cfg.autoTrigger) {
                    onCfgChange(cfg.copy(autoTrigger = it))
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        color = Color(0xFF38BDF8),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
    )
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
    ) {
        Text(label, color = Color(0xFFE2E8F0), fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF38BDF8),
                checkedTrackColor = Color(0xFF1E293B)
            )
        )
    }
}

@Composable
private fun SliderRow(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>,
    steps: Int = 0, onChange: (Float) -> Unit
) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text("$label: ${value.roundToInt()}", color = Color(0xFFCBD5E1), fontSize = 12.sp)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFF38BDF8),
                activeTrackColor = Color(0xFF38BDF8)
            )
        )
    }
}
