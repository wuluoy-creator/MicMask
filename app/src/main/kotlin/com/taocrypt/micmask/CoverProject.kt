package com.taocrypt.micmask

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import micmask.core.CoverMix
import micmask.core.CoverPcm
import micmask.core.PostFx
import micmask.core.PostFxSettings
import java.io.File
import java.util.UUID

internal enum class CoverExport(val extension: String) { MIX("wav"), M4A("m4a"), VOCAL("wav"), BACKING("wav") }

internal data class CoverConversion(
    val pitchShift: Float = 0f,
    val indexRate: Float = 0.3f,
    val protect: Float = 0.33f,
    val correctOctaves: Boolean = true,
    val envelopeFollow: Float = 1f,
)

internal data class CoverMixSettings(
    val vocalDb: Float = 0f,
    val backingDb: Float = 0f,
    val vocalPan: Float = 0f,
    val vocalOffsetMs: Int = 0,
    val backingOffsetMs: Int = 0,
    val vocalFx: PostFxSettings = PostFxSettings(),
) {
    companion object { const val MAX_VOCAL_OFFSET_MS = 500 }
}

internal data class CoverState(
    val separate: Boolean = true,
    val source: String? = null,
    val backing: String? = null,
    val duration: Float = 0f,
    val voice: String? = null,
    val separation: CoverSeparation = CoverSeparation.LEAD,
    val separatorMissingBytes: Long = 0L,
    val startSecond: Float = 0f,
    val conversion: CoverConversion = CoverConversion(),
    val mix: CoverMixSettings = CoverMixSettings(),
    val busy: Boolean = false,
    val cancelling: Boolean = false,
    val stage: String = "",
    val progress: Float = -1f,
    val error: String? = null,
    val isolatedPreview: File? = null,
    val original: File? = null,
    val preview: File? = null,
    val full: File? = null,
    val canRemix: Boolean = false,
    val hasBacking: Boolean = false,
) {
    val separatorReady get() = separatorMissingBytes == 0L
    val maxPreviewStart get() = (duration - 15f).coerceAtLeast(0f)
    val ready get() = source != null && voice != null && (!separate || separatorReady)
}

/** A single cover project. Completed stems are cached on disk and survive cheap mix edits. */
internal class CoverProject(
    private val context: Context,
    private val scope: CoroutineScope,
    private val blocked: (rendering: Boolean) -> Boolean,
    private val releaseFileEngine: suspend () -> Unit,
    private val toast: (String) -> Unit,
    private val share: (File) -> Unit,
) {
    companion object { private const val RATE = CoverMix.RATE }

    private val modelsDir = ModelStore.internalDir(context)
    private val _state = MutableStateFlow(CoverState(
        separatorMissingBytes = CoverSeparator.missingBytes(modelsDir, CoverSeparation.LEAD),
    ))
    val state = _state.asStateFlow()
    val busy get() = state.value.busy
    private var directory: File? = null
    private var source: CoverPcm? = null
    private var backing: CoverPcm? = null
    private var currentJob: Job? = null
    @Volatile private var cancel = false

    private data class Span(val start: Int, val frames: Int)
    private data class Split(val span: Span, val vocal: CoverPcm, val backing: CoverPcm)
    private data class VocalKey(
        val span: Span,
        val voice: String,
        val settings: CoverConversion,
        val hubertPath: String,
        val hubertSize: Long,
        val hubertModified: Long,
    )
    private data class Vocal(val key: VocalKey, val track: CoverPcm)
    private data class Mix(
        val span: Span, val vocal: CoverPcm, val vocalOrigin: Int, val vocalFx: PostFxSettings,
        val backing: CoverPcm?, val backingOrigin: Int, val wav: File,
    )
    private class Cache {
        var split: Split? = null
        var vocal: Vocal? = null
        var mix: Mix? = null
        var original: File? = null
        var isolated: File? = null
    }
    private val full = Cache()
    private val preview = Cache()

    fun refreshVoice(voices: List<String>, current: String) {
        if (busy) return
        if (state.value.voice !in voices) setVoice(current.takeIf { it in voices } ?: voices.firstOrNull())
    }

    fun setMode(separate: Boolean) {
        if (busy || state.value.separate == separate) return
        if (separate) {
            backing?.file?.delete()
            backing = null
        }
        invalidateTracks()
        updateInput(state.value.backing.takeUnless { separate }, accompaniment = true, separate = separate)
    }

    fun setSeparation(mode: CoverSeparation) {
        if (busy || !state.value.separate || state.value.separation == mode) return
        invalidateTracks()
        _state.update { it.copy(separation = mode, separatorMissingBytes = CoverSeparator.missingBytes(modelsDir, mode),
            isolatedPreview = null, original = null, preview = null, full = null, canRemix = false, error = null) }
    }

    /** The shared file input changed in direct conversion or came from the recorder. */
    fun clearSource() {
        source?.file?.delete()
        source = null
        invalidateTracks()
        updateInput(null, accompaniment = false)
    }

    fun setVoice(voice: String?) = changeConversion { it.copy(voice = voice) }
    fun setPitch(semitones: Float) = tuneConversion { it.copy(pitchShift = semitones.coerceIn(-24f, 24f)) }
    fun tuneConversion(change: (CoverConversion) -> CoverConversion) = changeConversion {
        it.copy(conversion = change(it.conversion))
    }

    private fun changeConversion(change: (CoverState) -> CoverState) {
        if (!busy) _state.update { state ->
            val updated = change(state)
            if (updated == state) state else updated.copy(preview = null, full = null, canRemix = false, error = null)
        }
    }

    fun setPreviewStart(second: Float) {
        if (!busy) _state.update {
            val start = second.coerceIn(0f, it.maxPreviewStart)
            if (it.startSecond == start) it else it.copy(startSecond = start, isolatedPreview = null, original = null, preview = null)
        }
    }

    fun tuneMix(change: (CoverMixSettings) -> CoverMixSettings) {
        if (!busy) _state.update {
            val mix = change(it.mix)
            if (mix == it.mix) it else it.copy(mix = mix, preview = null, full = null, error = null)
        }
    }

    fun pick(uri: Uri, accompaniment: Boolean = false, onLoaded: (String) -> Unit = {}) {
        if (accompaniment && state.value.separate) return
        run(tr("解码音频"), foreground = false) { check ->
            val name = AudioIo.displayName(context, uri)
            val path = scratch("input.pcm")
            try {
                val track = CoverAudioIo.decode(context, uri, path) { check() }
                check()
                if (accompaniment) {
                    backing?.file?.delete()
                    backing = track
                } else {
                    source?.file?.delete()
                    source = track
                }
                invalidateTracks()
                updateInput(name, accompaniment)
                onLoaded(name)
            } catch (failure: Throwable) {
                path.delete()
                throw failure
            }
        }
    }

    fun removeBacking() {
        if (busy || backing == null) return
        backing?.file?.delete()
        backing = null
        invalidateTracks()
        updateInput(null, true)
    }

    private fun updateInput(name: String?, accompaniment: Boolean, separate: Boolean = state.value.separate) {
        val duration = maxOf(source?.frames ?: 0, backing?.frames ?: 0).toFloat() / RATE
        _state.update { current ->
            current.copy(separate = separate, source = if (accompaniment) current.source else name,
                backing = if (accompaniment) name else current.backing,
                duration = duration, startSecond = 0f, isolatedPreview = null, original = null, preview = null, full = null,
                mix = if (accompaniment) current.mix.copy(backingOffsetMs = 0) else current.mix.copy(vocalOffsetMs = 0),
                hasBacking = (separate && source != null) || backing != null, canRemix = false, error = null)
        }
    }

    fun downloadModel() = run(tr("下载人声分离模型")) { check ->
        val mode = state.value.separation
        try {
            CoverSeparator.download(modelsDir, mode) { check(tr("下载人声分离模型"), it) }
        } finally {
            _state.update { it.copy(separatorMissingBytes = CoverSeparator.missingBytes(modelsDir, mode)) }
        }
    }

    private fun previewSpan(second: Float, frames: Int): Span {
        val start = (second * 100).toInt() * (RATE / 100)
        return Span(start, minOf(15 * RATE, frames - start))
    }

    /** Include neighboring lead samples so that timing edits can reuse the preview inference. */
    private fun previewWithPadding(span: Span, total: Int): Span {
        val padding = offsetFrames(CoverMixSettings.MAX_VOCAL_OFFSET_MS)
        val start = (span.start - padding).coerceAtLeast(0)
        val end = minOf(total, span.start + span.frames + padding)
        return Span(start, end - start)
    }

    private fun offsetFrames(ms: Int) = (ms.toLong() * RATE / 1000).toInt()

    fun prepareVocalPreview() {
        val project = state.value
        val input = source ?: return
        if (!project.separate || !project.separatorReady) return
        val stage = tr("提取人声片段")
        run(stage, rendering = true) { progress ->
            val span = previewSpan(project.startSecond, input.frames)
            val split = split(preview, project.separation, previewWithPadding(span, input.frames), input) { name, fraction ->
                progress(name, 0.9f * fraction)
            }
            val path = scratch("isolated.wav")
            try {
                progress(stage, 0.91f)
                split.vocal.reader().use { vocal ->
                    val offset = span.start - split.span.start
                    CoverMix.writeWav(path, span.frames, 1, { progress() }) { i, n -> vocal.read(offset + i, n) }
                }
                progress(stage, 1f)
                preview.isolated?.delete()
                preview.isolated = path
                _state.update { it.copy(isolatedPreview = path) }
            } catch (failure: Throwable) {
                path.delete()
                throw failure
            }
        }
    }

    fun render(short: Boolean) {
        val project = state.value
        val input = source ?: return
        val voice = project.voice ?: return
        if (!project.ready) return
        run(if (short) tr("生成试听") else tr("生成翻唱"), rendering = true) { progress ->
            val total = maxOf(input.frames, backing?.frames ?: 0)
            val span = if (short) previewSpan(project.startSecond, total) else Span(0, total)
            val cache = if (short) preview else full
            val vocalSpan = if (short) previewWithPadding(span, total) else span
            val split = if (project.separate) {
                split(cache, project.separation, vocalSpan, input) { stage, fraction -> progress(stage, 0.01f + 0.42f * fraction) }
            } else null
            val vocalSource = split?.vocal ?: input
            // Only the isolated lead enters RVC. Keep the remaining original stereo audio for the mix.
            val music = split?.backing ?: backing
            val origin = split?.span?.start ?: 0
            val hubert = HubertStore.prepareSelected(context) { progress(tr("正在释放内置 HuBERT…"), 0.44f) }
                ?: error(tr("HuBERT 模型不可用，请重新导入或检查存储空间"))
            val key = VocalKey(vocalSpan, voice, project.conversion, hubert.absolutePath, hubert.length(), hubert.lastModified())
            val fullVoice = full.vocal?.takeIf { short && it.key == key.copy(span = it.key.span) }
            val converted = fullVoice?.track ?: converted(cache, key, vocalSource, origin, hubert, progress)
            if (!short) _state.update { it.copy(canRemix = true) }
            val mix = project.mix
            val voiceStart = span.start - (fullVoice?.key?.span ?: vocalSpan).start - offsetFrames(mix.vocalOffsetMs)
            val backingOffset = if (project.separate) 0 else offsetFrames(mix.backingOffsetMs)
            val musicStart = span.start - origin - backingOffset
            val original = if (short) scratch("original.wav") else null
            val wav = scratch("cover.wav")
            try {
                progress(tr("混音"), 0.95f)
                if (original != null) input.reader().use { reader ->
                    CoverMix.writeWav(original, span.frames, 2, { progress() }) { i, n -> reader.read(span.start + i, n) }
                }
                converted.reader().use { reader -> music?.reader().use { accompaniment ->
                    val readLead = vocalReader(reader, voiceStart, mix.vocalFx)
                    CoverMix.writeWav(wav, span.frames, 2, { progress() }) { i, n ->
                        CoverMix.mix(readLead(i, n), accompaniment?.read(musicStart + i, n),
                            mix.vocalDb, mix.backingDb, mix.vocalPan)
                    }
                } }
                progress(tr("混音"), 1f)
                cache.mix?.wav?.delete()
                cache.mix = Mix(span, converted, voiceStart, mix.vocalFx, music, musicStart, wav)
                if (short) { cache.original?.delete(); cache.original = original }
                _state.update {
                    if (short) it.copy(original = original, preview = wav) else it.copy(full = wav, canRemix = true)
                }
            } catch (failure: Throwable) {
                original?.delete()
                wav.delete()
                throw failure
            }
        }
    }

    private fun split(cache: Cache, mode: CoverSeparation, span: Span, input: CoverPcm,
                      progress: (String, Float) -> Unit): Split {
        full.split?.takeIf { it.span == Span(0, input.frames) }?.let { return it }
        cache.split?.takeIf { it.span == span }?.let { return it }
        val vocal = pcm("dry.pcm", 1)
        val music = pcm("music.pcm", 2)
        try {
            CoverSeparator.split(modelsDir, mode, input, span.start, span.frames, vocal, music, progress)
            cache.split?.let { it.vocal.file.delete(); it.backing.file.delete() }
            return Split(span, vocal, music).also { cache.split = it }
        } catch (failure: Throwable) {
            vocal.file.delete()
            music.file.delete()
            throw failure
        }
    }

    private fun converted(
        cache: Cache, key: VocalKey, input: CoverPcm, origin: Int, hubert: File, progress: Progress,
    ): CoverPcm {
        val candidates = ModelStore.LIVE_NETG_ALL.asSequence().map { ModelStore.voiceFile(key.voice, it) }
        val voice = candidates.mapNotNull { ModelStore.locate(context, it) }.firstOrNull()
            ?: error(tr("请先导入或下载音色"))
        cache.vocal?.takeIf { it.key == key }?.let { return it.track }
        val index = if (key.settings.indexRate > 0f) {
            ModelStore.locate(context, ModelStore.voiceFile(key.voice, ModelStore.LIVE_INDEX))
        } else null
        val rmvpe = RmvpeStore.selected(context) ?: error(tr("RMVPE 模型不可用，请重新导入或检查存储空间"))
        val engine = VcEngine(emptyList(), hubert, rmvpe, voice to index)
        val vocal = pcm("converted.pcm", 1)
        try {
            progress(tr("加载音色"), 0.44f)
            engine.load(threads = 4) { progress(it, 0.44f) }
            CoverSinging.render(engine, input, key.span.start - origin, key.span.frames, key.settings, vocal) { stage, pct ->
                progress(stage, 0.45f + pct * 0.49f)
            }
            cache.vocal?.track?.file?.delete()
            cache.vocal = Vocal(key, vocal)
            return vocal
        } catch (failure: Throwable) {
            vocal.file.delete()
            throw failure
        } finally {
            engine.close()
        }
    }

    private fun vocalReader(reader: CoverPcm.Reader, origin: Int, settings: PostFxSettings): (Int, Int) -> FloatArray {
        val fx = if (settings.enabled) PostFx(RATE) else null
        return { start, count ->
            val samples = reader.read(origin + start, count)[0]
            if (fx != null) {
                // WAV writing reads the entire timeline once for peak detection and again for output.
                if (start == 0) fx.reset()
                fx.process(samples, count, settings)
            }
            samples
        }
    }

    fun export(kind: CoverExport, send: Boolean = false, bitrateKbps: Int = 192) {
        if (state.value.full == null) return
        val mix = full.mix ?: return
        val name = (state.value.source ?: "audio").substringBeforeLast('.').replace(Regex("[\\\\/:*?\"<>|]+"), "_").take(60)
        run(tr("导出")) { progress ->
            val base = name.ifBlank { "audio" } + "_cover_" + System.currentTimeMillis()
            val suffix = when (kind) {
                CoverExport.VOCAL -> "_vocal"
                CoverExport.BACKING -> "_backing"
                else -> ""
            }
            val dir = File(AudioIo.outputDir(context), "cover").apply { mkdirs() }
            val out = File(dir, "$base$suffix.${kind.extension}")
            try {
                when (kind) {
                    CoverExport.MIX -> mix.wav.inputStream().use { input -> out.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            progress()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                        }
                    } }
                    CoverExport.M4A -> CoverAudioIo.encodeM4a(mix.wav, out, bitrateKbps) { progress(tr("导出 M4A"), it) }
                    CoverExport.VOCAL -> mix.vocal.reader().use { input ->
                        val readLead = vocalReader(input, mix.vocalOrigin, mix.vocalFx)
                        CoverMix.writeWav(out, mix.span.frames, 1, { progress() }) { i, n -> arrayOf(readLead(i, n)) }
                    }
                    CoverExport.BACKING -> (mix.backing ?: error(tr("没有伴奏"))).reader().use { input ->
                        CoverMix.writeWav(out, mix.span.frames, 2, { progress() }) { i, n -> input.read(mix.backingOrigin + i, n) }
                    }
                }
                progress(tr("导出"), 1f)
                if (send) share(out)
                else {
                    val path = AudioIo.copyToMusic(context, out, if (kind == CoverExport.M4A) "audio/mp4" else "audio/wav") { progress() }
                    toast(tr("已导出到 {0}", path ?: out.absolutePath))
                }
            } catch (failure: Throwable) {
                out.delete()
                throw failure
            }
        }
    }

    private fun invalidateTracks() {
        directory?.listFiles()?.forEach { file ->
            if (file != source?.file && file != backing?.file) file.delete()
        }
        for (cache in listOf(full, preview)) {
            cache.split = null
            cache.vocal = null
            cache.mix = null
            cache.original = null
            cache.isolated = null
        }
    }

    private fun scratch(suffix: String): File {
        val dir = directory ?: File(context.cacheDir, "cover/${UUID.randomUUID()}").apply { mkdirs() }.also { directory = it }
        return File(dir, "${UUID.randomUUID()}-$suffix")
    }

    private fun pcm(suffix: String, channels: Int) = CoverPcm(scratch(suffix), RATE, channels)

    fun cancel() {
        if (!busy) return
        cancel = true
        _state.update { it.copy(cancelling = true, stage = tr("正在取消…"), progress = -1f) }
        FileVcService.update(context, tr("正在取消…"), -1f)
    }

    private class Progress(private val check: () -> Unit, private val update: (String, Float) -> Unit) {
        private var last = 0L
        private var lastStage: String? = null
        operator fun invoke(stage: String? = null, pct: Float = -1f) {
            check()
            if (stage == null) return
            val now = System.nanoTime()
            if (stage == lastStage && now - last < 120_000_000L && pct < 1f) return
            last = now
            lastStage = stage
            update(stage, pct)
        }
    }

    private fun run(initialStage: String, foreground: Boolean = true, rendering: Boolean = false, work: (Progress) -> Unit) {
        if (busy || blocked(rendering)) return
        cancel = false
        _state.update { it.copy(busy = true, stage = initialStage, progress = -1f, error = null) }
        currentJob = scope.launch {
            if (foreground) FileVcService.start(context, state.value.source ?: tr("翻唱"), ::cancel)
            try {
                if (rendering) releaseFileEngine()
                withContext(Dispatchers.IO) {
                    val progress = Progress({ ensureActive(); if (cancel) throw CancellationException() }) { stage, pct ->
                        _state.update { if (it.cancelling) it else it.copy(stage = stage, progress = maxOf(pct, it.progress)) }
                        if (foreground && !cancel) FileVcService.update(context, stage, state.value.progress)
                    }
                    progress()
                    work(progress)
                }
            } catch (_: CancellationException) {
                if (cancel) toast(tr("已取消转换"))
            } catch (failure: Throwable) {
                if (cancel) toast(tr("已取消转换")) else {
                    L.e("翻唱失败", failure)
                    _state.update { it.copy(error = tr("翻唱处理失败：{0}", failure.message ?: failure.javaClass.simpleName)) }
                }
            } finally {
                if (foreground) FileVcService.stop(context)
                _state.update { it.copy(busy = false, cancelling = false, stage = "", progress = -1f) }
            }
        }
    }

    fun close() {
        val job = currentJob
        if (job?.isActive == true) job.cancel()
        if (job != null && !job.isCompleted) job.invokeOnCompletion { directory?.deleteRecursively() }
        else directory?.deleteRecursively()
    }
}
