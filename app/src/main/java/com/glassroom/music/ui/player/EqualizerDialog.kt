package com.glassroom.music.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassroom.music.playback.AudioEqualizerController
import com.glassroom.music.playback.EqualizerPreset
import com.glassroom.music.ui.components.GlassButton
import com.glassroom.music.ui.components.GlassChip
import com.glassroom.music.ui.components.GlassDialog
import com.glassroom.music.ui.theme.GlassTypography
import com.glassroom.music.ui.theme.LocalGlassConfig
import kotlin.math.roundToInt

@Composable
fun EqualizerDialog(
    controller: AudioEqualizerController,
    playbackSpeed: Float = 1.0f,
    playbackPitch: Float = 1.0f,
    onSpeedPitchChange: ((Float, Float) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val eqState by controller.state.collectAsState()
    val glassConfig = LocalGlassConfig.current

    GlassDialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            // Header + Master Enable Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Equalizer,
                        contentDescription = null,
                        tint = glassConfig.accentPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Equalizer & Bass",
                            style = GlassTypography.headlineMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = glassConfig.textPrimary
                        )
                        Text(
                            text = if (eqState.isEnabled) "Aktif • ${eqState.activePreset.displayName}" else "Nonaktif",
                            style = GlassTypography.labelSmall,
                            color = glassConfig.textSecondary
                        )
                    }
                }

                Switch(
                    checked = eqState.isEnabled,
                    onCheckedChange = { controller.setEnabled(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = glassConfig.accentPrimary
                    )
                )
            }

            if (!eqState.isSupported) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Perangkat ini membatasi AudioEffect bawaan, preset tetap disimpan untuk perangkat yang mendukung.",
                    style = GlassTypography.labelSmall,
                    color = glassConfig.textSecondary
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Preset Chips Row
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(EqualizerPreset.entries.filter { it != EqualizerPreset.CUSTOM }) { preset ->
                    GlassChip(
                        text = preset.displayName,
                        isSelected = eqState.isEnabled && eqState.activePreset == preset,
                        onClick = { controller.selectPreset(preset) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 5-Band Sliders
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(glassConfig.inactiveTrackColor.copy(alpha = if (glassConfig.isDark) 0.22f else 0.28f))
                    .border(0.8.dp, glassConfig.borderSubtle, RoundedCornerShape(18.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                eqState.bands.forEach { band ->
                    val dbApprox = (band.normalizedLevel * 12f).roundToInt()
                    val dbText = if (dbApprox > 0) "+${dbApprox}dB" else "${dbApprox}dB"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = band.label,
                            style = GlassTypography.labelSmall.copy(fontSize = 11.sp),
                            color = glassConfig.textSecondary,
                            modifier = Modifier.width(52.dp)
                        )
                        Slider(
                            value = band.normalizedLevel,
                            onValueChange = { controller.setBandLevel(band.index, it) },
                            valueRange = -1f..1f,
                            enabled = true,
                            colors = SliderDefaults.colors(
                                thumbColor = if (eqState.isEnabled) glassConfig.accentPrimary else glassConfig.textTertiary,
                                activeTrackColor = if (eqState.isEnabled) glassConfig.accentPrimary else glassConfig.textTertiary,
                                inactiveTrackColor = glassConfig.inactiveTrackColor
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(30.dp)
                        )
                        Text(
                            text = dbText,
                            style = GlassTypography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (eqState.isEnabled && dbApprox != 0) glassConfig.accentPrimary else glassConfig.textTertiary,
                            modifier = Modifier.width(42.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Bass Boost Control
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = glassConfig.accentPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Bass Boost",
                        style = GlassTypography.titleMedium.copy(fontSize = 14.sp),
                        color = glassConfig.textPrimary
                    )
                }
                Text(
                    text = "${(eqState.bassBoostStrength * 100).roundToInt()}%",
                    style = GlassTypography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = glassConfig.accentPrimary
                )
            }
            Slider(
                value = eqState.bassBoostStrength,
                onValueChange = { controller.setBassBoost(it) },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = glassConfig.accentPrimary,
                    activeTrackColor = glassConfig.accentPrimary,
                    inactiveTrackColor = glassConfig.inactiveTrackColor
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Playback Speed & Slowed / Nightcore Controls
            if (onSpeedPitchChange != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(glassConfig.borderSubtle)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Speed,
                            contentDescription = null,
                            tint = glassConfig.accentPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Kecepatan & Vibe",
                            style = GlassTypography.titleMedium.copy(fontSize = 14.sp),
                            color = glassConfig.textPrimary
                        )
                    }
                    Text(
                        text = String.format("%.2fx", playbackSpeed),
                        style = GlassTypography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = glassConfig.accentPrimary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassChip(
                        text = "Normal",
                        isSelected = kotlin.math.abs(playbackSpeed - 1.0f) < 0.03f && kotlin.math.abs(playbackPitch - 1.0f) < 0.03f,
                        onClick = { onSpeedPitchChange(1.0f, 1.0f) },
                        modifier = Modifier.weight(1f)
                    )
                    GlassChip(
                        text = "Slowed",
                        isSelected = playbackSpeed <= 0.88f,
                        onClick = { onSpeedPitchChange(0.85f, 0.90f) },
                        modifier = Modifier.weight(1f)
                    )
                    GlassChip(
                        text = "Nightcore",
                        isSelected = playbackSpeed >= 1.18f,
                        onClick = { onSpeedPitchChange(1.20f, 1.15f) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Slider(
                    value = playbackSpeed,
                    onValueChange = { newSpeed -> onSpeedPitchChange(newSpeed, playbackPitch) },
                    valueRange = 0.75f..1.50f,
                    colors = SliderDefaults.colors(
                        thumbColor = glassConfig.accentPrimary,
                        activeTrackColor = glassConfig.accentPrimary,
                        inactiveTrackColor = glassConfig.inactiveTrackColor
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Footer Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(
                    text = "Reset",
                    onClick = {
                        controller.resetFlat()
                        onSpeedPitchChange?.invoke(1.0f, 1.0f)
                    },
                    modifier = Modifier.weight(1f)
                )
                GlassButton(
                    text = "Selesai",
                    isPrimary = true,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
