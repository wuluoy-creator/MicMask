package com.taocrypt.micmask

import kotlin.math.PI
import kotlin.math.cos

/** Keeps overlap samples on the capture timeline while limiting cancellation at a synthesis seam. */
internal class RvcOverlap(overlapSamples: Int, shortFadeSamples: Int) {
    private val tail = FloatArray(overlapSamples)
    private val fullFade = raisedCosine(overlapSamples)
    private val shortFade = raisedCosine(minOf(overlapSamples, shortFadeSamples))
    private var hasSynthesizedTail = false

    fun reset() {
        tail.fill(0f)
        keepFullFade()
    }

    /** A voice change still needs the full fade from the previous voice. */
    fun keepFullFade() {
        hasSynthesizedTail = false
    }

    fun blend(current: FloatArray, samples: Int, synthesized: Boolean) {
        val overlap = minOf(samples, tail.size)
        val fade = if (synthesized && hasSynthesizedTail && disagrees(current, overlap)) shortFade else fullFade
        for (i in 0 until minOf(overlap, fade.size)) {
            current[i] = tail[i] * (1f - fade[i]) + current[i] * fade[i]
        }
        current.copyInto(tail, startIndex = samples)
        hasSynthesizedTail = synthesized
    }

    private fun disagrees(current: FloatArray, samples: Int): Boolean {
        // Inspect short sections so a brief consonant is not masked by a louder vowel in the same overlap.
        for (start in 0 until samples step shortFade.size) {
            val end = minOf(samples, start + shortFade.size)
            var energy = 0f
            var difference = 0f
            for (i in start until end) {
                val a = tail[i]
                val b = current[i]
                val delta = a - b
                energy += a * a + b * b
                difference += delta * delta
            }
            // At a 50/50 mix, this much disagreement already costs about 0.5 dB in power.
            if (difference > 0.2f * energy) return true
        }
        return false
    }

    private fun raisedCosine(samples: Int) = FloatArray(samples) { i ->
        (0.5 - 0.5 * cos(PI * (i + 0.5) / samples)).toFloat()
    }
}
