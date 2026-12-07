package micmask.core

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 定点长度的 radix-2 复数 FFT（迭代 Cooley-Tukey）。
 * 预计算旋转因子表，误差不随级数累积。
 */
object Fft {

    private val tables = ConcurrentHashMap<Int, DoubleArray>()

    /** 返回长度 n 的旋转因子表：前 n/2 个为 cos(-2πk/n)，后 n/2 个为 sin(-2πk/n) */
    private fun table(n: Int): DoubleArray = tables.getOrPut(n) {
        val half = n / 2
        val t = DoubleArray(n)
        for (k in 0 until half) {
            val ang = -2.0 * PI * k / n
            t[k] = cos(ang)
            t[half + k] = sin(ang)
        }
        t
    }

    /** 原地 FFT。re/im 长度必须相同且为 2 的幂。 */
    fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        require(n == im.size && n > 0 && (n and (n - 1)) == 0) { "FFT 长度必须是 2 的幂" }
        if (n == 1) return
        val tw = table(n)
        val half = n / 2

        // 位反转置换
        var j = 0
        for (i in 1 until n) {
            var bit = half
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                var tmp = re[i]; re[i] = re[j]; re[j] = tmp
                tmp = im[i]; im[i] = im[j]; im[j] = tmp
            }
        }

        var len = 2
        while (len <= n) {
            val step = n / len
            val h = len / 2
            var i = 0
            while (i < n) {
                var k = 0
                while (k < h) {
                    val twIdx = k * step
                    val wr = tw[twIdx]
                    val wi = tw[half + twIdx]
                    val a = i + k
                    val b = a + h
                    val xr = re[b] * wr - im[b] * wi
                    val xi = re[b] * wi + im[b] * wr
                    val ur = re[a]
                    val ui = im[a]
                    re[a] = ur + xr; im[a] = ui + xi
                    re[b] = ur - xr; im[b] = ui - xi
                    k++
                }
                i += len
            }
            len = len shl 1
        }
    }

    /**
     * 实信号单边幅度谱。返回 n/2+1 个 bin。
     * 与 torch.stft(..., return_complex=True) 后取 sqrt(re^2+im^2) 等价。
     */
    fun rfftMagnitude(frame: DoubleArray): DoubleArray {
        if (frame.size == 1) return doubleArrayOf(sqrt(frame[0] * frame[0]))
        return RealSpectrum(frame.size).magnitudes { frame[it] }
    }

    /** Pack the even and odd samples into one half-length complex FFT. Reuse scratch between frames. */
    internal class RealSpectrum(size: Int) {
        init { require(size >= 2 && (size and (size - 1)) == 0) { "FFT 长度必须是 2 的幂" } }

        private val half = size / 2
        private val re = DoubleArray(half)
        private val im = DoubleArray(half)
        private val out = DoubleArray(half + 1)
        private val tw = table(size)

        /** The returned array is reused by the next frame. [powerOffset] is added before the square root. */
        inline fun magnitudes(powerOffset: Double = 0.0, sample: (Int) -> Double): DoubleArray {
            val real = re
            val imag = im
            for (i in real.indices) {
                real[i] = sample(2 * i)
                imag[i] = sample(2 * i + 1)
            }
            return transform(powerOffset)
        }

        private fun transform(powerOffset: Double): DoubleArray {
            fft(re, im)
            out[0] = magnitude(re[0] + im[0], 0.0, powerOffset)
            out[half] = magnitude(re[0] - im[0], 0.0, powerOffset)
            // Z[k] = E[k] + i*O[k]. Conjugate symmetry recovers both E and O from Z[k] and Z[half - k].
            // The two positive bins k and half - k then share one twiddle multiplication.
            for (k in 1 until half / 2) {
                val mirror = half - k
                val evenRe = (re[k] + re[mirror]) * 0.5
                val evenIm = (im[k] - im[mirror]) * 0.5
                val oddRe = (im[k] + im[mirror]) * 0.5
                val oddIm = (re[mirror] - re[k]) * 0.5
                val wr = tw[k]
                val wi = tw[half + k]
                val rotRe = wr * oddRe - wi * oddIm
                val rotIm = wr * oddIm + wi * oddRe
                out[k] = magnitude(evenRe + rotRe, evenIm + rotIm, powerOffset)
                out[mirror] = magnitude(evenRe - rotRe, evenIm - rotIm, powerOffset)
            }
            // At k=N/4, the odd part is multiplied by -i, which preserves the packed magnitude.
            if (half > 1) out[half / 2] = magnitude(re[half / 2], im[half / 2], powerOffset)
            return out
        }

        private fun magnitude(real: Double, imag: Double, powerOffset: Double): Double =
            sqrt(real * real + imag * imag + powerOffset)
    }
}