package micmask.core

import java.nio.FloatBuffer
import java.util.Arrays
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** 44.1 kHz stereo MDX-Net, with the FFT and tensor dimensions specified by the model. */
class CoverMdx(private val fftSize: Int, private val bins: Int, private val times: Int) {
    private companion object {
        const val HOP = 1024
        const val OVERLAP = HOP * 12
    }

    val shape get() = longArrayOf(1, 4, bins.toLong(), times.toLong())
    private val plane = bins * times
    val spectrumSize get() = 4 * plane
    private val trim = fftSize / 2
    private val window = HOP * (times - 1)
    private val valid = window - fftSize
    private val step = valid - OVERLAP

    private val hann = DoubleArray(fftSize) { 0.5 - 0.5 * cos(2 * PI * it / fftSize) }
    private val weights = DoubleArray(window + fftSize).also { sum ->
        for (frame in 0 until times) for (i in hann.indices) sum[frame * HOP + i] += hann[i] * hann[i]
    }
    private val real = DoubleArray(fftSize)
    private val imag = DoubleArray(fftSize)
    private val accumulator = DoubleArray(window + fftSize)
    private val fft = MdxFft(fftSize)

    /** Write the predicted stem and its stereo complement on the input timeline. */
    fun separate(frames: Int, read: (Int, Int) -> Array<FloatArray>, spectrum: FloatBuffer,
                 predict: () -> FloatBuffer, peak: Float, compensate: Float, suppressLowBins: Boolean,
                 progress: (Float) -> Unit, write: (Array<FloatArray>, Array<FloatArray>) -> Unit) {
        var start = 0
        var tail: Array<FloatArray>? = null
        progress(0f)
        while (start < frames) {
            val source = read(start - trim, window)
            forward(source, spectrum, 1f / peak, suppressLowBins)
            val predicted = inverse(predict())
            val remaining = frames - start
            val count = if (remaining <= valid) remaining else step
            val primary = Array(2) { FloatArray(count) }
            val residual = Array(2) { FloatArray(count) }
            for (i in 0 until count) {
                val previous = tail
                val weight = if (previous != null && i < OVERLAP) i.toFloat() / OVERLAP else 1f
                for (ch in 0..1) {
                    val value = if (previous != null && i < OVERLAP) {
                        previous[ch][i] * (1f - weight) + predicted[ch][i] * weight
                    } else predicted[ch][i]
                    primary[ch][i] = value * peak * compensate
                    residual[ch][i] = source[ch][trim + i] - primary[ch][i]
                }
            }
            write(primary, residual)
            tail = if (count < remaining) Array(2) { predicted[it].copyOfRange(step, valid) } else null
            start += count
            progress(start.toFloat() / frames)
        }
    }

    private fun forward(source: Array<FloatArray>, out: FloatBuffer, gain: Float, suppressLowBins: Boolean) {
        for (ch in 0..1) for (frame in 0 until times) {
            val start = frame * HOP - trim
            for (i in hann.indices) {
                val index = start + i
                val reflected = when {
                    index < 0 -> -index
                    index >= window -> 2 * (window - 1) - index
                    else -> index
                }
                real[i] = source[ch][reflected] * hann[i] * gain
                imag[i] = 0.0
            }
            fft.forward(real, imag)
            for (bin in 0 until bins) {
                val offset = (ch * 2 * bins + bin) * times + frame
                val suppress = suppressLowBins && bin < 3
                out.put(offset, if (suppress) 0f else real[bin].toFloat())
                out.put(offset + plane, if (suppress) 0f else imag[bin].toFloat())
            }
        }
    }

    private fun inverse(input: FloatBuffer): Array<FloatArray> = Array(2) { ch ->
        accumulator.fill(0.0)
        for (frame in 0 until times) {
            // Negate imaginary bins for an inverse FFT using the forward transform.
            real[0] = input.get(ch * 2 * plane + frame).toDouble()
            imag[0] = 0.0
            Arrays.fill(real, bins, fftSize - bins + 1, 0.0)
            Arrays.fill(imag, bins, fftSize - bins + 1, 0.0)
            for (bin in 1 until bins) {
                val offset = (ch * 2 * bins + bin) * times + frame
                real[bin] = input.get(offset).toDouble()
                imag[bin] = -input.get(offset + plane).toDouble()
                real[fftSize - bin] = real[bin]
                imag[fftSize - bin] = -imag[bin]
            }
            fft.forward(real, imag)
            for (i in hann.indices) accumulator[frame * HOP + i] += real[i] * hann[i] / fftSize
        }
        FloatArray(valid) { i ->
            val p = i + fftSize
            (accumulator[p] / weights[p]).toFloat().also { check(it.isFinite()) { "Invalid MDX output" } }
        }
    }

    /** Factor 6144 or 5120 into radix-2 FFTs, then combine their complex bins. */
    private class MdxFft(private val size: Int) {
        private val part = Integer.lowestOneBit(size)
        private val lanes = size / part
        private val re = Array(lanes) { DoubleArray(part) }
        private val im = Array(lanes) { DoubleArray(part) }
        private val c = Array(lanes) { lane -> DoubleArray(size) { cos(-2 * PI * lane * it / size) } }
        private val s = Array(lanes) { lane -> DoubleArray(size) { sin(-2 * PI * lane * it / size) } }

        fun forward(real: DoubleArray, imag: DoubleArray) {
            for (lane in 0 until lanes) {
                for (i in 0 until part) {
                    re[lane][i] = real[i * lanes + lane]
                    im[lane][i] = imag[i * lanes + lane]
                }
                Fft.fft(re[lane], im[lane])
            }
            for (k in 0 until size) {
                val bin = k % part
                var sumReal = re[0][bin]
                var sumImag = im[0][bin]
                for (lane in 1 until lanes) {
                    val r = re[lane][bin]
                    val i = im[lane][bin]
                    sumReal += r * c[lane][k] - i * s[lane][k]
                    sumImag += r * s[lane][k] + i * c[lane][k]
                }
                real[k] = sumReal
                imag[k] = sumImag
            }
        }
    }
}
