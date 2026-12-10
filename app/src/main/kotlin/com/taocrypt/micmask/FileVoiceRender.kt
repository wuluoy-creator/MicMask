package com.taocrypt.micmask

import com.taocrypt.micmask.inject.OutputGain
import micmask.core.PostFx
import micmask.core.PostFxSettings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

private const val INPUT_RATE = 16000
private const val CONTEXT = INPUT_RATE / 2
private const val FADE = INPUT_RATE / 25

/** Stitch overlapping predictions on the source timeline at the model's native sample rate. */
internal fun renderFileVoice(
    audio: FloatArray,
    sampleRate: Int,
    convert: (segment: FloatArray, index: Int, total: Int) -> FloatArray,
): FloatArray {
    require(audio.isNotEmpty())
    fun outputSample(inputSample: Int) = ((inputSample.toLong() * sampleRate + INPUT_RATE / 2) / INPUT_RATE).toInt()
    val output = FloatArray(outputSample(audio.size))
    val bounds = listOf(0) + quietCuts(audio) + audio.size
    val total = bounds.size - 1
    val lead = outputSample(CONTEXT)
    val fade = outputSample(FADE)
    for (i in 0 until total) {
        val start = bounds[i]
        val end = bounds[i + 1]
        val from = maxOf(0, start - CONTEXT)
        val to = minOf(audio.size, end + CONTEXT)
        val segment = FloatArray(end - start + 2 * CONTEXT)
        audio.copyInto(segment, from - start + CONTEXT, from, to)
        val rendered = convert(segment, i, total)
        val offset = outputSample(start)
        val length = outputSample(minOf(audio.size, end + FADE)) - offset
        check(rendered.size >= lead + length) { "RVC output too short" }
        val shared = if (i > 0) minOf(fade, length) else 0
        for (j in 0 until shared) {
            val weight = (0.5 - 0.5 * cos(PI * j / maxOf(1, shared - 1))).toFloat()
            val previous = output[offset + j]
            output[offset + j] = previous + (rendered[lead + j] - previous) * weight
        }
        rendered.copyInto(output, offset + shared, lead + shared, lead + length)
    }
    return output
}

/** Split near 30 s, keeping segment starts on the same 20 ms HuBERT grid. */
private fun quietCuts(audio: FloatArray): List<Int> {
    val interval = 30 * INPUT_RATE
    val window = 5 * INPUT_RATE
    val hop = INPUT_RATE / 50
    val cuts = ArrayList<Int>()
    var center = interval
    while (center + window < audio.size) {
        var best = center
        var least = Float.POSITIVE_INFINITY
        for (pos in center - window..minOf(center + window, audio.size - hop / 2) step hop) {
            var volume = 0f
            for (i in pos - hop / 2 until pos + hop / 2) volume += abs(audio[i])
            if (volume < least || (volume == least && abs(pos - center) < abs(best - center))) {
                best = pos
                least = volume
            }
        }
        cuts += best
        center = best + interval
    }
    return cuts
}

internal fun applyFileVoiceEffects(samples: FloatArray, sampleRate: Int, gainDb: Float, effects: PostFxSettings) {
    // Keep the usual file output level as the baseline. Normalize before applying user gain or EQ.
    var peak = 1e-9f
    for (sample in samples) peak = maxOf(peak, abs(sample))
    val scale = 0.95f / peak
    for (i in samples.indices) samples[i] *= scale
    if (effects.enabled) PostFx(sampleRate).process(samples, samples.size, effects)
    if (gainDb != 0f) OutputGain(sampleRate).process(samples, samples.size, gainDb)
}
