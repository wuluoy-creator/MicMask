package micmask.core

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Disk-backed, interleaved float PCM. Reads outside the track are zero-padded on the same timeline. */
class CoverPcm(val file: File, val rate: Int, val channels: Int) {
    val frames: Int get() = (file.length() / (channels * 4)).toInt()

    fun reader() = Reader(this)
    fun writer() = Writer(this)

    class Reader(private val track: CoverPcm) : Closeable {
        private val input = RandomAccessFile(track.file, "r")
        private val frames = track.frames
        private var bytes = ByteArray(0)

        fun read(start: Int, count: Int): Array<FloatArray> {
            val out = Array(track.channels) { FloatArray(count) }
            val first = maxOf(0, start)
            val last = minOf(frames, start + count)
            if (first >= last) return out
            val size = (last - first) * track.channels * 4
            if (bytes.size < size) bytes = ByteArray(size)
            input.seek(first.toLong() * track.channels * 4)
            input.readFully(bytes, 0, size)
            val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            for (i in first - start until last - start) {
                for (ch in out.indices) out[ch][i] = data.get()
            }
            return out
        }

        override fun close() = input.close()
    }

    class Writer(private val track: CoverPcm) : Closeable {
        private val output = track.file.outputStream().buffered()
        private var bytes = ByteArray(0)

        fun write(samples: Array<FloatArray>, start: Int = 0, count: Int = samples[0].size - start) {
            val size = count * track.channels * 4
            if (bytes.size < size) bytes = ByteArray(size)
            val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            for (i in start until start + count) {
                for (ch in 0 until track.channels) data.put(samples[ch][i])
            }
            output.write(bytes, 0, size)
        }

        override fun close() = output.close()
    }
}

/** Windowed sinc with a phase table, shared across every block so resampling cannot move track boundaries. */
class CoverResampler(private val sourceRate: Int, private val targetRate: Int) {
    private val radius = 16 * maxOf(1, (sourceRate + targetRate - 1) / targetRate)
    private val phases = 512
    private val cutoff = minOf(1.0, targetRate.toDouble() / sourceRate) * 0.96
    private val weights = if (sourceRate == targetRate) emptyArray() else Array(phases) { phase ->
        val row = FloatArray(radius * 2) { i ->
            val x = i - radius + 1 - phase.toDouble() / phases
            val angle = Math.PI * cutoff * x
            val sinc = if (angle == 0.0) 1.0 else sin(angle) / angle
            val window = 0.5 + 0.5 * cos(Math.PI * x / radius)
            (sinc * window * cutoff).toFloat()
        }
        val sum = row.sum()
        for (i in row.indices) row[i] /= sum
        row
    }

    fun frames(inputFrames: Int) = ((inputFrames.toLong() * targetRate + sourceRate / 2) / sourceRate).toInt()

    /** Read output [start, start+count) from any source that supports zero-padded range reads. */
    fun read(start: Int, count: Int, source: (Int, Int) -> Array<FloatArray>): Array<FloatArray> {
        if (sourceRate == targetRate || count == 0) return source(start, count)
        val first = Math.floorDiv(start.toLong() * sourceRate, targetRate.toLong()) - radius + 1
        val last = Math.floorDiv((start + count - 1L) * sourceRate, targetRate.toLong()) + radius
        val samples = source(first.toInt(), (last - first + 1).toInt())
        val out = Array(samples.size) { FloatArray(count) }
        var fixed = start.toLong() * sourceRate - first * targetRate
        for (i in 0 until count) {
            val offset = (fixed / targetRate).toInt() - radius + 1
            val row = weights[((fixed % targetRate) * phases / targetRate).toInt()]
            for (ch in samples.indices) {
                var value = 0f
                for (j in row.indices) value += samples[ch][offset + j] * row[j]
                out[ch][i] = value
            }
            fixed += sourceRate
        }
        return out
    }
}

object CoverMix {
    const val RATE = 44100
    const val BLOCK = 8192

    /** Keep stereo and relative levels. Apply a single shared attenuation only if samples would clip. */
    fun writeWav(file: File, frames: Int, channels: Int, check: () -> Unit,
                 read: (Int, Int) -> Array<FloatArray>) {
        var peak = 0.98f
        for (start in 0 until frames step BLOCK) {
            check()
            val x = read(start, minOf(BLOCK, frames - start))
            for (channel in x) for (value in channel) if (value.isFinite()) peak = maxOf(peak, abs(value))
        }
        val gain = 0.98f / peak
        val dataSize = frames * channels * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + dataSize); put("WAVEfmt ".toByteArray())
            putInt(16); putShort(1); putShort(channels.toShort()); putInt(RATE); putInt(RATE * channels * 2)
            putShort((channels * 2).toShort()); putShort(16); put("data".toByteArray()); putInt(dataSize)
        }
        file.outputStream().buffered().use { out ->
            out.write(header.array())
            val pcm = ByteBuffer.allocate(BLOCK * channels * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (start in 0 until frames step BLOCK) {
                check()
                val count = minOf(BLOCK, frames - start)
                val x = read(start, count)
                pcm.clear()
                for (i in 0 until count) for (ch in 0 until channels) {
                    val value = x[ch][i].takeIf(Float::isFinite) ?: 0f
                    pcm.putShort((value * gain * 32767).roundToInt().toShort())
                }
                out.write(pcm.array(), 0, pcm.position())
            }
        }
    }

    fun mix(vocal: FloatArray, backing: Array<FloatArray>?, vocalDb: Float, backingDb: Float,
            vocalPan: Float = 0f): Array<FloatArray> {
        val voiceGain = 10.0.pow(vocalDb / 20.0).toFloat()
        val backingGain = 10.0.pow(backingDb / 20.0).toFloat()
        val pan = vocalPan.coerceIn(-1f, 1f)
        return Array(2) { ch ->
            val leadGain = voiceGain * (if (ch == 0) 1f - maxOf(0f, pan) else 1f + minOf(0f, pan))
            val music = backing?.get(ch)
            FloatArray(vocal.size) { i -> vocal[i] * leadGain + (music?.get(i) ?: 0f) * backingGain }
        }
    }
}
