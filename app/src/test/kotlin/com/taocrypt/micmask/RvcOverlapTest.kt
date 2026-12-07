package com.taocrypt.micmask

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class RvcOverlapTest {
    private val samplesPerMs = 48
    private val overlapSamples = 50 * samplesPerMs
    private val blockSamples = 300 * samplesPerMs

    @Test fun repeatedOnsetsAndVowelsKeepTheirSamplePositions() {
        val overlap = RvcOverlap(overlapSamples, 5 * samplesPerMs)
        val syllable = FloatArray(75 * samplesPerMs) { i ->
            when (i / samplesPerMs) {
                in 8..13 -> (0.12 * sin(2 * PI * 2_200 * i / 48_000)).toFloat()
                in 14..46 -> (0.35 * sin(2 * PI * 180 * i / 48_000)).toFloat()
                else -> 0f
            }
        }
        repeat(4) { block ->
            val audio = FloatArray(blockSamples + overlapSamples) { syllable[it % syllable.size] }
            // The previous render loses the onset at its right edge and has a different voiced phase.
            for (i in 0 until overlapSamples) {
                audio[blockSamples + i] = if (i < 14 * samplesPerMs) 0f else -syllable[i]
            }
            overlap.blend(audio, blockSamples, synthesized = true)
            if (block > 0) {
                for (i in 0 until blockSamples) {
                    assertEquals("block $block sample $i", syllable[i % syllable.size], audio[i], 0f)
                }
            }
        }
    }

    @Test fun keepsFullFadeForMatchingAudioGapsAndVoiceChanges() {
        val overlap = RvcOverlap(overlapSamples, 5 * samplesPerMs)
        val midpoint = overlapSamples / 2
        fun blend(value: Float, synthesized: Boolean = true): Float {
            val audio = FloatArray(blockSamples + overlapSamples) { value }
            overlap.blend(audio, blockSamples, synthesized)
            return audio[midpoint]
        }

        blend(0.6f)
        assertEquals(0.55f, blend(0.5f), 0.001f)
        assertEquals(0.25f, blend(0f, synthesized = false), 0.001f)
        assertEquals(0.3f, blend(0.6f), 0.001f)
        overlap.keepFullFade()
        assertEquals(0f, blend(-0.6f), 0.001f)
    }
}
