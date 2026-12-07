package com.taocrypt.micmask

import micmask.core.Rmvpe
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechPitchTest {
    @Test fun compressesExtremesWhilePreservingIntonation() {
        val source = floatArrayOf(70f, 80f, 90f, 100f, 115f, 125f, 145f, 180f)
        val (coarse, fine) = Rmvpe.f0ToPitch(source, 12f, Rmvpe.SpeechPitch.FEMALE)

        assertTrue(fine[0] > 140f)
        assertArrayEquals(floatArrayOf(180f, 200f, 230f, 250f), fine.copyOfRange(2, 6), 0f)
        assertTrue(fine.last() < 310f)
        assertTrue((1 until fine.size).all { fine[it] > fine[it - 1] })
        assertArrayEquals(Rmvpe.f0ToPitch(fine).first, coarse)
    }

    @Test fun repairsIsolatedOctaveErrorsInBothDirections() {
        val source = floatArrayOf(100f, 202f, 103f, 0f, 118f, 60f, 122f)
        val (coarse, fine) = Rmvpe.f0ToPitch(source, 12f, Rmvpe.SpeechPitch.FEMALE)

        assertArrayEquals(floatArrayOf(200f, 202f, 206f, 0f, 236f, 240f, 244f), fine, 0f)
        assertEquals(1L, coarse[3])
    }

    @Test fun preservesSustainedPitchChangesAndVoicingBoundaries() {
        val source = floatArrayOf(110f, 220f, 0f, 220f, 220f, 110f, 0f)
        val (_, fine) = Rmvpe.f0ToPitch(source, 12f, Rmvpe.SpeechPitch.FEMALE)

        assertTrue(fine[1] > 250f)
        assertEquals(fine[1], fine[3], 0f)
        assertEquals(fine[3], fine[4], 0f)
        assertEquals(0f, fine[2], 0f)
        assertEquals(0f, fine.last(), 0f)
    }

    @Test fun malePresetSoftensTheEndsOfThePitchRange() {
        val preset = LivePitch.FEMALE_TO_MALE
        val source = floatArrayOf(60f, 140f, 180f, 240f, 300f, 360f, 420f)
        val (coarse, fine) = Rmvpe.f0ToPitch(source, preset.semitones, preset.speechPitch)

        assertTrue(fine[0] in 30f..60f)
        assertTrue(fine[1] > 70f)
        assertArrayEquals(floatArrayOf(90f, 120f, 150f), fine.copyOfRange(2, 5), 0f)
        assertTrue(fine[5] < 180f)
        assertTrue(fine.last() < 190f)
        assertTrue((1 until fine.size).all { fine[it] > fine[it - 1] })
        assertArrayEquals(Rmvpe.f0ToPitch(fine).first, coarse)
    }

    @Test fun malePresetRepairsOctaveErrorsAndKeepsUnvoicedFrames() {
        val preset = LivePitch.FEMALE_TO_MALE
        val source = floatArrayOf(210f, 424f, 214f, 0f, 224f, 114f, 232f)
        val (coarse, fine) = Rmvpe.f0ToPitch(source, preset.semitones, preset.speechPitch)

        assertArrayEquals(floatArrayOf(105f, 106f, 107f, 0f, 112f, 114f, 116f), fine, 0f)
        assertEquals(1L, coarse[3])
    }

    @Test fun decodesStoredPitchModes() {
        assertEquals(LivePitch(-12f), LivePitch.fromMode(-12f, 0))
        assertEquals(LivePitch.MALE_TO_FEMALE, LivePitch.fromMode(12f, 1))
        val preset = LivePitch.FEMALE_TO_MALE
        assertEquals(preset, LivePitch.fromMode(preset.semitones, preset.modeId))
        assertEquals(LivePitch(-5.5f), LivePitch.fromMode(-5.5f, -1))
    }

    @Test fun manualShiftKeepsExactSemitones() {
        val source = floatArrayOf(100f, 200f, 100f, 0f, 55f)
        assertArrayEquals(floatArrayOf(200f, 400f, 200f, 0f, 110f), Rmvpe.f0ToPitch(source, 12f).second, 0f)
        assertArrayEquals(floatArrayOf(50f, 100f, 50f, 0f, 27.5f), Rmvpe.f0ToPitch(source, -12f).second, 0f)
    }
}
