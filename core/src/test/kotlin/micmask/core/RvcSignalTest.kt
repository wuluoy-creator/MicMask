package micmask.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RvcSignalTest {
    @get:Rule val files = TemporaryFolder()

    @Test fun pitchGridsAgreeOnTheOnset() {
        val onset = 10 * Mel.HOP + 40
        fun track(firstCenter: Int) = FloatArray(103) { i ->
            if (firstCenter + i * Mel.HOP >= onset) 200f else 0f
        }
        val expected = FloatArray(100) { if (it >= 10) 200f else 0f }
        assertArrayEquals(expected, alignF0ToHubert(track(0), 100), 0f)
        val fcpeCenter = FcpeMel.FIRST_FRAME_CENTER
        assertArrayEquals(expected, alignF0ToHubert(track(fcpeCenter), 100, fcpeCenter), 0f)
    }

    @Test fun repairsBriefOctaveErrorsWithoutFlatteningSinging() {
        val errors = floatArrayOf(220f, 220f, 440f, 444f, 436f, 220f, 0f, 222f, 224f)
        val repaired = floatArrayOf(220f, 220f, 220f, 222f, 218f, 220f, 221f, 222f, 224f)
        assertArrayEquals(repaired, Rmvpe.correctSingingOctaves(errors), 0f)
        val contour = FloatArray(70) { i ->
            if (i < 40) 200f + i * 0.8f + 7f * sin(i * 0.29).toFloat()
            else 430f + (i - 40) * 0.8f + 7f * sin(i * 0.29).toFloat()
        }
        assertArrayEquals(contour, Rmvpe.correctSingingOctaves(contour), 0f)
    }

    @Test fun fileSpeechUsesTheLivePitchMappingWhileSingingUsesItsOwnContour() {
        val curve = listOf(0f, 0f, 0f, 0f, 0f, 6f)
        val track = floatArrayOf(0f, 200f, 400f, 202f, 0f, 800f)
        val aligned = alignF0ToHubert(track, 5)
        val settings = RvcConfig(pitchShift = 4.7f, speechPitchCurve = curve)
        val (coarse, fine) = settings.preparePitch(track, 5)
        val (expectedCoarse, expectedFine) = Rmvpe.speechF0ToPitch(aligned, 4.7f, curve)
        assertArrayEquals(expectedCoarse, coarse)
        assertArrayEquals(expectedFine, fine, 0f)

        val singing = alignF0ToHubert(Rmvpe.correctSingingOctaves(track), 5)
        assertArrayEquals(Rmvpe.f0ToPitch(singing, 4.7f).second,
            settings.copy(singing = true).preparePitch(track, 5).second, 0f)
    }

    @Test fun retrievalProtectionKeepsUnvoicedFramesAndEasesTheVoicedEdge() {
        val f0 = floatArrayOf(200f, 200f, 0f, 0f, 201f, 201f)
        val mixed = FloatArray(f0.size) { 1f }
        val raw = FloatArray(f0.size)
        assertEquals(4, Protect.applyFlat(mixed, raw, 1, f0.size, f0, 0.25f))
        assertArrayEquals(floatArrayOf(1f, 0.625f, 0.25f, 0.25f, 0.625f, 1f), mixed, 0f)
    }

    @Test fun secondProbeCanFindTheNearestVectorAcrossABoundary() {
        val index = writeIndex(intArrayOf(0, 1, 2))
        val query = floatArrayOf(0.49f)
        val raw = arrayOf(query, floatArrayOf(0.55f))
        assertEquals(0, index.search(query, k = 1).indices[0])
        assertEquals(1, index.search(query, k = 1, probes = 2).indices[0])
        assertEquals(0.49f, index.mix(raw, 0f)[0][0], 0f)
        assertEquals(0.1f, index.mix(raw, 1f)[0][0], 1e-6f)
        assertTrue(index.mix(raw, 1f, probes = 2)[0][0] > 0.50f)
        val rowMix = index.mix(raw, 0.4f).map { it[0] }.toFloatArray()
        assertArrayEquals(rowMix, index.mixFlat(floatArrayOf(0.49f, 0.55f), 0.4f), 0f)
        val emptyNearest = writeIndex(intArrayOf(0, 0, 2))
        assertArrayEquals(query, emptyNearest.mixFlat(query, 0.4f), 0f)
    }

    private fun writeIndex(starts: IntArray): FaissIvfIndex {
        val header = ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN)
        header.put("ATRIIDX1".toByteArray(Charsets.US_ASCII)).putInt(2).putInt(1).putInt(2)
        starts.forEach { header.putInt(it) }
        header.putFloat(0f).putFloat(1f).putInt(0).putInt(1).putFloat(0.1f).putFloat(0.51f)
        val file = files.newFile()
        file.writeBytes(header.array())
        return FaissIvfIndex.load(file)
    }

    @Test fun downsamplingPreservesVoiceBandAndRejectsAliasing() {
        val inputRate = 44_100
        val resampler = Resampler(inputRate, 16_000)
        fun resampleTone(hz: Int) = resampler.resample(FloatArray(inputRate / 10) { i ->
            sin(2 * PI * hz * i / inputRate).toFloat()
        })
        fun rms(x: FloatArray) = sqrt((64 until x.size - 64).sumOf { x[it].toDouble() * x[it] } / (x.size - 128))
        val passband = resampleTone(4_000)
        assertEquals(1_600, passband.size)
        assertEquals(1 / sqrt(2.0), rms(passband), 0.005)
        assertTrue(rms(resampleTone(10_000)) < 0.001)
    }
}
