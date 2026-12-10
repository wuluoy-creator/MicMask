package com.taocrypt.micmask

import micmask.core.PostFxSettings
import micmask.core.Wav
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileVoiceRenderTest {
    @get:Rule val files = TemporaryFolder()

    @Test fun longConversionCrossfadesOnTheSourceTimelineAtTheModelRate() {
        val input = FloatArray(36 * 16000 + 7)
        val output = renderFileVoice(input, 48000) { padded, segment, total ->
            assertEquals(2, total)
            FloatArray(padded.size * 3) { segment.toFloat() }
        }
        val cut = 30 * 48000
        assertEquals(input.size * 3, output.size)
        assertEquals(0f, output[cut], 0f)
        assertTrue(output[cut + 960] in 0.49f..0.51f)
        assertEquals(1f, output[cut + 1920], 0f)
        assertEquals(1f, output.last(), 0f)
    }

    @Test fun shortInputIsPaddedForInferenceAndCroppedBackToItsLength() {
        val source = floatArrayOf(0.2f, 0.4f, 0.6f)
        val output = renderFileVoice(source, 40000) { padded, _, _ ->
            assertEquals(16003, padded.size)
            FloatArray(padded.size * 5 / 2 + 1) { i -> padded[i * 2 / 5] }
        }
        assertEquals(8, output.size)
        assertEquals(source.first(), output.first(), 0f)
        assertEquals(source.last(), output.last(), 0f)
    }

    @Test fun savedWavPreservesProcessedLevelAndSampleRate() {
        val output = floatArrayOf(-0.2f, 0.1f, 0.2f)
        applyFileVoiceEffects(output, 48000, -6f, PostFxSettings(enabled = true, gateEnabled = false, compressorEnabled = false))
        val file = files.newFile("processed.wav")
        Wav.write(file, output, 48000, normalize = false)
        val saved = Wav.read(file)
        assertEquals(48000, saved.sampleRate)
        assertEquals(3, saved.samples.size)
        assertTrue(saved.samples.last() in 0.36f..0.38f)
        assertEquals(output.last(), saved.samples.last(), 0.0001f)
    }
}
