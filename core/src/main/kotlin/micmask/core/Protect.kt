package micmask.core

/**
 * 无声段保护（RVC 的 protect），实时变声用；与 [RvcPipeline] 第 6 步同一口径：
 * 清音使用 protect，紧邻清音的浊音帧使用中间权重；其余浊音帧保留检索特征。
 * 只在检索开启（index_rate > 0）且 protect < 0.5 时有意义：清音 / 辅音 / 气声帧少用检索特征，
 * 减少咬字被检索「抹糊」、呼吸声被唱成音高。protect = 0.5 等于关闭（RVC 原版约定）。
 */
object Protect {
    internal fun weight(f0: FloatArray, i: Int, frames: Int, protect: Float): Float = when {
        f0[i] <= 0f -> protect
        (i > 0 && f0[i - 1] <= 0f) || (i + 1 < frames && f0[i + 1] <= 0f) -> (1f + protect) * 0.5f
        else -> 1f
    }

    /**
     * 原地改 [phone]（[t] 帧 × [ed] 维，第 i 帧取 [feats0] 第 fOff+i 帧，与 phone 的取法相同）。
     * [f0] 与 phone 逐帧对应（RMVPE 和 FCPE 先分别对齐到 HuBERT 帧）。返回被保护（混合）的帧数。
     */
    fun apply(phone: FloatArray, ed: Int, t: Int, feats0: Array<FloatArray>, fOff: Int, f0: FloatArray, protect: Float): Int {
        if (feats0.isEmpty()) return 0
        val base = protect.coerceIn(0f, 0.5f)
        var n = 0
        for (i in 0 until t) {
            val w = weight(f0, i, t, base)
            if (w == 1f) continue
            val b = feats0[minOf(fOff + i, feats0.size - 1)]
            val o = i * ed
            val m = minOf(ed, b.size)
            for (j in 0 until m) phone[o + j] = phone[o + j] * w + b[j] * (1f - w)
            n++
        }
        return n
    }

    /**
     * 同 [apply]，但原特征 [raw] 与 [phone] 同为 [t] 帧 × [ed] 维的平铺数组（PR #3 起实时 HuBERT 直接输出对齐后的平铺特征）。
     * 返回被保护（混合）的帧数。
     */
    fun applyFlat(phone: FloatArray, raw: FloatArray, ed: Int, t: Int, f0: FloatArray, protect: Float): Int {
        val base = protect.coerceIn(0f, 0.5f)
        val frames = minOf(t, f0.size)
        var n = 0
        for (i in 0 until frames) {
            val w = weight(f0, i, frames, base)
            if (w == 1f) continue
            val o = i * ed
            if (o + ed > phone.size || o + ed > raw.size) break
            for (j in 0 until ed) phone[o + j] = phone[o + j] * w + raw[o + j] * (1f - w)
            n++
        }
        return n
    }
}
