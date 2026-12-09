package micmask.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 带限（Kaiser 窗 sinc）重采样器。
 *
 * PC 端基准用的是 ffmpeg swr（也是 windowed-sinc 一族），这里用等效质量的实现，
 * 保证 44.1k→16k 下变频后 HuBERT/音高特征不退化。
 */
class Resampler(val srcRate: Int, val dstRate: Int, tapsPerZero: Int = 16) {

    init { require(srcRate > 0 && dstRate > 0 && tapsPerZero > 0) }

    private val cutoff = min(1.0, dstRate.toDouble() / srcRate)
    private val kernelHalf = tapsPerZero / cutoff
    private val beta = 8.0
    private val windowScale = besselI0(beta)
    private val rateGcd = gcd(srcRate, dstRate)
    private val phaseCount = dstRate / rateGcd
    private val sourceStep = srcRate / rateGcd

    private class Kernel(val start: Int, val weights: DoubleArray, val sum: Double)

    private val phases by lazy {
        // Common ratios repeat after at most a few hundred output samples (e.g. 160 at 44.1k → 16k).
        if (phaseCount <= 512 && kernelHalf <= 256.0) Array(phaseCount, ::kernel) else null
    }

    private fun kernel(phase: Int): Kernel {
        val fraction = phase.toDouble() / phaseCount
        val start = kotlin.math.ceil(fraction - kernelHalf).toInt()
        val end = kotlin.math.floor(fraction + kernelHalf).toInt()
        var sum = 0.0
        val weights = DoubleArray(end - start + 1) { k ->
            val distance = fraction - (start + k)
            val w = coefficient(distance)
            sum += w
            w
        }
        return Kernel(start, weights, sum)
    }

    private fun coefficient(distance: Double): Double =
        cutoff * sinc(cutoff * distance) * kaiserWindow(distance / kernelHalf)

    private fun filterAt(x: FloatArray, center: Int, fraction: Double): Float {
        val first = kotlin.math.ceil(fraction - kernelHalf).toInt()
        val last = kotlin.math.floor(fraction + kernelHalf).toInt()
        var sum = 0.0
        var acc = 0.0
        for (offset in first..last) {
            val w = coefficient(fraction - offset)
            val i = center + offset
            if (i in x.indices) acc += x[i] * w
            sum += w
        }
        return (if (sum != 0.0) acc / sum else acc).toFloat()
    }

    fun resample(x: FloatArray): FloatArray {
        val outLen = (x.size.toLong() * dstRate / srcRate).toInt()
        val out = FloatArray(max(outLen, 1))
        val table = phases
        for (i in 0 until outLen) {
            val position = i.toLong() * sourceStep
            val phase = (position % phaseCount).toInt()
            val center = (position / phaseCount).toInt()
            if (table == null) {
                out[i] = filterAt(x, center, phase.toDouble() / phaseCount)
                continue
            }
            val filter = table[phase]
            val first = center + filter.start
            var acc = 0.0
            for (k in maxOf(0, -first) until minOf(filter.weights.size, x.size - first)) {
                acc += x[first + k] * filter.weights[k]
            }
            out[i] = (if (filter.sum != 0.0) acc / filter.sum else acc).toFloat()
        }
        return out
    }

    private fun sinc(v: Double): Double {
        if (abs(v) < 1e-9) return 1.0
        val p = PI * v
        return sin(p) / p
    }

    private fun kaiserWindow(t: Double): Double {
        val x = 1.0 - t * t
        if (x <= 0.0) return 0.0
        return besselI0(beta * sqrt(x)) / windowScale
    }

    companion object {
        private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)

        private fun besselI0(x: Double): Double {
            var sum = 1.0
            var term = 1.0
            var k = 1
            while (k < 64) {
                term *= (x / (2.0 * k)) * (x / (2.0 * k))
                sum += term
                if (term < 1e-16 * sum) break
                k++
            }
            return sum
        }

        /** 便捷函数：任意源采样率 -> 目标采样率 */
        fun convert(x: FloatArray, srcRate: Int, dstRate: Int): FloatArray =
            if (srcRate == dstRate) x else Resampler(srcRate, dstRate).resample(x)
    }
}

/**
 * 线性插值到指定长度。对应 torch 的 F.interpolate(mode="linear")，
 * 这里用于把 f0 从 100Hz 网格对齐到特征帧网格（本管线中 f0 与特征帧率一致，
 * 主要用于兜底对齐）。
 */
object LinearInterp {
    fun toLength(x: FloatArray, n: Int): FloatArray {
        if (x.isEmpty() || n <= 0) return FloatArray(0)
        if (x.size == n) return x.copyOf()
        val out = FloatArray(n)
        val scale = (x.size - 1).toDouble() / max(1, n - 1).toDouble()
        for (i in 0 until n) {
            val p = i * scale
            val i0 = p.toInt()
            val i1 = min(i0 + 1, x.size - 1)
            val f = p - i0
            out[i] = (x[i0] * (1 - f) + x[i1] * f).toFloat()
        }
        return out
    }

    @Suppress("unused")
    private fun unusedRound(v: Double): Long = v.roundToLong()
}
