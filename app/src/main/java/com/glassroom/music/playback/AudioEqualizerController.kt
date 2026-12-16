package com.glassroom.music.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

enum class EqualizerPreset(
    val displayName: String,
    val normalizedBands: List<Float>, // 5 bands in [-1f..1f]
    val defaultBassBoost: Float       // [0f..1f]
) {
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f), 0f),
    BASS_BOOST("Bass Boost", listOf(0.75f, 0.45f, 0.05f, 0.15f, 0.20f), 0.72f),
    POP("Pop", listOf(-0.10f, 0.35f, 0.50f, 0.35f, -0.10f), 0.25f),
    ROCK("Rock", listOf(0.55f, 0.25f, -0.15f, 0.30f, 0.55f), 0.45f),
    VOCAL("Vokal", listOf(-0.20f, 0.15f, 0.60f, 0.45f, 0.10f), 0.10f),
    LATE_NIGHT("Santai Malam", listOf(0.35f, 0.15f, -0.10f, -0.15f, -0.25f), 0.35f),
    CUSTOM("Kustom", listOf(0f, 0f, 0f, 0f, 0f), 0f)
}

@Immutable
data class EqualizerBandState(
    val index: Int,
    val label: String,
    val normalizedLevel: Float // -1f..1f
)

@Immutable
data class EqualizerUiState(
    val isEnabled: Boolean = false,
    val isSupported: Boolean = true,
    val activePreset: EqualizerPreset = EqualizerPreset.FLAT,
    val bands: List<EqualizerBandState> = DEFAULT_BANDS,
    val bassBoostStrength: Float = 0f // 0f..1f
) {
    companion object {
        val DEFAULT_BANDS = listOf(
            EqualizerBandState(0, "60 Hz", 0f),
            EqualizerBandState(1, "230 Hz", 0f),
            EqualizerBandState(2, "910 Hz", 0f),
            EqualizerBandState(3, "3.6 kHz", 0f),
            EqualizerBandState(4, "14 kHz", 0f)
        )
    }
}

/**
 * Native Android AudioEffect Equalizer + BassBoost controller bound to ExoPlayer's audioSessionId.
 * Gracefully degrades on OEM devices that restrict AudioEffect APIs.
 */
class AudioEqualizerController {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var attachedSessionId: Int = 0
    private var minLevelMb: Short = -1500
    private var maxLevelMb: Short = 1500

    private val _state = MutableStateFlow(EqualizerUiState())
    val state: StateFlow<EqualizerUiState> = _state.asStateFlow()

    @Synchronized
    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        releaseEffects()
        attachedSessionId = audioSessionId

        try {
            val eq = Equalizer(0, audioSessionId)
            val range = eq.bandLevelRange
            if (range != null && range.size >= 2) {
                minLevelMb = range[0]
                maxLevelMb = range[1]
            }
            val numBands = eq.numberOfBands.toInt().coerceIn(1, 8)
            val currentBands = _state.value.bands
            val hardwareBands = (0 until numBands).map { idx ->
                val centerHz = try {
                    eq.getCenterFreq(idx.toShort()) / 1000
                } catch (_: Exception) {
                    0
                }
                val label = when {
                    centerHz >= 1000 -> String.format("%.1fk", centerHz / 1000f).replace(".0k", " kHz").let {
                        if (it.endsWith("k")) "${it}Hz" else it
                    }
                    centerHz > 0 -> "$centerHz Hz"
                    else -> currentBands.getOrNull(idx)?.label ?: "B${idx + 1}"
                }
                val preservedLevel = currentBands.getOrNull(idx)?.normalizedLevel ?: 0f
                EqualizerBandState(index = idx, label = label, normalizedLevel = preservedLevel)
            }

            equalizer = eq
            bassBoost = try {
                BassBoost(0, audioSessionId)
            } catch (_: Exception) {
                null
            }

            _state.update { it.copy(isSupported = true, bands = hardwareBands) }
            applyCurrentStateToHardware()
        } catch (_: Throwable) {
            releaseEffects()
            _state.update { it.copy(isSupported = false) }
        }
    }

    fun setEnabled(enabled: Boolean) {
        _state.update { it.copy(isEnabled = enabled) }
        applyCurrentStateToHardware()
    }

    fun selectPreset(preset: EqualizerPreset) {
        if (preset == EqualizerPreset.CUSTOM) {
            _state.update { it.copy(activePreset = preset, isEnabled = true) }
            applyCurrentStateToHardware()
            return
        }
        _state.update { current ->
            val updatedBands = current.bands.mapIndexed { idx, band ->
                val target = preset.normalizedBands.getOrElse(idx) {
                    preset.normalizedBands.lastOrNull() ?: 0f
                }
                band.copy(normalizedLevel = target.coerceIn(-1f, 1f))
            }
            current.copy(
                isEnabled = preset != EqualizerPreset.FLAT || current.isEnabled,
                activePreset = preset,
                bands = updatedBands,
                bassBoostStrength = preset.defaultBassBoost
            )
        }
        applyCurrentStateToHardware()
    }

    fun setBandLevel(bandIndex: Int, normalizedLevel: Float) {
        val clamped = normalizedLevel.coerceIn(-1f, 1f)
        _state.update { current ->
            val updated = current.bands.map { band ->
                if (band.index == bandIndex) band.copy(normalizedLevel = clamped) else band
            }
            current.copy(
                isEnabled = true,
                activePreset = EqualizerPreset.CUSTOM,
                bands = updated
            )
        }
        applyCurrentStateToHardware()
    }

    fun setBassBoost(strength: Float) {
        val clamped = strength.coerceIn(0f, 1f)
        _state.update { current ->
            current.copy(
                isEnabled = true,
                activePreset = EqualizerPreset.CUSTOM,
                bassBoostStrength = clamped
            )
        }
        applyCurrentStateToHardware()
    }

    fun resetFlat() {
        selectPreset(EqualizerPreset.FLAT)
    }

    private fun applyCurrentStateToHardware() {
        val s = _state.value
        try {
            equalizer?.let { eq ->
                eq.enabled = s.isEnabled
                if (s.isEnabled) {
                    val hwCount = eq.numberOfBands.toInt()
                    s.bands.take(hwCount).forEach { band ->
                        val mb = normalizedToMillibels(band.normalizedLevel, minLevelMb, maxLevelMb)
                        eq.setBandLevel(band.index.toShort(), mb)
                    }
                }
            }
        } catch (_: Throwable) {
        }

        try {
            bassBoost?.let { bb ->
                bb.enabled = s.isEnabled && s.bassBoostStrength > 0.01f
                if (bb.strengthSupported) {
                    val strengthVal = (s.bassBoostStrength * 1000f).roundToInt().coerceIn(0, 1000).toShort()
                    bb.setStrength(strengthVal)
                }
            }
        } catch (_: Throwable) {
        }
    }

    @Synchronized
    fun release() {
        releaseEffects()
        attachedSessionId = 0
    }

    private fun releaseEffects() {
        try {
            equalizer?.release()
        } catch (_: Throwable) {
        }
        try {
            bassBoost?.release()
        } catch (_: Throwable) {
        }
        equalizer = null
        bassBoost = null
    }

    companion object {
        fun normalizedToMillibels(normalized: Float, minMb: Short, maxMb: Short): Short {
            val clamped = normalized.coerceIn(-1f, 1f)
            val value = if (clamped >= 0f) {
                (clamped * maxMb).roundToInt()
            } else {
                (-clamped * minMb).roundToInt()
            }
            return value.coerceIn(minMb.toInt(), maxMb.toInt()).toShort()
        }
    }
}
