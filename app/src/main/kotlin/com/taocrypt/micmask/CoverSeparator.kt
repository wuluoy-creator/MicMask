package com.taocrypt.micmask

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import com.taocrypt.micmask.repo.ModelRepo
import micmask.core.CoverMdx
import micmask.core.CoverMix
import micmask.core.CoverPcm
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

internal enum class CoverSeparation { LEAD, LEAD_DRY }

internal object CoverSeparator {
    private const val RELEASE = "https://github.com/TRvlvr/model_repo/releases/download/all_public_uvr_models"

    private data class Model(val name: String, val bytes: Long, val sha256: String,
                             val fft: Int, val bins: Int, val times: Int, val compensate: Float) {
        fun file(dir: File) = File(dir, name)
        fun ready(dir: File) = file(dir).let { it.isFile && it.length() == bytes }
    }

    // FFT dimensions and compensation for the second and third passes match UVR's model_data.json.
    private val INST = Model("UVR-MDX-NET-Inst_HQ_3.onnx", 66_759_214L,
        "317554b07fe1ea5279a77f2b1520a41ea4b93432560c4ffd08792c30fddf9adc", 6144, 3072, 256, 1f)
    private val HARMONY = Model("UVR_MDXNET_KARA_2.onnx", 52_786_726L,
        "bf32e15105a09c0f7dddd2b67346146334d6f3ecb399ed7638eba2ab07cbf5f4", 5120, 2048, 256, 1.065f)
    private val REVERB = Model("Reverb_HQ_By_FoxJoy.onnx", 66_780_123L,
        "233bb5c6aaa365e568659a0a81211746fa881f8f47f82d9e864fce1f7692db80", 6144, 3072, 512, 1.035f)

    private fun models(mode: CoverSeparation) = when (mode) {
        CoverSeparation.LEAD -> listOf(INST, HARMONY)
        CoverSeparation.LEAD_DRY -> listOf(INST, HARMONY, REVERB)
    }

    fun missingBytes(dir: File, mode: CoverSeparation) = models(mode).filterNot { it.ready(dir) }.sumOf { it.bytes }

    fun download(dir: File, mode: CoverSeparation, progress: (Float) -> Unit) {
        val missing = models(mode).filterNot { it.ready(dir) }
        val total = missing.sumOf { it.bytes }
        var completed = 0L
        for (model in missing) {
            progress(completed.toFloat() / total)
            ModelRepo.receive(listOf("$RELEASE/${model.name}"), model.file(dir), model.bytes, model.sha256, hint = false) {
                progress((completed + it.coerceIn(0L, model.bytes)).toFloat() / total)
            }
            completed += model.bytes
        }
        progress(1f)
    }

    fun split(dir: File, mode: CoverSeparation, source: CoverPcm, start: Int, frames: Int,
              vocal: CoverPcm, backing: CoverPcm, progress: (String, Float) -> Unit) {
        check(missingBytes(dir, mode) == 0L) { tr("请先下载人声分离模型") }
        val passes = models(mode).size
        fun report(stage: String, pass: Int = 0): (Float) -> Unit = { progress(stage, (pass + it) / passes) }
        val separateVocals = report(tr("分离人声和伴奏"))
        val allVocals = CoverPcm(File(vocal.file.path + ".all"), CoverMix.RATE, 2)
        val wetLead = if (mode == CoverSeparation.LEAD_DRY) CoverPcm(File(vocal.file.path + ".wet"), CoverMix.RATE, 2) else null
        try {
            allVocals.writer().use { out ->
                extract(dir, INST, source, start, frames, separateVocals) { _, vocals -> out.write(vocals) }
            }
            source.reader().use { original -> (wetLead ?: vocal).writer().use { voice -> backing.writer().use { music ->
                var pos = start
                extract(dir, HARMONY, allVocals, 0, frames, report(tr("分离主唱和和声"), 1)) { _, lead ->
                    val count = lead[0].size
                    voice.write(if (wetLead != null) lead else mono(lead))
                    // Subtract lead before dereverb so the remaining music includes the backing vocals.
                    val rest = original.read(pos, count)
                    for (ch in rest.indices) for (i in 0 until count) rest[ch][i] -= lead[ch][i]
                    music.write(rest)
                    pos += count
                }
            } } }
            allVocals.file.delete()
            if (wetLead != null) vocal.writer().use { voice ->
                extract(dir, REVERB, wetLead, 0, frames, report(tr("减少主唱混响"), 2)) { _, dry -> voice.write(mono(dry)) }
            }
        } finally {
            allVocals.file.delete()
            wetLead?.file?.delete()
        }
    }

    private fun extract(dir: File, model: Model, input: CoverPcm, start: Int, frames: Int,
                        progress: (Float) -> Unit, write: (Array<FloatArray>, Array<FloatArray>) -> Unit) {
        progress(0f)
        val frontend = CoverMdx(model.fft, model.bins, model.times)
        val shape = frontend.shape
        input.reader().use { pcm ->
            val refine = model != INST
            var peak = if (refine) 0.0001f else 1f
            if (refine) for (offset in 0 until frames step CoverMix.BLOCK) {
                progress(0f)
                val block = pcm.read(start + offset, minOf(CoverMix.BLOCK, frames - offset))
                for (channel in block) for (sample in channel) peak = maxOf(peak, abs(sample))
            }
            val env = OrtEnvironment.getEnvironment()
            OrtSession.SessionOptions().use { options ->
                options.setIntraOpNumThreads(4)
                options.addConfigEntry("session.intra_op.allow_spinning", "0")
                options.setMemoryPatternOptimization(false)
                env.createSession(model.file(dir).absolutePath, options).use { session ->
                    val inputName = session.inputNames.single()
                    val outputName = session.outputNames.single()
                    for (info in listOf(session.inputInfo.getValue(inputName), session.outputInfo.getValue(outputName))) {
                        val actual = (info.info as TensorInfo).shape
                        require(actual.size == shape.size && shape.indices.all { actual[it] <= 0 || actual[it] == shape[it] })
                    }
                    val spectrum = ByteBuffer.allocateDirect(frontend.spectrumSize * Float.SIZE_BYTES)
                        .order(ByteOrder.nativeOrder()).asFloatBuffer()
                    OnnxTensor.createTensor(env, spectrum, shape).use { tensor ->
                        val inputs = mapOf(inputName to tensor)
                        frontend.separate(frames, { offset, count -> pcm.read(start + offset, count) }, spectrum,
                            { session.run(inputs).use { result -> (result.get(0) as OnnxTensor).floatBuffer } },
                            peak, model.compensate, refine, progress, write)
                    }
                }
            }
        }
    }

    private fun mono(stereo: Array<FloatArray>) = arrayOf(FloatArray(stereo[0].size) { i ->
        (stereo[0][i] + stereo[1][i]) * 0.5f
    })
}