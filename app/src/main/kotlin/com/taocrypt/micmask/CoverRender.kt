package com.taocrypt.micmask

import micmask.core.CoverMix
import micmask.core.CoverPcm
import micmask.core.CoverResampler
import micmask.core.RvcConfig
import kotlin.math.abs
import kotlin.math.sqrt

/** Each converted range writes a fixed number of frames back at its source time. */
internal object CoverSinging {
    private const val RATE = CoverMix.RATE
    private const val BLOCK = 12 * RATE
    private const val FADE = RATE / 10
    private const val PAD = 8000 // 0.5 s @ 16 kHz

    fun render(engine: VcEngine, source: CoverPcm, start: Int, frames: Int, settings: CoverConversion, target: CoverPcm,
               progress: (String, Float) -> Unit) {
        val inputResampler = CoverResampler(RATE, 16000)
        val outputResampler = CoverResampler(engine.sampleRate, RATE)
        val config = RvcConfig(
            pitchShift = settings.pitchShift,
            indexRate = settings.indexRate,
            protect = settings.protect,
            singing = settings.correctOctaves,
        )
        source.reader().use { reader -> target.writer().use { writer ->
            var position = 0
            var tail = FloatArray(0)
            while (position < frames) {
                val count = minOf(BLOCK, frames - position)
                progress(tr("转换人声"), position.toFloat() / frames)
                val offset16k = (start + position).toLong() * 16000 / RATE
                val count16k = (count.toLong() * 16000 / RATE).toInt() + 2 * PAD
                val audio16k = mono(inputResampler.read(offset16k.toInt() - PAD, count16k, reader::read))
                val output = if (audio16k.none { abs(it) >= 0.00015f }) FloatArray(count) else {
                    AudioIo.preprocess16k(audio16k, maxGain = 8f)
                    val result = engine.convert(audio16k, config) { stage, pct ->
                        progress(tr(stage), (position + count * pct) / frames)
                    }
                    outputResampler.read(RATE / 2, count) { index, length ->
                        arrayOf(FloatArray(length) { i -> result.getOrElse(index + i) { 0f } })
                    }[0].also {
                        if (settings.envelopeFollow > 0f) {
                            val guide = mono(reader.read(start + position, count))
                            matchEnvelope(guide, it, settings.envelopeFollow)
                        }
                    }
                }
                for (i in 0 until minOf(tail.size, count)) output[i] = tail[i] + (output[i] - tail[i]) * i / tail.size
                val emit = if (position + count < frames) count - FADE else count
                writer.write(arrayOf(output), count = emit)
                if (emit < count) tail = output.copyOfRange(emit, count)
                position += emit
            }
            progress(tr("转换人声"), 1f)
        } }
    }

    private fun mono(channels: Array<FloatArray>): FloatArray = if (channels.size == 1) channels[0] else
        FloatArray(channels[0].size) { (channels[0][it] + channels[1][it]) * 0.5f }

    /** Blend the generated level with the source lead's level in 40 ms windows. */
    private fun matchEnvelope(reference: FloatArray, output: FloatArray, follow: Float) {
        val step = RATE / 25
        var previous = 0f
        for (start in output.indices step step) {
            val end = minOf(start + step, output.size)
            var dryEnergy = 0.0
            var wetEnergy = 0.0
            for (i in start until end) {
                dryEnergy += reference[i] * reference[i]
                wetEnergy += output[i] * output[i]
            }
            val dry = sqrt(dryEnergy / (end - start)).toFloat()
            val wet = sqrt(wetEnergy / (end - start)).toFloat()
            val matchedGain = (dry / maxOf(0.002f, wet)).coerceAtMost(3f) * (dry / 0.001f).coerceIn(0f, 1f)
            val target = (1f - follow) + follow * matchedGain
            if (start == 0) previous = target
            for (i in start until end) output[i] *= previous + (target - previous) * (i - start) / (end - start)
            previous = target
        }
    }
}
