package micmask.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

// DSP and preset values ported from RVC-Fabric 1.9.3 (tools/dsp_fx.py, MIT; see NOTICE.md).
enum class PostFxPreset(val id: String, val gains: List<Float>) {
    FLAT("flat", listOf(0f, 0f, 0f, 0f, 0f)),
    VOCAL_FRONT("vocal_front", listOf(-2f, 1f, 3f, 2.5f, 1f)),
    WARM("warm", listOf(2f, 1.5f, 0f, -1f, -2f)),
    BRIGHT("bright", listOf(-1.5f, 0f, 1f, 3f, 2.5f)),
    DE_NASAL("de_nasal", listOf(0f, -3.5f, -1f, 1.5f, 0.5f)),
    THICK("thick", listOf(3f, 1.5f, 0f, -0.5f, -1.5f));

    companion object {
        val frequencies = listOf(60, 250, 1000, 4000, 8000)
    }
}

data class PostFxSettings(
    val enabled: Boolean = false,
    val gateEnabled: Boolean = true,
    val gateThresholdDb: Float = -50f,
    val compressorEnabled: Boolean = true,
    val compressorThresholdDb: Float = -20f,
    val compressorRatio: Float = 4f,
    val eqEnabled: Boolean = true,
    val eqPreset: PostFxPreset? = PostFxPreset.FLAT,
    val eqGains: List<Float> = eqPreset?.gains ?: PostFxPreset.FLAT.gains,
    val outputGainDb: Float = 0f,
) {
    fun withPreset(preset: PostFxPreset) = copy(eqPreset = preset, eqGains = preset.gains)

    fun withBandGain(band: Int, gain: Float): PostFxSettings {
        if (gain == eqGains[band]) return this
        return copy(eqPreset = null, eqGains = eqGains.mapIndexed { i, db -> if (i == band) gain else db })
    }
}

/** A single output stream's gate, compressor and EQ state. Call only on the audio processing thread. */
class PostFx(private val sampleRate: Int) {
    private val gateAttack = timeCoefficient(2.0)
    private val gateRelease = timeCoefficient(50.0)
    private val gateHoldSamples = sampleRate / 50 // 20 ms
    private val gateFloor = dbToLinear(-20.0)
    private val compAttack = timeCoefficient(5.0)
    private val compRelease = timeCoefficient(100.0)

    private var applied = PostFxSettings()
    private var gateThreshold = dbToLinear(applied.gateThresholdDb.toDouble())
    private var compSlope = 1.0 - 1.0 / applied.compressorRatio
    private var outputGain = 1.0
    private var gateEnvelope = 0.0
    private var gateHold = 0
    private var gateGain = 1.0
    private var compEnvelopeDb = -100.0
    private var filters = emptyList<PeakingEq>()

    fun reset() {
        gateEnvelope = 0.0
        gateHold = 0
        gateGain = 1.0
        compEnvelopeDb = -100.0
        filters.forEach { it.reset() }
    }

    private fun configure(settings: PostFxSettings) {
        if (!settings.enabled || !settings.gateEnabled) {
            gateEnvelope = 0.0
            gateHold = 0
            gateGain = 1.0
        }
        if (!settings.enabled || !settings.compressorEnabled) compEnvelopeDb = -100.0
        if (!settings.enabled || !settings.eqEnabled) {
            filters = emptyList()
        } else if (!applied.enabled || !applied.eqEnabled || applied.eqGains != settings.eqGains) {
            filters = settings.eqGains.mapIndexedNotNull { i, db ->
                if (db == 0f) null else PeakingEq(sampleRate, PostFxPreset.frequencies[i], db.toDouble())
            }
        }
        gateThreshold = dbToLinear(settings.gateThresholdDb.toDouble())
        compSlope = 1.0 - 1.0 / settings.compressorRatio
        outputGain = dbToLinear(settings.outputGainDb.toDouble())
        applied = settings
    }

    /** In-place processing of the emitted samples. The overlap held for the next block stays dry. */
    fun process(samples: FloatArray, count: Int, settings: PostFxSettings) {
        if (settings != applied) configure(settings)
        if (!settings.enabled) return
        if (settings.gateEnabled) gate(samples, count)
        if (settings.compressorEnabled) compress(samples, count, settings.compressorThresholdDb)
        if (filters.isNotEmpty()) {
            for (i in 0 until count) {
                var value = samples[i].toDouble()
                for (j in filters.indices) value = filters[j].process(value)
                samples[i] = value.toFloat()
            }
        }
        for (i in 0 until count) samples[i] = tanh(samples[i] * outputGain).toFloat()
    }

    private fun gate(samples: FloatArray, count: Int) {
        var envelope = gateEnvelope
        var hold = gateHold
        var gain = gateGain
        for (i in 0 until count) {
            val level = abs(samples[i].toDouble())
            val coefficient = if (level > envelope) gateAttack else gateRelease
            envelope = level + (envelope - level) * coefficient
            val target = when {
                envelope >= gateThreshold -> { hold = gateHoldSamples; 1.0 }
                hold > 0 -> { hold--; 1.0 }
                else -> gateFloor
            }
            gain = target + (gain - target) * if (target < gain) gateRelease else gateAttack
            samples[i] = (samples[i] * gain).toFloat()
        }
        gateEnvelope = envelope
        gateHold = hold
        gateGain = gain
    }

    private fun compress(samples: FloatArray, count: Int, thresholdDb: Float) {
        var envelope = compEnvelopeDb
        for (i in 0 until count) {
            val levelDb = 20.0 * log10(abs(samples[i].toDouble()) + 1e-10)
            val coefficient = if (levelDb > envelope) compAttack else compRelease
            envelope = levelDb + (envelope - levelDb) * coefficient
            if (envelope > thresholdDb) {
                samples[i] = (samples[i] * dbToLinear(-(envelope - thresholdDb) * compSlope)).toFloat()
            }
        }
        compEnvelopeDb = envelope
    }

    private fun timeCoefficient(ms: Double) = exp(-1.0 / (sampleRate * ms * 0.001))
    private fun dbToLinear(db: Double) = 10.0.pow(db / 20.0)

    /** RBJ peaking EQ, transposed direct form II. All five bands use Q = 1.1. */
    private class PeakingEq(sampleRate: Int, frequency: Int, gainDb: Double) {
        private val w = 2.0 * PI * minOf(frequency.toDouble(), sampleRate * 0.45) / sampleRate
        private val a = 10.0.pow(gainDb / 40.0)
        private val alpha = sin(w) / 2.2
        private val a0 = 1.0 + alpha / a
        private val b0 = (1.0 + alpha * a) / a0
        private val b1 = -2.0 * cos(w) / a0
        private val b2 = (1.0 - alpha * a) / a0
        private val a2 = (1.0 - alpha / a) / a0
        private var z1 = 0.0
        private var z2 = 0.0

        fun reset() { z1 = 0.0; z2 = 0.0 }

        fun process(input: Double): Double {
            val output = b0 * input + z1
            z1 = b1 * (input - output) + z2
            z2 = b2 * input - a2 * output
            return output
        }
    }
}
