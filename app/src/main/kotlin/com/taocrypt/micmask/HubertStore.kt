package com.taocrypt.micmask

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import android.net.Uri
import java.io.File
import kotlin.math.sin

enum class HubertSource { BUILTIN, CUSTOM, LEGACY }

internal object HubertStore {
    const val PREF = "hubert_source"
    private const val BUNDLED_FILE = "hubert_fp32.onnx"
    private const val ASSET = "hubert/$BUNDLED_FILE"

    private fun directory(ctx: Context) = File(ctx.noBackupFilesDir, "hubert")
    private fun bundled(ctx: Context) = File(directory(ctx), BUNDLED_FILE)
    private fun custom(ctx: Context) = File(directory(ctx), "hubert_custom.onnx")

    fun file(ctx: Context, source: HubertSource): File? = when (source) {
        HubertSource.BUILTIN -> bundled(ctx).takeIf { it.isFile && it.length() > 1024 }
        HubertSource.CUSTOM -> custom(ctx).takeIf { it.isFile && it.length() > 1024 }
        HubertSource.LEGACY -> ModelStore.locateInstalled(ctx, ModelStore.HUBERT)
    }

    fun source(ctx: Context): HubertSource {
        val selected = Prefs.main(ctx).getString(PREF, null)
        return HubertSource.entries.firstOrNull { it.name == selected && file(ctx, it) != null } ?: HubertSource.BUILTIN
    }

    fun selected(ctx: Context): File? = file(ctx, source(ctx))

    /** Resolve on the worker thread before starting inference. */
    fun prepareSelected(ctx: Context, onCopy: () -> Unit = {}): File? {
        val source = source(ctx)
        if (source == HubertSource.BUILTIN) prepareBundled(ctx, onCopy)
        return file(ctx, source)
    }

    fun hasBundled(ctx: Context) = bundledModelSize(ctx, ASSET) > 1024

    @Synchronized
    fun prepareBundled(ctx: Context, onCopy: () -> Unit = {}): Boolean {
        val target = bundled(ctx)
        val copied = prepareBundledModel(ctx, ASSET, target, onCopy)
        if (target.isFile && target.length() > 1024) {
            File(target.parentFile, "hubert_fp16.onnx").delete()
            File(target.parentFile, "hubert_fp16.onnx.sha256").delete()
        }
        return copied
    }

    fun installCustom(ctx: Context, uri: Uri, onValidate: () -> Unit) =
        installFeatureModel(ctx, uri, custom(ctx)) { file -> onValidate(); checkModel(file) }

    private fun checkModel(file: File) {
        val env = OrtEnvironment.getEnvironment()
        OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(2)
            env.createSession(file.absolutePath, options).use { session ->
                val input = requireNotNull(session.inputInfo.entries.singleOrNull()) {
                    tr("HuBERT 需接受单声道 16 kHz、长度可变的 FP32 波形")
                }
                val tensor = input.value.info as? TensorInfo
                require(tensor != null && tensor.type == OnnxJavaType.FLOAT && tensor.shape.size == 2 &&
                    tensor.shape[0] in longArrayOf(1, -1) && tensor.shape[1] < 0) {
                    tr("HuBERT 需接受单声道 16 kHz、长度可变的 FP32 波形")
                }
                val outputs = mapOf("feat" to 768, "feat9" to 256)
                for ((name, dim) in outputs) {
                    val info = session.outputInfo[name]?.info as? TensorInfo
                    require(info != null && info.type == OnnxJavaType.FLOAT && info.shape.size == 3 &&
                        info.shape[2] == dim.toLong()) { tr("HuBERT 缺少 FP32 输出 {0}（{1} 维）", name, dim) }
                }
                for (length in listOf(8000, 16320)) {
                    val audio = FloatArray(length) { i -> (sin(i * 0.045) * 0.1).toFloat() }
                    OnnxTensor.createTensor(env, RvcFeatureInput.fill(audio), longArrayOf(1, length.toLong())).use { value ->
                        session.run(mapOf(input.key to value), outputs.keys).use { result ->
                            for ((name, dim) in outputs) {
                                val out = result.get(name).orElseThrow { IllegalStateException("Missing $name") } as OnnxTensor
                                val frames = (length - 400) / 320 + 1L
                                val samples = out.floatBuffer
                                require(out.info.shape.contentEquals(longArrayOf(1, frames, dim.toLong())) && samples.hasRemaining()) {
                                    tr("HuBERT 输出 {0} 的帧数不符合 RVC 要求", name)
                                }
                                while (samples.hasRemaining()) require(samples.get().isFinite()) { tr("HuBERT 输出包含无效数值") }
                            }
                        }
                    }
                }
            }
        }
    }
}