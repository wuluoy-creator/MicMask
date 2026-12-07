package com.taocrypt.micmask

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import android.net.Uri
import java.io.File
import micmask.core.Mel

internal object RmvpeStore {
    const val PREF = "rmvpe_custom"
    private const val ASSET = "rmvpe/${ModelStore.RMVPE}"
    private const val PITCH_BINS = 360L
    private fun directory(ctx: Context) = File(ctx.noBackupFilesDir, "rmvpe")
    private fun bundled(ctx: Context) = File(directory(ctx), ModelStore.RMVPE)
    private fun custom(ctx: Context) = File(directory(ctx), "rmvpe_custom.onnx")

    fun customFile(ctx: Context): File? = custom(ctx).takeIf { it.isFile }
    fun usesCustom(ctx: Context): Boolean = Prefs.main(ctx).getBoolean(PREF, false) && customFile(ctx) != null
    fun defaultFile(ctx: Context): File? = bundled(ctx).takeIf { it.isFile && it.length() > 1024 }
        ?: ModelStore.locateInstalled(ctx, ModelStore.RMVPE)
    fun selected(ctx: Context): File? = (if (usesCustom(ctx)) customFile(ctx) else null) ?: defaultFile(ctx)
    fun hasBundled(ctx: Context) = bundledModelSize(ctx, ASSET) > 1024

    @Synchronized
    fun prepareBundled(ctx: Context, onCopy: () -> Unit = {}): Boolean =
        prepareBundledModel(ctx, ASSET, bundled(ctx), onCopy)

    fun deleteExtracted(ctx: Context) { bundled(ctx).delete() }

    fun installCustom(ctx: Context, uri: Uri, onValidate: () -> Unit) =
        installFeatureModel(ctx, uri, custom(ctx)) { file -> onValidate(); checkModel(file) }

    private fun checkModel(file: File) {
        val env = OrtEnvironment.getEnvironment()
        val inputError = tr("RMVPE 需要长度可变的 FP32 log-mel 输入 [1, 128, T]")
        val outputError = tr("RMVPE 需要有效的 FP32 音高分数输出 [1, T, 360]")
        OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(2)
            env.createSession(file.absolutePath, options).use { session ->
                val input = requireNotNull(session.inputInfo.entries.singleOrNull()) { inputError }
                val info = input.value.info as? TensorInfo
                require(info != null && info.type == OnnxJavaType.FLOAT) { inputError }
                val shape = info.shape
                val mels = Mel.N_MELS.toLong()
                require(shape.size == 3 && (shape[0] == 1L || shape[0] < 0) &&
                    (shape[1] == mels || shape[1] < 0) && shape[2] < 0) { inputError }

                // 实时窗口补齐为 128 帧，文件变声的帧数随音频变化。
                for (frames in intArrayOf(64, 128)) {
                    val mel = FloatArray(Mel.N_MELS * frames) { -5f }
                    OnnxTensor.createTensor(env, RvcFeatureInput.fill(mel), longArrayOf(1, mels, frames.toLong())).use { tensor ->
                        session.run(mapOf(input.key to tensor)).use { result ->
                            val output = result.get(0) as? OnnxTensor ?: error(outputError)
                            require(output.info.type == OnnxJavaType.FLOAT &&
                                output.info.shape.contentEquals(longArrayOf(1, frames.toLong(), PITCH_BINS))) { outputError }
                            val values = output.floatBuffer
                            while (values.hasRemaining()) require(values.get() in 0f..1f) { outputError }
                        }
                    }
                }
            }
        }
    }
}
