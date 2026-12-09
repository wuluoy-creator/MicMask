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
    enum class SpeechPitch(
        val id: Int,
        internal val lowHz: Float,
        internal val highHz: Float,
        internal val lowKneeHz: Float,
        internal val highKneeHz: Float,
    ) {
        FEMALE(1, 180f, 250f, 50f, 90f),
        MALE(2, 90f, 150f, 25f, 55f),
    }

    private const val N_CLASS = 360
    private const val CENTS_BASE = 1997.3794084376191
    private const val PAD = 4

    private val cents = DoubleArray(N_CLASS) { 20.0 * it + CENTS_BASE }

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
     * @param pitchShift 半音数（f0_up_key），在转换前作用
     * @param speechPitch 口语预设，稳定基频并压缩变调后的两端音高。null 时按固定半音变调。
     */
    fun f0ToPitch(
        f0: FloatArray,
        pitchShift: Float = 0f,
        speechPitch: SpeechPitch? = null,
        framePitchShift: FloatArray? = null,
    ): Pair<LongArray, FloatArray> {
        require(framePitchShift == null || framePitchShift.size == f0.size) { "逐帧音高偏移长度与 f0 不一致" }
        // 逐位对齐 numpy 的 float32 计算（RVC / voice-changer 的 f0 是 float32 数组）：
        // f*2^(k/12)、1+f/700、log、1127*… 都是 float32；减 lo 那步 numpy 升到 float64 再存回 float32。
        // jfk 1000 万帧随机测试与 numpy 2.5 结果不一致 1 帧（原 double 版约 7.5e-6）
        val n = f0.size
        val pitch = LongArray(n)
        val pitchf = FloatArray(n)
        val lo = 1127.0 * ln(1.0 + 50.0 / 700.0)
        val hi = 1127.0 * ln(1.0 + 1100.0 / 700.0)
        val scale = 2.0.pow(pitchShift / 12.0).toFloat()

        for (i in 0 until n) {
            val extra = framePitchShift?.get(i)?.let { if (it.isFinite()) it.coerceIn(-6f, 6f) else 0f } ?: 0f
            val frameScale = if (extra == 0f) scale else scale * 2.0.pow(extra / 12.0).toFloat()
            val f = if (speechPitch == null) f0[i] * frameScale else adaptSpeechPitch(f0, i, frameScale, speechPitch)
            pitchf[i] = f
            val a = 1f + f / 700f
            var m = 1127f * ln(a.toDouble()).toFloat()
            if (m > 0f) m = ((m.toDouble() - lo) * 254.0 / (hi - lo) + 1.0).toFloat()
            if (m <= 1f) m = 1f
            if (m > 255f) m = 255f
            pitch[i] = Math.rint(m.toDouble()).toLong()
        }
        return pitch to pitchf
    }

    private fun adaptSpeechPitch(f0: FloatArray, i: Int, scale: Float, profile: SpeechPitch): Float {
        var hz = f0[i]
        if (hz <= 0f) return 0f

        // 仅纠正夹在稳定浊音之间的单帧八度误判，保留清音、音节边缘和连续的真实音高变化。
        if (i > 0 && i < f0.lastIndex) {
            val prev = f0[i - 1]
            val next = f0[i + 1]
            if (prev > 0f && next > 0f && maxOf(prev, next) <= minOf(prev, next) * 1.12f) {
                val ratio = hz / ((prev + next) * 0.5f)
                hz = when (ratio) {
                    in 1.8f..2.2f -> hz * 0.5f
                    in 0.45f..0.55f -> hz * 2f
                    else -> hz
                }
            }
        }

        // 目标区间内保留固定半音的结果。两端从斜率 1 平滑压缩，保持语调起伏。
        val shifted = hz * scale
        val adapted = when {
            shifted < profile.lowHz -> {
                val d = profile.lowHz - shifted
                profile.lowHz - d / (1f + d / profile.lowKneeHz)
            }
            shifted > profile.highHz -> {
                val d = shifted - profile.highHz
                profile.highHz + d / (1f + d / profile.highKneeHz)
            }
            else -> shifted
        }
        // 极低的人声（如气泡音）可能已低于压缩后的音高，降调预设以原音高为上限。
        return if (profile == SpeechPitch.MALE) minOf(hz, adapted) else adapted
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