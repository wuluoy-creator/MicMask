package micmask.core

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

/** Match the centered pitch grid to the 10 ms slots of the duplicated HuBERT rows. */
fun alignF0ToHubert(f0: FloatArray, frames: Int, firstF0Center: Int = 0): FloatArray {
    // The first valid HuBERT row spans 400 samples (stride 320). Its two slots have
    // centers at 120 and 280 samples. RMVPE starts at 0, FCPE at 80 (all at 16 kHz).
    val firstHubertCenter = 400 / 2 - Mel.HOP / 2
    val offset = ((firstHubertCenter - firstF0Center + Mel.HOP / 2) / Mel.HOP).coerceIn(0, f0.size)
    return f0.copyOfRange(offset, offset + minOf(frames, f0.size - offset))
}

/**
 * RMVPE 后处理，逐行对齐 infer/lib/rmvpe.py 的 RMVPE.decode / to_local_average_cents，
 * 以及 infer/modules/vc/pipeline.py 里的 f0 -> (pitch, pitchf) 变换。
 */
object Rmvpe {
    private const val N_CLASS = 360
    private const val CENTS_BASE = 1997.3794084376191
    private const val PAD = 4

    private val cents = DoubleArray(N_CLASS) { 20.0 * it + CENTS_BASE }

    val PITCH_CURVE_HZ = listOf(80f, 120f, 180f, 270f, 400f, 800f)
    private val curveLogHz = PITCH_CURVE_HZ.map { ln(it.toDouble()) }.toDoubleArray()
    private val logSemitone = ln(2.0) / 12.0
    private val maxLogCorrection = 2.0 * logSemitone
    private val pitchMelLo = 1127.0 * ln(1.0 + 50.0 / 700.0)
    private val pitchMelHi = 1127.0 * ln(1.0 + 1100.0 / 700.0)

    /**
     * @param hidden (T, 360) 模型输出的 salience
     * @return f0 (T,) 单位 Hz，未发声帧为 0
     */
    fun decode(hidden: Array<FloatArray>, thred: Double = 0.03): FloatArray =
        FloatArray(hidden.size) { decodeFrame(hidden[it], 0, thred) }

    /** ORT already supplies contiguous salience rows, including trailing padded frames. */
    fun decode(flat: FloatArray, frames: Int, stride: Int, thred: Double = 0.03): FloatArray {
        require(frames >= 0 && stride >= N_CLASS && frames.toLong() * stride <= flat.size)
        return FloatArray(frames) { decodeFrame(flat, it * stride, thred) }
    }

    private fun decodeFrame(row: FloatArray, offset: Int, thred: Double): Float {
        var best = 0
        var peak = row[offset]
        for (i in 1 until N_CLASS) {
            val v = row[offset + i]
            if (v > peak) { peak = v; best = i }
        }
        if (peak <= thred) return 0f
        var weighted = 0.0
        var weight = 0.0
        for (i in maxOf(0, best - PAD)..minOf(N_CLASS - 1, best + PAD)) {
            val v = row[offset + i].toDouble()
            weighted += v * cents[i]
            weight += v
        }
        if (weight == 0.0) return 0f
        val hz = 10.0 * 2.0.pow((weighted / weight) / 1200.0)
        return if (hz == 10.0) 0f else hz.toFloat()
    }

    /** Repair short octave errors and single-frame gaps between consistent voiced anchors. */
    fun correctSingingOctaves(f0: FloatArray): FloatArray = f0.copyOf().also { corrected ->
        for (i in 1 until f0.lastIndex) {
            val before = f0[i - 1]
            val after = f0[i + 1]
            if (before <= 0f || after <= 0f) continue
            if (f0[i] == 0f && maxOf(before, after) <= minOf(before, after) * 1.05f) {
                corrected[i] = (before + after) * 0.5f
                continue
            }
            if (maxOf(before, after) > minOf(before, after) * 1.10f) continue
            val ratio = f0[i] / ((before + after) * 0.5f)
            corrected[i] = when (ratio) {
                in 1.85f..2.15f -> f0[i] * 0.5f
                in 0.465f..0.54f -> f0[i] * 2f
                else -> f0[i]
            }
        }
        for (length in 2..3) {
            for (start in 1 until f0.size - length) {
                val before = f0[start - 1]
                val after = f0[start + length]
                if (before <= 0f || after <= 0f || maxOf(before, after) > minOf(before, after) * 1.10f) continue
                val anchor = (before + after) * 0.5f
                val frames = start until start + length
                val scale = when {
                    frames.all { f0[it] / anchor in 1.85f..2.15f } -> 0.5f
                    frames.all { f0[it] / anchor in 0.465f..0.54f } -> 2f
                    else -> continue
                }
                for (i in frames) corrected[i] = f0[i] * scale
            }
        }
    }

    /**
     * f0(Hz) -> pitch(整数 mel 级) / pitchf(float f0)。
     * 对齐 infer/modules/vc/pipeline.py：
     *   lo, hi = 1127*ln(1+50/700), 1127*ln(1+1100/700)
     *   m = 1127*ln(1+f0/700); m[m>0] = (m[m>0]-lo)*254/(hi-lo)+1
     *   m[m<=1] = 1; m[m>255] = 255; pitch = rint(m)   // rint 是四舍六入五取偶
     *
     * @param pitchShift 固定偏移，单位为半音。
     */
    fun f0ToPitch(f0: FloatArray, pitchShift: Float = 0f): Pair<LongArray, FloatArray> {
        val scale = 2.0.pow(pitchShift / 12.0).toFloat()
        val pitch = LongArray(f0.size)
        val pitchf = FloatArray(f0.size)
        for (i in f0.indices) {
            val hz = f0[i] * scale
            pitchf[i] = hz
            pitch[i] = coarsePitch(hz)
        }
        return pitch to pitchf
    }

    /** 实时变调合并半音基准、近期 F0 自动修正（±2 半音）和 [PITCH_CURVE_HZ] 各节点的微调。 */
    fun speechF0ToPitch(
        f0: FloatArray,
        pitchShift: Float,
        pitchCurve: List<Float>,
    ): Pair<LongArray, FloatArray> {
        val curve = pitchCurve.takeIf { it.size == curveLogHz.size && it.any { value -> abs(value) >= 0.01f } }
        val baseLogShift = pitchShift * logSemitone
        val pitch = LongArray(f0.size)
        val pitchf = FloatArray(f0.size)

        // 在已有的 F0 窗口内取最近 400ms。共享同一段历史的重叠帧使用同一个局部参考。
        val window = 40
        val logHistory = DoubleArray(window) { Double.NaN }
        var logSum = 0.0
        var voicedCount = 0
        var weightedLogSum = 0.0
        var weightedVoicedCount = 0

        for (i in f0.indices) {
            val hz = repairSpeechOctave(f0, i)
            val voiced = if (hz > 0f) 1 else 0
            val logHz = if (voiced == 1) ln(hz.toDouble()) else 0.0
            val slot = i % window
            val expiredLogHz = logHistory[slot]
            logHistory[slot] = if (voiced == 1) logHz else Double.NaN

            // 三角加权的对数频率平均。旧帧每步减一份权重，清音跳过统计。
            weightedLogSum += window * logHz - logSum
            weightedVoicedCount += window * voiced - voicedCount
            logSum += logHz
            voicedCount += voiced
            if (!expiredLogHz.isNaN()) {
                logSum -= expiredLogHz
                voicedCount--
            }
            if (voiced == 0) {
                pitch[i] = 1L
                continue
            }

            // 曲线和自动修正共用修复后的 F0，只对合成的偏移做一次指数换算。
            val referenceLogHz = weightedLogSum / weightedVoicedCount
            val correction = ((referenceLogHz - logHz) * 0.25).coerceIn(-maxLogCorrection, maxLogCorrection)
            val curveShift = if (curve == null) 0.0 else curveShiftAt(logHz, curve)
            val shiftedHz = hz * exp(baseLogShift + correction + curveShift * logSemitone).toFloat()
            pitchf[i] = shiftedHz
            pitch[i] = coarsePitch(shiftedHz)
        }
        return pitch to pitchf
    }

    private fun curveShiftAt(logHz: Double, curve: List<Float>): Double {
        if (logHz <= curveLogHz.first()) return curve.first().toDouble()
        for (i in 1..curveLogHz.lastIndex) {
            val right = curveLogHz[i]
            if (logHz <= right) {
                val left = curveLogHz[i - 1]
                val fraction = (logHz - left) / (right - left)
                return curve[i - 1] + (curve[i] - curve[i - 1]) * fraction
            }
        }
        return curve.last().toDouble()
    }

    private fun coarsePitch(hz: Float): Long {
        // 沿用 RVC / numpy 的 float32 计算和就近取偶舍入。
        val a = 1f + hz / 700f
        var m = 1127f * ln(a.toDouble()).toFloat()
        if (m > 0f) m = ((m.toDouble() - pitchMelLo) * 254.0 / (pitchMelHi - pitchMelLo) + 1.0).toFloat()
        return Math.rint(m.coerceIn(1f, 255f).toDouble()).toLong()
    }

    private fun repairSpeechOctave(f0: FloatArray, i: Int): Float {
        val hz = f0[i]
        if (!hz.isFinite() || hz <= 0f) return 0f

        // 仅纠正夹在稳定浊音之间的单帧八度误判，保留清音、音节边缘和连续的真实音高变化。
        if (i > 0 && i < f0.lastIndex) {
            val prev = f0[i - 1]
            val next = f0[i + 1]
            if (prev > 0f && next > 0f && maxOf(prev, next) <= minOf(prev, next) * 1.12f) {
                val ratio = hz / ((prev + next) * 0.5f)
                return when (ratio) {
                    in 1.8f..2.2f -> hz * 0.5f
                    in 0.45f..0.55f -> hz * 2f
                    else -> hz
                }
            }
        }
        return hz
    }

    /**
     * RMVPE 输入：帧数补到 32 的倍数，镜像填充（对齐 voice-changer / Applio 的 F.pad(mode="reflect")）。
     * 原来补 0：log-mel 里 0 相当于很响的平坦谱，实时窗口尾部（正好是要用的帧）有声/无声误判约 20%，镜像后约 10%（jfk 实测）。
     * 返回按 [mel][帧] 展平的数组和补齐后的帧数。
     */
    fun padMel(mel: Array<FloatArray>): Pair<FloatArray, Int> {
        val nMels = mel.size
        val frames = mel[0].size
        val total = 32 * ((frames - 1) / 32 + 1)
        val flat = FloatArray(nMels * total)
        for (m in 0 until nMels) {
            val row = mel[m]; val o = m * total
            System.arraycopy(row, 0, flat, o, frames)
            for (j in frames until total) {
                var k = 2 * (frames - 1) - j
                if (k < 0) k = 0                           // 帧数太少（< 补的数）时退化为边缘复制
                flat[o + j] = row[k]
            }
        }
        return flat to total
    }

    /** 最近邻上采样 ×2（等价 F.interpolate(scale_factor=2)，默认 mode='nearest'） */
    fun nearestUp2(x: Array<FloatArray>): Array<FloatArray> {
        val t = x.size
        if (t == 0) return x
        val d = x[0].size
        val out = Array(t * 2) { FloatArray(d) }
        for (i in 0 until t) {
            System.arraycopy(x[i], 0, out[2 * i], 0, d)
            System.arraycopy(x[i], 0, out[2 * i + 1], 0, d)
        }
        return out
    }

    @Suppress("unused")
    private fun unusedAbs(v: Double) = abs(v).let { exp(it) - 1.0 }
}