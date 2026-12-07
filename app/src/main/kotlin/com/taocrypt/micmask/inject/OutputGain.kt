package com.taocrypt.micmask.inject

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.tanh

/** AI 输出增益与峰值限幅。每次实时变声会话独立维护包络。 */
class OutputGain(sampleRate: Int) {
    private val attack = exp(-1f / (0.0005f * sampleRate))
    private val release = exp(-1f / (0.08f * sampleRate))
    private var envelope = 0f
    private var limiter = 1f
    private var gainDb = 0f
    private var gain = 1f

    fun process(samples: FloatArray, count: Int, db: Float) {
        val value = if (db.isFinite()) db.coerceIn(-24f, 24f) else 0f
        if (abs(value) <= 1e-3f) return
        if (value != gainDb) {
            gainDb = value
            gain = 10f.pow(value / 20f)
        }
        for (i in 0 until count) {
            val amplified = samples[i] * gain
            val peak = abs(amplified)
            envelope = peak + (envelope - peak) * if (peak > envelope) attack else release
            val target = if (envelope > 0.9f) 0.9f / envelope else 1f
            limiter = target + (limiter - target) * if (target < limiter) attack else release
            val sample = amplified * limiter
            val magnitude = abs(sample)
            samples[i] = if (magnitude <= 0.8f) sample else {
                val limited = 0.8f + 0.2f * tanh((magnitude - 0.8f) / 0.2f)
                if (sample < 0f) -limited else limited
            }
        }
    }
}
