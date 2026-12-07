package com.taocrypt.micmask.inject

import org.junit.Test
import kotlin.math.abs

class OutputGainTest {
    @Test
    fun gainChangesWithoutClippingLoudSamples() {
        val gain = OutputGain(48_000)
        val samples = floatArrayOf(0.1f, -0.1f, 0.99f)
        gain.process(samples, samples.size, 0f)
        check(samples.contentEquals(floatArrayOf(0.1f, -0.1f, 0.99f)))
        gain.process(samples, 2, 6f)
        check(abs(samples[0] - 0.199526f) < 0.000001f && samples[1] == -samples[0])
        check(samples[2] == 0.99f)
        val loud = FloatArray(4_800) { if (it % 2 == 0) 0.9f else -0.9f }
        gain.process(loud, loud.size, 24f)
        check(loud.all { it.isFinite() && abs(it) <= 1f })
        check(abs(loud.last()) in 0.8f..0.95f)
    }
}
