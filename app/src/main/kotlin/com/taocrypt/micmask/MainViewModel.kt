package com.taocrypt.micmask

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import micmask.core.PostFxSettings
import micmask.core.RvcConfig
import micmask.core.Wav
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class FileVoiceMode { DIRECT, SONG, DRY_VOCAL }

data class UiState(
    val modelDir: String = "",
    val modelItems: List<ModelStore.Item> = emptyList(),
    val modelsReady: Boolean = false,

    // ---- 首次启动从 APK 内解包模型（全量包才有事做） ----
    val importing: Boolean = false,
    val importDone: Int = 0,
    val importTotal: Int = 0,
    val importName: String = "",
    val engineLoaded: Boolean = false,

    val loadingEngine: Boolean = false,
    val engineLog: String = "",

    val fileMode: FileVoiceMode = FileVoiceMode.DIRECT,
    val srcName: String? = null,
    val srcInfo: String? = null,

    val busy: Boolean = false,
    val stage: String = "",
    val progress: Float = 0f,

    val resultFile: File? = null,
    /** 文件变声：点开始变声后为 true（转换中+完成后保持，用于 file_result 推荐位）；换输入/失败时清掉 */
    val fileVcStarted: Boolean = false,
    val resultDisplay: String? = null,
    val resultSeconds: Float = 0f,
    val elapsedMs: Long = 0L,

    val error: String? = null,
    val toast: String? = null,

    // ---------------------------------------------------------------- 录音
    val recording: Boolean = false,
    val recElapsedMs: Long = 0L,
    /** 0..1 实时电平 */
    val recLevel: Float = 0f,
    /** 0..1 本次录音峰值电平，贴 1 说明可能削波 */
    val recPeakLevel: Float = 0f,
    val recSampleRate: Int = 0,
    /** 最近一次录音落盘的 wav（原始采样率） */
    val recFile: File? = null,
    val recSeconds: Float = 0f,
    val recCount: Int = 0,


    // 参数
    val fileVoice: String? = null,
    val fileReady: Boolean = false,
    val fileHasIndex: Boolean = false,
    val filePitch: LivePitch = LivePitch(),
    val fileGain: Float = 0f,
    val filePostFx: PostFxSettings = PostFxSettings(),
    val indexRate: Float = 0.3f,
    val protect: Float = 0.33f,
    val sid: Int = 0,
    val overlap: Int = 64,
    val useIndex: Boolean = true,
    /** 0 = 跟随 ORT 默认线程数（与 PC 基准一致；显式设值会改变 INT8 图的数值，见 VcEngine.load 注释） */
    val threads: Int = 0,

    val liveOn: Boolean = false,
    /** true=通话模式（系统回声消除+降噪，外放不串音）；false=原始麦克风（音质优先，建议戴耳机） */
    val liveAec: Boolean = true,
    /** 本机性能测试结果（空=还没测） */
    val liveBench: String = "",
    /** 文件变声页：正在读取/解码选中的音频（显示在输入卡片里），值为文件名 */
    val srcLoading: String? = null,
    /** 热切换音色时 shell 引擎当前阶段（显示在音色列表项上），空=没在切换 */
    val voiceStage: String = "",
    /** 新音色加载期间，liveVoice 仍指向正在输出的音色。 */
    val voicePending: String = "",
    val liveVoices: List<String> = emptyList(),
    /** 置顶的本地音色 */
    val voicePins: Set<String> = emptySet(),
    val liveVoice: String = "",
    val liveBenching: Boolean = false,
    /** 性能测试结束弹窗内容（null = 不弹） */
    val benchDialog: String? = null,
    /** 性能测试主测速已出结果、线程寻优在后台跑 */
    val benchTuning: Boolean = false,
    /** 缺基础模型（HuBERT/RMVPE）提示弹窗：只导入了自己的音色、没从仓库下过任何音色时出现（alpha.7） */
    val baseMissDialog: Boolean = false,
    /** 外放回音提示弹窗（每次变声最多一次，可「不再提示」） */
    val echoAsk: Boolean = false,
    /** 外放时打开耳返的确认弹窗 */
    val monSpeakerAsk: Boolean = false,
    /** alpha.32：这台手机的系统不允许 shell（Shizuku / adb）注入麦克风的说明弹窗 */
    val shellNoRouteAsk: Boolean = false,
    /** alpha.32：这台手机装的是第三方 Shizuku 兼容版（它的启动器会把注入进程带崩，自启也不行）的说明弹窗 */
    val shizukuCompatAsk: Boolean = false,
    val logMsg: String = "",
    val liveMsg: String = "",
    /** 状态行性能摘要与展开明细（实时 AI 变声中） */
    val livePerf: String = "",
    val livePerfDetail: String = "",
    /** 手动范围的目标应用包名。 */
    val liveTargets: String = com.taocrypt.micmask.inject.MicInjector.DEFAULT_TARGET,
    /** Shizuku 状态文字 */
    val injectStatus: String = "",

    // ---------------- v2：在线模型仓库 ----------------
    val repoUrl: String = "",
    /** 多个模型仓库（按顺序合并，同名音色/文件以靠前的仓库为准），含备注名与开关 */
    val repos: List<RepoEntry> = emptyList(),
    val repoModels: List<com.taocrypt.micmask.repo.ModelRepo.RModel> = emptyList(),
    /** 模型仓库清单顶层 previewSource（试听原声），没有为 null */
    val repoPreviewSource: com.taocrypt.micmask.repo.VoicePreview.Source? = null,
    val repoLoading: Boolean = false,
    val repoMsg: String = "",
    /** 最近一次获取模型仓库成功（含部分仓库失败、仓库为空）；加载中/全部失败/未配置为 false（alpha92 repo_list 推荐位用） */
    val repoOk: Boolean = false,
    /** AI 页模型仓库分类 tab：female / male / other */
    val repoTab: String = "female",
    /** AI 页模型仓库：搜索词、只看某个仓库（地址，空 = 全部） */
    val repoQuery: String = "",
    val repoFilter: String = "",
    /** 正在下载的音色 id（null=空闲） */
    val dlId: String? = null,
    val dlProgress: Float = 0f,
    val dlName: String = "",
    /** 外放模式：没有 Shizuku 授权时，AI 录播结果通过媒体通道播放 */
    val speakerMode: Boolean = false,
    /** 用户选了普通模式（不走 Shizuku） */
    val forceNormal: Boolean = false,
    /** 运行模式选了 ROOT（不经 Shizuku，su 执行） */
    val rootMode: Boolean = false,
    /** 系统权限模式生效中（App 已是 priv-app 且用户选了它） */
    val privMode: Boolean = false,
    /** App 自身已被授予 MODIFY_AUDIO_ROUTING（装了系统权限模块）；为 false 时界面不显示系统权限模式 */
    val privAvail: Boolean = false,
    /** 进程内供音（模块 Zygisk 部分）可用：MICMASK_ZYGISK 环境变量 + /dev/micmask 共享通道 */
    val zygAvail: Boolean = false,
    /** 用户开启了进程内供音 */
    val zygMode: Boolean = false,
    val zygTargets: Set<String> = emptySet(),
    /** 进程内供音的目标应用白名单 */
    val shareAudioAsk: List<Uri> = emptyList(),
    /** round10：白名单里正在运行、加入白名单前就已启动的应用（需重启才生效） */
    val zygRestart: List<String> = emptyList(),
    /** 录播（外放模式）：转换中 / 进度 / 结果 */
    val clipBusy: Boolean = false,
    val clipStage: String = "",
    val clipProgress: Float = 0f,
    val clipFile: File? = null,
    val clipPlaying: Boolean = false,
    /** 耳返 / 实时试听 */
    val liveMonitor: Boolean = false,
    val aiPitch: LivePitch = LivePitch(),
    /** 输出音量增益 dB（实时变声），AI / 普通各一份 */
    val aiGain: Float = 0f,
    val hubertSource: HubertSource = HubertSource.BUILTIN,
    val rmvpeCustom: Boolean = false,
    /** AI 实时高级：档位 0 自动/1 标准/2 省电、静音门限 dB、特征/合成线程 */
    val aiTier: Int = 0,
    val aiGate: Float = LiveRvc.GATE_DB,
    val aiFeatTh: Int = 3,
    val aiSynTh: Int = 4,
    val liveFloat: Boolean = false,
    val previewLeft: Int = 0,
    /** 录制预览阶段：0 空闲 1 录制中 2 转换中（等变声尾巴） 3 播放中；previewLeft 在 3 时是剩余秒数 */
    val previewPhase: Int = 0,
)

const val GAIN_MIN = -24f
const val GAIN_MAX = 24f

class MainViewModel(app: Application) : AndroidViewModel(app) {

    companion object {
        /** phone15：音色导出包里的说明文件名 */
        const val VOICE_MANIFEST = "micmask-voice.json"
        /** 测速配置口径代号（与 RvcCalSettings 的 s3 / RvcTuner.CAL_LOGIC_PINNED 同步变）；变了启动时清一次旧测速摘要 */
        const val CAL_EPOCH = "s3-cal2"
        /** 文件变声最长时长（秒）：整段推理内存随时长涨，超了解码前就拦 */
        const val MAX_FILE_SEC = 600
        /** round10 分享分流：模型文件（与原模型导入识别的一致）/ 普通音频 / 其它已知非音频后缀 */
        val SHARE_MODEL_EXT = setOf("onnx", "zip", "index", "bin", "pth")
        val SHARE_AUDIO_EXT = setOf("mp3", "wav", "m4a", "ogg", "oga", "opus", "flac", "aac", "amr", "wma", "3gp", "3ga", "mp4", "webm", "mka", "aif", "aiff", "caf", "slk", "silk")
        val SHARE_KNOWN_OTHER = setOf("txt", "json", "pdf", "apk", "jpg", "jpeg", "png", "gif", "webp", "doc", "docx", "7z", "rar")
        /** 结果历史保留条数（App 内副本，LRU） */
        const val MAX_RESULTS = 30
        @Volatile var current: MainViewModel? = null
        /** 不内置任何模型仓库：用户在设置里填自己有权使用的仓库 */
        const val DEFAULT_REPO = ""
        /** 仓库列表：新键 repos（JSON），没有就沿用 alpha41 的 repoUrls 或更早的单个 repoUrl */
        fun loadRepos(ctx: android.content.Context): List<RepoEntry> {
            val sp = Prefs.main(ctx)
            sp.getString("repos", null)?.let { js -> runCatching {
                val a = org.json.JSONArray(js)
                return (0 until a.length()).map { a.getJSONObject(it) }
                    .map { RepoEntry(it.optString("url"), it.optString("name"), it.optBoolean("on", true)) }.filter { it.url.isNotBlank() }
            } }
            val l = sp.getString("repoUrls", null)?.split('\n') ?: listOf(sp.getString("repoUrl", null).orEmpty())
            return l.map { it.trim() }.filter { it.isNotEmpty() }.distinct().map { RepoEntry(it) }
        }
    }

    private val ctx: Context get() = getApplication()

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private data class FileModelVersion(val file: File, val length: Long = file.length(), val stamp: Long = file.lastModified())
    private data class FileEngineSettings(
        val voice: String?, val model: FileModelVersion, val index: FileModelVersion?, val threads: Int,
    )
    private var engine: VcEngine? = null
    private var fileEngineSettings: FileEngineSettings? = null
    private var fileJob: Job? = null
    internal val cover = CoverProject(ctx, viewModelScope,
        blocked = { rendering ->
            _state.value.let { it.busy || it.recording || it.loadingEngine || (rendering && it.importing) }
        },
        releaseFileEngine = {
            val previous = engine
            if (previous != null) {
                engine = null
                fileEngineSettings = null
                _state.value = _state.value.copy(engineLoaded = false, engineLog = "")
                withContext(Dispatchers.IO) { previous.close() }
            }
        }, toast = ::toast, share = ::shareResult)
    // 源文件供文件变声两条链路复用，分轨不能使用已下混的 pending16k。
    private var pendingSrc: Uri? = null
    private var pending16k: FloatArray? = null
        set(v) { field = v; _srcWave.value = v?.let { AudioIo.waveOf(it) } }
    /** 文件变声输入的波形缩略图 */
    private val _srcWave = MutableStateFlow<FloatArray?>(null)
    val srcWave: StateFlow<FloatArray?> = _srcWave.asStateFlow()

    private val recorder = Recorder(app)

    private val prefs = Prefs.main(ctx)
    private val _postFx = MutableStateFlow(PostFxConfig.decode(prefs.all[PostFxConfig.PREF_KEY] as? String))
    val postFx: StateFlow<PostFxSettings> = _postFx.asStateFlow()

    init {
        com.taocrypt.micmask.inject.MicInjector.tunePostFx = PostFxConfig.encode(_postFx.value)
        calEpochCleanup()
        viewModelScope.launch(Dispatchers.IO) {
            ctx.getSystemService(android.app.NotificationManager::class.java)?.let { manager ->
                LegacyFeatureData.notificationChannels.forEach { manager.deleteNotificationChannel(it) }
            }
            val remaining = LegacyFeatureData.removeFiles(ctx.filesDir, ctx.cacheDir, ctx.getExternalFilesDirs(null).filterNotNull())
            if (remaining.isNotEmpty()) L.w("旧版数据清理未完成：${remaining.joinToString()}")
        }
        // 开始实时变声时引擎会测速/读缓存，把结果记到当前音色上（自动降档的临时结果不记）
        com.taocrypt.micmask.inject.MicInjector.onBench = { r ->
            val v = _state.value.liveVoice
            // 「声码器准备中」是热切换音色后的临时摘要（ORT 整图先出声），等 NEON/NPU 换上后的最终摘要再记
            if (v.isNotEmpty() && !r.contains("自动") && !r.contains("准备中") && _state.value.voicePending.isEmpty()) {
                ctx.getSharedPreferences("live", 0).edit().putString("bench_$v", r).apply()
                _state.value = _state.value.copy(liveBench = r)
            }
        }
        // round7 R1：注入进程报推理加载卡住 → 重启注入进程并重新开始 AI 变声（只自动重来一次，连续卡住就停下提示）
        com.taocrypt.micmask.inject.MicInjector.onEngineStuck = {
            if (_state.value.liveOn) {
                val again = System.currentTimeMillis() - lastStuckMs < 120_000L
                lastStuckMs = System.currentTimeMillis()
                L.w("UI 推理加载卡住：重启注入进程${if (again) "（2 分钟内第二次，不再自动重开变声）" else "并重新开始变声"}")
                _state.value = _state.value.copy(liveOn = false, liveMsg = tr("推理卡住，正在重启注入服务…"))
                Thread {
                    com.taocrypt.micmask.inject.MicInjector.recycleStuck(ctx, "推理加载卡住，App 自动重启注入进程")
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        LiveService.stop(ctx)
                        if (!again && !_state.value.liveOn) toggleLive()
                        else _state.value = _state.value.copy(liveMsg = tr("推理多次卡住，已停止：请在设置里「停止注入」后重试，并导出日志反馈"))
                    }
                }.start()
            }
        }
        // alpha.32：shell 没有 MODIFY_AUDIO_ROUTING（ROM 不允许 Shizuku / adb 注入）→ 弹说明；之后同设备同模式点开始直接弹，不再启动注入
        com.taocrypt.micmask.inject.MicInjector.onShellNoRoute = {
            _state.value = _state.value.copy(shellNoRouteAsk = true)
        }
        // alpha.32：第三方 Shizuku 兼容版。刚识别到 → 提示再点一次（下次改用自启）；自启也不行 → 弹说明
        com.taocrypt.micmask.inject.MicInjector.onShizukuCompat = { blocked ->
            _state.value = if (blocked) _state.value.copy(shizukuCompatAsk = true)
                else _state.value.copy(liveMsg = tr("检测到第三方 Shizuku 兼容版：已改用自启方式启动注入进程，请再点一次开始"))
        }
        // 外放回音（两台外放、同时开麦 → 对方声音被收进麦克风再变声送回、越来越尖）：每次变声最多提示一次，可「不再提示」
        com.taocrypt.micmask.inject.MicInjector.onEchoRisk = {
            if (prefs.getBoolean("echo_hint_off", false)) L.i("UI 外放回音提示：已设「不再提示」，不弹")
            else {
                L.i("UI 外放回音提示")
                // 弹窗只在 App 前台可见；Toast 在悬浮窗 / 后台也能看到
                _state.value = _state.value.copy(echoAsk = true, toast = tr("外放回音：对方声音被麦克风收进去再变声送回（越来越尖）。请戴耳机，或关闭耳返、调高静音门限"))
            }
        }
        // round7 N14：模型文件损坏（ORT 解析失败）→ 本机这份改名 .bad，基础模型弹「缺基础模型」引导重新下载
        com.taocrypt.micmask.inject.MicInjector.onModelCorrupt = onModelCorrupt@ { name ->
            if (name == ModelStore.HUBERT && HubertStore.source(ctx) != HubertSource.LEGACY) {
                if (HubertStore.source(ctx) == HubertSource.BUILTIN) {
                    HubertStore.file(ctx, HubertSource.BUILTIN)?.delete()
                    reimportModels()
                } else toast(tr("自定义 HuBERT 读取失败，请重新导入或切回内置模型"))
                return@onModelCorrupt
            }
            if (name == ModelStore.RMVPE) {
                if (RmvpeStore.usesCustom(ctx)) {
                    toast(tr("自定义 RMVPE 读取失败，请重新导入或切回内置模型"))
                    return@onModelCorrupt
                }
                if (RmvpeStore.hasBundled(ctx)) {
                    RmvpeStore.deleteExtracted(ctx)
                    reimportModels()
                    return@onModelCorrupt
                }
            }
            val f = ModelStore.locate(ctx, name)
            val ok = f?.let { runCatching { it.renameTo(File(it.path + ".bad")) }.getOrDefault(false) } ?: false
            L.w("UI 模型文件损坏：$name ${if (f == null) "（本机找不到这个文件）" else if (ok) "已改名 ${f.name}.bad" else "改名失败"}")
            val base = name == ModelStore.HUBERT || name == ModelStore.RMVPE
            _state.value = _state.value.copy(toast = tr("模型文件损坏：{0}，请从模型仓库重新下载", name), baseMissDialog = base || _state.value.baseMissDialog)
            runCatching { refreshModels() }
        }
        com.taocrypt.micmask.inject.MicInjector.forceNormal = prefs.getBoolean("force_normal", false)
        com.taocrypt.micmask.inject.MicInjector.rootMode = prefs.getBoolean("root_mode", false)
        val privAvail = com.taocrypt.micmask.inject.MicInjector.privGranted(ctx)
        if (privAvail) {
            // 第一次检测到系统权限（刚刷模块）且没选普通模式：自动切到系统权限模式；之后以用户选择为准
            if (!prefs.contains("priv_mode") && !com.taocrypt.micmask.inject.MicInjector.forceNormal) {
                prefs.edit().putBoolean("priv_mode", true).apply()
                L.i("检测到系统权限（MODIFY_AUDIO_ROUTING 已授予），自动启用系统权限模式")
            }
            com.taocrypt.micmask.inject.MicInjector.privMode = prefs.getBoolean("priv_mode", false) && !com.taocrypt.micmask.inject.MicInjector.forceNormal
        }
        if (com.taocrypt.micmask.inject.MicInjector.rootMode && !com.taocrypt.micmask.inject.MicInjector.forceNormal && !com.taocrypt.micmask.inject.MicInjector.privMode)
            Thread { com.taocrypt.micmask.inject.MicInjector.checkRoot(); android.os.Handler(android.os.Looper.getMainLooper()).post { refreshInjectState() } }.start()
        // 进程内供音（模块 Zygisk 部分）：第一次检测到可用自动开启（白名单默认空，选了目标应用才真正生效）；之后以用户选择为准
        val zygAvail = com.taocrypt.micmask.inject.MicInjector.zygAvailable()
        if (zygAvail && !prefs.contains("zyg_mode")) {
            prefs.edit().putBoolean("zyg_mode", true).apply()
            L.i("检测到 MicMask 模块的进程内供音（Zygisk ${com.taocrypt.micmask.inject.MicInjector.zygiskVersion()}），自动开启；选择目标应用后生效")
        }
        com.taocrypt.micmask.inject.MicInjector.zygMode = prefs.getBoolean("zyg_mode", false)
        com.taocrypt.micmask.inject.MicInjector.zygTargets = prefs.getStringSet("zyg_targets", emptySet())?.toSet() ?: emptySet()
        com.taocrypt.micmask.inject.MicInjector.zygModuleMismatch?.let { L.w("MicMask 模块：$it（status: ${com.taocrypt.micmask.inject.ShmSink.status().replace('\n', ' ')}）") }
        if (com.taocrypt.micmask.inject.MicInjector.zygMode && !zygAvail) L.w("进程内供音已开启但不可用：${com.taocrypt.micmask.inject.MicInjector.zygUnavailableWhy()}，变声时回退 AudioPolicy 注入")
        if (zygAvail) Thread { com.taocrypt.micmask.inject.MicInjector.pushZygTargets()?.let { L.w("进程内供音：同步白名单失败：$it") } }.start()
        // round11：旧版选的白名单没有「加入时刻」→ 记为 0（时刻未知，按已生效处理，不提示重启；只有之后新加入且未接入的目标才提示）
        run { val m = zygAddedAt(); val miss = com.taocrypt.micmask.inject.MicInjector.zygTargets - m.keys; if (miss.isNotEmpty()) { miss.forEach { m[it] = 0L }; saveZygAddedAt(m) } }
        _state.value = _state.value.copy(zygAvail = zygAvail, zygMode = com.taocrypt.micmask.inject.MicInjector.zygMode, zygTargets = com.taocrypt.micmask.inject.MicInjector.zygTargets)
        // round11：开着进程内供音、模块却与 App 不一致 → 启动时提示一次
        if (com.taocrypt.micmask.inject.MicInjector.zygMode) com.taocrypt.micmask.inject.MicInjector.zygModuleMismatch?.let { _state.value = _state.value.copy(toast = it) }
        com.taocrypt.micmask.inject.MicInjector.recCompat = prefs.getBoolean("rec_compat", false)
        com.taocrypt.micmask.inject.MicInjector.loadScope(prefs)
        // exitstuck：上一个 App 进程（被一键清理 / 强停）留下的注入进程是孤儿，启动时检查并清理
        com.taocrypt.micmask.inject.MicInjector.startupSweep(ctx)
        _state.value = _state.value.copy(forceNormal = com.taocrypt.micmask.inject.MicInjector.forceNormal, rootMode = com.taocrypt.micmask.inject.MicInjector.rootMode,
            privMode = com.taocrypt.micmask.inject.MicInjector.privMode, privAvail = privAvail)
        // Toast 由 ViewModel 直接用系统 Toast 弹出：App 在后台（悬浮窗操作）时也能看到
        viewModelScope.launch {
            _state.collect { st -> st.toast?.let { msg ->
                android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
                _state.value = _state.value.copy(toast = null)
            } }
        }
        _state.value = _state.value.copy(liveAec = ctx.getSharedPreferences("live", 0).getBoolean("aec", true), liveBench = "",
            repos = loadRepos(ctx), repoUrl = loadRepos(ctx).firstOrNull { it.on }?.url ?: DEFAULT_REPO)
        refreshVoices()

        val s = _state.value
        _state.value = s.copy(
            fileVoice = prefs.getString("file_voice", null),
            filePitch = LivePitch(readPitchPref(), readPitchCurve("file_pitch_curve")).normalized(),
            fileGain = prefs.getFloat("file_gain", 0f).coerceIn(GAIN_MIN, GAIN_MAX),
            filePostFx = PostFxConfig.decode(prefs.getString("file_post_fx", null)),
            indexRate = prefs.getFloat("indexRate", 0.3f),
            protect = prefs.getFloat("protect", 0.33f),
            sid = prefs.getInt("sid", 0),
            overlap = prefs.getInt("overlap", 64),
            useIndex = prefs.getBoolean("useIndex", true),
            threads = prefs.getInt("threads", 0),
            liveTargets = prefs.getString(LegacyFeatureData.LIVE_TARGETS, null) ?: com.taocrypt.micmask.inject.MicInjector.DEFAULT_TARGET,
        )
        loadAiSettings()
        current = this
        runCatching { restoreLiveFloat() }
        refreshInjectState()
        refreshModels()
        // 全量包：首次启动把 APK 里的模型解包到工作目录，用户装完即用。
        // 轻量包 assets 里没有 models/，这里会立刻返回。
        startAutoImport()
        restoreLastRecording()
        autoRunIfRequested()
        viewModelScope.launch {
            recorder.state.collect { r ->
                _state.value = _state.value.copy(
                    recording = r.recording,
                    recElapsedMs = r.elapsedMs,
                    recLevel = r.level,
                    recPeakLevel = r.peakLevel,
                    recSampleRate = r.sampleRate,
                )
            }
        }
    }

    // ------------------------------------------------ 首次启动自动导入模型

    /**
     * 在后台释放 APK 里打包的模型。
     *
     * 放在后台 IO 线程 —— 910 MB 的拷贝，UI 线程会直接 ANR。
     * 已存在且大小一致的文件会跳过，所以第二次启动是一瞬间的事。
     */
    private fun startAutoImport() {
        if (!ModelStore.hasBundledModels(ctx)) return
        if (_state.value.importing) return

        viewModelScope.launch {
            _state.value = _state.value.copy(importing = true, importDone = 0,
                importTotal = 0, importName = tr("正在准备…"))
            val copied = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    ModelStore.ensureExtractedFromAssets(ctx) { d, t, n ->
                        _state.value = _state.value.copy(
                            importDone = d, importTotal = t, importName = n)
                    }
                }.getOrElse { t ->
                    L.w("自动导入模型失败：${t.message}")
                    -1
                }
            }
            L.i("自动导入完成：copied=$copied")
            _state.value = _state.value.copy(importing = false, importName = "")
            refreshModels()
            if (copied > 0) {
                _state.value = _state.value.copy(toast = tr("模型已自动导入完成（{0} 个文件）", copied))
            } else if (copied < 0) {
                _state.value = _state.value.copy(error = tr("模型自动导入失败，请检查存储空间后重试"))
            }
        }
    }

    /**
     * 从手机里选模型导入：可以选模型 zip 包，也可以直接多选那几个 .onnx/.bin。
     * 只认 ModelStore 里的四个文件名，写到内部私有目录（先写 .part 再改名）。
     */
    private var compat = 0
    private val importAliases = java.util.concurrent.ConcurrentHashMap<String, String>()
    private var compatErr: String? = null
    private var pthOk = 0
    private var idxOk = 0
    /** 本次导入每个 .index 的向量条数，拼进导入完成提示 */
    private val idxNotes = mutableListOf<String>()
    fun importModelFiles(uris: List<Uri>) {
        if (uris.isEmpty() || _state.value.importing) return
        val known0 = (ModelStore.required + ModelStore.optional + ModelStore.FCPE).toSet()
        // phone15：音色的检索索引（<音色>_stream_index.bin）也认，导出包里带着它（以前只能经 .index 转换得到）
        val known = object : AbstractSet<String>() { override val size get() = known0.size; override fun iterator() = known0.iterator(); override fun contains(element: String) = element in known0 || ModelStore.VOICE_RE.matches(element) || ModelStore.INDEX_RE.matches(element) }
        // 浏览器/网盘重复下载会把文件改名成「hubert_dyn8 (1).onnx」「rmvpe_q8-1.onnx」等，按基础文件名认回来
        val dupSuffix = Regex("""(?:\s*[（(]\d{1,3}[)）]|[-_ ]\d{1,3}|\s+copy)$""", RegexOption.IGNORE_CASE)
        fun canon(name: String): String {
            if (name in known) return name
            val ext = name.substringAfterLast('.', "")
            val stem = name.substringBeforeLast('.')
            val cand = (stem.replace(dupSuffix, "") + if (ext.isEmpty()) "" else ".$ext").trim()
            return known0.firstOrNull { it.equals(cand, ignoreCase = true) || it.equals(name, ignoreCase = true) }
                ?.also { if (it != name) L.i("导入：$name 按 $it 识别") } ?: name
        }
        viewModelScope.launch {
            _state.value = _state.value.copy(importing = true, importDone = 0,
                importTotal = known.size, importName = tr("正在读取…"))
            val result = kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching {
                    val dir = ModelStore.internalDir(ctx).also { it.mkdirs() }
                    var n = 0
                    compat = 0; compatErr = null; pthOk = 0; idxOk = 0; idxNotes.clear(); importAliases.clear()
                    val pthVids = ArrayList<String>(); val indexUris = ArrayList<Pair<Uri, String>>(); var pthTried = 0
                    fun save(name: String, input: java.io.InputStream) {
                        _state.value = _state.value.copy(importName = name)
                        val dst = File(dir, name)
                        writeAtomic(dst) { tmp ->
                            tmp.outputStream().use { input.copyTo(it, 1 shl 20) }
                            if (name.endsWith(".onnx", true)) ModelCheck.onnxProblem(tmp)?.let { why ->
                                L.w("导入：$name 校验失败（$why，${tmp.length()} 字节）")
                                throw java.io.IOException(tr("{0} 文件不完整或已损坏，请从模型仓库重新下载", name))
                            }
                        }
                        ModelStore.externalDir(ctx).let { File(it, name).delete() }
                        n++
                        _state.value = _state.value.copy(importDone = n)
                    }
                    for (u in uris) {
                        val disp = queryName(u) ?: u.lastPathSegment.orEmpty()
                        val base = canon(disp.substringAfterLast('/'))
                        if (base.lowercase().endsWith(".zip")) {
                            ctx.contentResolver.openInputStream(u)!!.use { raw ->
                                java.util.zip.ZipInputStream(raw.buffered(1 shl 20)).use { z ->
                                    while (true) {
                                        val e = z.nextEntry ?: break
                                        val en = canon(e.name.substringAfterLast('/'))
                                        if (!e.isDirectory && en == VOICE_MANIFEST) {
                                            // phone15：音色导出包的说明文件 → 记下显示名，导入完套上（本机已起过名的不覆盖）
                                            runCatching {
                                                val j = org.json.JSONObject(String(z.readBytes().let { b -> if (b.size > 65536) b.copyOf(65536) else b }, Charsets.UTF_8))
                                                val vid = j.optString("voice"); val nm = j.optString("name")
                                                if (vid.isNotBlank() && nm.isNotBlank()) importAliases[vid] = nm
                                            }
                                        } else if (!e.isDirectory && en in known) save(en, z)
                                    }
                                }
                            }
                        } else if (base in known) {
                            ctx.contentResolver.openInputStream(u)!!.use { save(base, it) }
                        } else if (base.lowercase().endsWith(".onnx")) {
                            // 兼容模式：w-okada voice-changer 导出的 RVC ONNX，先落盘检查再改名成 <音色>_stream_compat.onnx
                            val tmp = File(dir, "compat_import.part")
                            _state.value = _state.value.copy(importName = base)
                            ctx.contentResolver.openInputStream(u)!!.use { i -> tmp.outputStream().use { i.copyTo(it, 1 shl 20) } }
                            val why = ModelStore.checkCompatOnnx(tmp)
                            if (why != null) { tmp.delete(); L.w("兼容导入 $base 失败：$why"); compatErr = "$base：$why"; continue }
                            val vid = base.substringBeforeLast('.').replace(Regex("[^\\p{L}\\p{N}-]+"), "_").replace("_stream", "").trim('_').ifEmpty { "compat" }
                            val dst = File(dir, "${vid}_stream_compat.onnx")
                            dst.delete()
                            if (!tmp.renameTo(dst)) throw java.io.IOException(tr("改名失败：{0}", dst.name))
                            L.i("兼容模式导入 $base → ${dst.name}")
                            n++; compat++
                            _state.value = _state.value.copy(importDone = n)
                        } else if (base.lowercase().endsWith(".pth")) {
                            // 手机直接导入 RVC .pth：模板 + 权重配方 + 校准量化（PthConvert），生成标准档/省电档两个流式模型
                            pthTried++
                            val why = runCatching { PthConvert.run(ctx, u, base) { s -> _state.value = _state.value.copy(importName = "$base · $s") } }
                                .fold({ n += 2; pthOk++; pthVids += it; _state.value = _state.value.copy(importDone = n); null }, { L.e("pth 导入 $base 失败", it); it.message ?: it.toString() })
                            if (why != null) compatErr = "$base：$why"
                        } else if (base.lowercase().endsWith(".index")) {
                            indexUris += u to base   // 等 .pth 都转完再配对音色
                        } else {
                            L.w("跳过不认识的文件：$base")
                        }
                    }
                    for ((u, base) in indexUris) {
                        if (pthTried > 0 && pthVids.isEmpty()) continue   // 同批的 .pth 失败了，索引不要挂到别的音色上；错误已由 .pth 报出
                        val v = IndexConvert.pickVoice(ctx, base, pthVids)
                        if (v == null) { compatErr = listOfNotNull(compatErr, tr("{0}：不知道属于哪个音色，请和 .pth 一起导入，或把文件名改成含音色名", base)).joinToString("；"); continue }
                        _state.value = _state.value.copy(importName = tr("{0} · 转换检索索引", base))
                        runCatching { IndexConvert.run(ctx, u, v) }
                            .onSuccess { inf -> n++; idxOk++; _state.value = _state.value.copy(importDone = n)
                                idxNotes += tr("{0} 已转换 {1} 条检索向量", base, inf.ntotal) }
                            .onFailure { L.e("index 导入 $base 失败", it); compatErr = listOfNotNull(compatErr, "$base：${it.message}").joinToString("；") }
                    }
                    n
                }
            }
            _state.value = _state.value.copy(importing = false, importName = "")
            for ((vid, nm) in importAliases) if (vid in ModelStore.voices(ctx) && ctx.getSharedPreferences("live", 0).getString("alias_$vid", null).isNullOrBlank()) {
                ModelStore.setVoiceAlias(ctx, vid, nm); L.i("导入：音色 $vid 显示名 → $nm（来自导出包）")
            }

            refreshModels()
            if (result.isSuccess && baseMissing()) { L.w("导入后仍缺基础模型（HuBERT/RMVPE），提示添加官方仓库"); _state.value = _state.value.copy(baseMissDialog = true) }
            _state.value = _state.value.copy(
                toast = result.fold(
                    { when {
                        idxOk > 0 && pthOk == 0 -> tr("已导入 {0} 个检索索引，在 AI 页「高级」可调检索比例", idxOk) + idxNotes.joinToString("") { "；$it" } + (compatErr?.let { "；" + tr("无法导入：{0}", it) } ?: "")
                        pthOk > 0 -> (if (idxOk > 0) tr("已从 .pth 生成 {0} 个音色（含检索索引）", pthOk) + idxNotes.joinToString("") { "；$it" } else tr("已从 .pth 生成 {0} 个音色（标准档+省电档）；没带 .index，检索功能不可用", pthOk)) + (compatErr?.let { "；" + tr("无法导入：{0}", it) } ?: "")
                        compat > 0 -> tr("已按兼容模式导入 {0} 个音色：录音变声可用，实时较慢只建议高性能机；用 convert_rvc.py 转成流式版会快很多", compat)
                        it > 0 -> tr("已导入 {0} 个模型文件", it)
                        compatErr != null -> tr("无法导入：{0}", compatErr)
                        else -> tr("没找到模型文件（要选模型 zip 或那几个 .onnx/.bin）")
                    } },
                    { L.e("模型导入失败", it); tr("模型导入失败：{0}", it.message) },
                )
            )
        }
    }

    private fun queryName(u: Uri): String? = runCatching {
        ctx.contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()

    /** 设置页「重新导入模型」入口：清掉半截文件后再跑一次 */
    fun reimportModels() {
        if (_state.value.importing) return
        viewModelScope.launch {
            _state.value = _state.value.copy(importing = true, importDone = 0,
                importTotal = 0, importName = tr("正在准备…"))
            val copied = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    ModelStore.ensureExtractedFromAssets(ctx) { d, t, n ->
                        _state.value = _state.value.copy(
                            importDone = d, importTotal = t, importName = n)
                    }
                }.getOrElse { -1 }
            }
            _state.value = _state.value.copy(importing = false, importName = "")
            refreshModels()
            _state.value = _state.value.copy(
                toast = when {
                    copied > 0 -> tr("已导入 {0} 个模型文件", copied)
                    copied < 0 -> tr("模型自动导入失败，请检查存储空间后重试")
                    else -> tr("模型已是最新")
                }
            )
        }
    }

    fun refreshModels() {
        val dir = ModelStore.modelDir(ctx)
        runCatching { refreshVoices() }
        val st = ModelStore.status(ctx)
        L.i("models dir=${dir.absolutePath} ready=${st.ready} " +
            st.items.joinToString(", ") { "${it.name}=${if (it.present) "${it.sizeBytes / 1048576}MB" else "缺"}" })
        _state.value = withFileModelAvailability(_state.value.copy(
            modelDir = dir.absolutePath,
            modelItems = st.items,
            modelsReady = st.ready,
            hubertSource = HubertStore.source(ctx),
            rmvpeCustom = RmvpeStore.usesCustom(ctx),
        ))
    }

    private fun withFileModelAvailability(st: UiState): UiState {
        val voice = st.fileVoice
        return if (voice == null) {
            st.copy(fileReady = st.modelsReady, fileHasIndex = st.modelItems.any { it.name == ModelStore.INDEX && it.present })
        } else {
            st.copy(fileReady = ModelStore.voiceModel(ctx, voice) != null && !baseMissing(),
                fileHasIndex = ModelStore.hasIndex(ctx, voice))
        }
    }

    fun selectFileVoice(voice: String?) {
        val st = _state.value
        if (st.busy || st.loadingEngine || st.importing || st.recording || cover.busy || voice == st.fileVoice) return
        if (voice != null && voice !in st.liveVoices) return
        prefs.edit().putString("file_voice", voice).apply()
        _state.value = withFileModelAvailability(st.copy(fileVoice = voice, error = null))
    }

    fun setFilePitch(pitch: LivePitch) {
        val next = pitch.normalized().let { it.copy(semitones = Math.round(it.semitones * 10f) / 10f) }
        if (next == _state.value.filePitch) return
        prefs.edit().putFloat("pitch", next.semitones)
            .putString("file_pitch_curve", org.json.JSONArray(next.pitchCurve).toString()).apply()
        _state.value = _state.value.copy(filePitch = next)
    }

    fun setFileGain(db: Float) {
        val gain = db.coerceIn(GAIN_MIN, GAIN_MAX)
        prefs.edit().putFloat("file_gain", gain).apply()
        _state.value = _state.value.copy(fileGain = gain)
    }

    fun updateFilePostFx(change: (PostFxSettings) -> PostFxSettings) {
        val settings = change(_state.value.filePostFx)
        prefs.edit().putString("file_post_fx", PostFxConfig.encode(settings)).apply()
        _state.value = _state.value.copy(filePostFx = settings)
    }

    private fun readPitchCurve(key: String): List<Float> = prefs.getString(key, null)?.let { raw -> runCatching {
        val json = org.json.JSONArray(raw)
        List(minOf(json.length(), LivePitch.CURVE_HZ.size)) { i -> json.optDouble(i, 0.0).toFloat() }
    }.getOrNull() }.orEmpty()
    /** 文件变调 pref：旧版存 Int，新版存 Float；读到旧整数值时原样迁移为浮点 */
    private fun readPitchPref(): Float {
        val raw = prefs.all["pitch"]
        return when (raw) {
            is Float -> raw
            is Int -> raw.toFloat().also { prefs.edit().remove("pitch").putFloat("pitch", it).apply() }
            is Long -> raw.toFloat().also { prefs.edit().remove("pitch").putFloat("pitch", it).apply() }
            else -> 0f
        }.coerceIn(-24f, 24f)
    }
    fun setIndexRate(v: Float) { prefs.edit().putFloat("indexRate", v).apply(); _state.value = _state.value.copy(indexRate = v) }
    fun setProtect(v: Float) { prefs.edit().putFloat("protect", v).apply(); _state.value = _state.value.copy(protect = v) }
    fun setSid(v: Int) { prefs.edit().putInt("sid", v).apply(); _state.value = _state.value.copy(sid = v) }
    fun setOverlap(v: Int) { prefs.edit().putInt("overlap", v).apply(); _state.value = _state.value.copy(overlap = v) }
    fun setUseIndex(v: Boolean) { prefs.edit().putBoolean("useIndex", v).apply(); _state.value = _state.value.copy(useIndex = v) }
    fun resetFileParams() {
        prefs.edit().remove("pitch").remove("file_pitch_curve").remove("file_gain").remove("file_post_fx")
            .remove("indexRate").remove("protect").remove("sid").remove("overlap").remove("useIndex").remove("threads").apply()
        _state.value = _state.value.copy(filePitch = LivePitch(), fileGain = 0f, filePostFx = PostFxSettings(),
            indexRate = 0.3f, protect = 0.33f, sid = 0, overlap = 64, useIndex = true, threads = 0)
    }
    fun setThreads(v: Int) { prefs.edit().putInt("threads", v).apply(); _state.value = _state.value.copy(threads = v) }

    fun refreshInjectState() {
        val inj = com.taocrypt.micmask.inject.MicInjector
        val txt = when {
            inj.privMode -> tr("系统权限模式（App 自带音频路由权限）") + (if (inj.binder != null) tr("，注入服务：") + inj.ping() else "")
            inj.rootMode -> if (inj.rootOk) tr("Root 已授权") + (if (inj.binder != null) tr("，注入服务：") + inj.ping() else "") else tr("Root 未授权（在 Magisk / KernelSU / APatch 里允许 MicMask）")
            !inj.shizukuRunning() -> tr("Shizuku 未运行（先装 Shizuku 并用无线调试启动）")
            !inj.shizukuPermitted() -> tr("Shizuku 已运行，未授权本 App")
            else -> tr("Shizuku 已授权") + (if (inj.binder != null) tr("，注入服务：") + inj.ping() else "")
        }
        val uids = _state.value.liveTargets.split(',', ' ', ';').filter { it.isNotBlank() }
            .joinToString { p -> val u = inj.uidOf(ctx, p.trim()); if (u < 0) tr("{0} 未安装", p.trim()) else "uid=$u" }
        _state.value = _state.value.copy(
            speakerMode = !inj.shizukuGranted(),
            injectStatus = txt + tr("\n目标：{0}", uids) + "\nAndroid ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}) ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}",
        )
    }

    fun toast(msg: String) { _state.value = _state.value.copy(toast = msg) }

    /** 无条件停止（悬浮窗/通知用）：不看状态，一律下发 DISARM */
    fun stopAll() {
        statLiveEnd()
        stopClipPlayback()
        // 用户停止：顺带清掉其他（孤儿）注入进程；没连上注入服务时（如 App 被清理后重开）结束所有注入进程
        com.taocrypt.micmask.inject.MicInjector.stopLive(ctx)
        LiveService.stop(ctx)
        _state.value = _state.value.copy(liveOn = false, liveMsg = tr("已停止"))
        L.i("UI 停止（悬浮窗）")
    }

    /** 当前是否走外放模式（无 Shizuku 授权） */
    fun speakerMode(): Boolean = !com.taocrypt.micmask.inject.MicInjector.shizukuGranted().also { g ->
        if (_state.value.speakerMode == g) _state.value = _state.value.copy(speakerMode = !g)
    }

    // 普通模式下录制并转换一段 AI 变声，使用媒体音频播放。
    private var clipEngine: LiveRvc? = null
    private var clipEngineVoice: String? = null
    private var clipPlayer: android.media.MediaPlayer? = null

    fun stopClipPlayback() {
        clipPlayer?.release()
        clipPlayer = null
        _state.value = _state.value.copy(clipPlaying = false)
    }

    private fun playClipFile() {
        val f = _state.value.clipFile ?: return
        stopClipPlayback()
        val player = android.media.MediaPlayer()
        try {
            player.setAudioAttributes(android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
            player.setDataSource(f.absolutePath)
            player.setOnCompletionListener { if (clipPlayer === it) stopClipPlayback() }
            player.setOnErrorListener { p, what, extra ->
                if (clipPlayer === p) {
                    stopClipPlayback()
                    L.w("录播播放失败：$what/$extra")
                    toast(tr("播放失败"))
                }
                true
            }
            clipPlayer = player
            player.setOnPreparedListener {
                if (clipPlayer === it) it.start()
            }
            _state.value = _state.value.copy(clipPlaying = true)
            player.prepareAsync()
        } catch (t: Exception) {
            if (clipPlayer === player) stopClipPlayback() else player.release()
            L.e("录播播放失败", t)
            toast(tr("播放失败"))
        }
    }

    fun clipStart() {
        if (_state.value.clipBusy || _state.value.recording || _state.value.importing) return
        stopClipPlayback()
        startRecording()
    }

    fun clipCancel() = cancelRecording()

    /** @param autoPlay 主页松手直接外放；悬浮窗传 false，改为手动点播放 */
    fun clipStop(autoPlay: Boolean = true) {
        if (!_state.value.recording) return
        val r = recorder.stop()
        _state.value = _state.value.copy(recording = false, recElapsedMs = 0L, recLevel = 0f)
        if (r == null) { _state.value = _state.value.copy(toast = tr("太短了，按住多说一会儿")); return }
        clipRaw = r.file.absolutePath; clipSigDone = null
        clipConvert(autoPlay = autoPlay, again = false)
    }

    private var clipRaw: String? = null
    private var clipSigDone: String? = null

    private fun clipSig(fx: PostFxSettings = postFx.value): String {
        val st = _state.value
        return "${ModelStore.currentVoice(ctx)}|${st.aiPitch}|${st.aiTier}|${st.aiGate}|${st.aiFeatTh}|${st.aiSynTh}|${aiIndex()}|${aiFormant()}|${aiFormantAlgo()}|$fx"
    }

    private fun clipStale(): Boolean =
        clipRaw?.let { File(it).exists() } == true && clipSig() != clipSigDone

    /** 悬浮窗切换音色后重新转换上次录音。 */
    fun clipReconvertIfStale() {
        val st = _state.value
        if (st.clipBusy || st.recording || st.importing || st.clipPlaying || !clipStale()) return
        clipConvert(autoPlay = false, again = true)
    }

    fun clipPlay() {
        val st = _state.value
        if (st.clipBusy || st.recording || st.importing) return
        if (clipStale()) clipConvert(autoPlay = true, again = true) else playClipFile()
    }

    private fun clipConvert(autoPlay: Boolean, again: Boolean) {
        val raw = clipRaw ?: return
        val fx = postFx.value
        val sig = clipSig(fx)
        val st0 = _state.value
        _state.value = st0.copy(clipBusy = true, clipStage = tr("读取录音"), clipProgress = 0f)
        viewModelScope.launch {
            val res = kotlinx.coroutines.withContext(Dispatchers.Default) {
                runCatching {
                    val wav = Wav.read(File(raw))
                    val pcm = micmask.core.Resampler.convert(wav.samples, wav.sampleRate, LiveRvc.SR)
                    val x = ShortArray(pcm.size) { (pcm[it] * 32768f).toInt().coerceIn(-32768, 32767).toShort() }
                    val voice = ModelStore.currentVoice(ctx) ?: throw IllegalStateException(tr("还没有音色，先在变声页下载"))
                    val tu = _state.value
                    // 档位/线程变了要换新引擎（release 后执行器不可复用）
                    clipEngine?.let { if (clipEngineVoice == voice && (it.tune(tu.aiTier, tu.aiGate, tu.aiFeatTh, tu.aiSynTh) or it.setVocoder(aiTuneVoc()))) { it.release(); clipEngine = null } }
                    val e = clipEngine?.takeIf { clipEngineVoice == voice } ?: run {
                        clipEngine?.release()
                        LiveRvc { canon -> ModelStore.locate(ctx, if (canon.startsWith(ModelStore.DEFAULT_VOICE + "_stream")) ModelStore.voiceFile(voice, canon) else canon) }
                            .also { it.pickCache = File(ctx.filesDir, "pick_clip_$voice.txt"); it.tune(tu.aiTier, tu.aiGate, tu.aiFeatTh, tu.aiSynTh); it.setVocoder(aiTuneVoc()); clipEngine = it; clipEngineVoice = voice }
                    }
                    e.indexRate = aiIndex(); e.protect = aiProtect(); e.setVocoder(aiTuneVoc())
                    e.rmsFollow = aiRms(); e.formant = aiFormant(); e.formantAlgo = aiFormantAlgo()
                    e.postFxConfig = { fx }
                    if (e.phaseLock != aiPhaseLock()) { e.phaseLock = aiPhaseLock(); e.release() }
                    e.pitchConfig = { st0.aiPitch }
                    _state.value = _state.value.copy(clipStage = tr("加载模型"))
                    e.load({ m -> _state.value = _state.value.copy(clipStage = m) })
                    _state.value = _state.value.copy(clipStage = tr("AI 变声"))
                    val y = e.offline(x) { p -> _state.value = _state.value.copy(clipProgress = p) }
                    val dir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "clips").also { it.mkdirs() }
                    dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(9)?.forEach { it.delete() }
                    val f = File(dir, "clip_${System.currentTimeMillis()}.wav")
                    var pk = 1e-6f; for (v in y) pk = maxOf(pk, kotlin.math.abs(v / 32768f))
                    micmask.core.Wav.write(f, FloatArray(y.size) { y[it] / 32768f }, LiveRvc.SR, peak = minOf(0.95f, pk))
                    f
                }
            }
            res.onSuccess { f ->
                clipSigDone = sig
                BeaconHub.event("ai_start", mapOf("tier" to _state.value.aiTier, "mode" to "normal"))
                L.i("AI 录播 → ${f.name}")
                _state.value = _state.value.copy(clipBusy = false, clipStage = "", clipFile = f,
                    toast = when {
                        autoPlay -> tr("转换完成，正在外放")
                        again -> tr("已按当前音色重新转换，点 ▶ 播放")
                        else -> tr("转换完成，点 ▶ 播放")
                    })
                if (autoPlay) playClipFile()
            }.onFailure {
                L.e("录播转换失败", it)
                _state.value = _state.value.copy(clipBusy = false, clipStage = "", toast = tr("转换失败：{0}", it.message))
            }
        }
    }

    // ---------------- 匿名统计（Beacon，未同意时空操作） ----------------
    private var liveStatAt = 0L
    private var liveStatSeq = 0

    /** ai_start：等 shell 报出录音路径（最多 15 秒）再发，取不到就不带 recPath */
    private fun statLiveStart() {
        liveStatAt = System.currentTimeMillis()
        val seq = ++liveStatSeq
        val tier = _state.value.aiTier
        val inj = com.taocrypt.micmask.inject.MicInjector
        inj.recPathNow = ""
        viewModelScope.launch {
            var n = 0
            while (n < 60 && inj.recPathNow.isEmpty() && seq == liveStatSeq) { kotlinx.coroutines.delay(250); n++ }
            BeaconHub.event("ai_start", buildMap {
                put("tier", tier); put("mode", "shizuku")
                putAll(socProps())
                inj.recPathNow.takeIf { it.isNotEmpty() }?.let { put("recPath", it) }
            })
        }
    }

    /** SoC 信息（统计用，定默认档位）：Android 12+ 有 SOC_MANUFACTURER/SOC_MODEL，否则只有 Build.HARDWARE；另带 CPU 核数 */
    private fun socProps(): Map<String, Any> = buildMap {
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            android.os.Build.SOC_MODEL.takeIf { it.isNotBlank() && it != android.os.Build.UNKNOWN }?.let { put("soc", it) }
            android.os.Build.SOC_MANUFACTURER.takeIf { it.isNotBlank() && it != android.os.Build.UNKNOWN }?.let { put("socVendor", it) }
        }
        put("hw", android.os.Build.HARDWARE)
        put("cores", Runtime.getRuntime().availableProcessors())
    }

    /**
     * 推理耗时（统计用）：从 shell 引擎的测速摘要（bench=）和最近一次运行状态（eng=）里抽数字。
     * bench 形如「[兼容模式·]标准档：每步 300ms · 特征 68ms · 合成 115ms · 负载 61%」或「省电档(自动)：每步 500ms」；
     * eng 形如「特征 70ms / 合成 120ms（预算 300ms）· 丢块 2」。取不到的字段不带。
     */
    private fun benchProps(bench: String, eng: String): Map<String, Any> = buildMap {
        fun num(src: String, re: String) = Regex(re).find(src)?.groupValues?.get(1)?.toIntOrNull()
        num(bench, "每步 (\\d+)ms")?.let { put("stepMs", it) }
        num(bench, "特征 (\\d+)ms")?.let { put("featMs", it) }
        num(bench, "合成 (\\d+)ms")?.let { put("synMs", it) }
        num(bench, "负载 (\\d+)%")?.let { put("loadPct", it) }
        if ("自动" in bench) put("autoDown", 1)
        if ("兼容模式" in bench) put("compat", 1)
        num(eng, "特征 (\\d+)ms")?.let { put("featLastMs", it) }
        num(eng, "合成 (\\d+)ms")?.let { put("synLastMs", it) }
        num(eng, "丢块 (\\d+)")?.let { put("dropped", it) }
    }

    /** ai_stop：时长（秒）、断流次数（shell 状态 under=，取不到不带）；同一次只发一回 */
    private fun statLiveEnd() {
        val t0 = liveStatAt
        if (t0 == 0L) return
        liveStatAt = 0L; liveStatSeq++
        val inj = com.taocrypt.micmask.inject.MicInjector
        val under = inj.underNow
        val bench = inj.benchNow; val eng = inj.engState
        BeaconHub.event("ai_stop", buildMap {
            put("sec", ((System.currentTimeMillis() - t0) / 1000L).coerceAtLeast(0L))
            if (under >= 0) put("underruns", under)
            putAll(socProps())
            putAll(benchProps(bench, eng))
        })
    }

    @Volatile private var lastStuckMs = 0L
    fun toggleLive() {
        val inj = com.taocrypt.micmask.inject.MicInjector
        if (!inj.liveOn && !_state.value.liveOn && speakerMode()) {
            L.w("UI 开始变声被拒：未授权 Shizuku / 外放录播模式")
            toast(tr("未授权 Shizuku：当前为录播模式，在变声页按住按钮录一句"))
            return
        }
        if (inj.liveOn || _state.value.liveOn) {
            statLiveEnd()
            inj.stopLive(ctx)
            // 推理在 shell 进程，随 DISARM 停止
            LiveService.stop(ctx)
            _state.value = _state.value.copy(liveOn = false, liveMsg = tr("已停止"))
            return
        }
        if (_state.value.importing) return
        // Beacon 阻断公告（停服维护等）生效期间不允许开始新的变声；已在变声中的不打断，停止后再弹阻断弹窗
        com.taocrypt.micmask.BeaconHub.blockingNotice()?.let { n ->
            L.i("阻断公告 #${n.id} 生效中，不开始变声")
            _state.value = _state.value.copy(toast = tr("暂停使用：{0}", n.title.ifBlank { tr("公告") }))
            return
        }
        // alpha.32：已记住这台手机的 shell 没有音频路由权限（同设备 + 同授权模式 + 同版本）→ 直接弹说明，不启动注入，日志只记这一行
        if (inj.shellRouteBlocked(ctx)) {
            L.i("UI 开始变声被拒：已记住本机系统不允许 shell 注入麦克风（${inj.routeGateMode()}），直接弹说明")
            _state.value = _state.value.copy(liveMsg = tr("启动失败：{0}", tr("这台手机的系统不允许 Shizuku / adb 注入麦克风")), shellNoRouteAsk = true)
            return
        }
        // alpha.32：已记住本机是第三方 Shizuku 兼容版且自启也不行 → 直接弹说明，不启动注入，日志只记这一行
        if (inj.shizukuCompatBlocked(ctx)) {
            L.i("UI 开始变声被拒：已记住本机装的是第三方 Shizuku 兼容版（自启也不行），直接弹说明")
            _state.value = _state.value.copy(liveMsg = tr("启动失败：{0}", tr("当前 Shizuku 不是官方版")), shizukuCompatAsk = true)
            return
        }
        // 2.1.1：性能测试的线程寻优还在后台跑 → 不和测速抢注入进程：请求停止寻优，测完手上这一组后自动开始
        if (threadTune.deferStart()) {
            L.i("UI 开始变声：线程寻优进行中，先结束寻优再开始")
            _state.value = _state.value.copy(liveMsg = tr("正在结束后台线程寻优，测完当前这组后自动开始变声…"))
            return
        }
        val src = if (_state.value.liveAec) android.media.MediaRecorder.AudioSource.VOICE_COMMUNICATION else android.media.MediaRecorder.AudioSource.MIC
        if (!scopeAuto() && whitelist().isEmpty()) L.i("UI 白名单为空：只做本机试听（目标=自身）")
        Thread { runCatching { com.taocrypt.micmask.inject.MicInjector.auditPlayAudio() } }.start()
        if ((aiVocoder() == 3 || aiHubNpu()) && npuArch() != null && !npuInstalled()) L.w("UI 开始实时变声：已选 NPU，但 NPU 组件不在（可能被清理软件删除），本次用 CPU；请在 AI 页「高级」重新下载")
        L.i("UI 开始实时变声：录音=${if (_state.value.liveAec) "通话(回声消除)" else "原始麦克风"} 音高=${_state.value.aiPitch} 目标=${if (scopeAuto()) "自动识别" else _state.value.liveTargets}")
        _state.value = _state.value.copy(liveOn = true, liveMsg = tr("启动中…"))
        val cb: (String) -> Unit = { msg ->
            val ended = msg.startsWith("已停止") || msg.contains("失败") || msg.startsWith("缺") || msg.startsWith("没找到") || msg.contains("Shizuku") ||
                msg.startsWith("Stopped") || msg.contains("fail", true) || msg.startsWith("Missing") || msg.startsWith("Not found") || msg.startsWith("Couldn't find")
            _state.value = _state.value.copy(liveOn = inj.liveOn || !ended, liveMsg = msg,
                livePerf = if (ended) "" else inj.perfLine, livePerfDetail = if (ended) "" else inj.perfDetail)
            if (ended && !inj.liveOn) statLiveEnd()
        }
        if (!LiveRvc.modelPresent(ctx)) {
            L.w("开始 AI 变声：缺流式合成器模型（没有可用音色），不启动")   // round7 N14：拒绝启动也落日志
            _state.value = _state.value.copy(liveOn = false, liveMsg = tr("缺流式合成器模型，请先在模型页下载或导入实时模型包"))
            return
        }
        if (baseMissing()) {
            L.w("开始 AI 变声：缺基础模型（HuBERT/RMVPE）")
            _state.value = _state.value.copy(liveOn = false, liveMsg = tr("缺基础模型：请先添加官方模型仓库并下载任意一个音色"), baseMissDialog = true)
            return
        }
        stopClipPlayback()
        LiveService.onStop = { stopAll() }
        LiveService.start(ctx, liveTarget(), { _state.value.aiPitch }, src, cb)
        statLiveStart()
        if (_state.value.liveMonitor) viewModelScope.launch {
            repeat(60) { if (inj.liveOn) { kotlinx.coroutines.delay(800); inj.setMonitor(true); return@launch }; kotlinx.coroutines.delay(250) }
        }
    }

    /** 白名单为空时用自身包名占位，变声只用于本机试听/耳返 */
    private fun liveTarget(): String = _state.value.liveTargets.ifBlank { ctx.packageName }


    /** 分享模型仓库：系统分享面板，文字格式见 RepoShare */
    fun shareRepo(r: RepoEntry) {
        val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
            .putExtra(android.content.Intent.EXTRA_TEXT, com.taocrypt.micmask.repo.RepoShare.format(r.name, r.url, I18n.english))
        ctx.startActivity(android.content.Intent.createChooser(i, tr("分享模型仓库")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    fun copyRepo(r: RepoEntry) {
        ctx.getSystemService(android.content.ClipboardManager::class.java)
            ?.setPrimaryClip(android.content.ClipData.newPlainText("MicMask", com.taocrypt.micmask.repo.RepoShare.format(r.name, r.url, I18n.english)))
        _state.value = _state.value.copy(toast = tr("已复制"))
    }
    /** 添加仓库弹窗打开时读剪贴板，判断要不要自动填（规则见 RepoShare.clipFill） */
    fun repoClipFill(): com.taocrypt.micmask.repo.RepoShare.Fill {
        val text = runCatching { ctx.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip
            ?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString() }.getOrNull()
        return com.taocrypt.micmask.repo.RepoShare.clipFill(text, _state.value.repos.map { it.url })
    }
    fun setAiGain(db: Float) {
        val gain = db.coerceIn(GAIN_MIN, GAIN_MAX)
        _state.value = _state.value.copy(aiGain = gain)
        prefs.edit().putFloat("ai_gain", gain).apply()
        com.taocrypt.micmask.inject.MicInjector.setOutputGain(gain)
    }

    fun updatePostFx(change: (PostFxSettings) -> PostFxSettings) {
        val current = _postFx.value
        val settings = change(current)
        if (settings == current) return
        val encoded = PostFxConfig.encode(settings)
        prefs.edit().putString(PostFxConfig.PREF_KEY, encoded).apply()
        _postFx.value = settings
        val injector = com.taocrypt.micmask.inject.MicInjector
        injector.tunePostFx = encoded
        if (injector.liveOn) viewModelScope.launch(Dispatchers.IO) { injector.pushTune() }
    }

    private fun loadAiSettings() {
        val gain = prefs.getFloat("ai_gain", 0f).coerceIn(GAIN_MIN, GAIN_MAX)
        val legacyMode = if (prefs.getBoolean("ai_adaptive_female_pitch", false)) 1 else 0
        // 没有存过半音值的旧设置用原模式的基准值。
        val defaultSemitones = when (prefs.getInt("ai_pitch_mode", legacyMode)) {
            1 -> 12f
            2 -> -12f
            else -> 0f
        }
        val pitch = LivePitch(prefs.getFloat("ai_semis", defaultSemitones), readPitchCurve("ai_pitch_curve")).normalized()
        _state.value = _state.value.copy(aiPitch = pitch, aiGain = gain,
            liveMonitor = prefs.getBoolean("monitor", false), aiTier = prefs.getInt("ai_tier", 0), aiGate = migrateGate(),
            aiFeatTh = prefs.getInt("ai_feat_th", 3), aiSynTh = prefs.getInt("ai_syn_th", 4))
        com.taocrypt.micmask.inject.MicInjector.setOutputGain(gain)
        syncTune()
    }

    /** alpha.6：默认门限 -50 → -60，上限 -40。旧默认 -50 跟着改；高于 -40 的压到 -40（只迁移一次） */
    private fun migrateGate(): Float {
        var g = prefs.getFloat("ai_gate", LiveRvc.GATE_DB)
        if (!prefs.getBoolean("ai_gate_v2", false)) {
            val old = g
            if (g == -50f) g = LiveRvc.GATE_DB
            g = g.coerceIn(-80f, LiveRvc.GATE_MAX)
            prefs.edit().putFloat("ai_gate", g).putBoolean("ai_gate_v2", true).apply()
            if (old != g) L.i("静音门限迁移：${old}dB → ${g}dB")
        }
        return g.coerceIn(-80f, LiveRvc.GATE_MAX)
    }
    private fun syncTune() {
        val st = _state.value; val inj = com.taocrypt.micmask.inject.MicInjector
        inj.tuneTier = st.aiTier; inj.tuneGate = st.aiGate; inj.tuneFeat = st.aiFeatTh; inj.tuneSyn = st.aiSynTh
        inj.tunePin = prefs.getBoolean("ai_pin", true)
        inj.tuneIdx = aiIndex()
        inj.tuneProtect = aiProtect()
        inj.tuneAdpf = aiAdpfTight()
        inj.tuneSched = com.taocrypt.micmask.RvcSched.pack(aiSchedMode(), aiBacklog(), aiNpuGrey())
        inj.tuneVoc = aiTuneVoc()
        inj.tuneRms = aiRms(); inj.tuneFormant = aiFormant(); inj.tuneFormantAlgo = aiFormantAlgo(); inj.tunePl = aiPhaseLock(); inj.tuneDnIn = aiDnIn(); inj.tuneDnOut = aiDnOut()
        inj.tuneMic = aiMic()
        inj.tuneBtLazy = btLazy()
        inj.tuneAec = aecMode()
        inj.tuneCallRecycle = callRecycle()
        syncVp()
    }
    // ---- 声纹门限（设置页「声纹门限」卡片）：可选，默认关；叠加在静音门限之后，只放行像本人的声音
    /** 录入/下载进度文字（null = 空闲），界面显示在卡片里 */
    val vpProgress = MutableStateFlow<String?>(null)
    @Volatile private var vpJob: kotlinx.coroutines.Job? = null
    @Volatile private var vpCancel = false
    /** 声纹模式 0=关 1=声纹门限（CAM++）2=声纹聚焦（Alkove）；默认关。旧版只有 vp_on 开关：开 → 门限 */
    fun vpMode(): Int = if (prefs.contains("vp_mode")) prefs.getInt("vp_mode", 0).coerceIn(0, 2) else if (prefs.getBoolean("vp_on", false)) 1 else 0
    private fun saveVpMode(m: Int) { prefs.edit().putInt("vp_mode", m).putBoolean("vp_on", m == 1).apply() }
    fun vpOn(): Boolean = vpMode() == 1
    fun vpThr(): Float = prefs.getFloat("vp_thr", SpeakerGate.DEFAULT_THR)
    fun vpData(): Voiceprint.Data? = Voiceprint.load(ctx)
    fun vpModelReady(): Boolean = Voiceprint.modelReady(ctx)
    fun vpBusy(): Boolean = vpJob?.isActive == true
    /** 开关、阈值、声纹嵌入同步给注入进程的 tune 参数（模型或声纹缺失时传「关」） */
    private fun syncVp() {
        val inj = com.taocrypt.micmask.inject.MicInjector
        val d = if (vpOn()) Voiceprint.load(ctx) else null
        inj.tuneVpOn = vpOn() && d != null && Voiceprint.modelReady(ctx)
        inj.tuneVpThr = vpThr()
        // 声纹聚焦模式下也带上已录的声纹门限声纹（开关仍为关）：外放且聚焦算力不足时 shell 可临时改用声纹门限
        inj.tuneVpEmb = (d ?: if (vpMode() == 2 && Voiceprint.modelReady(ctx)) Voiceprint.load(ctx) else null)?.emb
        // 声纹聚焦：与门限互斥（模式只能选一个）；声纹 JSON 不管模式都带上，shell 据此持久化
        inj.tuneFocus = if (vpMode() == 2 && AlkoveStore.modelsReady(ctx)) 1 else 0
        inj.tuneFocusPrint = AlkoveStore.loadPrint(ctx)
    }
    /** 没下载模型就先下载（前台服务保活 + 进度）；返回是否可用 */
    private suspend fun vpEnsureModel(): Boolean {
        if (Voiceprint.modelReady(ctx)) return true
        com.taocrypt.micmask.repo.DownloadService.start(ctx, tr("声纹模型"))
        return try {
            vpProgress.value = tr("下载声纹模型…")
            Voiceprint.download(ctx) { p ->
                vpProgress.value = tr("下载声纹模型 {0}%", (p * 100).toInt()); com.taocrypt.micmask.repo.DownloadService.progress(ctx, p, SpeakerEmbedder.MODEL)
            }
            L.i("声纹模型已下载")
            true
        } catch (t: Throwable) {
            L.e("声纹模型下载失败", t)
            withContext(Dispatchers.Main) { toast(tr("声纹模型下载失败，声纹门限不可用：{0}", t.message ?: t.javaClass.simpleName) + dlNetNote(t)) }
            false
        } finally { com.taocrypt.micmask.repo.DownloadService.stop(ctx); vpProgress.value = null }
    }
    /** 声纹聚焦模型（三个 .alk，约 4.5 MB）没下载就先下载（前台服务保活 + 进度）；返回是否可用 */
    private suspend fun focusEnsureModels(): Boolean {
        if (AlkoveStore.modelsReady(ctx)) return true
        com.taocrypt.micmask.repo.DownloadService.start(ctx, tr("声纹聚焦模型"))
        return try {
            vpProgress.value = tr("下载声纹聚焦模型…")
            AlkoveStore.download(ctx) { p ->
                vpProgress.value = tr("下载声纹聚焦模型 {0}%", (p * 100).toInt()); com.taocrypt.micmask.repo.DownloadService.progress(ctx, p, "alkove")
            }
            L.i("声纹聚焦模型已下载")
            true
        } catch (t: Throwable) {
            L.e("声纹聚焦模型下载失败", t)
            withContext(Dispatchers.Main) { toast(tr("声纹聚焦模型下载失败：{0}", t.message ?: t.javaClass.simpleName) + dlNetNote(t)) }
            false
        } finally { com.taocrypt.micmask.repo.DownloadService.stop(ctx); vpProgress.value = null }
    }
    /**
     * 切换声纹模式（设置页下拉）：0 关 / 1 声纹门限 / 2 声纹聚焦，二者互斥。选门限缺模型先下载，选聚焦缺模型先下载；
     * 门限没录入声纹时照样选上，但录入前不生效（提示先录入）；聚焦没注册声纹时按就近人声运行。[done] 回调最终模式
     */
    fun setVpMode(m: Int, done: (Int) -> Unit) {
        val want = m.coerceIn(0, 2)
        if (want == 0) {
            saveVpMode(0); syncVp(); commitAiTune()
            L.i("UI 声纹模式 → 关"); done(0); return
        }
        if (vpBusy()) { done(vpMode()); return }
        vpJob = viewModelScope.launch(Dispatchers.IO) {
            val had = if (want == 1) Voiceprint.modelReady(ctx) else AlkoveStore.modelsReady(ctx)
            val ok = if (want == 1) vpEnsureModel() else focusEnsureModels()
            if (ok) {
                saveVpMode(want); syncVp(); commitAiTune()
                L.i("UI 声纹模式 → " + if (want == 1) "声纹门限 阈值=${vpThr()} 已录入=${Voiceprint.load(ctx) != null}" else "声纹聚焦（Alkove）已注册=${AlkoveStore.printTime(ctx) != null}")
            }
            withContext(Dispatchers.Main) {
                if (ok && want == 1 && Voiceprint.load(ctx) == null) toast(tr("请先录入声纹，录入后声纹门限才生效"))
                else if (ok && !had && _state.value.liveOn) toast(tr("模型已下载，下次开始变声时生效"))
                done(if (ok) want else vpMode())
            }
        }
    }
    /** 放行阈值（拦截阈值 = 放行 - 0.07，shell 侧换算）：拖动时只记下，松手 commitAiTune 推给运行中的引擎 */
    fun setVpThr(v: Float) {
        prefs.edit().putFloat("vp_thr", v.coerceIn(0.1f, 0.7f)).apply()
        com.taocrypt.micmask.inject.MicInjector.tuneVpThr = vpThr()
    }
    /**
     * 录入声纹：录 [Voiceprint.ENROLL_S] 秒本人说话 → 算嵌入均值存私有目录。
     * 2.1.1-alpha.6：变声中走实时链路录入（[vpEnrollLive]，与打分同一录音源/设备/系统处理，推荐）；未变声时仍用 App 内机身麦录入
     */
    fun vpEnroll(done: (Boolean) -> Unit) {
        if (vpBusy()) return
        if (_state.value.liveOn) { vpEnrollLive(done); return }
        if (!hasMicPermission()) { toast(tr("需要麦克风权限才能录音")); done(false); return }
        vpCancel = false
        vpJob = viewModelScope.launch(Dispatchers.IO) {
            val r = runCatching {
                if (!vpEnsureModel()) throw IllegalStateException(tr("声纹模型还没下载"))
                vpProgress.value = tr("准备录音…")
                val x = Voiceprint.record({ vpCancel }) { sec, db ->
                    vpProgress.value = tr("录音中 {0}/{1} 秒 · 电平 {2} dB：请用平常的音量连续说话", sec, Voiceprint.ENROLL_S, db.toInt())
                }
                vpProgress.value = tr("计算声纹…")
                Voiceprint.enroll(ctx, x)
            }
            vpProgress.value = null
            r.onSuccess { d -> syncVp(); commitAiTune(); L.i("UI 声纹已录入 有效窗=${d.windows} 自洽度=${"%.2f".format(d.consistency)}") }
                .onFailure { L.w("UI 声纹录入失败：${it.message}") }
            withContext(Dispatchers.Main) {
                r.onSuccess { d -> toast(if (d.consistency < 0.6f) tr("声纹已录入，但录音里杂音或别人的声音偏多，建议安静环境重录") else tr("声纹已录入")) }
                    .onFailure { toast(tr("录入失败：{0}", it.message ?: it.javaClass.simpleName)) }
                done(r.isSuccess)
            }
        }
    }
    fun vpCancelEnroll() { vpCancel = true }

    /** 变声中录入：让 shell 从实时链路取声音、在 shell 里算嵌入，取回后保存（旧版注入服务不支持时提示重新开始变声） */
    private fun vpEnrollLive(done: (Boolean) -> Unit) {
        val inj = com.taocrypt.micmask.inject.MicInjector
        vpCancel = false
        vpJob = viewModelScope.launch(Dispatchers.IO) {
            val r = runCatching {
                if (!vpEnsureModel()) throw IllegalStateException(tr("声纹模型还没下载"))
                var st = inj.vpEnroll(1, Voiceprint.ENROLL_S) ?: throw IllegalStateException(tr("注入服务版本较旧，不支持变声中录入：请停止变声后重新开始再试"))
                if (st.state == 4 && st.err == 2) throw IllegalStateException(tr("声纹模型还没送到变声进程：请停止变声后重新开始再试"))
                L.i("UI 声纹录入（变声中）开始")
                while (true) {
                    if (vpCancel) { inj.vpEnroll(0); throw IllegalStateException(tr("已取消")) }
                    when (st.state) {
                        1 -> vpProgress.value = tr("录音中 {0}/{1} 秒 · 电平 {2} dB：请用平常的音量连续说话（变声中，走实时链路）", st.sec, Voiceprint.ENROLL_S, st.levelDb.toInt())
                        2 -> vpProgress.value = tr("计算声纹…")
                        3 -> break
                        4 -> throw IllegalStateException(when (st.err) {
                            1 -> tr("变声已停止，录入中断")
                            2 -> tr("声纹模型还没送到变声进程：请停止变声后重新开始再试")
                            3 -> tr("有效语音太少：请离麦克风近一些，用平常的音量连续说话后重录")
                            5 -> tr("已取消")
                            else -> tr("录入失败：{0}", st.detail)
                        })
                        else -> throw IllegalStateException(tr("录入失败：{0}", "state=${st.state}"))
                    }
                    kotlinx.coroutines.delay(300)
                    st = inj.vpEnroll(2) ?: throw IllegalStateException(tr("变声已停止，录入中断"))
                }
                val e = st.emb ?: throw IllegalStateException(tr("声纹维度不对，请重新录入"))
                Voiceprint.saveComputed(ctx, e, st.consistency, st.windows)
            }
            vpProgress.value = null
            r.onSuccess { d -> syncVp(); commitAiTune(); L.i("UI 声纹已录入（变声中）有效窗=${d.windows} 自洽度=${"%.2f".format(d.consistency)}") }
                .onFailure { L.w("UI 声纹录入（变声中）失败：${it.message}") }
            withContext(Dispatchers.Main) {
                r.onSuccess { d -> toast(if (d.consistency < 0.6f) tr("声纹已录入，但录音里杂音或别人的声音偏多，建议安静环境重录") else tr("声纹已录入")) }
                    .onFailure { toast(tr("录入失败：{0}", it.message ?: it.javaClass.simpleName)) }
                done(r.isSuccess)
            }
        }
    }
    /**
     * after-211：声纹门限建议阈值。[refresh] = 变声中向 shell 取当前声纹录入后实测的相似度重新算（IO 线程调）；
     * 算出的建议按声纹录入时间存在 prefs，停止变声后仍显示；重新录入后作废。只建议，不改用户设的阈值
     */
    fun vpSuggestion(refresh: Boolean): VpSuggest.Result? {
        val d = Voiceprint.load(ctx) ?: return null
        if (refresh && _state.value.liveOn && vpOn()) {
            val sims = com.taocrypt.micmask.inject.MicInjector.vpScores()
            val r = sims?.let { VpSuggest.suggest(it) }
            if (r != null) {
                val old = prefs.getFloat("vp_sug_thr", -1f).takeIf { prefs.getLong("vp_sug_t", 0L) == d.time }
                val oldN = prefs.getInt("vp_sug_n", 0)
                // 已有同一声纹的建议时，只有样本更多才覆盖（换了引擎 / shell 重启后重新攒的少量分数不顶掉之前的）
                if (old == null || r.n >= oldN) {
                    prefs.edit().putLong("vp_sug_t", d.time).putFloat("vp_sug_thr", r.thr).putFloat("vp_sug_low", r.low)
                        .putFloat("vp_sug_med", r.median).putInt("vp_sug_n", r.n).putInt("vp_sug_clamp", r.clamp).apply()
                    if (old == null || old != r.thr) L.i("UI 声纹建议阈值 ${"%.2f".format(r.thr)}（实测 ${r.n} 次 P10=${"%.2f".format(r.low)} 中位=${"%.2f".format(r.median)}，当前 ${"%.2f".format(vpThr())}）")
                }
            }
        }
        if (prefs.getLong("vp_sug_t", 0L) != d.time) return null
        val thr = prefs.getFloat("vp_sug_thr", -1f).takeIf { it > 0f } ?: return null
        return VpSuggest.Result(thr, prefs.getFloat("vp_sug_low", 0f), prefs.getFloat("vp_sug_med", 0f), prefs.getInt("vp_sug_n", 0), prefs.getInt("vp_sug_clamp", 0))
    }
    /** 一键采用建议阈值（用户点了才改），推给运行中的引擎 */
    fun vpApplySuggestion(thr: Float) {
        val old = vpThr()
        setVpThr(thr); commitAiTune()
        L.i("UI 声纹 采用建议阈值 ${"%.2f".format(old)} → ${"%.2f".format(vpThr())}")
    }
    /** 删除录入的声纹（并关闭声纹门限） */
    fun vpDelete() {
        Voiceprint.delete(ctx)
        if (vpMode() == 1) saveVpMode(0)
        syncVp(); commitAiTune()
        L.i("UI 已删除声纹")
    }
    // ---- 声纹聚焦（Alkove）：Timbre 学习声纹（约 8 秒），JSON 存私有目录并经 tune 交给 shell
    fun focusModelsReady(): Boolean = AlkoveStore.modelsReady(ctx)
    fun focusPrintTime(): Long? = AlkoveStore.printTime(ctx)
    /** 注册聚焦声纹。变声中不能录（麦克风被注入链路占用） */
    fun focusEnroll(done: (Boolean) -> Unit) {
        if (vpBusy()) return
        if (_state.value.liveOn) { toast(tr("变声中不能录入，先关闭变声")); done(false); return }
        if (!hasMicPermission()) { toast(tr("需要麦克风权限才能录音")); done(false); return }
        vpCancel = false
        vpJob = viewModelScope.launch(Dispatchers.IO) {
            val r = runCatching {
                if (!focusEnsureModels()) throw IllegalStateException(tr("声纹聚焦模型还没下载"))
                vpProgress.value = tr("准备录音…")
                AlkoveStore.enroll(ctx, { vpCancel }) { sec, p, db ->
                    vpProgress.value = tr("录音中 {0} 秒 · 已学习 {1}% · 电平 {2} dB：请用平常的音量连续说话", sec, (p * 100).toInt(), db.toInt())
                }
            }
            vpProgress.value = null
            r.onSuccess { syncVp(); commitAiTune(); L.i("UI 聚焦声纹已注册 接受=${it.accepted} 拒绝=${it.rejected} 录音=${it.seconds}s") }
                .onFailure { L.w("UI 聚焦声纹注册失败：${it.message}") }
            withContext(Dispatchers.Main) {
                r.onSuccess { toast(if (it.rejected > it.accepted) tr("声纹已注册，但录音里杂音或别人的声音偏多，建议安静环境重录") else tr("声纹已注册")) }
                    .onFailure { toast(tr("注册失败：{0}", it.message ?: it.javaClass.simpleName)) }
                done(r.isSuccess)
            }
        }
    }
    /** 删除聚焦声纹（模式不变，之后按就近人声运行） */
    fun focusDelete() {
        AlkoveStore.deletePrint(ctx)
        syncVp(); commitAiTune()
        L.i("UI 已删除聚焦声纹（按就近人声运行）")
    }
    fun aiRms(): Float = prefs.getFloat("ai_rms", 0f)
    fun aiFormant(): Float = prefs.getFloat("ai_formant", 0f)
    fun aiFormantAlgo(): Int = prefs.getInt("ai_formant_algo", LiveRvc.FORMANT_PSOLA)
    fun aiPhaseLock(): Boolean = prefs.getBoolean("ai_phase_lock", false)
    /** 输入/输出降噪（谱门限）：即时生效，不重载 */
    fun aiDnIn(): Boolean = prefs.getBoolean("ai_dn_in", false)
    fun aiDnOut(): Boolean = prefs.getBoolean("ai_dn_out", false)
    fun setAiDnIn(v: Boolean) { prefs.edit().putBoolean("ai_dn_in", v).apply(); com.taocrypt.micmask.inject.MicInjector.tuneDnIn = v; commitAiTune() }
    fun setAiDnOut(v: Boolean) { prefs.edit().putBoolean("ai_dn_out", v).apply(); com.taocrypt.micmask.inject.MicInjector.tuneDnOut = v; commitAiTune() }
    /** 响度跟随 / 共振峰：不重载，松手后 commitAiTune 推给运行中的引擎；相位锁定会重载合成器 */
    fun setAiRms(v: Float) { prefs.edit().putFloat("ai_rms", v).apply(); com.taocrypt.micmask.inject.MicInjector.tuneRms = v; clipEngine?.rmsFollow = v }
    fun setAiFormant(v: Float) { prefs.edit().putFloat("ai_formant", v).apply(); com.taocrypt.micmask.inject.MicInjector.tuneFormant = v; clipEngine?.formant = v }
    fun setAiFormantAlgo(v: Int) {
        prefs.edit().putInt("ai_formant_algo", v).apply()
        com.taocrypt.micmask.inject.MicInjector.tuneFormantAlgo = v
        clipEngine?.formantAlgo = v
        L.i("UI 共振峰算法 → ${LiveRvc.formantAlgoLabel(v)}")
        commitAiTune()
    }
    fun setAiPhaseLock(v: Boolean) { prefs.edit().putBoolean("ai_phase_lock", v).apply(); com.taocrypt.micmask.inject.MicInjector.tunePl = v; commitAiTune() }
    /** 声码器（pref ai_vocoder = auto / ort / neon16 / npu）→ 0 自动 1 ORT 整图 2 NEON fp16 3 骁龙 NPU */
    fun aiVocoder(): Int = when (prefs.getString("ai_vocoder", "auto")) { "ort" -> 1; "neon16" -> 2; "npu" -> 3; else -> 0 }
    fun hasHubert(source: HubertSource): Boolean = HubertStore.file(ctx, source) != null

    fun canChangeFeatureModels(st: UiState): Boolean = !st.liveOn && !st.liveBenching && !st.benchTuning &&
        !st.busy && !st.loadingEngine && !st.clipBusy && !st.recording && !st.importing && st.dlId == null && !voiceSwitching &&
        !com.taocrypt.micmask.inject.MicInjector.liveOn

    fun selectHubert(source: HubertSource) {
        if (!canChangeFeatureModels(_state.value) || source == HubertStore.source(ctx)) return
        if (!hasHubert(source)) {
            toast(tr("HuBERT 模型不可用，请重新导入或检查存储空间"))
            return
        }
        applyHubert(source)
    }

    fun importHubert(uri: Uri) = importFeatureModel(uri, "HuBERT", HubertStore::installCustom) {
        applyHubert(HubertSource.CUSTOM)
    }

    private fun applyHubert(source: HubertSource) {
        prefs.edit().putString(HubertStore.PREF, source.name).apply()
        featureModelChanged(ModelStore.HUBERT, "HuBERT")
    }

    fun hasCustomRmvpe() = RmvpeStore.customFile(ctx) != null
    fun hasRmvpe() = RmvpeStore.selected(ctx) != null

    fun selectRmvpe(custom: Boolean) {
        if (!canChangeFeatureModels(_state.value) || custom == RmvpeStore.usesCustom(ctx)) return
        val file = if (custom) RmvpeStore.customFile(ctx) else RmvpeStore.defaultFile(ctx)
        if (file == null) {
            toast(tr("RMVPE 模型不可用，请重新导入或检查存储空间"))
            return
        }
        applyRmvpe(custom)
    }

    fun importRmvpe(uri: Uri) = importFeatureModel(uri, "RMVPE", RmvpeStore::installCustom) {
        applyRmvpe(custom = true)
    }

    private fun applyRmvpe(custom: Boolean) {
        prefs.edit().putBoolean(RmvpeStore.PREF, custom).apply()
        featureModelChanged(ModelStore.RMVPE, "RMVPE")
    }

    private fun importFeatureModel(
        uri: Uri, label: String, install: (Context, Uri, () -> Unit) -> Unit, onInstalled: () -> Unit,
    ) {
        if (!canChangeFeatureModels(_state.value)) return
        _state.value = _state.value.copy(importing = true, importName = tr("正在读取…"), importDone = 0, importTotal = 2)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    install(ctx, uri) {
                        _state.value = _state.value.copy(importName = tr("正在验证 {0}…", label), importDone = 1)
                    }
                }
                onInstalled()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                L.w("自定义 $label 验证失败：${e.message}")
                toast(tr("导入 {0} 失败：{1}", label, e.message))
            } finally {
                _state.value = _state.value.copy(importing = false, importName = "")
            }
        }
    }

    private fun featureModelChanged(name: String, label: String) {
        unloadEngine()
        val clip = clipEngine
        clipEngine = null
        clipEngineVoice = null
        clipSigDone = null
        if (clip != null) viewModelScope.launch(Dispatchers.Default) { clip.release() }
        val inj = com.taocrypt.micmask.inject.MicInjector
        inj.tuneVoc = aiTuneVoc()
        inj.forgetModelError(name)
        val livePrefs = ctx.getSharedPreferences("live", 0)
        val edit = livePrefs.edit()
        livePrefs.all.keys.filter { it.startsWith("bench_") }.forEach { edit.remove(it) }
        edit.apply()
        refreshModels()
        _state.value = _state.value.copy(liveBench = "", benchDialog = null, toast = tr("下次加载时使用所选 {0}", label))
    }

    /** HuBERT（内容特征）也交给骁龙 NPU；默认关 */
    private fun hubertNpuFlags(): Int = when (HubertStore.source(ctx)) {
        HubertSource.BUILTIN -> 4 or LiveRvc.HUBERT_FP16_FLAG
        HubertSource.CUSTOM -> 0
        HubertSource.LEGACY -> 4
    }
    fun hubertNpuSupported(): Boolean = hubertNpuFlags() != 0
    fun aiHubNpu(): Boolean = hubertNpuSupported() && prefs.getBoolean("ai_hubert_npu", false)
    fun setAiHubNpu(on: Boolean) {
        if (on && !hubertNpuSupported() || on == prefs.getBoolean("ai_hubert_npu", false)) return
        prefs.edit().putBoolean("ai_hubert_npu", on).apply()
        com.taocrypt.micmask.inject.MicInjector.tuneVoc = aiTuneVoc()
        L.i("AI HuBERT NPU → $on")
    }
    /** 发给推理引擎的值：声码器 0..3，HuBERT 上 NPU 再加 4，音高用 FCPE（且模型已下载）再加 8（LiveRvc.FCPE_FLAG），
     *  NEON 合并计算（PR #3，实验，默认关）再加 16（LiveRvc.FUSED_NEON_FLAG；PR 原用 8，与 FCPE 冲突，合并时改为 16） */
    fun aiTuneVoc(): Int {
        val vocoder = aiVocoder()
        val fused = aiFusedNeon() && rvcCanUseNeon(vocoder)
        return vocoder or (if (aiHubNpu()) hubertNpuFlags() else 0) or (if (aiF0Fcpe() && FcpeStore.ready(ctx)) LiveRvc.FCPE_FLAG else 0) or
            (if (fused) LiveRvc.FUSED_NEON_FLAG else 0)
    }
    fun aiFusedNeon() = prefs.getBoolean("ai_fused_neon", false)
    fun setAiFusedNeon(on: Boolean) {
        prefs.edit().putBoolean("ai_fused_neon", on).apply()
        com.taocrypt.micmask.inject.MicInjector.tuneVoc = aiTuneVoc()
    }
    // ---- 音高算法（2.1.1-alpha.27）：pref ai_f0 = "rmvpe"（默认）/ "fcpe"
    fun aiF0Fcpe(): Boolean = prefs.getString("ai_f0", "rmvpe") == "fcpe"
    fun fcpeReady(): Boolean = FcpeStore.ready(ctx)
    val fcpeProgress = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    /** 仓库里拿不到 FCPE 时弹提示：true = 没添加/没启用模型仓库，false = 仓库里没有 FCPE；null = 不弹 */
    val fcpeMiss = kotlinx.coroutines.flow.MutableStateFlow<Boolean?>(null)
    fun dismissFcpeMiss() { fcpeMiss.value = null }
    /** 有没有启用的模型仓库（选 FCPE 时先判断，没有就直接提示去添加，不弹下载框） */
    fun hasRepo(): Boolean = _state.value.repos.any { it.on }
    @Volatile private var fcpeJob: kotlinx.coroutines.Job? = null
    /** 切换音高算法：变声中只换音高会话（不停流）；刚下载的模型先补交给注入进程 */
    fun setAiF0(fcpe: Boolean) {
        val k = if (fcpe) "fcpe" else "rmvpe"
        if (k == prefs.getString("ai_f0", "rmvpe")) return
        prefs.edit().putString("ai_f0", k).apply()
        val v = aiTuneVoc()
        com.taocrypt.micmask.inject.MicInjector.tuneVoc = v
        clipEngine?.setVocoder(v)
        L.i("AI 音高算法 → $k${if (fcpe && !FcpeStore.ready(ctx)) "（模型未下载，仍用 RMVPE）" else ""}")
        if (_state.value.liveOn) Thread {
            val inj = com.taocrypt.micmask.inject.MicInjector
            if (fcpe) inj.sendLiveModels(ctx, ModelStore.liveNames(ctx))?.let { L.w("FCPE 模型交给注入进程失败：$it") }
            inj.pushTune()
        }.start()
    }
    /**
     * 从已添加的模型仓库下载 FCPE 模型（约 15 MB，前台服务保活）；[onDone] 在主线程回调是否成功。
     * 用已获取的仓库清单，里面没有 FCPE 就重新拉一次（清单可能是仓库更新前拿的）；仓库里没有则弹「还缺 FCPE 模型」提示，仍用 RMVPE。
     */
    fun fcpeDownload(onDone: (Boolean) -> Unit) {
        if (fcpeJob?.isActive == true) return
        fcpeJob = viewModelScope.launch(Dispatchers.IO) {
            com.taocrypt.micmask.repo.DownloadService.start(ctx, tr("FCPE 音高模型"))
            val ok = try {
                fcpeProgress.value = tr("准备下载…")
                val urls = _state.value.repos.filter { it.on }.map { it.url }
                val man = when {
                    urls.isEmpty() -> null
                    repoManifest?.pitch?.any { it.name == FcpeStore.FILE } == true -> repoManifest
                    else -> com.taocrypt.micmask.repo.ModelRepo.fetchAll(urls).also { m ->
                        if (m.errors.isEmpty()) repoManifest = m
                        if (m.pitch.none { it.name == FcpeStore.FILE } && m.errors.isNotEmpty())
                            throw java.io.IOException(tr("部分仓库获取失败：") + m.errors.joinToString("；"))
                    }
                }
                FcpeStore.download(ctx, man) { p ->
                    fcpeProgress.value = tr("下载中 {0}%", (p * 100).toInt()); com.taocrypt.micmask.repo.DownloadService.progress(ctx, p, FcpeStore.FILE)
                }
                L.i("FCPE 音高模型已下载"); fcpeProgress.value = null; true
            } catch (t: FcpeStore.Missing) {
                L.w("FCPE 音高模型：${t.message}，仍用 RMVPE")
                fcpeProgress.value = null; fcpeMiss.value = t.noRepo; false
            } catch (t: Throwable) {
                L.e("FCPE 音高模型下载失败", t)
                fcpeProgress.value = tr("下载失败：{0}", t.message ?: t.javaClass.simpleName) + dlNetNote(t); false
            } finally { com.taocrypt.micmask.repo.DownloadService.stop(ctx) }
            withContext(Dispatchers.Main) { onDone(ok) }
        }
    }
    fun fcpeDelete() {
        if (aiF0Fcpe()) setAiF0(false)
        FcpeStore.delete(ctx); fcpeProgress.value = null
        L.i("FCPE 音高模型已删除")
    }
    // ---- 无声段保护（实时，2.1.1-alpha.27）：pref ai_protect，0..0.5，0.5 = 关；与文件变声的 protect 分开存
    fun aiProtect(): Float = prefs.getFloat("ai_protect", 0.33f).coerceIn(0f, 0.5f)
    /** 不重载模型：拖动时更新字段，松手后 commitAiTune 推给运行中的引擎 */
    fun setAiProtect(v: Float) {
        val n = v.coerceIn(0f, 0.5f)
        prefs.edit().putFloat("ai_protect", n).apply()
        com.taocrypt.micmask.inject.MicInjector.tuneProtect = n
        clipEngine?.protect = n
    }
    /** 改声码器：运行中推给注入进程（会重新加载合成器，停顿 1~3 秒；首次用 NEON 还要拆分模型） */
    fun setAiVocoder(v: Int) {
        val k = when (v) { 1 -> "ort"; 2 -> "neon16"; 3 -> "npu"; else -> "auto" }
        if (k == prefs.getString("ai_vocoder", "auto")) return
        prefs.edit().putString("ai_vocoder", k).apply()
        com.taocrypt.micmask.inject.MicInjector.tuneVoc = aiTuneVoc()
        L.i("AI 声码器 → $k")
    }
    // ---- 骁龙 NPU 组件（QNN，按需从官方 Maven 仓库下载）
    /** null = 本机不是已知骁龙；否则 HTP 架构 */
    fun npuArch(): String? = QnnPack.deviceArch()
    /** 系统权限模式下注入服务就在 App 进程里，才认 App 内部备用目录（Shizuku / ROOT 的 shell 进程读不了） */
    private fun npuDirs(arch: String) = QnnPack.appDirs(ctx, arch, allowInternal = com.taocrypt.micmask.inject.MicInjector.privMode)
    /** 每次现查（外部 / 备用目录被清理软件删掉后界面回到「未下载」） */
    fun npuInstalled(): Boolean = npuArch()?.let { QnnPack.installedDir(npuDirs(it), it) != null } ?: false
    val npuProgress = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    @Volatile private var npuJob: kotlinx.coroutines.Job? = null
    fun npuDownload(onDone: (Boolean) -> Unit) {
        val arch = npuArch() ?: return onDone(false)
        if (npuJob?.isActive == true) return
        npuJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val primary = QnnPack.appDir(ctx, arch)
            val fallback = if (com.taocrypt.micmask.inject.MicInjector.privMode) QnnPack.fallbackDir(ctx.filesDir, arch) else null
            val ok = runCatching {
                val dir = QnnPack.download(primary, arch, fallback = fallback, recreate = { ctx.getExternalFilesDir(null) }, storageState = { android.os.Environment.getExternalStorageState() }) { p ->
                    npuProgress.value = tr("下载中 {0}%（{1} / {2} MB，{3}）", (p.done * 100 / maxOf(1, p.total)).toInt(), p.done shr 20, p.total shr 20, p.mirror)
                }
                // 下载结束后目录被外部删掉（清理软件等）：不算成功
                if (!QnnPack.installed(dir, arch)) throw QnnPack.DirUnavailable(dir, gone = true)
            }.onFailure {
                L.e("NPU 组件下载失败", it)
                npuProgress.value = if (it is QnnPack.DirUnavailable) npuDirMsg(it) else tr("下载失败：{0}", it.message ?: it.javaClass.simpleName) + dlNetNote(it)
            }.isSuccess
            if (ok) { npuProgress.value = null; L.i("NPU 组件已下载（$arch）") }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { onDone(ok) }
        }
    }
    private fun npuDirMsg(e: QnnPack.DirUnavailable) =
        if (e.gone) tr("NPU 组件目录在下载过程中被删除：{0}（可能被清理软件删除，请重新下载）", e.dir.path)
        else tr("无法创建 NPU 组件目录：{0}（可能被清理软件删除或无权限，请重启 App 再试）", e.dir.path) +
            (e.why?.let { "\n" + tr("系统原因：{0}", it) } ?: "") +
            (if (!com.taocrypt.micmask.inject.MicInjector.privMode) "\n" + tr("注入进程只能读外部目录 Android/data，不能改存到 App 内部；请重启手机后再下载") else "")
    fun npuCancel() { QnnPack.cancel = true }
    fun npuBusy(): Boolean = npuJob?.isActive == true
    /** 删除 NPU 组件：下载还在跑时先取消并等它结束再删（否则下载线程会往刚删掉的目录里写，报 ENOENT） */
    fun npuDelete() {
        val arch = npuArch() ?: return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val j = npuJob
            if (j?.isActive == true) {
                L.i("NPU 组件：删除前先取消正在进行的下载")
                QnnPack.cancel = true
                j.join()
            }
            val dirs = QnnPack.appDirs(ctx, arch, allowInternal = true)   // 两处都删（备用目录可能是以前系统权限模式下装的）
            val ok = QnnPack.deleteAll(dirs)
            L.i("NPU 组件：已删除 ${dirs.joinToString { it.path }}（成功=$ok）")
            npuProgress.value = null
        }
    }

    /** 本机 CPU 是否支持 NEON fp16 声码器（ARMv8.2 asimdhp） */
    fun neonVocoderSupported(): Boolean = NeonVocoder.fp16Supported()
    fun aiIndex(): Float = prefs.getFloat("ai_index", 0.3f)
    /** 检索比例：不重载模型，松手后推给运行中的引擎 */
    fun setAiIndex(v: Float) {
        prefs.edit().putFloat("ai_index", v).apply()
        com.taocrypt.micmask.inject.MicInjector.tuneIdx = v
        clipEngine?.indexRate = v
    }
    fun voiceHasIndex(): Boolean = ModelStore.currentVoice(ctx)?.let { ModelStore.hasIndex(ctx, it) } == true
    /** AI 实时高级参数；运行中会推给注入进程（档位/线程变了会重载模型，约停顿 1~3 秒） */
    fun setAiTune(tier: Int = _state.value.aiTier, gate: Float = _state.value.aiGate, feat: Int = _state.value.aiFeatTh, syn: Int = _state.value.aiSynTh) {
        val st = _state.value
        if (tier == st.aiTier && gate == st.aiGate && feat == st.aiFeatTh && syn == st.aiSynTh) return
        _state.value = st.copy(aiTier = tier, aiGate = gate, aiFeatTh = feat, aiSynTh = syn)
        prefs.edit().putInt("ai_tier", tier).putFloat("ai_gate", gate).putInt("ai_feat_th", feat).putInt("ai_syn_th", syn).apply()
        syncTune()
        L.i("AI 高级参数：档位=$tier 门限=${gate}dB 线程=$feat/$syn")
    }
    /** 滑杆松手 / 选项点下后推给运行中的引擎 */
    /** round7 R1：800 ms 防抖。连点档位 / 连拖线程滑杆只推最后一次，避免注入进程 1–2 s 内连续重载模型 */
    @Volatile private var tuneJob: kotlinx.coroutines.Job? = null
    fun commitAiTune() {
        if (!_state.value.liveOn) return
        tuneJob?.cancel()
        tuneJob = viewModelScope.launch {
            kotlinx.coroutines.delay(800)
            if (_state.value.liveOn) Thread { com.taocrypt.micmask.inject.MicInjector.pushTune() }.start()
        }
    }
    /** 通话时自动重新接管（默认开）：进入通话后迟迟看不到目标应用录音时，撤掉注入让它先开麦再接管 */
    fun callRecycle(): Boolean = prefs.getBoolean("call_recycle", true)
    fun setCallRecycle(on: Boolean) {
        prefs.edit().putBoolean("call_recycle", on).apply()
        com.taocrypt.micmask.inject.MicInjector.tuneCallRecycle = on
        L.i("UI 通话接管 → ${if (on) "开" else "关"}")
        if (_state.value.liveOn) Thread { com.taocrypt.micmask.inject.MicInjector.pushTune() }.start()
    }
    /** 软件回声消除（WebRTC AEC3），默认关。 */
    fun aecMode(): Int = prefs.getInt("aec_mode", 0)
    fun setAecMode(v: Int) {
        val n = v.coerceIn(0, 1)
        prefs.edit().putInt("aec_mode", n).apply()
        com.taocrypt.micmask.inject.MicInjector.tuneAec = n
        L.i("UI 软件回声消除 → ${if (n != 0) "开" else "关"}")
        commitAiTune()
    }
    /** 输入麦克风 0=自动 1=机身麦 2=耳机麦 3=蓝牙耳机（phone15）；变声中改了即推给 shell（每 1 s 重选时生效） */
    fun aiMic(): Int = prefs.getInt("ai_mic", 0).coerceIn(0, 3)
    fun setAiMic(v: Int) {
        val n = v.coerceIn(0, 3)
        prefs.edit().putInt("ai_mic", n).apply()
        com.taocrypt.micmask.inject.MicInjector.tuneMic = n
        L.i("输入麦克风 → ${listOf("自动", "机身麦", "耳机麦", "蓝牙耳机")[n]}" + if (n == 3) "（已连接的蓝牙耳机麦：${btInputNames().ifEmpty { "无" }}）" else "")
        if (_state.value.liveOn) Thread { com.taocrypt.micmask.inject.MicInjector.pushTune() }.start()
    }
    /**
     * 2.1.4-alpha.2：按需占用（只在目标应用录音时打开蓝牙通话链路，停录 3 s 后释放，开麦时先用机身麦顶上）。默认关：
     * 按住说话每次都要重新建链，开头 0.5–1.5 s 是机身麦的声音，部分耳机切换时会有提示音 / 媒体声断一下
     */
    fun btLazy(): Boolean = prefs.getBoolean("bt_lazy", false)
    fun setBtLazy(v: Boolean) {
        prefs.edit().putBoolean("bt_lazy", v).apply()
        com.taocrypt.micmask.inject.MicInjector.tuneBtLazy = v
        L.i("按需占用 → ${if (v) "开" else "关"}")
        if (_state.value.liveOn) Thread { com.taocrypt.micmask.inject.MicInjector.pushTune() }.start()
    }
    /** 2.1.4-alpha.2 B1：选「蓝牙耳机」时的一次性说明（通话模式 → 视频 / 音乐变单声道）是否已看过 */
    fun btMicHintSeen(): Boolean = prefs.getBoolean("bt_mic_hint_seen", false)
    fun setBtMicHintSeen() { prefs.edit().putBoolean("bt_mic_hint_seen", true).apply() }
    /** 当前能看到的蓝牙耳机输入（SCO / LE Audio），给设置页提示用 */
    fun btInputNames(): String = runCatching {
        val am = ctx.getSystemService(android.media.AudioManager::class.java)
        am.getDevices(android.media.AudioManager.GET_DEVICES_INPUTS).filter { it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == 26 }
            .joinToString("、") { it.productName.toString().ifBlank { if (it.type == 26) "LE Audio" else "SCO" } }
    }.getOrDefault("")
    fun btConnectGranted(): Boolean = android.os.Build.VERSION.SDK_INT < 31 ||
        ctx.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED
    fun aiPin(): Boolean = prefs.getBoolean("ai_pin", true)
    // ---- alpha.31 调度诊断（AI → 高级 → 实验功能）：默认值跟着「实际生效的调度方式」走（自动 = 天玑 PR #3、其余 27 版） ----
    /** 调度方式 0 自动 / 1 27 版调度 / 2 PR #3 调度（[com.taocrypt.micmask.RvcSched]） */
    fun aiSchedMode(): Int = prefs.getInt("ai_sched", com.taocrypt.micmask.RvcSched.AUTO).coerceIn(0, 2)
    /** 实际生效：true = PR #3 调度 */
    fun aiSchedPr3(): Boolean = com.taocrypt.micmask.RvcSched.usePr3(aiSchedMode(), CpuPin.mediaTek)
    /** 把调度诊断几项写进注入参数（调度方式变了，跟着它走默认的 ADPF 也要重算） */
    private fun syncSched() {
        val inj = com.taocrypt.micmask.inject.MicInjector
        inj.tuneSched = com.taocrypt.micmask.RvcSched.pack(aiSchedMode(), aiBacklog(), aiNpuGrey())
        inj.tuneAdpf = aiAdpfTight()
    }
    fun setAiSchedMode(m: Int) {
        if (m == aiSchedMode()) return
        prefs.edit().apply { if (m == com.taocrypt.micmask.RvcSched.AUTO) remove("ai_sched") else putInt("ai_sched", m) }.apply()
        syncSched(); L.i("调度方式 → ${com.taocrypt.micmask.RvcSched.label(m)}（实际 ${com.taocrypt.micmask.RvcSched.pathLabel(aiSchedPr3())}）")
        commitAiTune()
    }
    /** 输入积压处理 0 关 / 1 1.5 块 / 2 3 块（静音优先）；没设过按调度路径默认（PR #3 → 3 块，27 版 → 关） */
    fun aiBacklog(): Int = prefs.getInt("ai_backlog", -1).takeIf { com.taocrypt.micmask.RvcBacklog.valid(it) }
        ?: com.taocrypt.micmask.RvcSched.defaultBacklog(aiSchedPr3())
    fun setAiBacklog(m: Int) {
        if (m == aiBacklog() && prefs.contains("ai_backlog")) return
        prefs.edit().apply { if (m == com.taocrypt.micmask.RvcSched.defaultBacklog(aiSchedPr3())) remove("ai_backlog") else putInt("ai_backlog", m) }.apply()
        syncSched(); L.i("输入积压处理 → ${com.taocrypt.micmask.RvcBacklog.label(m)}")
        commitAiTune()
    }
    /** NPU 过载退 NEON（rt-overload 灰区）：没设过按调度路径默认（PR #3 开，27 版关） */
    fun aiNpuGrey(): Boolean = if (prefs.contains("ai_npu_grey_neon")) prefs.getBoolean("ai_npu_grey_neon", true)
        else com.taocrypt.micmask.RvcSched.defaultNpuGrey(aiSchedPr3())
    fun setAiNpuGrey(on: Boolean) {
        prefs.edit().apply { if (on == com.taocrypt.micmask.RvcSched.defaultNpuGrey(aiSchedPr3())) remove("ai_npu_grey_neon") else putBoolean("ai_npu_grey_neon", on) }.apply()
        syncSched(); L.i("NPU 过载退 NEON → $on")
        commitAiTune()
    }
    /** 实验功能里调度这几项有没有偏离默认（「已自定义」标记用）：调度方式非自动、或积压 / ADPF / NPU 退回存了与默认不同的值、或关了绑大核 */
    fun aiSchedCustom(): Boolean = aiSchedMode() != com.taocrypt.micmask.RvcSched.AUTO ||
        (prefs.contains("ai_backlog") && aiBacklog() != com.taocrypt.micmask.RvcSched.defaultBacklog(aiSchedPr3())) ||
        (prefs.contains("ai_adpf_tight") && aiAdpfTight() != com.taocrypt.micmask.RvcSched.defaultAdpfTight(aiSchedPr3())) ||
        (prefs.contains("ai_npu_grey_neon") && aiNpuGrey() != com.taocrypt.micmask.RvcSched.defaultNpuGrey(aiSchedPr3())) ||
        !aiPin()
    /** ADPF 目标收紧（rt-overload）：开 = 块长 × 60%，关 = 整块（alpha.27 行为）；没设过按调度路径默认（alpha.31：PR #3 开、27 版关）。即时生效，不影响测速配置 */
    fun aiAdpfTight(): Boolean = if (prefs.contains("ai_adpf_tight")) prefs.getBoolean("ai_adpf_tight", true)
        else com.taocrypt.micmask.RvcSched.defaultAdpfTight(aiSchedPr3())
    fun setAiAdpfTight(on: Boolean) {
        if (on == aiAdpfTight() && prefs.contains("ai_adpf_tight")) return
        prefs.edit().apply { if (on == com.taocrypt.micmask.RvcSched.defaultAdpfTight(aiSchedPr3())) remove("ai_adpf_tight") else putBoolean("ai_adpf_tight", on) }.apply()
        com.taocrypt.micmask.inject.MicInjector.tuneAdpf = on
        L.i("ADPF 目标收紧 → $on")
        commitAiTune()
    }
    fun setAiPin(on: Boolean) {
        if (on == aiPin()) return
        prefs.edit().putBoolean("ai_pin", on).apply()
        com.taocrypt.micmask.inject.MicInjector.tunePin = on
        L.i("允许测速比较核心分配 → $on")
        commitAiTune()
    }
    /** 高级页「恢复默认」后自增，界面据此刷新本地开关状态 */
    val aiResetGen = androidx.compose.runtime.mutableIntStateOf(0)
    fun resetAiTune() {
        setAiTune(0, LiveRvc.GATE_DB, 3, 4); setAiIndex(0.3f); setAiProtect(0.33f); setAiVocoder(0); setAiHubNpu(false); setAiF0(false); setAiFusedNeon(false)
        // alpha.31：调度诊断几项回到「自动 + 按平台默认」（清掉键，默认跟着调度路径走）
        prefs.edit().remove("ai_sched").remove("ai_backlog").remove("ai_adpf_tight").remove("ai_npu_grey_neon").apply()
        syncSched()
        setAiRms(0f); setAiFormant(0f); setAiPin(true); setAiMic(0)
        prefs.edit().remove("ai_formant_algo").apply()
        com.taocrypt.micmask.inject.MicInjector.tuneFormantAlgo = LiveRvc.FORMANT_PSOLA
        clipEngine?.formantAlgo = LiveRvc.FORMANT_PSOLA
        prefs.edit().putBoolean("ai_phase_lock", false).putBoolean("ai_dn_in", false).putBoolean("ai_dn_out", false).apply()
        com.taocrypt.micmask.inject.MicInjector.tunePl = false; com.taocrypt.micmask.inject.MicInjector.tuneDnIn = false; com.taocrypt.micmask.inject.MicInjector.tuneDnOut = false
        commitAiTune(); aiResetGen.intValue++
    }
    /** round11 P1-c：清除换源记录（换源全部无效 / 源 7 会被抢占的学习记录） */
    fun clearSwitchRecords() {
        viewModelScope.launch {
            val r = kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { com.taocrypt.micmask.inject.MicInjector.clearSwitchRecords(ctx) } }
            _state.value = _state.value.copy(toast = r.getOrElse { L.e("清除换源记录失败", it); tr("操作失败：{0}", it.message) })
        }
    }
    /** 兜底：退出后仍在变声、停不下来时，结束所有注入进程（含卡死、孤儿的），真麦克风随之还原 */
    fun forceStopInjectors() {
        stopAll()
        _state.value = _state.value.copy(toast = tr("正在结束注入进程…"))
        viewModelScope.launch {
            val r = kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { com.taocrypt.micmask.inject.MicInjector.forceKillAll(ctx) } }
            _state.value = _state.value.copy(toast = r.getOrElse { L.e("停止注入失败", it); tr("操作失败：{0}", it.message) })
        }
    }

    /** 一键还原：把被设成 ignore/deny 的 PLAY_AUDIO 改回 allow，并清掉残留注入进程 */
    fun repairAudio() {
        stopAll()
        _state.value = _state.value.copy(toast = tr("正在检查…"))
        viewModelScope.launch {
            val r = kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { com.taocrypt.micmask.inject.MicInjector.repairAudio(ctx) } }
            _state.value = _state.value.copy(toast = r.getOrElse { L.e("音频还原失败", it); tr("还原失败：{0}", it.message) })
        }
    }
    fun setLiveFloat(on: Boolean) {
        if (on && !canFloat()) { _state.value = _state.value.copy(toast = tr("请先授予「显示在其他应用上层」权限")); requestFloatPermission(); return }
        prefs.edit().putBoolean("lf_on", on).apply()
        LiveFloatService.toggle(ctx, on)
        _state.value = _state.value.copy(liveFloat = on)
    }
    /** 启动时恢复上次的悬浮窗开关 */
    private fun restoreLiveFloat() {
        if (CrashGuard.safeMode) return   // 安全模式不恢复悬浮窗
        if (prefs.getBoolean("lf_on", false) && !LiveFloatService.running && canFloat()) {
            LiveFloatService.toggle(ctx, true); _state.value = _state.value.copy(liveFloat = true)
            L.i("UI 恢复悬浮窗")
        }
    }
    fun refreshLiveFloat() { _state.value = _state.value.copy(liveFloat = LiveFloatService.running) }

    fun setLiveMonitor(on: Boolean) {
        _state.value = _state.value.copy(liveMonitor = on)
        prefs.edit().putBoolean("monitor", on).apply()
        com.taocrypt.micmask.inject.MicInjector.setMonitor(on)
        L.i("UI 耳返 → $on")
    }

    /** 录制预览：录 [sec] 秒变声结果，录完自动在本机回放（需实时变声在运行） */
    private var recJob: kotlinx.coroutines.Job? = null
    /** 按住录制：down=true 开始；松手 down=false 回放；cancel=true 丢弃 */
    fun holdPreview(down: Boolean, cancel: Boolean = false) {
        val inj = com.taocrypt.micmask.inject.MicInjector
        if (down) {
            if (!inj.liveOn) { _state.value = _state.value.copy(toast = tr("先开始变声，再按住录制预览")); return }
            recJob?.cancel()
            inj.capturePreview(30)
            recJob = viewModelScope.launch {
                var t = 0
                while (t < 30) { _state.value = _state.value.copy(previewPhase = 1, previewLeft = t.coerceAtLeast(1)); kotlinx.coroutines.delay(1000); t++ }
                finishPreview()   // 录满 30 秒自动结束
            }
        } else {
            if (_state.value.previewPhase != 1) return
            recJob?.cancel()
            if (cancel) {
                inj.capturePreview(-1); _state.value = _state.value.copy(previewPhase = 0, previewLeft = 0)
                L.i("UI 预览 取消")
            } else recJob = viewModelScope.launch { finishPreview() }
        }
    }

    /** 松手：等变声尾巴（转换中）→ 回放（播放中，倒计时）→ 空闲 */
    private suspend fun finishPreview() {
        _state.value = _state.value.copy(previewPhase = 2, previewLeft = 0)
        val r = withContext(Dispatchers.IO) { com.taocrypt.micmask.inject.MicInjector.capturePreview(0) }
        val tail = r[0]; val dur = r[1]
        L.i("UI 预览 松手回放 尾巴=${tail}ms 时长=${dur}ms")
        if (dur <= 0) { _state.value = _state.value.copy(previewPhase = 0, previewLeft = 0, toast = tr("太短了，按住多说一会儿")); return }
        if (r.getOrNull(2) == -1) _state.value = _state.value.copy(toast = tr("试听只回放了已收到的部分，可能缺几个字，可以再录一次试试"))
        if (tail > 0) kotlinx.coroutines.delay(tail.toLong() + 150)
        var left = dur
        while (left > 0) {
            _state.value = _state.value.copy(previewPhase = 3, previewLeft = (left + 999) / 1000)
            val step = minOf(left, 1000); kotlinx.coroutines.delay(step.toLong()); left -= step
        }
        _state.value = _state.value.copy(previewPhase = 0, previewLeft = 0)
    }

    fun exportLogs() {
        _state.value = _state.value.copy(logMsg = tr("正在导出…"))
        Thread {
            val m = runCatching { tr("已导出到 ") + L.exportToDownloads(ctx) }.getOrElse { tr("导出失败：{0}", it.message) }
            _state.value = _state.value.copy(logMsg = m)
        }.start()
    }

    /** 性能测试：在本机实测各档合成器，选能稳定跑的最低延迟档，结果记住 */
    fun dismissBenchDialog() { _state.value = _state.value.copy(benchDialog = null) }
    fun baseMissing(): Boolean = ModelStore.locate(ctx, ModelStore.HUBERT) == null || ModelStore.locate(ctx, ModelStore.RMVPE) == null
    fun dismissBaseDialog() { _state.value = _state.value.copy(baseMissDialog = false) }
    fun dismissShellNoRoute() { _state.value = _state.value.copy(shellNoRouteAsk = false) }
    fun dismissShizukuCompat() { _state.value = _state.value.copy(shizukuCompatAsk = false) }
    /** 外放回音提示：关闭；[never] = 不再提示 */
    fun echoHintDone(never: Boolean) {
        if (never) { prefs.edit().putBoolean("echo_hint_off", true).apply(); L.i("UI 外放回音提示 → 不再提示") }
        _state.value = _state.value.copy(echoAsk = false)
    }
    /** 现在是不是外放（没接有线 / USB / 蓝牙等耳机类输出） */
    fun speakerOut(): Boolean = runCatching {
        val am = ctx.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
        com.taocrypt.micmask.inject.EchoPolicy.guessFromConnected(am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).map { it.type }) ==
            com.taocrypt.micmask.inject.EchoPolicy.Out.SPEAKER
    }.getOrDefault(false)
    private var monConfirmMs = 0L
    /**
     * 用户点耳返开关：外放时打开先确认（耳返从扬声器放出来会啸叫 / 回音）。App 内弹确认框；
     * 悬浮窗（[fromFloat]）弹 Toast，4 秒内再点一次才打开。关耳返、戴着耳机时直接生效
     */
    fun requestLiveMonitor(on: Boolean, fromFloat: Boolean = false) {
        if (!on || !speakerOut()) { setLiveMonitor(on); return }
        if (!fromFloat) { _state.value = _state.value.copy(monSpeakerAsk = true); return }
        val now = System.currentTimeMillis()
        if (now - monConfirmMs <= 4000L) { monConfirmMs = 0L; L.i("UI 耳返：外放，悬浮窗二次确认打开"); setLiveMonitor(true) }
        else { monConfirmMs = now; toast(tr("外放时开耳返会啸叫、产生回音，建议先戴耳机；4 秒内再点一次确认打开")) }
    }
    fun monSpeakerDone(open: Boolean) {
        _state.value = _state.value.copy(monSpeakerAsk = false)
        L.i("UI 耳返：外放确认 → ${if (open) "仍然打开" else "取消"}")
        if (open) setLiveMonitor(true)
    }
    /**
     * 测速配置口径更新（2026-12：配置身份去掉 App 安装时间、平时绑大核的机型新增「默认绑大核」基线并换口径）后，
     * 注入进程里的旧测速配置都对不上新键、不再使用；音色列表里留着的旧「本音色测速结果」摘要会误导，启动时清掉一次并提示。
     * 旧性能测试（非天玑）的摘要不受影响（它不存测速配置）。
     */
    private fun calEpochCleanup() = runCatching {
        if (prefs.getString("cal_epoch", "") == CAL_EPOCH) return@runCatching
        val lp = ctx.getSharedPreferences("live", 0)
        val stale = lp.all.filter { (k, v) -> k.startsWith("bench_") && (v as? String)?.startsWith("本音色测速结果") == true }.keys
        if (stale.isNotEmpty()) lp.edit().apply { stale.forEach { remove(it) } }.apply()
        prefs.edit().putString("cal_epoch", CAL_EPOCH).apply()
        if (stale.isNotEmpty()) {
            L.i("测速口径更新（$CAL_EPOCH）：旧测速配置不再使用，清除 ${stale.size} 个音色的测速摘要")
            _state.value = _state.value.copy(toast = tr("测速规则已更新，之前的测速配置已失效（现在会和「默认绑大核」一起比较），需要时请重新测速"))
        }
    }.onFailure { L.w("测速口径更新清理失败：${it.message}") }

    fun calibrateVoice(clear: Boolean) {
        val inj = com.taocrypt.micmask.inject.MicInjector
        val st = _state.value
        if (inj.liveOn || st.liveOn || st.liveBenching || threadTune.isActive) return
        if (!LiveRvc.modelPresent(ctx) || baseMissing()) {
            _state.value = st.copy(benchDialog = tr("缺实时变声模型，先在模型页导入"))
            return
        }
        _state.value = st.copy(liveBenching = true, liveMsg = if (clear) tr("正在清除测速配置…") else if (CpuPin.mediaTek && aiSchedPr3()) tr("正在用内置人声测速，中断后 30 分钟内再点「性能测试」可接着测")
            else tr("正在用内置人声测速，中断后 30 分钟内再点「CPU／NEON 实验测速」可接着测"))
        syncTune()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val names = ModelStore.liveNames(ctx)
                    if (clear) inj.clearCalibration(ctx, names, st.aiPitch) else inj.calibrate(ctx, names, st.aiPitch)
                }.getOrElse { tr("失败：{0}", it.message) }
            }
            L.i("RVC-CAL UI voice=${st.liveVoice} clear=$clear $result")
            val summary = result.lineSequence().take(2).joinToString(" ")
            val current = _state.value
            if (current.liveVoice == st.liveVoice && !result.startsWith("失败")) {
                val editor = ctx.getSharedPreferences("live", 0).edit()
                if (clear) editor.remove("bench_${st.liveVoice}") else editor.putString("bench_${st.liveVoice}", summary)
                editor.apply()
            }
            _state.value = current.copy(liveBenching = false, liveMsg = summary, benchDialog = result,
                liveBench = if (current.liveVoice == st.liveVoice) summary else current.liveBench)
        }
    }

    /** 2.1.1：性能测试的线程寻优在后台跑（主测速一完成就弹结果），寻优中点开始变声 = 停掉寻优、测完手上这组后自动开始 */
    private val threadTune = BenchThreadTune()

    fun runLiveBench() {
        if (_state.value.importing) return
        // 天玑走 PR #3 调度时「性能测试」= 联合测速；改成 27 版调度后回到 alpha.27 的测速
        if (CpuPin.mediaTek && aiSchedPr3()) { calibrateVoice(false); return }
        if (com.taocrypt.micmask.inject.MicInjector.liveOn || _state.value.liveBenching || threadTune.isActive) return
        if (!LiveRvc.modelPresent(ctx)) { _state.value = _state.value.copy(liveBench = tr("缺实时变声模型，先在模型页导入")); return }
        _state.value = _state.value.copy(liveBenching = true, liveMsg = tr("性能测试中，约 1–2 分钟…"))
        Thread {
            // 用「全自动」测：档位自动、声码器各方式都测，装了 NPU 组件就连 HuBERT 也试 NPU；测完把最快的配置存下来
            // 档位 / 声码器只对这次测速临时指定（liveBench 参数），不改全局 tune 参数
            val inj = com.taocrypt.micmask.inject.MicInjector
            val raw = runCatching { inj.liveBench(ctx, ModelStore.liveNames(ctx), tier = 0, voc = if (npuInstalled()) hubertNpuFlags() else 0) }.getOrElse { "失败：${it.message}" }
            val r = raw.substringBefore('§')
            L.i("UI 性能测试结果：$raw")
            val voice = _state.value.liveVoice
            if (!r.startsWith("失败")) ctx.getSharedPreferences("live", 0).edit().putString("bench_$voice", r).apply()
            val parts = raw.substringAfter('§', "").split(';').takeIf { it.size >= 2 && !r.startsWith("失败") }
            if (parts == null) {
                _state.value = _state.value.copy(liveBenching = false, liveBench = r, liveMsg = if (r.startsWith("失败")) r else tr("性能测试完成"),
                    benchDialog = if (r.startsWith("失败")) r else listOf(tr("性能测试完成"), r).joinToString("\n\n"))
                return@Thread
            }
            val kind = parts[0]; val hub = parts[1]
            // phone15：NPU/NEON 是「试跑出错」才落到 ORT 时，不把 ORT 钉成设置，留「自动」（每次开变声重新测速选最快，出错的那次不影响下次）
            val trialFailed = parts.getOrNull(2) == "fail" && kind == "ORT"
            val v = when (kind) { "NEON" -> 2; "NPU" -> 3; else -> if (trialFailed) 0 else 1 }
            if (trialFailed) L.w("UI 性能测试：拆分声码器试跑出错，声码器保持「自动」而不是钉成 ORT 整图")
            prefs.edit().putString("ai_vocoder", when (v) { 2 -> "neon16"; 3 -> "npu"; 0 -> "auto"; else -> "ort" }).apply {
                if (hubertNpuSupported()) putBoolean("ai_hubert_npu", hub == "1")
            }.apply()
            setAiTune(tier = 0)
            inj.tuneVoc = aiTuneVoc(); commitAiTune()
            val vocLabel = if (trialFailed) tr("自动（NPU 试跑出错，未固定为 ORT）") else kind
            val hubLabel = if (hub == "1") "NPU" else "CPU"
            // 线程寻优：在已选声码器下试几组「特征/合成」线程，取两段较慢者最小、其次总和最小的一组
            val cores = Runtime.getRuntime().availableProcessors()
            fun ms(x: String, k: String) = Regex("$k (\\d+)ms").find(x)?.groupValues?.get(1)?.toIntOrNull()
            // round10 P1（7 Gen 3）：特征 / 合成是分开单测的，实际两段并行跑。绑大核时两段合计线程不超过大核数（4 大核上 4/4 = 8 线程互相抢核，实测慢 1.7–2 倍）；
            // 不绑或大核不可区分时以核心数为上限。当前设置本身超限（旧版测出的手动 4/4）时不作为候选
            // 大核数与平时「默认绑大核」用的是同一套判定（RvcDefaultPin.legacyBig），避免测出的线程按另一套核心数取上限
            val nBig = if (aiPin()) CpuPin.legacyBigCores(CpuPin.topology()).size else 0
            val thLim = if (nBig >= 2) nBig else cores
            val curF = _state.value.aiFeatTh; val curS = _state.value.aiSynTh
            val curDefault = curF == LiveRvc.FEAT_THREADS && curS == LiveRvc.SYN_THREADS   // 默认 3/4 由 LiveRvc.effThreads 自动串行 / 自适应，不算超限
            val curOk = curDefault || curF + curS <= thLim
            L.i("UI 性能测试：线程候选上限 两段合计 ≤ $thLim（${if (nBig >= 2) "绑大核，大核 $nBig 个" else "核心 $cores"}）；当前 $curF/$curS${if (curOk) "" else " 超限，不保留"}")
            val cands = BenchThreadTune.candidates(thLim, curF, curS)
            if (cands.isEmpty() || !threadTune.begin()) {
                // 没有可试的线程组：直接出结果（与以前一样）
                val applied = tr("已自动采用：档位自动 · 声码器 {0} · HuBERT {1} · 线程 {2}/{3}", vocLabel, hubLabel, curF, curS)
                L.i("UI 性能测试：$applied（无线程候选）")
                _state.value = _state.value.copy(liveBenching = false, liveBench = r, liveMsg = applied, benchDialog = listOf(applied, r).joinToString("\n\n"))
                return@Thread
            }
            // 主测速完成：立刻弹结果，线程寻优在后台继续（以前要等最多 9 组线程都测完才弹，用户反馈「测完半天才弹」）
            val head = tr("已自动采用：档位自动 · 声码器 {0} · HuBERT {1}", vocLabel, hubLabel)
            val tuningNote = tr("正在后台试 {0} 组线程，完成后自动采用最快的一组并提示；可以先关掉这个窗口。期间点「开始」会先结束寻优再开始变声", cands.size)
            val shown = listOf(head, tuningNote, r).joinToString("\n\n")
            _state.value = _state.value.copy(liveBenching = false, benchTuning = true, liveBench = r, liveMsg = tr("性能测试：试线程…"), benchDialog = shown)
            L.i("UI 性能测试：$head；后台线程寻优 ${cands.size} 组")
            var best = Triple(curF, curS, 0 to 0)
            var applied = ""
            var pending = false
            try {
                // 基线 = 当前设置在平时的跑法（ai_pin 开时绑大核；默认 3/4 在大核少时按 alpha.27 规则串行，摘要里带「· 串行」）。
                // 每块耗时：并行取两段较慢者，串行取两段之和（RvcDefaultPin.benchCost），以前一律按并行算会把串行基线算得过快
                val curSerial = r.contains("· 串行")
                best = Triple(curF, curS, if (curOk) (ms(r, "特征") ?: 9999) to (ms(r, "合成") ?: 9999) else 99999 to 99999)
                var bestCost = if (curOk) RvcDefaultPin.benchCost(best.third.first, best.third.second, curSerial) else 99999
                L.i("UI 性能测试：基线 $curF/$curS${if (curSerial) " 串行" else " 并行"}${if (nBig >= 2) " 绑大核" else ""} 每块 ${bestCost}ms")
                val tier = _state.value.aiTier; val voc = inj.tuneVoc
                var stopped = false
                for ((f, s) in cands) {
                    if (threadTune.shouldStop()) { stopped = true; break }
                    _state.value = _state.value.copy(liveMsg = tr("性能测试：试线程 {0}/{1}…", f, s))
                    // 线程只对这次测速生效：寻优中途开始变声 / 改设置都不会带着试验线程跑
                    val x = runCatching { inj.liveBench(ctx, ModelStore.liveNames(ctx), tier = tier, voc = voc, feat = f, syn = s) }.getOrDefault("失败").substringBefore('§')
                    val a = ms(x, "特征") ?: continue; val b = ms(x, "合成") ?: continue
                    val cost = RvcDefaultPin.benchCost(a, b, x.contains("· 串行"))
                    L.i("UI 线程 $f/$s：特征 ${a}ms 合成 ${b}ms 每块 ${cost}ms${if (x.contains("· 串行")) "（串行）" else ""}")
                    val (pa, pb) = best.third
                    if (RvcDefaultPin.benchBetter(cost, a + b, bestCost, pa + pb)) { best = Triple(f, s, a to b); bestCost = cost }
                }
                if (stopped || threadTune.shouldStop()) L.i("UI 性能测试：线程寻优被中断（开始变声或界面关闭），按已测的最快一组采用")
                val nowF = _state.value.aiFeatTh; val nowS = _state.value.aiSynTh
                if (BenchThreadTune.userChanged(curF, curS, nowF, nowS)) {
                    // 寻优期间用户手动改了线程：尊重用户，不覆盖
                    applied = tr("线程寻优期间你手动改了线程，保留你的设置 {0}/{1}", nowF, nowS)
                } else {
                    setAiTune(feat = best.first, syn = best.second)
                    prefs.edit().putInt("ai_feat_th", best.first).putInt("ai_syn_th", best.second).apply()
                    syncTune(); commitAiTune()
                    applied = tr("已自动采用：档位自动 · 声码器 {0} · HuBERT {1} · 线程 {2}/{3}", vocLabel, hubLabel, best.first, best.second)
                }
                L.i("UI 性能测试：$applied")
            } catch (t: Throwable) {
                L.w("UI 性能测试：线程寻优出错：${t.message}")
                syncTune()
                applied = tr("线程寻优出错，线程保持 {0}/{1}", _state.value.aiFeatTh, _state.value.aiSynTh)
            } finally {
                pending = threadTune.finish()
            }
            val done = tr("线程寻优完成：{0}", applied)
            val cur = _state.value
            // 结果窗口还开着就原地更新，关掉了就用提示条告诉用户；不再二次弹窗
            val dialogOpen = cur.benchDialog == shown
            _state.value = cur.copy(benchTuning = false, liveMsg = if (pending) cur.liveMsg else applied,
                benchDialog = if (dialogOpen) listOf(applied, r).joinToString("\n\n") else cur.benchDialog,
                toast = if (dialogOpen) cur.toast else done)
            if (pending) viewModelScope.launch(Dispatchers.Main) {
                // 寻优中点过「开始」：现在补上（期间已经由别的入口开始了就不再切换，免得变成「停止」）
                if (!_state.value.liveOn && !com.taocrypt.micmask.inject.MicInjector.liveOn) { L.i("UI 线程寻优已结束，补上刚才的「开始变声」"); toggleLive() }
            }
        }.start()
    }

    // ---------------------------------------------------------------- v2 模型仓库 / 音色管理
    private var repoManifest: com.taocrypt.micmask.repo.ModelRepo.Manifest? = null

    // 本地音色排序：置顶的在前，其余按拖动后的顺序。
    private fun voicePins(): Set<String> = prefs.getString("voicePins", "")!!.split('\n').filter { it.isNotEmpty() }.toCollection(LinkedHashSet())
    private fun orderVoices(all: List<String>): List<String> {
        val ord = prefs.getString("voiceOrder", "")!!.split('\n').filter { it.isNotEmpty() }
        val pins = voicePins()
        val idx = { v: String -> ord.indexOf(v).let { if (it < 0) Int.MAX_VALUE else it } }
        return all.sortedWith(compareBy<String>({ if (it in pins) 0 else 1 }, { if (it in pins) pins.indexOf(it) else idx(it) }))
    }
    private fun saveVoiceOrder(l: List<String>, pins: Set<String>) {
        prefs.edit().putString("voiceOrder", l.joinToString("\n")).putString("voicePins", pins.joinToString("\n")).apply()
        _state.value = _state.value.copy(liveVoices = orderVoices(l), voicePins = pins)
    }
    fun togglePinVoice(v: String) {
        val p = LinkedHashSet(_state.value.voicePins); if (!p.remove(v)) p.add(v)
        saveVoiceOrder(_state.value.liveVoices, p)
    }
    /** 拖动排序：只在同一组内移动（置顶组 / 普通组），跨组以置顶状态为准 */
    fun moveVoice(from: Int, to: Int) {
        val l = _state.value.liveVoices.toMutableList()
        if (from !in l.indices || to !in l.indices || from == to) return
        val v = l.removeAt(from); l.add(to, v)
        val pins = _state.value.voicePins
        // 置顶组的顺序 = 拖完后它们在列表里的顺序
        saveVoiceOrder(l, l.filter { it in pins }.toCollection(LinkedHashSet()))
    }

    fun setRepoTab(t: String) { _state.value = _state.value.copy(repoTab = t) }
    fun setRepoQuery(q: String) { _state.value = _state.value.copy(repoQuery = q) }
    fun setRepoFilter(u: String) { _state.value = _state.value.copy(repoFilter = u) }
    fun setRepoUrl(v: String) = setRepos(listOf(RepoEntry(v.trim())))
    /** 保存仓库列表（去空、按地址去重）；旧键 repoUrl 同步为第一个启用的，降级到旧版本也能用 */
    fun setRepos(list: List<RepoEntry>, refresh: Boolean = false) {
        val l = list.map { it.copy(url = it.url.trim(), name = it.name.trim()) }.filter { it.url.isNotEmpty() }.distinctBy { it.url }
        val arr = org.json.JSONArray(); l.forEach { arr.put(org.json.JSONObject().put("url", it.url).put("name", it.name).put("on", it.on)) }
        val first = l.firstOrNull { it.on }?.url.orEmpty()
        prefs.edit().putString("repos", arr.toString()).putString("repoUrl", first).apply()
        _state.value = _state.value.copy(repos = l, repoUrl = first)
        if (refresh) refreshRepo(com.taocrypt.micmask.repo.RepoRefreshGate.Kind.FORCE)
    }
    /** 新增或修改（old 为原地址，null 表示新增） */
    fun saveRepo(old: String?, url: String, name: String) {
        val e = RepoEntry(url.trim(), name.trim(), true); val l = _state.value.repos
        setRepos(if (old == null) l + e else l.map { if (it.url == old) e.copy(on = it.on) else it }, refresh = true)
    }
    /** after-211：添加 / 修改仓库前检查清单；同一清单已在列表里也算错误 */
    suspend fun checkRepo(old: String?, url: String): com.taocrypt.micmask.repo.ModelRepo.Check {
        val R = com.taocrypt.micmask.repo.ModelRepo
        val mu = R.manifestUrl(url)
        _state.value.repos.firstOrNull { it.url != old && R.manifestUrl(it.url) == mu && mu.isNotEmpty() }?.let {
            return com.taocrypt.micmask.repo.ModelRepo.Check(mu, tr("这个仓库已经添加过了（{0}）", it.label)) }
        val c = kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { R.check(url) }.getOrElse { com.taocrypt.micmask.repo.ModelRepo.Check(mu, it.message ?: "?") } }
        L.i("仓库检查 $mu：" + (c.error.ifEmpty { c.summary }) + if (c.warnings.isNotEmpty()) " · 提示 ${c.warnings.size} 条" else "")
        return c
    }
    fun removeRepo(url: String) = setRepos(_state.value.repos.filter { it.url != url }, refresh = true)
    fun toggleRepo(url: String, on: Boolean) = setRepos(_state.value.repos.map { if (it.url == url) it.copy(on = on) else it }, refresh = true)
    /** 拖动排序结束时调用 */
    fun moveRepo(from: Int, to: Int) {
        val l = _state.value.repos.toMutableList()
        if (from !in l.indices || to !in l.indices || from == to) return
        l.add(to, l.removeAt(from)); setRepos(l, refresh = true)
    }

    private val repoGate = com.taocrypt.micmask.repo.RepoRefreshGate()

    /**
     * 获取模型列表。[kind]：MANUAL = 用户点刷新（冷却内只提示）；AUTO = 页面自动补拉（只防并发）；
     * FORCE = 添加 / 编辑 / 开关 / 排序仓库后（进行中则结束后再刷一次）。规则见 RepoRefreshGate
     */
    fun refreshRepo(kind: com.taocrypt.micmask.repo.RepoRefreshGate.Kind = com.taocrypt.micmask.repo.RepoRefreshGate.Kind.AUTO) {
        if (_state.value.repos.none { it.on } && !repoGate.running) { refreshRepoNow(); return }
        when (val d = repoGate.request(android.os.SystemClock.elapsedRealtime(), kind)) {
            is com.taocrypt.micmask.repo.RepoRefreshGate.Decision.Cooldown -> _state.value = _state.value.copy(toast = tr("刚刚已刷新，请 {0} 秒后再试", d.secondsLeft))
            com.taocrypt.micmask.repo.RepoRefreshGate.Decision.Start -> refreshRepoNow()
            else -> {}  // 进行中：不重复发起（FORCE 已排队，结束后再刷）
        }
    }

    private fun refreshRepoDone() {
        if (repoGate.finish(android.os.SystemClock.elapsedRealtime())) refreshRepo(com.taocrypt.micmask.repo.RepoRefreshGate.Kind.FORCE)
    }

    private fun refreshRepoNow() {
        val urls = _state.value.repos.filter { it.on }.map { it.url }
        if (urls.isEmpty()) {
            repoManifest = null
            stopVoicePreview()
            _state.value = _state.value.copy(repoModels = emptyList(), repoPreviewSource = null, repoOk = false, repoMsg = if (_state.value.repos.isEmpty()) tr("还没填模型仓库地址（设置页）") else tr("模型仓库都已关闭（设置页）"))
            if (repoGate.running) refreshRepoDone()
            return
        }
        _state.value = _state.value.copy(repoLoading = true, repoOk = false, repoMsg = tr("正在获取模型列表…"))
        viewModelScope.launch {
            val r = kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { com.taocrypt.micmask.repo.ModelRepo.fetchAll(urls) } }
            r.onSuccess { repoManifest = it; _state.value = _state.value.copy(repoPreviewSource = it.previewSource) }
            _state.value = _state.value.copy(repoLoading = false,
                repoOk = r.getOrNull()?.let { m -> !(m.errors.isNotEmpty() && m.models.isEmpty()) } ?: false,
                repoModels = r.getOrNull()?.models ?: _state.value.repoModels,
                // 多仓库时部分失败也照常显示能拿到的
                repoMsg = r.fold({ m -> when { m.errors.isNotEmpty() && m.models.isEmpty() -> tr("获取失败：") + m.errors.joinToString("；")
                    m.errors.isNotEmpty() -> tr("部分仓库获取失败：") + m.errors.joinToString("；"); m.models.isEmpty() -> tr("仓库里还没有模型"); else -> "" } },
                    { L.e("模型仓库获取失败", it); tr("获取失败：{0}", it.message) }))
            refreshRepoDone()
        }
    }

    // ---- 模型仓库音色试听（VoicePreview / VoicePreviewPlayer）：按需下载到 cacheDir/previews，校验后用媒体音量外放，不进变声链路 ----
    /** 正在播的试听（VoicePreview.token：「音色id/male」，原声「.source/male」） */
    val prevPlaying = androidx.compose.runtime.mutableStateOf<String?>(null)
    /** 正在下载 / 准备的试听 */
    val prevLoading = androidx.compose.runtime.mutableStateOf<String?>(null)
    /** 播放进度 0..1（单独的 Compose 状态，不刷整个 UiState） */
    val prevProgress = androidx.compose.runtime.mutableFloatStateOf(0f)
    /** 试听素材：male = 男声原素材，female = 女声原素材；记住上次选择 */
    val prevSrc = androidx.compose.runtime.mutableStateOf(prefs.getString("repoPreviewSrc", null)?.takeIf { it in com.taocrypt.micmask.repo.VoicePreview.KEYS } ?: com.taocrypt.micmask.repo.VoicePreview.MALE)
    private var prevJob: kotlinx.coroutines.Job? = null

    fun setVpSrc(k: String) {
        if (k !in com.taocrypt.micmask.repo.VoicePreview.KEYS || prevSrc.value == k) return
        prevSrc.value = k; prefs.edit().putString("repoPreviewSrc", k).apply()
        stopVoicePreview()
    }

    fun stopVoicePreview() {
        prevJob?.cancel(); prevJob = null
        VoicePreviewPlayer.stop()
        if (prevPlaying.value != null) prevPlaying.value = null
        if (prevLoading.value != null) prevLoading.value = null
        prevProgress.floatValue = 0f
    }

    /** 试听 / 停止：[m] 为 null 播原声（previewSource）。再点同一个 = 停止；点别的先停当前的（同一时间只播一个） */
    fun toggleVoicePreview(m: com.taocrypt.micmask.repo.ModelRepo.RModel?, key: String) {
        val VP = com.taocrypt.micmask.repo.VoicePreview
        val token = VP.token(m?.id, key)
        val same = prevPlaying.value == token || prevLoading.value == token
        stopVoicePreview()
        if (same) return
        val clip = (if (m == null) _state.value.repoPreviewSource?.clips?.get(key) else m.preview[key]) ?: return
        val dst = VP.cacheFile(java.io.File(ctx.cacheDir, "previews"), m?.id, key)
        prevLoading.value = token
        val what = m?.name?.ifBlank { m.id } ?: tr("原声")
        prevJob = viewModelScope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching { VP.ensure(dst, clip) { _, f -> com.taocrypt.micmask.repo.ModelRepo.downloadPreview(clip, f) } }
            }
            if (prevLoading.value != token) return@launch
            prevLoading.value = null
            r.onFailure {
                if (it is kotlinx.coroutines.CancellationException) return@launch
                L.w("试听下载失败 $token：${it.message}")
                _state.value = _state.value.copy(toast = tr("试听下载失败：{0}", it.message ?: it.javaClass.simpleName)); return@launch
            }
            L.i("试听 $token（${if (r.getOrNull() == true) "缓存" else "已下载"}）${clip.size}B")
            val ok = runCatching {
                VoicePreviewPlayer.play(dst, onEnd = { if (prevPlaying.value == token) { prevPlaying.value = null; prevProgress.floatValue = 0f } },
                    onError = { e -> L.w("试听播放出错 $token：$e"); if (prevPlaying.value == token) { prevPlaying.value = null; prevProgress.floatValue = 0f }
                        _state.value = _state.value.copy(toast = tr("试听播放失败：{0}", what)) })
            }.onFailure { L.w("试听播放失败 $token：${it.message}"); dst.delete(); _state.value = _state.value.copy(toast = tr("试听播放失败：{0}", what)) }.isSuccess
            if (!ok) return@launch
            prevPlaying.value = token; prevProgress.floatValue = 0f
            while (prevPlaying.value == token) {
                VoicePreviewPlayer.position()?.let { (p, d) -> prevProgress.floatValue = VP.progress(p, d) }
                kotlinx.coroutines.delay(200)
            }
        }
    }

    fun downloadRepoModel(m: com.taocrypt.micmask.repo.ModelRepo.RModel, onlyMissing: Boolean = false) {
        val man = repoManifest ?: return
        if (_state.value.dlId != null || com.taocrypt.micmask.inject.MicInjector.liveOn) return
        _state.value = _state.value.copy(dlId = m.id, dlProgress = 0f, dlName = "")
        com.taocrypt.micmask.repo.DownloadService.start(ctx, m.name.ifBlank { m.id })
        viewModelScope.launch {
            val r = try { kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching { com.taocrypt.micmask.repo.ModelRepo.download(ctx, man, m, onlyMissing) { p, n -> _state.value = _state.value.copy(dlProgress = p, dlName = n); com.taocrypt.micmask.repo.DownloadService.progress(ctx, p, n) } }
            } } finally { com.taocrypt.micmask.repo.DownloadService.stop(ctx) }
            _state.value = _state.value.copy(dlId = null, dlName = "",
                toast = r.fold({ if (onlyMissing) tr("已补全：{0}", m.name) else tr("已下载：{0}", m.name) }, { L.e("模型下载失败", it); tr("下载失败：{0}", it.message) + dlNetNote(it) }))
            if (r.isSuccess && m.name.isNotBlank()) ModelStore.voices(ctx).firstOrNull { it == m.id }?.let { ModelStore.setVoiceAlias(ctx, it, m.name) }
            refreshModels()
        }
    }

    /** 从模型仓库下载文件变声（句级）模型，只下缺的 */
    fun downloadFileModel() {
        if (_state.value.dlId != null) return
        val man = repoManifest
        if (man == null) { refreshRepo(); _state.value = _state.value.copy(toast = tr("正在获取仓库清单，稍后再点一次")); return }
        _state.value = _state.value.copy(dlId = "file", dlProgress = 0f, dlName = "")
        com.taocrypt.micmask.repo.DownloadService.start(ctx, tr("句级模型"))
        viewModelScope.launch {
            val r = try { kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching { com.taocrypt.micmask.repo.ModelRepo.downloadFileModel(ctx, man) { p, n -> _state.value = _state.value.copy(dlProgress = p, dlName = n); com.taocrypt.micmask.repo.DownloadService.progress(ctx, p, n) } }
            } } finally { com.taocrypt.micmask.repo.DownloadService.stop(ctx) }
            _state.value = _state.value.copy(dlId = null, dlName = "",
                toast = r.fold({ tr("句级模型已就绪") }, { L.e("句级模型下载失败", it); tr("下载失败：{0}", it.message) + dlNetNote(it) }))
            refreshModels()
        }
    }

    fun repoInstalled(m: com.taocrypt.micmask.repo.ModelRepo.RModel): Boolean = com.taocrypt.micmask.repo.ModelRepo.installed(ctx, m)
    fun repoMissing(m: com.taocrypt.micmask.repo.ModelRepo.RModel): Int = com.taocrypt.micmask.repo.ModelRepo.missing(ctx, m).size

    fun voiceLabel(v: String): String = ModelStore.voiceLabel(ctx, v)
    /** 只有兼容模式模型（w-okada 原版 ONNX，整段推理、比流式版慢很多） */
    fun isCompatVoice(v: String): Boolean = ModelStore.isCompatOnly(ctx, v)
    fun voiceSizeMb(v: String): Float = ModelStore.voiceSize(ctx, v) / 1048576f

    fun renameVoice(v: String, alias: String) {
        ModelStore.setVoiceAlias(ctx, v, alias)
        refreshVoices()
    }

    // ---------------------------------------------------------------- 音色导出（phone15）
    /**
     * 导出包 = 「导入模型」能直接吃的 zip：音色的流式合成器（<音色>_stream[_b50]_<qdq|fp32|d8|compat>.onnx）、
     * 检索索引（<音色>_stream_index.bin）、说明文件 micmask-voice.json（显示名、文件清单、导出版本）。
     * 可选带上基础模型（HuBERT / RMVPE，导入方没有时才需要）。
     * 本机生成的缓存（QNN 上下文 *.ctx.onnx、NEON 拆分前半图 *.pre.onnx、ORT 优化缓存 *.ort、测速结果）和 QNN 运行库一律不打包：
     * 文件名只按 VOICE_RE / INDEX_RE 精确匹配，另外再按关键字兜底排除。
     */
    fun voiceExportFiles(v: String, withBase: Boolean): List<File> {
        val bad = Regex("(?i)(qnn|htp|\\.ctx\\.|\\.pre\\.onnx$|\\.ort$|\\.so$|\\.part$|libQnn|cdsp)")
        val fs = ModelStore.voiceFiles(ctx, v).filter { it.length() > 1024 && !bad.containsMatchIn(it.name) }
            .distinctBy { it.name }.sortedBy { it.name }
        val base = if (withBase) listOf(ModelStore.HUBERT, ModelStore.RMVPE).mapNotNull { ModelStore.locateInstalled(ctx, it) } else emptyList()
        return fs + base
    }
    fun voiceExportBytes(v: String, withBase: Boolean): Long = voiceExportFiles(v, withBase).sumOf { it.length() }
    fun voiceExportName(v: String): String {
        val n = voiceLabel(v).replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().take(40).ifEmpty { v }
        return "MicMask-voice-$n.zip"
    }
    private fun writeVoiceZip(os: java.io.OutputStream, v: String, withBase: Boolean): Int {
        val files = voiceExportFiles(v, withBase)
        if (files.none { ModelStore.VOICE_RE.matches(it.name) }) throw IllegalStateException(tr("这个音色没有可导出的模型文件"))
        java.util.zip.ZipOutputStream(os.buffered(1 shl 20)).use { z ->
            z.setLevel(java.util.zip.Deflater.BEST_SPEED)
            val man = org.json.JSONObject()
                .put("format", 1).put("voice", v).put("name", voiceLabel(v))
                .put("app", BuildConfig.VERSION_NAME).put("exportedAt", System.currentTimeMillis())
                .put("files", org.json.JSONArray(files.map { org.json.JSONObject().put("name", it.name).put("size", it.length()) }))
                .put("note", "MicMask 音色导出包：在 MicMask「AI 变声 › 导入模型」选择本 zip 即可导入。请勿传播未经授权的角色/真人音色。")
            z.putNextEntry(java.util.zip.ZipEntry(VOICE_MANIFEST)); z.write(man.toString(2).toByteArray(Charsets.UTF_8)); z.closeEntry()
            for (f in files) {
                z.putNextEntry(java.util.zip.ZipEntry(f.name).apply { time = f.lastModified() })
                f.inputStream().use { it.copyTo(z, 1 shl 20) }
                z.closeEntry()
            }
        }
        return files.size
    }
    /** 导出到用户用系统文件选择器（SAF）选的位置 */
    fun exportVoiceTo(v: String, uri: Uri, withBase: Boolean) {
        _state.value = _state.value.copy(toast = tr("正在导出 {0}…", voiceLabel(v)))
        viewModelScope.launch(Dispatchers.IO) {
            val r = runCatching { ctx.contentResolver.openOutputStream(uri, "w")!!.use { writeVoiceZip(it, v, withBase) } }
            r.onSuccess { L.i("UI 导出音色 $v → $uri（$it 个文件，基础模型=${withBase}）") }.onFailure { L.e("导出音色 $v 失败", it) }
            _state.value = _state.value.copy(toast = r.fold({ tr("已导出 {0}（{1} 个文件）", voiceLabel(v), it) }, { tr("导出失败：{0}", it.message) }))
        }
    }
    /** 导出到 cache/voiceshare/ 后交给系统分享（FileProvider）；回调在主线程，失败为 null */
    fun exportVoiceForShare(v: String, withBase: Boolean, done: (File?) -> Unit) {
        _state.value = _state.value.copy(toast = tr("正在打包 {0}…", voiceLabel(v)))
        viewModelScope.launch(Dispatchers.IO) {
            val r = runCatching {
                val dir = File(ctx.cacheDir, "voiceshare").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
                val f = File(dir, voiceExportName(v))
                f.outputStream().use { writeVoiceZip(it, v, withBase) }
                L.i("UI 导出音色 $v 用于分享：${f.name} ${f.length() shr 20}MB（基础模型=${withBase}）")
                f
            }.onFailure { L.e("导出音色 $v 失败", it) }
            r.exceptionOrNull()?.let { e -> _state.value = _state.value.copy(toast = tr("导出失败：{0}", e.message)) }
            kotlinx.coroutines.withContext(Dispatchers.Main) { done(r.getOrNull()) }
        }
    }

    /** 删除文件变声模型（合成器 + 检索索引）；先释放内存里的引擎 */
    fun deleteFileModels() {
        val s = _state.value
        if (s.busy || s.loadingEngine || s.dlId == "file") { _state.value = s.copy(toast = tr("正在转换或下载，完成后再删")); return }
        val e = engine
        engine = null
        fileEngineSettings = null
        _state.value = s.copy(engineLoaded = false, engineLog = "")
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { e?.close() }
            val b = ModelStore.deleteFileModels(ctx)
            L.i("UI 删除句级模型 ${b / 1048576}MB")
            withContext(Dispatchers.Main) {
                refreshModels()
                _state.value = _state.value.copy(toast = tr("已删除句级模型，释放 {0} MB", "%.0f".format(b / 1048576.0)))
            }
        }
    }

    fun fileModelBytes() = ModelStore.fileOnlyBytes(ctx)

    fun deleteVoice(v: String) {
        if (com.taocrypt.micmask.inject.MicInjector.liveOn) { _state.value = _state.value.copy(toast = tr("先停止实时变声再删除")); return }
        val st = _state.value
        if (st.busy && st.fileVcStarted && st.fileVoice == v) {
            toast(tr("正在转换，完成后再删"))
            return
        }
        val n = ModelStore.deleteVoice(ctx, v)
        L.i("UI 删除音色 $v（$n 个文件）")
        refreshModels()
        _state.value = _state.value.copy(toast = tr("已删除 {0}", ModelStore.voiceLabel(v)))
    }

    /** 白名单：已选包名集合（存成逗号分隔，沿用注入目标字段） */
    fun whitelist(): Set<String> = _state.value.liveTargets.split(',', ' ', ';').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    fun setWhitelist(pkgs: Set<String>) = setLiveTargets(pkgs.sorted().joinToString(","))

    /** 进程内供音开关（设置「运行模式」）；变声中不能改 */
    fun setZygMode(on: Boolean) {
        val inj = com.taocrypt.micmask.inject.MicInjector
        if (inj.liveOn || _state.value.liveOn) { toast(tr("请先关闭变声，再切换模式")); return }
        if (on && !inj.zygAvailable()) { toast(inj.zygUnavailableWhy()); return }
        inj.zygMode = on
        prefs.edit().putBoolean("zyg_mode", on).apply()
        _state.value = _state.value.copy(zygMode = on, zygRestart = if (on) _state.value.zygRestart else emptyList())
        L.i("UI 进程内供音 → ${if (on) "开" else "关"}（目标 ${inj.zygTargets.size} 个）")
        if (on) checkZygRestart()
    }

    fun zygTargets(): Set<String> = com.taocrypt.micmask.inject.MicInjector.zygTargets

    /** 进程内供音的目标应用（白名单）：存 prefs 并立刻写到 /dev/micmask/targets.txt（已在运行的目标应用要重启才加载） */
    fun setZygTargets(pkgs: Set<String>) {
        val inj = com.taocrypt.micmask.inject.MicInjector
        // round10：记下每个应用加入白名单的时刻，用来判断「正在运行的主进程是不是加入之前启动的」（Zygisk 只在 fork 时读白名单）
        val m = zygAddedAt(); val now = System.currentTimeMillis()
        (pkgs - m.keys).forEach { m[it] = now }; m.keys.retainAll(pkgs); saveZygAddedAt(m)
        inj.zygTargets = pkgs.toSet()
        prefs.edit().putStringSet("zyg_targets", pkgs.toSet()).apply()
        _state.value = _state.value.copy(zygTargets = pkgs.toSet(), zygRestart = _state.value.zygRestart.filter { it in pkgs })
        Thread {
            val err = inj.pushZygTargets()
            if (err != null) L.w("进程内供音：写白名单失败：$err") else L.i("进程内供音白名单：${pkgs.sorted().joinToString().ifEmpty { "（空）" }}")
            checkZygRestart0()
        }.start()
    }

    private fun zygAddedAt(): MutableMap<String, Long> = (prefs.getString("zyg_added", "") ?: "").split('\n').mapNotNull { l ->
        val i = l.lastIndexOf('='); if (i <= 0) null else l.substring(0, i) to (l.substring(i + 1).toLongOrNull() ?: return@mapNotNull null)
    }.toMap(LinkedHashMap())
    private fun saveZygAddedAt(m: Map<String, Long>) { prefs.edit().putString("zyg_added", m.entries.joinToString("\n") { "${it.key}=${it.value}" }).apply() }

    /** round10：检查白名单里哪些目标正在运行且需重启（后台线程） */
    fun checkZygRestart() { if (_state.value.zygMode && _state.value.zygAvail) Thread { checkZygRestart0() }.start() }
    private fun checkZygRestart0() {
        val inj = com.taocrypt.micmask.inject.MicInjector
        val m = zygAddedAt(); m.keys.retainAll(inj.zygTargets)
        val list = runCatching { inj.zygStaleRunning(m) }.getOrDefault(emptyList())
        _state.value = _state.value.copy(zygRestart = list)
    }

    /** round10：一键重启需要重启的目标应用（root 执行 am force-stop，用户重新打开后由 Zygisk 加载） */
    fun restartZygTargets() {
        val pkgs = _state.value.zygRestart
        if (pkgs.isEmpty()) return
        if (_state.value.liveOn) { toast(tr("请先关闭变声，再重启目标应用")); return }
        Thread {
            val err = com.taocrypt.micmask.inject.MicInjector.forceStopPkgs(pkgs)
            if (err != null) { L.w("进程内供音：一键重启失败：$err"); toast(tr("重启失败：{0}", err)) }
            else toast(tr("已结束 {0} 个应用，重新打开它们后进程内供音即生效", pkgs.size))
            Thread.sleep(800); checkZygRestart0()
        }.start()
    }

    fun refreshVoices() {
        val v = ModelStore.currentVoice(ctx) ?: ""
        _state.value = _state.value.copy(liveVoices = orderVoices(ModelStore.voices(ctx)), voicePins = voicePins(), liveVoice = v,
            liveBench = ctx.getSharedPreferences("live", 0).getString("bench_$v", "") ?: "")
    }

    @Volatile private var voiceSwitching = false
    fun setLiveVoice(v: String) {
        if (_state.value.liveBenching || voiceSwitching) return
        if (v == _state.value.liveVoice) return
        if (threadTune.isActive) { _state.value = _state.value.copy(toast = tr("正在后台试线程（性能测试），完成后再换音色")); return }
        val inj = com.taocrypt.micmask.inject.MicInjector
        val hot = inj.liveOn
        val old = _state.value.liveVoice
        val lp = ctx.getSharedPreferences("live", 0)
        lp.edit().putString("voice", v).apply()
        L.i("UI 切换音色 → $v${if (hot) "（变声中热切换）" else ""}")
        BeaconHub.event("voice_switch", mapOf("hot" to hot, "builtin" to (v == ModelStore.DEFAULT_VOICE)))
        if (!hot) { refreshVoices(); return }
        // 变声中：把新音色的合成器送给 shell，只重载合成器（HuBERT/RMVPE 不动），麦克风通道不断。
        // 2.1.1-alpha.10 起 shell 热切换：旧音色一直出声到新合成器就绪，交叉淡化换上（不断流）；NPU/NEON 声码器之后在后台换上。
        // 状态行等引擎真正用新音色跑起来（引擎代数 gen 增加）后才换成新音色和它的测速
        voiceSwitching = true
        val label = ModelStore.voiceLabel(v)
        _state.value = _state.value.copy(voicePending = v, toast = tr("切换到 {0}…", label))
        viewModelScope.launch(Dispatchers.IO) {
            var msg: String? = null
            var loadStarted = false
            try {
                val gen0 = inj.engGenNow()
                val err = inj.sendLiveModels(ctx, ModelStore.liveNames(ctx))
                msg = when {
                    err != null -> tr("切换音色失败：{0}", err)
                    gen0 < 0 || !inj.reloadLive() -> tr("切换音色失败：注入服务没在 AI 变声，重开一次变声试试")
                    else -> null
                }
                if (msg == null) {
                    loadStarted = true
                    val t0 = System.currentTimeMillis()
                    _state.value = _state.value.copy(voiceStage = tr("准备中…"))
                    while (true) {
                        kotlinx.coroutines.delay(200)
                        if (inj.engGenNow() > gen0) break
                        val es = inj.engState
                        val stage = when {
                            es.contains("测速") -> tr("首次使用，测速中…")
                            es.contains("声码器") -> tr("准备声码器…")
                            es.contains("合成器") -> tr("加载合成器…")
                            es.contains("HuBERT") || es.contains("RMVPE") -> tr("加载特征模型…")
                            es.contains("加载模型") -> tr("加载模型…")
                            es.contains("就绪") -> tr("启动中…")
                            else -> null
                        }
                        if (stage != null && stage != _state.value.voiceStage) _state.value = _state.value.copy(voiceStage = stage)
                        msg = when {
                            es.startsWith("失败") -> tr("切换音色失败：{0}", es.removePrefix("失败：").removePrefix("失败"))
                            !inj.liveOn -> tr("切换音色失败：变声已停止")
                            System.currentTimeMillis() - t0 > 60_000 -> tr("切换音色超时，重开一次变声试试")
                            else -> null
                        }
                        if (msg != null) break
                    }
                }
                L.i("UI 热切换音色 $v 结果=${msg ?: "成功"}")
                if (msg == null) {
                    val b = inj.benchNow
                    if (b.isNotEmpty() && !b.contains("自动") && !b.contains("准备中")) lp.edit().putString("bench_$v", b).apply()
                    _state.value = _state.value.copy(voicePending = "", voiceStage = "")
                    refreshVoices()
                    if (b.isNotEmpty()) _state.value = _state.value.copy(liveBench = b)
                    _state.value = _state.value.copy(toast = tr("已切换到 {0}", label))
                } else {
                    // 没切成：音色设置退回旧的；还没开始重载时把旧模型送回去，保持 shell 与界面一致
                    lp.edit().putString("voice", old).apply()
                    if (!loadStarted) runCatching { inj.sendLiveModels(ctx, ModelStore.liveNames(ctx)) }
                    _state.value = _state.value.copy(voicePending = "", voiceStage = "")
                    refreshVoices()
                    _state.value = _state.value.copy(toast = msg)
                }
            } catch (t: Throwable) {
                L.e("UI 热切换音色异常", t)
                lp.edit().putString("voice", old).apply()
                _state.value = _state.value.copy(voicePending = "", voiceStage = "")
                refreshVoices()
                _state.value = _state.value.copy(toast = tr("切换音色失败：{0}", t.message ?: t.javaClass.simpleName))
            } finally { voiceSwitching = false }
        }
    }

    fun setLiveAec(on: Boolean) {
        if (com.taocrypt.micmask.inject.MicInjector.liveOn) return
        ctx.getSharedPreferences("live", 0).edit().putBoolean("aec", on).apply()
        _state.value = _state.value.copy(liveAec = on)
    }

    /** 悬浮窗「降噪」：未变声直接切；变声中切换录音源后重启一次（录音源只能在启动时设定） */
    fun toggleLiveAecAnywhere() {
        val on = !_state.value.liveAec
        ctx.getSharedPreferences("live", 0).edit().putBoolean("aec", on).apply()
        _state.value = _state.value.copy(liveAec = on)
        L.i("UI 降噪 → $on")
        if (com.taocrypt.micmask.inject.MicInjector.liveOn || _state.value.liveOn) {
            toggleLive()
            viewModelScope.launch { kotlinx.coroutines.delay(900); if (!_state.value.liveOn) toggleLive() }
        }
    }

    /** AI 变声的全局音高和基频映射曲线，实时经 Binder 同步给推理引擎。 */
    fun setAiPitch(pitch: LivePitch) {
        val normalized = pitch.normalized()
        if (_state.value.aiPitch == normalized) return
        val curveJson = org.json.JSONArray().also { json -> normalized.pitchCurve.forEach { json.put(it.toDouble()) } }.toString()
        prefs.edit().putFloat("ai_semis", normalized.semitones)
            .putString("ai_pitch_curve", curveJson)
            .remove("ai_pitch_mode").remove("ai_adaptive_female_pitch").apply()
        _state.value = _state.value.copy(aiPitch = normalized)
        com.taocrypt.micmask.inject.MicInjector.setLivePitch(normalized)
    }

    /** latency-help：「延迟太高？」自检（阻塞约 0.6 s，在 IO 线程调） */
    fun latencyCheck(): Pair<LatencySnapshot, LatencyReport> {
        val bench = _state.value.liveBench
        val backend = Regex("NPU|NEON|ORT|兼容模式").findAll(bench).map { it.value }.distinct().joinToString("+")
        return LatencyProbe.run(ctx, _state.value.aiTier, backend)
    }

    /** dl-net-hint：下载失败像网络问题时，在错误文案后加一句（并弹一次网络说明，同一次下载只弹一次） */
    private fun dlNetNote(t: Throwable?): String =
        if (com.taocrypt.micmask.repo.DownloadNetHint.failed(t)) tr("（通常是网络问题，与 App 无关）") else ""

    /** 是否已在系统电池优化白名单 */
    fun batteryWhitelisted(): Boolean = runCatching {
        (ctx.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)
    }.getOrDefault(false)

    /** 设置页「电池白名单」：先用 Shizuku/root 以 shell 身份加入；失败则打开系统授权弹窗 */
    fun addBatteryWhitelist(done: (Boolean) -> Unit) {
        val pkg = ctx.packageName
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val out = runCatching {
                com.taocrypt.micmask.inject.MicInjector.shellCmd("dumpsys deviceidle whitelist +$pkg; cmd appops set $pkg RUN_ANY_IN_BACKGROUND allow")
            }.getOrElse { "ERR ${it.message}" }
            val ok = batteryWhitelisted()
            L.i("UI 电池白名单：${if (ok) "已加入" else "未加入"} 输出=${out.replace('\n', ';').take(200)}")
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                if (!ok) runCatching {
                    ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        android.net.Uri.parse("package:$pkg")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                }.onFailure { L.w("UI 电池白名单 系统弹窗打开失败：${it.message}") }
                val vivo = android.os.Build.MANUFACTURER.equals("vivo", true) || android.os.Build.MANUFACTURER.equals("iqoo", true)
                toast(if (ok && vivo) tr("已加入电池白名单。vivo 还需在 设置 → 电池 → 后台耗电管理 里允许 MicMask 后台高耗电")
                      else if (ok) tr("已加入电池白名单") else tr("请在系统弹窗中允许忽略电池优化"))
                done(ok)
            }
        }
    }

    /** 设置页「兼容录音」：下次开始变声时生效 */
    fun setRecCompat(on: Boolean) {
        prefs.edit().putBoolean("rec_compat", on).apply()
        com.taocrypt.micmask.inject.MicInjector.recCompat = on
        L.i("UI 兼容录音 → $on")
        if (com.taocrypt.micmask.inject.MicInjector.liveOn) toast(tr("重新开始变声后生效"))
    }

    fun recCompat(): Boolean = com.taocrypt.micmask.inject.MicInjector.recCompat

    /** 生效范围：自动识别 / 手动选择目标应用 */
    fun scopeAuto(): Boolean = com.taocrypt.micmask.inject.MicInjector.scopeAuto
    fun setScopeAuto(on: Boolean) {
        prefs.edit().putBoolean("scope_auto", on).apply()
        com.taocrypt.micmask.inject.MicInjector.scopeAuto = on
        L.i("UI 生效范围 → ${if (on) "自动识别" else "手动"}")
    }

    /** 运行模式：0=Shizuku，1=ROOT，2=普通。切换后丢掉已连的注入服务，下次开始按新模式拉起 */
    fun setPermMode(mode: Int) {
        val inj = com.taocrypt.micmask.inject.MicInjector
        if (inj.liveOn || _state.value.liveOn) { toast(tr("请先关闭变声，再切换模式")); return }
        // 从系统权限模式切回 Shizuku/ROOT/普通：先注销本进程里的注入服务（不在系统权限模式时不进这里）
        if (inj.privMode) {
            inj.resetBackend()
            inj.privMode = false
            prefs.edit().putBoolean("priv_mode", false).apply()
            _state.value = _state.value.copy(privMode = false)
            L.i("UI 关闭系统权限模式")
        }
        val normal = mode == 2; val root = mode == 1
        if (!normal && root != inj.rootMode) inj.resetBackend()
        prefs.edit().putBoolean("force_normal", normal).apply { if (!normal) putBoolean("root_mode", root) }.apply()
        inj.forceNormal = normal
        if (!normal) inj.rootMode = root
        _state.value = _state.value.copy(forceNormal = normal, rootMode = inj.rootMode)
        L.i("UI 权限模式 → ${listOf("Shizuku", "ROOT", "普通")[mode]}")
        if (!normal && !inj.shizukuPermitted()) requestShizuku() else refreshInjectState()
    }

    /** 系统权限模式开关（只有 App 被授予 MODIFY_AUDIO_ROUTING 时界面才显示）；关掉后回到之前的 Shizuku/ROOT 选择 */
    fun setPrivMode(on: Boolean) {
        val inj = com.taocrypt.micmask.inject.MicInjector
        if (inj.liveOn || _state.value.liveOn) { toast(tr("请先关闭变声，再切换模式")); return }
        if (on == inj.privMode) return
        if (on && !inj.privGranted(ctx)) { toast(tr("系统权限不可用：请确认已刷入 MicMask 系统权限模块并重启手机")); return }
        inj.resetBackend()
        inj.privMode = on
        if (on) inj.forceNormal = false
        prefs.edit().putBoolean("priv_mode", on).apply { if (on) putBoolean("force_normal", false) }.apply()
        _state.value = _state.value.copy(privMode = on, forceNormal = inj.forceNormal)
        L.i("UI 系统权限模式 → ${if (on) "开" else "关"}")
        if (!on && !inj.forceNormal && !inj.shizukuPermitted()) requestShizuku() else refreshInjectState()
    }

    fun requestShizuku() {
        if (com.taocrypt.micmask.inject.MicInjector.rootMode) {
            com.taocrypt.micmask.inject.MicInjector.requestShizuku { ok ->
                if (!ok) toast(tr("没有获取到 Root 权限，请在 Magisk / KernelSU / APatch 里允许 MicMask"))
                android.os.Handler(android.os.Looper.getMainLooper()).post { refreshInjectState() }
            }
            return
        }
        if (!com.taocrypt.micmask.inject.MicInjector.shizukuRunning()) { toast(tr("Shizuku 没有运行，请先打开 Shizuku 并启动服务")); refreshInjectState(); return }
        com.taocrypt.micmask.inject.MicInjector.requestShizuku(ctx) { ok ->
            L.i("Shizuku 授权结果：$ok")
            if (!ok) toast(tr("Shizuku 授权被拒绝"))
            android.os.Handler(android.os.Looper.getMainLooper()).post { refreshInjectState() }
        }
        refreshInjectState()
    }

    fun setLiveTargets(pkg: String) {
        val p = pkg.trim()
        prefs.edit().putString(LegacyFeatureData.LIVE_TARGETS, p).apply()
        _state.value = _state.value.copy(liveTargets = p)
        refreshInjectState()
    }

    /** 悬浮窗权限是否已授予 */
    fun canFloat(): Boolean = OverlayPerm.granted(ctx, "AI 悬浮窗")

    /** 打开系统「显示在其他应用上层」授权页 */
    fun requestFloatPermission() {
        runCatching {
            ctx.startActivity(
                android.content.Intent(
                    android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:" + ctx.packageName),
                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure { L.w("打开悬浮窗授权页失败：${it.message}") }
    }

    fun clearToast() { _state.value = _state.value.copy(toast = null) }
    fun clearError() { _state.value = _state.value.copy(error = null) }

    // ---------------------------------------------------------------- 录音

    /** RECORD_AUDIO 是否已授权（UI 层据此决定是先要权限还是直接开录） */
    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun startRecording() {
        val s = _state.value
        if (s.recording || cover.busy) return
        if (!hasMicPermission()) {
            _state.value = s.copy(error = tr("需要麦克风权限才能录音"))
            return
        }
        val err = recorder.start()
        if (err != null) _state.value = _state.value.copy(error = err)
    }

    /** 停止录音并将结果载入文件变声。 */
    fun stopRecording() {
        val s = _state.value
        if (!s.recording) return
        val r = recorder.stop()
        if (r == null) {
            _state.value = s.copy(toast = tr("录音太短（不足 0.3 秒），已丢弃"))
            return
        }
        pending16k = r.samples16k
        val uri = Uri.fromFile(r.file)
        pendingSrc = uri
        cover.clearSource()
        val desc = buildString {
            append(tr("录音 %.1f 秒 · %d Hz · 已重采样到 16 kHz").format(r.seconds, r.originRate))
            if (r.clipped) append(tr(" · 峰值偏大，可能削波"))
            if (r.tooQuiet) append(tr(" · 几乎没有声音"))
        }
        L.i("录音 → 变声输入：${r.file.absolutePath}")
        _state.value = s.copy(
            recording = false,
            recFile = r.file,
            recSeconds = r.seconds,
            recCount = s.recCount + 1,
            srcName = r.file.name,
            srcInfo = desc,
            resultFile = null, fileVcStarted = false,
            error = null,
            toast = when {
                r.tooQuiet -> tr("录到的几乎都是底噪，请检查麦克风后重录")
                r.clipped -> tr("录音完成，但音量偏大，建议离麦克风远一点")
                else -> tr("录音完成，已作为变声输入")
            },
        )
        if (s.fileMode != FileVoiceMode.DIRECT) cover.pick(uri)
    }

    fun cancelRecording() {
        recorder.cancel()
        _state.value = _state.value.copy(recording = false, recElapsedMs = 0L, recLevel = 0f)
    }

    /** 把之前录的某一条回放素材设为变声输入（不进录音器，直接读 wav） */
    fun useRecordingAsInput(f: File) {
        if (_state.value.fileMode != FileVoiceMode.DIRECT) {
            pickAudio(Uri.fromFile(f))
            return
        }
        _state.value = _state.value.copy(busy = true, stage = tr("读取录音"), progress = 0.05f, error = null)
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val raw = Wav.read(f)
                val mono16k = if (raw.sampleRate == AudioIo.TARGET_SR) raw.samples
                else micmask.core.Resampler.convert(raw.samples, raw.sampleRate, AudioIo.TARGET_SR)
                AudioIo.preprocess16k(mono16k)
                pending16k = mono16k
                pendingSrc = Uri.fromFile(f)
                cover.clearSource()
                _state.value = _state.value.copy(
                    busy = false,
                    srcName = f.name,
                    srcInfo = tr("录音文件 · %.1f 秒 · %d Hz").format(
                        raw.samples.size.toFloat() / raw.sampleRate, raw.sampleRate
                    ),
                    resultFile = null, fileVcStarted = false,
                )
            } catch (t: Throwable) {
                L.e("读取录音失败", t)
                _state.value = _state.value.copy(busy = false, error = tr("读取录音失败：{0}", t.message))
            }
        }
    }

    fun listRecordings(): List<File> = AudioIo.listWavs(ctx, "recordings")

    /** 通过文件选择器把音频导入历史录音（解码成 16k wav 存到 recordings/） */
    fun importRecordings(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _state.value = _state.value.copy(busy = true, stage = tr("导入音频"), progress = 0.02f, error = null)
        viewModelScope.launch(Dispatchers.Default) {
            var ok = 0; val fail = mutableListOf<String>()
            uris.forEachIndexed { i, u ->
                val nm = runCatching { AudioIo.displayName(ctx, u) }.getOrDefault("")
                _state.value = _state.value.copy(srcLoading = tr("导入 {0}/{1} · {2}", i + 1, uris.size, nm), progress = i.toFloat() / uris.size)
                runCatching {
                    val d = AudioIo.decodeTo16k(ctx, u)
                    val base = d.sourceName.substringBeforeLast('.').replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").take(40).ifBlank { "audio" }
                    var name = "imp_$base"; var k = 1
                    while (File(AudioIo.recordingsDir(ctx), "$name.wav").exists()) name = "imp_${base}_${++k}"
                    AudioIo.saveLocalWav(ctx, d.samples, 16000, "recordings", name, normalize = false)
                    ok++
                }.onFailure { L.e("导入录音失败 $u", it); fail += AudioIo.displayName(ctx, u) }
                _state.value = _state.value.copy(progress = (i + 1f) / uris.size)
            }
            L.i("导入历史录音 $ok/${uris.size}")
            _state.value = _state.value.copy(busy = false, srcLoading = null, recCount = listRecordings().size,
                toast = tr("已导入 {0} 条到历史录音", ok) + if (fail.isNotEmpty()) tr("，{0} 条失败：{1}", fail.size, fail.joinToString("、")) else "")
        }
    }

    /** 删除历史录音（多选）；删到当前录音时回落到最新一条 */
    fun deleteRecordings(files: Collection<File>): Int {
        val n = files.count { it.delete() }
        val all = AudioIo.listWavs(ctx, "recordings")
        val s = _state.value
        _state.value = s.copy(recCount = all.size,
            recFile = s.recFile?.takeIf { it.exists() },
            toast = tr("已删除 {0} 条录音", n))
        if (_state.value.recFile == null) restoreLastRecording()
        L.i("删除录音 $n 条，剩 ${all.size}")
        return n
    }

    private fun restoreLastRecording() {
        val all = AudioIo.listWavs(ctx, "recordings")
        val latest = all.firstOrNull() ?: return
        _state.value = _state.value.copy(
            recFile = latest,
            recCount = all.size,
            recSeconds = try {
                val d = Wav.read(latest)
                d.samples.size.toFloat() / d.sampleRate
            } catch (_: Throwable) {
                0f
            },
        )
    }

    /** 关闭文件变声引擎释放内存（转换中不允许）。 */
    fun unloadEngine() {
        if (_state.value.busy || _state.value.loadingEngine) { _state.value = _state.value.copy(toast = tr("正在转换，完成后再释放")); return }
        val e = engine ?: run { _state.value = _state.value.copy(engineLoaded = false); return }
        engine = null
        fileEngineSettings = null
        _state.value = _state.value.copy(engineLoaded = false, engineLog = "", toast = tr("已释放模型内存"))
        viewModelScope.launch(Dispatchers.Default) { runCatching { e.close() }.onFailure { L.e("释放模型失败", it) }; System.gc() }
        L.i("文件变声模型已卸载")
    }

    private fun newFileEngine(voice: Pair<File, File?>? = null): VcEngine {
        val hubert = HubertStore.selected(ctx) ?: error(tr("HuBERT 模型不可用，请重新导入或检查存储空间"))
        val rmvpe = RmvpeStore.selected(ctx) ?: error(tr("RMVPE 模型不可用，请重新导入或检查存储空间"))
        return VcEngine(ModelStore.candidateDirs(ctx), hubert, rmvpe, voice)
    }

    private fun prepareFileEngine(config: FileEngineSettings) {
        val previous = engine
        engine = null
        fileEngineSettings = null
        if (previous != null) runCatching { previous.close() }
        ModelStore.ensureExtractedFromAssets(ctx)
        val voice = config.voice?.let { config.model.file to config.index?.file }
        val next = newFileEngine(voice)
        try {
            next.load(withIndex = config.index != null, threads = config.threads) { line ->
                _state.update { it.copy(engineLog = it.engineLog + line + "\n") }
            }
        } catch (failure: Throwable) {
            runCatching { next.close() }
            throw failure
        }
        engine = next
        fileEngineSettings = config
        _state.update { it.copy(loadingEngine = false, engineLoaded = true, engineLog = it.engineLog + tr("模型加载完成\n")) }
    }

    // ---------------------------------------------------------------- 输入通路

    private val audioExts = setOf("wav", "mp3", "m4a", "aac", "flac", "ogg")

    /** 扫描 App 私有目录（外部优先）里的音频文件，按名字排序 */
    fun scanImportableAudio(): List<File> {
        val roots = listOfNotNull(ctx.getExternalFilesDir(null), ctx.filesDir)
        return roots.asSequence()
            .flatMap { d -> d.listFiles()?.asSequence() ?: emptySequence() }
            .filter { it.isFile && it.extension.lowercase() in audioExts }
            .sortedBy { it.name }
            .toList()
    }

    /**
     * 免文件选择器的导入：把 wav/mp3 丢进 App 私有目录，点一下就能载入。
     * 模拟器 / 真机自动化都用这条路。
     */
    fun importFromDir() {
        val found = scanImportableAudio()
        L.i("importFromDir 候选 ${found.size} 个：" + found.joinToString(", ") { it.name })
        val f = found.firstOrNull()
        if (f == null) {
            val hint = ctx.getExternalFilesDir(null)?.absolutePath ?: ctx.filesDir.absolutePath
            _state.value = _state.value.copy(error = tr("App 目录里没找到音频；把 wav/mp3 放到 {0}", hint))
            return
        }
        pickAudio(Uri.fromFile(f))
    }

    /** 将共享的模型文件交给音色导入，将第一段音频载入文件变声。 */
    fun handleShared(uris: List<Uri>): String? {
        val names = uris.associateWith { u ->
            runCatching { AudioIo.displayName(ctx, u) }.getOrNull() ?: u.lastPathSegment.orEmpty()
        }
        fun ext(u: Uri) = names.getValue(u).substringBefore('?').substringAfterLast('.', "").lowercase()
        val models = uris.filter { ext(it) in SHARE_MODEL_EXT }
        val audio = (uris - models.toSet()).filter { u ->
            ext(u) in SHARE_AUDIO_EXT || (ext(u) !in SHARE_KNOWN_OTHER &&
                runCatching { ctx.contentResolver.getType(u) }.getOrNull()?.startsWith("audio/") == true)
        }
        val unknown = uris - models.toSet() - audio.toSet()
        L.i("分享导入：模型 ${models.size} 个，音频 ${audio.size} 个，无法识别 ${unknown.size} 个")
        if (unknown.isNotEmpty()) toast(tr("无法识别：{0}。请选择模型文件或常见音频文件。",
            unknown.joinToString("、") { names.getValue(it).ifEmpty { "?" } }.take(120)))
        if (models.isNotEmpty()) importModelFiles(models)
        val modelPage = if (models.isNotEmpty()) "voices" else null
        if (audio.isEmpty()) return modelPage
        if (_state.value.busy || _state.value.recording || cover.busy) {
            toast(tr("请先完成当前录音或转换，再分享音频"))
            return modelPage
        }
        pickAudio(audio.first())
        if (audio.size > 1) toast(tr("一次只能变声一段，已打开第一个"))
        return "file"
    }

    /** QQ / 微信语音是 SILK 编码（文件头 #!SILK_V3，微信前面多一个 0x02），系统解码器不认 */
    private fun isSilk(uri: Uri): Boolean = runCatching {
        ctx.contentResolver.openInputStream(uri)?.use { s ->
            val b = ByteArray(12); val n = s.read(b)
            n > 0 && String(b, 0, n, Charsets.ISO_8859_1).contains("#!SILK")
        } ?: false
    }.getOrDefault(false)

    fun setFileVoiceMode(mode: FileVoiceMode) {
        val s = _state.value
        if (s.fileMode == mode || s.busy || s.recording || s.importing || s.loadingEngine || cover.busy) return
        _state.value = s.copy(fileMode = mode, error = null)
        if (mode == FileVoiceMode.DIRECT) {
            if (pending16k == null) pendingSrc?.let { decodeFileInput(it, s.srcName.orEmpty(), newSource = false) }
        } else {
            cover.setMode(separate = mode == FileVoiceMode.SONG)
            if (cover.state.value.source == null) pendingSrc?.let { cover.pick(it) }
        }
    }

    fun pickAudio(uri: Uri) {
        val s = _state.value
        if (s.busy || s.recording || cover.busy) return
        val nm = runCatching { AudioIo.displayName(ctx, uri) }.getOrNull() ?: uri.lastPathSegment ?: ""
        if (isSilk(uri)) {
            L.w("选中的是 SILK 语音（QQ/微信），系统无法解码：$nm")
            _state.value = _state.value.copy(error = tr("这是 QQ/微信的 SILK 语音，手机系统解不开。请先用 SILK 转换工具转成 mp3/wav 再导入，或直接用录音/实时变声。"))
            return
        }
        if (s.fileMode == FileVoiceMode.DIRECT) {
            decodeFileInput(uri, nm, newSource = true)
        } else {
            cover.pick(uri) { name ->
                pendingSrc = uri
                pending16k = null
                _state.value = _state.value.copy(srcName = name, srcInfo = null, resultFile = null, fileVcStarted = false)
            }
        }
    }

    private fun decodeFileInput(uri: Uri, name: String, newSource: Boolean) {
        _state.value = _state.value.copy(busy = true, stage = tr("解码音频"), progress = 0.02f, error = null, srcLoading = name)
        viewModelScope.launch(Dispatchers.Default) {
            try {
                // 解码前先看时长：整段转换内存随时长线性涨，超长直接拦下，不白等解码
                AudioIo.probeDurationSec(ctx, uri)?.let { sec ->
                    if (sec > MAX_FILE_SEC) {
                        L.w("文件太长 %.0f 秒（上限 %d 秒），未解码".format(sec, MAX_FILE_SEC))
                        _state.value = _state.value.copy(busy = false, srcLoading = null, error = tr("音频太长（{0} 秒），文件变声最长 {1} 秒，先剪短再来", sec.toInt(), MAX_FILE_SEC))
                        return@launch
                    }
                }
                val d = AudioIo.decodeTo16k(ctx, uri)
                if (newSource) cover.clearSource()
                pendingSrc = uri
                pending16k = d.samples
                val sec = d.samples.size / 16000f
                L.i("解码完成 ${d.sourceName} 原始 ${d.originRate}Hz -> 16k ${d.samples.size} 点 (%.2f 秒)".format(sec))
                _state.value = _state.value.copy(
                    busy = false, srcLoading = null,
                    resultFile = null, fileVcStarted = false, srcName = d.sourceName,
                    srcInfo = tr("原始 {0} Hz · %.1f 秒 · 已重采样到 16 kHz", d.originRate).format(sec),
                )
            } catch (t: Throwable) {
                L.e("音频解码失败", t)
                _state.value = _state.value.copy(busy = false, srcLoading = null, error = tr("音频解码失败：{0}", t.message))
            }
        }
    }

    /** 用一段已经解好的 16k 音频（模拟器/测试注入用） */
    fun setPreparedAudio(name: String, samples16k: FloatArray) {
        pendingSrc = null
        pending16k = samples16k
        cover.clearSource()
        _state.value = _state.value.copy(
            fileMode = FileVoiceMode.DIRECT, srcName = name,
            srcInfo = tr("已注入 16 kHz 音频 · %.1f 秒").format(samples16k.size / 16000f),
            resultFile = null, fileVcStarted = false, error = null,
        )
    }

    fun fileSourceUri(): Uri? = pendingSrc

    fun convert() {
        if (cover.busy) { toast(tr("请先完成翻唱任务")); return }
        if (_state.value.fileMode != FileVoiceMode.DIRECT) {
            cover.render(short = false)
            return
        }
        val audio = pending16k
        if (audio == null || audio.isEmpty()) {
            _state.value = _state.value.copy(error = tr("先选一段音频"))
            return
        }
        val s = _state.value
        if (s.busy || s.importing || s.recording || s.loadingEngine) return
        val voice = s.fileVoice
        val model = if (voice == null) ModelStore.locate(ctx, ModelStore.NET_G) else ModelStore.voiceModel(ctx, voice)
        if (model == null) {
            _state.value = s.copy(error = if (voice == null) tr("先导入或下载句级模型") else tr("请先导入或下载音色"))
            return
        }
        val index = when {
            !s.useIndex || s.indexRate == 0f -> null
            voice == null -> ModelStore.locate(ctx, ModelStore.INDEX)
            else -> ModelStore.voiceIndex(ctx, voice)
        }
        val settings = FileEngineSettings(voice, FileModelVersion(model), index?.let { FileModelVersion(it) }, s.threads)
        val needsLoad = engine?.loaded != true || fileEngineSettings != settings
        fileCancel = false
        _state.value = s.copy(busy = true, stage = if (needsLoad) tr("加载中…") else tr("准备"), progress = 0f,
            error = null, fileVcStarted = true, loadingEngine = needsLoad, engineLoaded = !needsLoad,
            engineLog = if (needsLoad) "" else s.engineLog)
        fileJob = viewModelScope.launch(Dispatchers.Default) {
            val t0 = System.currentTimeMillis()
            try {
                val cfg = RvcConfig(
                    pitchShift = s.filePitch.semitones,
                    speechPitchCurve = s.filePitch.pitchCurve,
                    indexRate = s.indexRate,
                    protect = s.protect,
                    sid = s.sid,
                    overlapFrames = s.overlap,
                    seed = System.nanoTime(),
                )
                val saved: AudioIo.SaveResult
                val rate: Int
                val samples: Int
                FileVcService.start(ctx, s.srcName.orEmpty(), ::requestFileCancel)
                try {
                    if (needsLoad) prepareFileEngine(settings)
                    checkFileCancellation()
                    val active = checkNotNull(engine)
                    rate = active.sampleRate
                    val out = renderFileVoice(audio, rate) { segment, k, total ->
                        checkFileCancellation()
                        val label = if (total > 1) tr("第 {0}/{1} 段", k + 1, total) + " · " else ""
                        active.convert(segment, cfg) { stage, pct ->
                            updateFileProgress(label + tr(stage), 0.95f * (k + pct) / total)
                        }
                    }
                    updateFileProgress(tr("后期处理"), 0.95f)
                    applyFileVoiceEffects(out, rate, s.fileGain, s.filePostFx)
                    updateFileProgress(tr("保存结果"), 0.98f)
                    val stamp = SimpleDateFormat("MMdd_HHmmss_SSS", Locale.US).format(Date())
                    val base = (s.srcName ?: "audio").substringBeforeLast('.') + "_micmask_$stamp"
                    saved = AudioIo.saveWav(ctx, out, rate, base, normalize = false, check = ::checkFileCancellation)
                    samples = out.size
                } finally {
                    FileVcService.stop(ctx)
                }
                val ms = System.currentTimeMillis() - t0
                AudioIo.pruneOutputs(ctx, MAX_RESULTS).let { if (it > 0) L.i("结果历史超过 $MAX_RESULTS 条，删掉最旧的 $it 条（App 内副本）") }
                val srcSec = audio.size / 16000f
                BeaconHub.event("file_vc", mapOf("sec" to srcSec.toInt(), "ms" to ms))
                L.i("完成：输出 $samples 点 @${rate}Hz，文件 ${saved.file.absolutePath}，耗时 ${ms}ms，RTF=${"%.3f".format(ms / 1000.0 / srcSec)}")
                _state.update { it.copy(
                    busy = false, stage = "", progress = 1f,
                    resultFile = saved.file,
                    resultDisplay = saved.displayPath,
                    resultSeconds = samples / rate.toFloat(),
                    elapsedMs = ms,
                    toast = tr("转换完成（%.2f 秒音频用了 %.1f 秒，RTF=%.2f）").format(
                        srcSec, ms / 1000.0, ms / 1000.0 / srcSec
                    ),
                ) }
            } catch (t: FileVcCancelled) {
                L.i("文件变声已取消")
                _state.update { it.copy(busy = false, loadingEngine = false, stage = "", fileVcStarted = false, toast = tr("已取消转换")) }
            } catch (t: Throwable) {
                L.e("转换失败", t)
                val error = if (_state.value.loadingEngine) tr("模型加载失败：{0}", t.message) else tr("转换失败：{0}", t.message)
                _state.update { it.copy(busy = false, loadingEngine = false, stage = "", fileVcStarted = false, error = error) }
            }
        }
    }

    private class FileVcCancelled : java.util.concurrent.CancellationException("cancelled")
    @Volatile private var fileCancel = false

    fun cancelFileVc() {
        if (_state.value.busy && _state.value.fileVcStarted) requestFileCancel()
    }

    private fun requestFileCancel() {
        fileCancel = true
        val stage = tr("正在取消…")
        _state.update { it.copy(stage = stage) }
        FileVcService.update(ctx, stage, -1f)
    }

    private fun checkFileCancellation() {
        if (fileCancel) throw FileVcCancelled()
    }

    private fun updateFileProgress(stage: String, progress: Float) {
        checkFileCancellation()
        _state.update { it.copy(stage = stage, progress = progress) }
        FileVcService.update(ctx, stage, progress)
    }

    // ---------------------------------------------------------------- 结果历史 / 导出

    fun listResults(): List<File> = AudioIo.listOutputs(ctx)

    /** 从历史里挑一条作为当前结果（可试听、导出、分享） */
    fun useResult(f: File) {
        val sec = runCatching { Wav.read(f).let { it.samples.size.toFloat() / it.sampleRate } }.getOrDefault(0f)
        _state.value = _state.value.copy(resultFile = f, resultDisplay = f.name, resultSeconds = sec, elapsedMs = 0L)
    }

    fun deleteResults(fs: Set<File>) {
        fs.forEach { it.delete() }
        if (_state.value.resultFile in fs) _state.value = _state.value.copy(resultFile = null)
        _state.value = _state.value.copy(toast = tr("已删除 {0} 条", fs.size))
    }

    /** 导出：wav 原样，m4a 用系统 AAC 编码；都存进「音乐/MicMask」 */
    fun exportResult(f: File, m4a: Boolean) {
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val src = if (m4a) File(AudioIo.outputDir(ctx), f.nameWithoutExtension + ".m4a").also { dst ->
                    if (!dst.exists()) { val t = System.currentTimeMillis(); AudioIo.encodeM4a(f, dst); L.i("导出 m4a ${dst.length() shr 10}KB 用时 ${System.currentTimeMillis() - t}ms") }
                } else f
                val where = AudioIo.copyToMusic(ctx, src, if (m4a) "audio/mp4" else "audio/wav") ?: src.absolutePath
                _state.value = _state.value.copy(toast = tr("已导出到 {0}", where))
            } catch (t: Throwable) {
                L.e("导出失败", t)
                _state.value = _state.value.copy(error = tr("导出失败：{0}", t.message))
            }
        }
    }

    /** 系统分享（发给 QQ / 微信等） */
    fun shareResult(f: File) {
        runCatching {
            val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
            val i = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = if (f.extension == "m4a") "audio/mp4" else "audio/wav"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(android.content.Intent.createChooser(i, tr("分享")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { L.e("分享失败", it); _state.value = _state.value.copy(error = tr("分享失败：{0}", it.message)) }
    }

    // ---------------------------------------------------------------- 调试通路

    /**
     * DEBUG 专用：App 外部私有目录里若存在 `AUTORUN` 文件，则跳过所有 UI 交互，
     * 直接「加载模型 → 导入第一段音频 → 转换 → 存盘」。
     *
     * 模拟器/真机无人值守验证用；release 包里这个文件不存在，自然不触发。
     */
    private fun autoRunIfRequested() {
        if (!BuildConfig.DEBUG) return
        val ext = ctx.getExternalFilesDir(null) ?: return
        if (!File(ext, "AUTORUN").exists()) return
        L.i("=== AUTORUN 触发 ===")
        viewModelScope.launch(Dispatchers.Default) {
            try {
                ModelStore.ensureExtractedFromAssets(ctx)
                val e = engine ?: newFileEngine().also { engine = it }
                // 线程数可被 <外部目录>/threads.txt 覆盖（调试用）。
                // 背景：ORT 的 INT8 量化 MatMul 结果随 intra_op 线程数【分档变化】
                //   （实测桌面：4/8 -> 一档，12 -> 又一档，>=16 与默认 -> 与基准逐位相同）。
                // PC 基准是 32 线程跑出来的，所以只有 >=16 线程才能逐位复现；
                // 默认 threads=0 表示跟随 ORT 默认（手机上即核心数），数值上等价于「本机档位」。
                val thrFile = File(ext, "threads.txt")
                val threads = if (thrFile.exists()) {
                    thrFile.readText().trim().toIntOrNull()?.also { L.i("autorun> 线程数被 threads.txt 覆盖为 $it") } ?: 0
                } else 0
                // 执行提供器：<外部目录>/ep.txt 写 cpu | xnnpack | nnapi（默认 cpu）
                val epFile = File(ext, "ep.txt")
                val ep = if (epFile.exists()) epFile.readText().trim().lowercase() else "cpu"
                // 算子级 profiling：<外部目录>/profile.txt 存在即开启，结果写入 ort_profile/
                val profDir = if (File(ext, "profile.txt").exists()) File(ext, "ort_profile") else null
                e.load(
                    withIndex = _state.value.useIndex,
                    threads = threads,
                    ep = ep,
                    profileDir = profDir,
                ) { L.i("autorun> $it") }
                // net_g 分块并行度：<外部目录>/parallel.txt 写 1..8（默认 4）
                val parFile = File(ext, "parallel.txt")
                if (parFile.exists()) {
                    val n = parFile.readText().trim().toIntOrNull() ?: 4
                    e.setBlockParallelism(n)
                    L.i("autorun> net_g 块并行度被 parallel.txt 覆盖为 $n")
                }
                _state.value = _state.value.copy(engineLoaded = true, engineLog = "模型加载完成（autorun）\n")

                // 输入二选一：
                //  A) input16k.f32 存在 → 直接用（裸 f32 @16k），用于隔离「前端重采样」这一段，
                //     与 PC 基准 audio16k.f32 完全同源；
                //  B) 否则走正常前端：读 44.1k wav → 重采样 16k → 去直流 → 峰值归一化。
                val inF32 = File(ext, "input16k.f32")
                val samples: FloatArray
                val srcLabel: String
                if (inF32.exists() && inF32.length() > 4096) {
                    val n = (inF32.length() / 4).toInt()
                    samples = Wav.readF32(inF32, n)
                    srcLabel = "input16k.f32(裸,${n}点)"
                    L.i("autorun> 使用裸 16k 输入 ${n} 点")
                } else {
                    val f = scanImportableAudio().firstOrNull()
                        ?: throw IllegalStateException("App 目录里没有音频文件")
                    val d = AudioIo.decodeTo16k(ctx, Uri.fromFile(f))
                    samples = d.samples
                    srcLabel = "${f.name}(原始${d.originRate}Hz)"
                    L.i("autorun> 音频 ${f.name} 原始 ${d.originRate}Hz -> ${d.samples.size} 点")
                }

                // 把真正喂进管线的 16k 波形落盘，便于 PC 侧用同一输入复算（隔离前端差异）
                Wav.writeF32(File(ext, "audio16k_dump.f32"), samples)
                var pk = 1e-9f
                var msum = 0.0
                for (v in samples) { if (abs(v) > pk) pk = abs(v); msum += v }
                L.i("autorun> 管线输入 %d 点 peak=%.5f mean=%.6f".format(samples.size, pk, msum / samples.size))

                // 若提供了基准噪声块，则复用（用于「同输入+同噪声」的严格比对）
                val rndRef = File(ext, "blocks_rnd.f32")
                if (rndRef.exists() && rndRef.length() > 4096) {
                    try {
                        e.installRndFromReference(rndRef)
                    } catch (t: Throwable) {
                        L.e("装载基准噪声失败，改用自生成噪声", t)
                    }
                }

                val cfg = RvcConfig(
                    outSampleRate = 40000,
                    pitchShift = _state.value.filePitch.semitones,
                    indexRate = if (_state.value.useIndex) _state.value.indexRate else 0f,
                    protect = _state.value.protect,
                    sid = _state.value.sid,
                    overlapFrames = _state.value.overlap,
                    topK = 8,
                    seed = 12345L,
                )
                val t0 = System.currentTimeMillis()
                val out = e.convertWithDebugDump(samples, cfg, File(ext, "dbg"))
                val ms = System.currentTimeMillis() - t0
                L.i("分阶段耗时(ms): " + e.timings().entries.joinToString(", ") { "${it.key}=${it.value}" })
                // 原始 f32 输出（未经 16bit 量化），与 out_40000.f32 直接比对
                Wav.writeF32(File(ext, "out_40000_dump.f32"), out)
                val saved = AudioIo.saveWav(ctx, out, 40000, "autorun_40000")
                val srcSec = samples.size / 16000f
                L.i("=== AUTORUN DONE === [$srcLabel] 输出 ${out.size} 点 @40k -> ${saved.file.absolutePath} 用时 ${ms}ms RTF=${"%.3f".format(ms / 1000.0 / srcSec)}")
                _state.value = _state.value.copy(
                    engineLoaded = true, busy = false,
                    srcName = srcLabel,
                    resultFile = saved.file,
                    resultDisplay = saved.displayPath,
                    resultSeconds = out.size / 40000f,
                    elapsedMs = ms,
                )
                if (profDir != null) {
                    // 释放 net_g 会话，强制 ONNX Runtime 把算子级 profile 落盘
                    e.flushProfileAndUnload()
                    L.i("profile flushed -> ${profDir.absolutePath}")
                }
            } catch (t: Throwable) {
                L.e("=== AUTORUN FAILED ===", t)
                _state.value = _state.value.copy(error = "autorun 失败：${t.message}")
            }
        }
    }

    override fun onCleared() {
        if (current === this) current = null
        stopVoicePreview()
        stopClipPlayback()
        threadTune.cancel()
        cover.close()
        super.onCleared()
        recorder.release()
        fileCancel = true
        val runningFileJob = fileJob
        if (runningFileJob != null && !runningFileJob.isCompleted) {
            runningFileJob.invokeOnCompletion { closeFileEngine() }
        } else closeFileEngine()
    }

    private fun closeFileEngine() {
        val previous = engine
        engine = null
        fileEngineSettings = null
        runCatching { previous?.close() }
    }

    @Suppress("unused")
    private suspend fun unusedWithContext() = withContext(Dispatchers.Default) { Unit }
}

/** 模型仓库：地址、备注名（空则显示地址）、是否启用 */
data class RepoEntry(val url: String, val name: String = "", val on: Boolean = true) {
    val label: String get() = name.ifBlank { url.substringAfter("://").removeSuffix("/") }
}