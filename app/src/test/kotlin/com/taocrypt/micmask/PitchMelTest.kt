package com.taocrypt.micmask

import java.util.Random
import kotlin.math.sqrt
import micmask.core.FcpeMel
import micmask.core.Fft
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class PitchMelTest {
    @Test fun packedSpectrumMatchesFullComplexFft() {
        val random = Random(7)
        // Include DC, Nyquist, and energy in the other bins.
        val input = DoubleArray(FcpeMel.N_FFT) { i ->
            random.nextDouble() + if (i % 2 == 0) 0.25 else -0.25
        }
        val re = input.copyOf()
        val im = DoubleArray(input.size)
        Fft.fft(re, im)
        val expected = DoubleArray(input.size / 2 + 1) { sqrt(re[it] * re[it] + im[it] * im[it]) }
        assertArrayEquals(expected, Fft.rfftMagnitude(input), 1e-10)
    }

    @Test fun slidingFcpeMatchesIndependentWindowsAcrossTiersAndAfterGap() {
        val random = Random(7)
        val audio = FloatArray(33_120) { random.nextFloat() - 0.5f }
        val sliding = FcpeMel.Sliding()
        var start = 0
        for (advance in intArrayOf(0, 4_000, 4_800, 8_000)) {
            start += advance
            val window = audio.copyOfRange(start, start + 16_320)
            assertArrayEquals(FcpeMel.logMel(window), sliding.logMel(window, advance), 0f)
        }
        val afterGap = audio.copyOfRange(0, 16_320)
        assertArrayEquals(FcpeMel.logMel(afterGap), sliding.logMel(afterGap, 4_800), 0f)
    }
}
