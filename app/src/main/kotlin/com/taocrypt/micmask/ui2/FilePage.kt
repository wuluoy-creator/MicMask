package com.taocrypt.micmask.ui2

import com.taocrypt.micmask.tr

import com.taocrypt.micmask.ModelStore
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.state.ToggleableState
import top.yukonga.miuix.kmp.basic.Checkbox
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.taocrypt.micmask.FileVoiceMode
import com.taocrypt.micmask.MainViewModel
import com.taocrypt.micmask.UiState
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import java.io.File
import kotlin.math.roundToInt

private val Pad2 = PaddingValues(horizontal = 12.dp)
internal val Dim @Composable get() = MiuixTheme.colorScheme.onSurfaceVariantSummary

/** 单实例试听播放器：同时只有一条在响 */
internal class ClipPlayer {
    var playingKey: String? by mutableStateOf(null)
        private set
    private var mp: MediaPlayer? = null
    fun toggle(ctx: Context, key: String, file: File) = toggle(ctx, key) { it.setDataSource(file.absolutePath) }

    fun toggle(ctx: Context, key: String, uri: Uri) = toggle(ctx, key) { it.setDataSource(ctx, uri) }

    private fun toggle(ctx: Context, key: String, setSource: (MediaPlayer) -> Unit) {
        if (isPlaying(key)) { stop(); return }
        stop()
        try {
            val player = MediaPlayer()
            mp = player
            playingKey = key
            setSource(player)
            player.setOnPreparedListener { if (mp === it) it.start() }
            player.setOnCompletionListener { if (mp === it) stop() }
            player.setOnErrorListener { failed, what, extra ->
                if (mp === failed) {
                    stop()
                    Toast.makeText(ctx, tr("播放失败：{0}", "$what/$extra"), Toast.LENGTH_SHORT).show()
                }
                true
            }
            player.prepareAsync()
        } catch (failure: Exception) {
            stop()
            Toast.makeText(ctx, tr("播放失败：{0}", failure.message), Toast.LENGTH_SHORT).show()
        }
    }

    fun isPlaying(key: String) = playingKey == key

    fun stop() {
        val previous = mp
        mp = null
        playingKey = null
        runCatching { previous?.release() }
    }
}

/** 带标题、数值和说明的滑块 */
@Composable
internal fun LabeledSlider(title: String, value: String, hint: String?, v: Float, range: ClosedFloatingPointRange<Float>,
                           steps: Int = 0, enabled: Boolean = true, onValueClick: (() -> Unit)? = null, onChange: (Float) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), fontSize = 15.sp)
            Text(value, fontSize = 13.sp, color = MiuixTheme.colorScheme.primary, modifier = if (onValueClick != null && enabled) Modifier.clickable { onValueClick() } else Modifier)
        }
        if (hint != null) Text(hint, fontSize = 12.sp, color = Dim)
        Spacer(Modifier.height(6.dp))
        Slider(value = v.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range, steps = steps, enabled = enabled)
    }
}

/**
 * 文件变声共用音频输入、转换按钮和结果。按处理方式显示句级参数或歌曲控件。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FilePage(
    vm: MainViewModel,
    st: UiState,
    bottom: Dp,
    openModels: () -> Unit,
    openParams: () -> Unit,
) {
    val ctx = LocalContext.current
    val project = vm.cover
    val cover by project.state.collectAsState()
    val singing = st.fileMode != FileVoiceMode.DIRECT
    val busy = st.busy || cover.busy
    val editable = !busy && !st.recording && !st.importing && !st.loadingEngine
    val showCoverProgress = singing && (cover.busy || cover.error != null)
    val clip = remember { ClipPlayer() }
    DisposableEffect(Unit) { onDispose { clip.stop() } }
    LaunchedEffect(Unit) { vm.refreshModels() }
    LaunchedEffect(singing, st.liveVoices, st.liveVoice, cover.busy) {
        if (singing) project.refreshVoice(st.liveVoices, st.liveVoice)
    }
    var recList by remember { mutableStateOf<List<File>?>(null) }
    val impPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) { recList = null; vm.importRecordings(uris) }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            clip.stop()
            vm.pickAudio(uri)
        }
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) vm.startRecording() else Toast.makeText(ctx, tr("没有麦克风权限，无法录音"), Toast.LENGTH_LONG).show()
    }
    var resList by remember { mutableStateOf<List<File>?>(null) }
    var expOpen by remember { mutableStateOf<File?>(null) }
    val wave by vm.srcWave.collectAsState()
    val source = vm.fileSourceUri().takeIf { !singing && st.srcInfo != null && st.srcLoading == null }
    LaunchedEffect(source) { if (clip.isPlaying("source")) clip.stop() }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = if (showCoverProgress) 8.dp else bottom)) {
            // ---- 输入 ----
            SmallTitle(tr("输入"))
            Card(Modifier.fillMaxWidth().padding(Pad2)) {
                WindowDropdownPreference(
                    items = listOf(tr("直接变声"), tr("原曲分轨换声"), tr("干声换声与混音")),
                    selectedIndex = st.fileMode.ordinal,
                    title = tr("处理方式"),
                    summary = when (st.fileMode) {
                        FileVoiceMode.DIRECT -> null
                        FileVoiceMode.SONG -> tr("提取主唱换声，保留原有伴奏和和声")
                        FileVoiceMode.DRY_VOCAL -> tr("使用已有的主唱干声，可另加伴奏")
                    },
                    enabled = editable,
                    onSelectedIndexChange = { index ->
                        clip.stop()
                        vm.setFileVoiceMode(FileVoiceMode.entries[index])
                    },
                )
                val pickLabel = when (st.fileMode) {
                    FileVoiceMode.DIRECT -> tr("选择音频")
                    FileVoiceMode.SONG -> tr("选择原曲")
                    FileVoiceMode.DRY_VOCAL -> tr("选择干声")
                }
                Column(Modifier.padding(16.dp)) {
                    if (st.srcLoading != null) {
                        // 读取/解码中：大文件要几秒，在这里显示，不然看起来像没反应
                        Text(st.srcLoading, fontWeight = FontWeight.Medium, maxLines = 1)
                        Text(if (st.stage == tr("导入音频")) tr("正在导入到历史录音…") else tr("正在读取并解码，长音频要几秒…"), fontSize = 12.sp, color = Dim)
                        Spacer(Modifier.height(8.dp))
                        if (st.stage == tr("导入音频")) LinearProgressIndicator(progress = st.progress) else LinearProgressIndicator()
                    } else {
                        Text(st.srcName ?: tr("未选择"), fontWeight = FontWeight.Medium)
                        if (!singing || st.srcName == null) {
                            Text(st.srcInfo ?: tr("支持 wav / mp3 / m4a / flac / ogg，最长 {0} 分钟，或直接录一段", MainViewModel.MAX_FILE_SEC / 60), fontSize = 12.sp, color = Dim)
                        }
                        if (!singing) wave?.takeIf { it.isNotEmpty() && st.srcName != null }?.let { WaveThumb(it) }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(if (st.srcName == null) pickLabel else tr("换一个"), onClick = { picker.launch(arrayOf("audio/*")) },
                            enabled = editable, modifier = Modifier.weight(1f))
                        TextButton(if (st.recording) tr("停止录音") else tr("录音"), onClick = {
                            clip.stop()
                            when { st.recording -> vm.stopRecording(); vm.hasMicPermission() -> vm.startRecording()
                                else -> perm.launch(android.Manifest.permission.RECORD_AUDIO) }
                        }, enabled = st.recording || editable, modifier = Modifier.weight(1f), colors = ButtonDefaults.textButtonColorsPrimary())
                    }
                    if (st.recording) {
                        Spacer(Modifier.height(10.dp))
                        Text(tr("录音中 %02d:%02d · %.1f kHz").format(st.recElapsedMs / 60000, st.recElapsedMs / 1000 % 60, st.recSampleRate / 1000f), fontSize = 13.sp)
                        LevelMeter(st.recLevel)
                        Text(when { st.recLevel > 0.95f -> tr("音量偏大，可能削波"); st.recLevel < 0.12f -> tr("声音太小，靠近一点"); else -> tr("电平正常") },
                            fontSize = 12.sp, color = Dim)
                    }
                    if (source != null && !st.recording) {
                        Spacer(Modifier.height(6.dp))
                        TextButton(if (clip.isPlaying("source")) tr("停止") else tr("试听原声"),
                            onClick = { clip.toggle(ctx, "source", source) }, enabled = editable, modifier = Modifier.fillMaxWidth())
                    }
                    val recording = st.recFile
                    if (!st.recording && recording != null && source != Uri.fromFile(recording)) {
                        Spacer(Modifier.height(6.dp))
                        TextButton(if (clip.isPlaying("rec")) tr("停止") else tr("试听录音 %.1f 秒").format(st.recSeconds),
                            onClick = { clip.toggle(ctx, "rec", recording) }, enabled = editable, modifier = Modifier.fillMaxWidth())
                    }
                }
                if (singing) CoverInputOptions(project, cover, editable, clip)
            }

            if (singing) {
                CoverControls(project, cover, st, editable, clip)
            } else {
                val choices = listOf<String?>(null) + st.liveVoices + listOfNotNull(st.fileVoice?.takeUnless { it in st.liveVoices })
                SmallTitle(tr("转换设置"))
                Card(Modifier.fillMaxWidth().padding(Pad2)) {
                    WindowDropdownPreference(
                        items = choices.map { it?.let(vm::voiceLabel) ?: tr("句级模型") },
                        selectedIndex = choices.indexOf(st.fileVoice),
                        title = tr("变声音色"),
                        summary = when {
                            st.loadingEngine -> tr("加载中…")
                            st.fileReady -> tr("模型已就绪")
                            st.fileVoice == null -> tr("先导入或下载句级模型")
                            st.fileVoice !in st.liveVoices -> tr("请先导入或下载音色")
                            else -> tr("缺少基础模型")
                        },
                        enabled = editable && choices.size > 1,
                        onSelectedIndexChange = { vm.selectFileVoice(choices[it]) },
                    )
                    ArrowPreference(title = tr("模型管理"),
                        summary = if (st.dlId == "file") tr("下载中 {0}%", (st.dlProgress * 100).toInt())
                            else tr("导入音色、管理句级模型与释放内存"),
                        enabled = editable, onClick = openModels)
                }
                SmallTitle(tr("音高与音量"))
                Card(Modifier.fillMaxWidth().padding(Pad2)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        VoicePitchControls(st.filePitch, enabled = editable, onChange = vm::setFilePitch)
                        VoiceGainControls(st.fileGain, enabled = editable, onChange = vm::setFileGain)
                    }
                    ArrowPreference(title = tr("文件变声参数"), summary = tr("检索、推理线程与后期处理"),
                        enabled = editable, onClick = openParams)
                }
            }

            // ---- 转换 ----
            Spacer(Modifier.height(16.dp))
            Card(Modifier.fillMaxWidth().padding(Pad2)) {
                Column(Modifier.padding(16.dp)) {
                    TextButton(when {
                        st.recording -> tr("先停止录音")
                        st.srcLoading != null -> tr("正在读取音频…")
                        st.loadingEngine -> tr("加载中…")
                        cover.busy -> cover.stage
                        st.busy -> tr("转换中…")
                        singing && cover.canRemix && cover.full == null -> tr("重新混音")
                        singing -> tr("生成翻唱")
                        else -> tr("开始变声")
                    }, onClick = { clip.stop(); vm.convert() },
                        enabled = editable && (if (singing) cover.ready else st.srcInfo != null && st.fileReady),
                        modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.textButtonColorsPrimary())
                    if (st.busy && st.srcLoading == null) {
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(progress = st.progress)
                        Text("${st.stage}  ${(st.progress * 100).roundToInt()}%", fontSize = 12.sp, color = Dim)
                        if (st.fileVcStarted) TextButton(tr("取消转换"), onClick = { vm.cancelFileVc() }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            // ---- 结果 ----
            val result = if (singing) cover.full else st.resultFile
            result?.let { rf ->
                SmallTitle(tr("结果"))
                Card(Modifier.fillMaxWidth().padding(Pad2)) {
                    Column(Modifier.padding(16.dp)) {
                        if (singing) {
                            Text(tr("立体声 · %.1f 秒").format(cover.duration), fontWeight = FontWeight.Medium)
                        } else {
                            Text(tr("时长 %.1f 秒 · 用时 %.1f 秒").format(st.resultSeconds, st.elapsedMs / 1000.0), fontWeight = FontWeight.Medium)
                            Text(st.resultDisplay ?: rf.name, fontSize = 11.sp, color = Dim)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(if (clip.isPlaying("res")) tr("停止") else if (singing) tr("试听") else tr("试听变声"),
                                onClick = { clip.toggle(ctx, "res", rf) }, enabled = !busy, modifier = Modifier.weight(1f))
                            TextButton(tr("导出"), onClick = { expOpen = rf }, enabled = !busy, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // alpha91：点开始变声就显示（转换中+完成后保持同一条；BeaconHub 每次启动每位置只挑一次）
            if ((!singing && st.fileVcStarted) || result != null) BeaconSlotCard("file_result", st.liveOn, Modifier.fillMaxWidth().padding(Pad2).padding(top = 12.dp))

            val resCount = remember(st.resultFile, resList) { vm.listResults().size }
            SmallTitle(tr("历史记录"))
            Card(Modifier.fillMaxWidth().padding(Pad2)) {
                ArrowPreference(title = tr("历史录音"), summary = tr("{0} 条", st.recCount), enabled = !cover.busy, onClick = { recList = vm.listRecordings() })
                if (!singing && resCount > 0) ArrowPreference(title = tr("历史结果"), summary = tr("{0} 条，保留最近 {1} 条", resCount, MainViewModel.MAX_RESULTS), onClick = { resList = vm.listResults() })
            }
        }
        if (showCoverProgress) {
            CoverProgress(project, cover, Modifier.fillMaxWidth().padding(Pad2).padding(bottom = bottom))
        }
    }

    expOpen?.let { f ->
        if (singing && f == cover.full) {
            CoverExportDialog(project, cover) { expOpen = null }
            return@let
        }
        WindowDialog(show = true, title = tr("导出"), summary = tr("存进「音乐/MicMask」，或直接分享"), onDismissRequest = { expOpen = null }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(tr("WAV（无损，体积大）"), onClick = { vm.exportResult(f, m4a = false); expOpen = null }, modifier = Modifier.fillMaxWidth())
                TextButton(tr("M4A（AAC 128kbps，约小 5 倍）"), onClick = { vm.exportResult(f, m4a = true); expOpen = null }, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColorsPrimary())
                TextButton(tr("分享 WAV"), onClick = { vm.shareResult(f); expOpen = null }, modifier = Modifier.fillMaxWidth())
                TextButton(tr("取消"), onClick = { expOpen = null }, modifier = Modifier.fillMaxWidth())
            }
        }
    }

    resList?.let { list ->
        var sel by remember(list) { mutableStateOf(setOf<File>()) }
        var picking by remember(list) { mutableStateOf(false) }
        WindowDialog(show = true, title = tr("历史结果"), summary = if (picking) tr("已选 {0} 条", sel.size) else tr("点一条设为当前结果，长按多选"),
            onDismissRequest = { resList = null }) {
            Column {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    list.forEach { f ->
                        val on = f in sel
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (on) MiuixTheme.colorScheme.primary.copy(alpha = 0.12f) else MiuixTheme.colorScheme.secondaryContainer)
                            .combinedClickable(
                                onClick = { if (picking) sel = if (on) sel - f else sel + f else { clip.stop(); vm.useResult(f); resList = null } },
                                onLongClick = { picking = true; sel = sel + f })
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(f.nameWithoutExtension.substringBefore("_micmask_").ifBlank { f.nameWithoutExtension }, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(f.lastModified())) + " · " + recInfo(f), fontSize = 12.sp, color = Dim)
                            }
                            if (picking) Checkbox(state = ToggleableState(on), onClick = { sel = if (on) sel - f else sel + f })
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (picking) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(tr("取消多选"), onClick = { picking = false; sel = emptySet() }, modifier = Modifier.weight(1f))
                        TextButton(tr("删除 {0}", sel.size), enabled = sel.isNotEmpty(), colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = { vm.deleteResults(sel); val left = vm.listResults(); sel = emptySet(); picking = false
                                resList = if (left.isEmpty()) null else left },
                            modifier = Modifier.weight(1f))
                    }
                } else TextButton(tr("关闭"), onClick = { resList = null }, modifier = Modifier.fillMaxWidth())
            }
        }
    }

    recList?.let { list ->
        var sel by remember(list) { mutableStateOf(setOf<File>()) }
        var picking by remember(list) { mutableStateOf(false) }
        WindowDialog(show = true, title = tr("历史录音"), summary = if (picking) tr("已选 {0} 条", sel.size) else tr("点一条用作输入，长按多选"),
            onDismissRequest = { recList = null }) {
            Column {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    if (list.isEmpty()) Text(tr("还没有录音"), color = Dim, modifier = Modifier.padding(vertical = 16.dp))
                    list.forEach { f ->
                        val on = f in sel
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (on) MiuixTheme.colorScheme.primary.copy(alpha = 0.12f) else MiuixTheme.colorScheme.secondaryContainer)
                            .combinedClickable(
                                onClick = { if (picking) sel = if (on) sel - f else sel + f else if (editable) { clip.stop(); vm.useRecordingAsInput(f); recList = null } },
                                onLongClick = { picking = true; sel = sel + f })
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(recTitle(f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(recInfo(f), fontSize = 12.sp, color = Dim)
                            }
                            if (picking) Checkbox(state = ToggleableState(on), onClick = { sel = if (on) sel - f else sel + f })
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (picking) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(if (sel.size == list.size) tr("全不选") else tr("全选"), onClick = { sel = if (sel.size == list.size) emptySet() else list.toSet() },
                            modifier = Modifier.weight(1f))
                        TextButton(tr("删除 {0}", sel.size), enabled = sel.isNotEmpty(), colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = { vm.deleteRecordings(sel); val left = vm.listRecordings(); sel = emptySet(); picking = false
                                recList = if (left.isEmpty()) null else left },
                            modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(tr("取消多选"), onClick = { picking = false; sel = emptySet() }, modifier = Modifier.fillMaxWidth())
                } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(tr("多选删除"), enabled = list.isNotEmpty(), onClick = { picking = true }, modifier = Modifier.weight(1f))
                    TextButton(tr("导入音频"), enabled = editable, onClick = { impPicker.launch(arrayOf("audio/*")) },
                        modifier = Modifier.weight(1f), colors = ButtonDefaults.textButtonColorsPrimary())
                }
            }
        }
    }
}

@Composable
internal fun FileModelsPage(vm: MainViewModel, st: UiState, openRepository: () -> Unit, openRepos: () -> Unit) {
    val hasRepo = st.repos.any { it.on }
    LaunchedEffect(hasRepo) { if (hasRepo) vm.refreshRepo() }
    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.importModelFiles(uris)
    }
    var delFileOpen by remember { mutableStateOf(false) }
    val idle = !st.busy && !st.recording && !st.loadingEngine && !st.importing
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(top = 8.dp, bottom = 24.dp)) {
        Card(Modifier.fillMaxWidth().padding(Pad2)) {
            st.modelItems.filterNot { it.name in ModelStore.LIVE_NETG_ALL }.forEach { m ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.name + if (m.required) "" else tr("（可选）"), fontSize = 14.sp)
                        Text(if (m.present) "%.1f MB".format(m.sizeBytes / 1048576.0) else tr("缺失"), fontSize = 12.sp,
                            color = if (m.present) Dim else Color(0xFFE5484D))
                    }
                }
            }
            if (st.engineLoaded) ArrowPreference(title = tr("释放模型内存"),
                summary = tr("下次转换时自动加载"), enabled = idle, onClick = { vm.unloadEngine() })
            ArrowPreference(title = tr("模型仓库"), enabled = idle, onClick = openRepository)
            ArrowPreference(title = tr("导入模型"), summary = tr("zip、.pth、.index、.onnx 或 .bin"), enabled = idle && st.dlId == null,
                onClick = { modelPicker.launch(arrayOf("*/*")) })
            val delBytes = remember(st.modelItems) { vm.fileModelBytes() }
            if (delBytes > 0) ArrowPreference(title = tr("删除句级模型"),
                summary = tr("合成器 + 检索索引，约 {0} MB；实时变声共用的特征/音高模型保留", "%.0f".format(delBytes / 1048576.0)),
                enabled = idle && st.dlId == null, onClick = { delFileOpen = true })
            val idxMissing = st.modelItems.any { it.name == ModelStore.INDEX && !it.present }
            if (!st.modelsReady || idxMissing || st.dlId == "file") {
                val dl = st.dlId == "file"
                if (dl || hasRepo) {
                    ArrowPreference(title = if (dl) tr("下载中 {0}%", (st.dlProgress * 100).toInt()) else tr("在线下载句级模型"),
                        summary = if (dl) st.dlName.ifBlank { tr("准备中…") } else tr("约 75 MB（合成器 + 检索索引），基础文件缺了一起下"),
                        enabled = idle && st.dlId == null && !st.repoLoading, onClick = { vm.downloadFileModel() })
                } else {
                    ArrowPreference(title = tr("仓库管理"), summary = tr("添加或启用仓库以下载句级模型"), onClick = openRepos)
                }
            }
            if (st.loadingEngine && st.engineLog.isNotBlank()) Text(st.engineLog.lineSequence().lastOrNull { it.isNotBlank() }.orEmpty(), Modifier.padding(horizontal = 16.dp, vertical = 8.dp), fontSize = 11.sp, color = Dim)
        }
        // 推荐位 model_download：句级/基础模型下载中显示在模型卡片下方，下载结束自动收起
        if (st.dlId == "file") BeaconSlotCard("model_download", st.liveOn, Modifier.fillMaxWidth().padding(Pad2).padding(top = 12.dp))

    }
    if (delFileOpen) {
        WindowDialog(show = true, title = tr("删除句级模型"), summary = tr("删除后可重新下载或导入句级模型。"), onDismissRequest = { delFileOpen = false }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(tr("取消"), onClick = { delFileOpen = false }, modifier = Modifier.weight(1f))
                TextButton(tr("删除"), onClick = { vm.deleteFileModels(); delFileOpen = false }, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary())
            }
        }
    }

}

@Composable
internal fun FileParamsPage(vm: MainViewModel, st: UiState) {
    val editable = !st.busy && !st.loadingEngine
    val hasIndex = st.fileHasIndex
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
        SmallTitle(tr("音质与音色"))
        Card(Modifier.fillMaxWidth().padding(Pad2)) {
            SwitchPreference(checked = st.useIndex, enabled = editable && hasIndex, onCheckedChange = vm::setUseIndex, title = tr("音色检索"),
                summary = if (hasIndex) tr("更像目标音色，慢一点；需要检索文件") else tr("当前音色没有检索索引"))
            if (hasIndex && st.useIndex) {
                LabeledSlider(tr("检索混合比例"), "%.2f".format(st.indexRate), null, st.indexRate, 0f..1f, enabled = editable, onChange = vm::setIndexRate)
                if (st.indexRate > 0f) LabeledSlider(tr("无声段保护"), "%.2f".format(st.protect), tr("检索开着时，没有音高的字头、辅音和呼吸声少用检索特征，减少咬字发糊、气声被唱出音调。越小保护越强，0.5 为关闭；检索比例为 0 时不起作用。默认 0.33"),
                    st.protect, 0f..0.5f, enabled = editable, onChange = vm::setProtect)
            }
        }
        SmallTitle(tr("合成与性能"))
        Card(Modifier.fillMaxWidth().padding(Pad2)) {
            if (st.fileVoice == null) {
                LabeledSlider(tr("说话人 ID"), "${st.sid}", tr("单人模型保持 0"), st.sid.toFloat(), 0f..108f, 107, enabled = editable) { vm.setSid(it.roundToInt()) }
                LabeledSlider(tr("拼接重叠"), tr("{0} 帧", st.overlap), tr("长音频分块拼接的平滑程度"), st.overlap.toFloat(), 0f..256f, 15, enabled = editable) { vm.setOverlap(it.roundToInt()) }
            }
            LabeledSlider(tr("推理线程"), if (st.threads == 0) tr("自动") else "${st.threads}", tr("本机 {0} 核，0 = 自动。修改后在下次转换生效", Runtime.getRuntime().availableProcessors()),
                st.threads.toFloat(), 0f..8f, 7, enabled = editable) { vm.setThreads(it.roundToInt()) }
        }
        SmallTitle(tr("输出音色"))
        Card(Modifier.fillMaxWidth().padding(Pad2)) {
            PostFxPreferences(st.filePostFx, tr("应用于下次直接变声的试听和导出"), enabled = editable, update = vm::updateFilePostFx)
        }
        Card(Modifier.fillMaxWidth().padding(Pad2).padding(top = 12.dp)) {
            ArrowPreference(title = tr("恢复默认参数"), enabled = editable, onClick = { vm.resetFileParams() })
        }
    }
}

/** rec_1120_004419.wav → 11-20 00:44:19 */
private fun recTitle(f: File): String =
    Regex("^rec_(\\d{2})(\\d{2})_(\\d{2})(\\d{2})(\\d{2})").find(f.name)?.groupValues?.let { g -> "${g[1]}-${g[2]} ${g[3]}:${g[4]}:${g[5]}" } ?: f.nameWithoutExtension

/** 时长（读 wav 头）+ 大小 */
private fun recInfo(f: File): String {
    val sec = runCatching {
        java.io.RandomAccessFile(f, "r").use { r ->
            val h = ByteArray(44); r.readFully(h)
            val bb = java.nio.ByteBuffer.wrap(h).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            val byteRate = bb.getInt(28)
            if (byteRate > 0) (f.length() - 44).toFloat() / byteRate else null
        }
    }.getOrNull()
    val kb = f.length() / 1024f
    val size = if (kb >= 1024) "%.1f MB".format(kb / 1024) else "%.0f KB".format(kb)
    return (if (sec != null) tr("%.1f 秒 · ").format(sec) else "") + size
}

/** 输入波形缩略图（峰值柱状） */
@Composable
private fun WaveThumb(w: FloatArray) {
    val c = MiuixTheme.colorScheme.primary
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().padding(top = 8.dp).height(40.dp)) {
        val n = w.size; val bw = size.width / n; val mid = size.height / 2
        for (i in 0 until n) {
            val h = maxOf(1f, w[i] * size.height * 0.95f)
            drawRect(c, topLeft = androidx.compose.ui.geometry.Offset(i * bw + bw * 0.15f, mid - h / 2),
                size = androidx.compose.ui.geometry.Size(bw * 0.7f, h))
        }
    }
}

@Composable
private fun LevelMeter(level: Float) {
    val pct = level.coerceIn(0f, 1f)
    val c = when { pct > 0.95f -> Color(0xFFE5484D); pct > 0.78f -> Color(0xFFE5A100); else -> MiuixTheme.colorScheme.primary }
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(MiuixTheme.colorScheme.secondaryContainer)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(pct.coerceAtLeast(0.02f)).clip(RoundedCornerShape(4.dp)).background(c))
    }
}