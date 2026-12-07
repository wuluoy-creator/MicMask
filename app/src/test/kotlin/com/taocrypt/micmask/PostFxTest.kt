package com.taocrypt.micmask

import micmask.core.PostFx
import micmask.core.PostFxPreset
import micmask.core.PostFxSettings
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.tanh

class PostFxTest {
    private val sampleRate = 48000
    private val enabled = PostFxSettings(enabled = true)

    @Test fun fabricPresetsAndCustomBand() {
        assertEquals(listOf(60, 250, 1000, 4000, 8000), PostFxPreset.frequencies)
        assertEquals(mapOf(
            "flat" to listOf(0f, 0f, 0f, 0f, 0f),
            "vocal_front" to listOf(-2f, 1f, 3f, 2.5f, 1f),
            "warm" to listOf(2f, 1.5f, 0f, -1f, -2f),
            "bright" to listOf(-1.5f, 0f, 1f, 3f, 2.5f),
            "de_nasal" to listOf(0f, -3.5f, -1f, 1.5f, 0.5f),
            "thick" to listOf(3f, 1.5f, 0f, -0.5f, -1.5f),
        ), PostFxPreset.entries.associate { it.id to it.gains })
        val custom = enabled.withPreset(PostFxPreset.BRIGHT).withBandGain(2, 6f)
        assertEquals(null, custom.eqPreset)
        assertEquals(listOf(-1.5f, 0f, 6f, 3f, 2.5f), custom.eqGains)
        assertEquals(PostFxPreset.FLAT.gains, custom.withPreset(PostFxPreset.FLAT).eqGains)
    }

    @Test fun masterOffBypassesEverySample() {
        val fx = PostFx(sampleRate)
        val settings = enabled.withPreset(PostFxPreset.WARM).copy(outputGainDb = 12f)
        fx.process(FloatArray(4800) { 0.5f }, 4800, settings)
        val dry = floatArrayOf(1.2f, -0.3f, 0f, 0.004f)
        val samples = dry.copyOf()
        fx.process(samples, samples.size, settings.copy(enabled = false))
        assertArrayEquals(dry, samples, 0f)
    }

    @Test fun gateCompressorAndEqRetainStateAcrossBlocks() {
        val settings = enabled.withPreset(PostFxPreset.VOCAL_FRONT)
        val input = FloatArray(sampleRate) { i ->
            val amplitude = if (i < 9600 || i >= 33600) 0.001f else 0.6f
            amplitude * sin(2 * PI * 1000 * i / sampleRate).toFloat()
        }
        val whole = input.copyOf()
        PostFx(sampleRate).process(whole, whole.size, settings)
        val stream = PostFx(sampleRate)
        val split = FloatArray(input.size)
        for (start in input.indices step 7001) {
            val chunk = input.copyOfRange(start, minOf(start + 7001, input.size))
            stream.process(chunk, chunk.size, settings.copy())
            chunk.copyInto(split, start)
        }
        assertArrayEquals(whole, split, 0f)
        assertTrue("Gate attenuates below threshold", abs(whole[3492]) < abs(input[3492]) * 0.5f)
        assertTrue("Compressor reduces loud sections", abs(whole[30012]) < abs(input[30012]) * 0.7f)

        val eqOnly = enabled.copy(gateEnabled = false, compressorEnabled = false).withBandGain(2, 6f)
        val tone = FloatArray(4800) { (0.03 * sin(2 * PI * 1000 * it / sampleRate)).toFloat() }
        PostFx(sampleRate).process(tone, tone.size, eqOnly)
        assertEquals(tanh(0.03 * Math.pow(10.0, 6.0 / 20)).toFloat(), tone[4716], 1e-5f)
    }

    @Test fun softLimitFollowsOutputGainAndLeavesOverlapUntouched() {
        val samples = floatArrayOf(100f, -100f, 0.1f, 0.5f)
        val settings = enabled.copy(gateEnabled = false, compressorEnabled = false, outputGainDb = 12f)
        PostFx(sampleRate).process(samples, 3, settings)
        assertTrue(samples.all { it.isFinite() && abs(it) <= 1f })
        assertEquals(tanh(0.1 * Math.pow(10.0, 12.0 / 20)).toFloat(), samples[2], 1e-6f)
        assertEquals(0.5f, samples[3], 0f)
    }
}
