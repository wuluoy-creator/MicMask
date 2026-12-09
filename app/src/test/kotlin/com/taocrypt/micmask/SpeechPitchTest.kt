package com.taocrypt.micmask

import micmask.core.Rmvpe
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechPitchTest {
    @Test fun usesEverySliderValueAsTheDynamicBaseline() {
        val history = FloatArray(45) { 170f }
        val source = history + floatArrayOf(55f, 170f, 425f, 0f)
        val low = history.size
        val high = low + 2
        val maxCorrection = Rmvpe.f0ToPitch(floatArrayOf(1f), 2f).second[0]
        for (semitones in floatArrayOf(-24f, -7.4f, 0f, 4.7f, 24f)) {
            val (coarse, fine) = LivePitch(semitones).applyToF0(source)
            val fixed = Rmvpe.f0ToPitch(source, semitones).second

            assertEquals(fixed[low - 1], fine[low - 1], 0f)
            assertTrue(fine[low] / fixed[low] in 1.01f..maxCorrection + 1e-6f)
            assertTrue(fixed[high] / fine[high] in 1.01f..maxCorrection + 1e-6f)
            assertTrue(fine[low] < fine[low + 1] && fine[low + 1] < fine[high])
            assertEquals(0f, fine.last(), 0f)
            assertArrayEquals(Rmvpe.f0ToPitch(fine).first, coarse)
        }
    }

    @Test fun repairsIsolatedOctaveErrorsBeforeApplyingTheCurve() {
        val pitch = LivePitch(4.7f, listOf(2f, 1f, 0f, -1f, -2f, 3f))
        val source = floatArrayOf(100f, 202f, 103f, 0f, 118f, 60f, 122f)
        val corrected = floatArrayOf(100f, 101f, 103f, 0f, 118f, 120f, 122f)
        val (coarse, fine) = pitch.applyToF0(source)

        assertArrayEquals(pitch.applyToF0(corrected).second, fine, 0f)
        assertEquals(1L, coarse[3])
    }

    @Test fun preservesSustainedPitchChangesAndVoicingBoundaries() {
        val source = floatArrayOf(110f, 220f, 0f, 220f, 220f, 110f, 0f)
        val (_, fine) = LivePitch(4.7f).applyToF0(source)

        assertTrue(fine[1] > fine[0] * 1.5f)
        assertTrue(fine[3] > fine[5] * 1.5f)
        assertTrue(fine[4] > fine[5] * 1.5f)
        assertEquals(0f, fine[2], 0f)
        assertEquals(0f, fine.last(), 0f)
    }

    @Test fun adaptsTheSameNoteToTheRecentVoicedRegister() {
        val low = FloatArray(50) { 105f }.also { it[it.lastIndex] = 132f }
        val high = FloatArray(50) { 165f }.also { it[it.lastIndex] = 132f }
        val pitch = LivePitch(-7.4f)
        val fixed = Rmvpe.f0ToPitch(low, pitch.semitones).second.last()

        assertTrue(pitch.applyToF0(low).second.last() < fixed)
        assertTrue(pitch.applyToF0(high).second.last() > fixed)
    }

    @Test fun interpolatesThe800HzNodeOnTopOfTheDynamicBaseline() {
        val midpoint = kotlin.math.sqrt(400f * 800f)
        val history = FloatArray(45) { 380f }
        val source = history + floatArrayOf(400f, midpoint, 800f)
        val pitch = LivePitch(4.7f)
        val withCurve = pitch.copy(pitchCurve = listOf(0f, 0f, 0f, 0f, 0f, 6f)).normalized()
        val (coarse, fine) = withCurve.applyToF0(source)
        val baseline = pitch.applyToF0(source).second
        val curveOffsets = floatArrayOf(0f, 3f, 6f)
        val expected = FloatArray(curveOffsets.size) { i ->
            Rmvpe.f0ToPitch(floatArrayOf(baseline[history.size + i]), curveOffsets[i]).second[0]
        }

        assertArrayEquals(expected, fine.copyOfRange(history.size, fine.size), 5e-4f)
        assertArrayEquals(Rmvpe.f0ToPitch(fine).first, coarse)
    }

    @Test fun extendsTheSavedFivePointCurveWithoutChangingItsTail() {
        val saved = listOf(1f, 2f, 1f, 0f, -2f)
        val normalized = LivePitch(4.7f, saved).normalized()

        assertEquals(saved + saved.last(), normalized.pitchCurve)
        assertEquals(4.7f, normalized.semitones, 0f)
    }

    @Test fun sharedFramesUseTheSameLocalReferenceAcrossWindows() {
        val source = FloatArray(125) { i ->
            when {
                i in 50..53 -> 0f
                i < 65 -> 110f + i * 0.5f
                else -> 170f - (i - 65) * 0.6f
            }
        }
        val pitch = LivePitch(4.7f)
        val first = pitch.applyToF0(source.copyOfRange(0, 100)).second
        val next = pitch.applyToF0(source.copyOfRange(25, 125)).second

        // 过去 40 帧及八度修复的邻帧都在两块的重叠区内。
        assertArrayEquals(first.copyOfRange(65, 99), next.copyOfRange(40, 74), 1e-4f)
    }

    @Test fun fixedShiftKeepsExactSemitones() {
        val source = floatArrayOf(100f, 200f, 100f, 0f, 55f)
        assertArrayEquals(floatArrayOf(200f, 400f, 200f, 0f, 110f), Rmvpe.f0ToPitch(source, 12f).second, 0f)
        assertArrayEquals(floatArrayOf(50f, 100f, 50f, 0f, 27.5f), Rmvpe.f0ToPitch(source, -12f).second, 0f)
    }
}
