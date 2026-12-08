package com.taocrypt.micmask.ui2

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.taocrypt.micmask.CoverConversion
import com.taocrypt.micmask.CoverExport
import com.taocrypt.micmask.CoverMixSettings
import com.taocrypt.micmask.CoverProject
import com.taocrypt.micmask.CoverSeparation
import com.taocrypt.micmask.CoverState
import com.taocrypt.micmask.ModelStore
import com.taocrypt.micmask.UiState
import com.taocrypt.micmask.tr
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import kotlin.math.abs
import kotlin.math.roundToInt

private val coverPad = PaddingValues(horizontal = 12.dp)

@Composable
internal fun CoverInputOptions(project: CoverProject, state: CoverState, editable: Boolean, player: ClipPlayer) {
    val backingPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            player.stop()
            project.pick(uri, accompaniment = true)
        }
    }
    if (state.separate) {
        WindowDropdownPreference(
            items = listOf(tr("分离主唱与和声"), tr("分离主唱并去混响")),
            selectedIndex = state.separation.ordinal,
            title = tr("分离方案"),
            summary = when (state.separation) {
                CoverSeparation.LEAD -> tr("提取主唱，将分出的和声留在伴奏")
                CoverSeparation.LEAD_DRY -> tr("在分离主唱后减少混响，分出的和声留在伴奏")
            },
            enabled = editable,
            onSelectedIndexChange = { index ->
                player.stop()
                project.setSeparation(CoverSeparation.entries[index])
            },
        )
        if (!state.separatorReady) {
            val remainingMiB = (state.separatorMissingBytes + 524_288) / 1_048_576
            ArrowPreference(title = tr("下载人声分离模型"), summary = tr("还需下载约 {0} MiB，之后可离线分离", remainingMiB),
                enabled = editable, onClick = { project.downloadModel() })
        }
    } else {
        ArrowPreference(title = tr("选择伴奏（可选）"), summary = state.backing ?: tr("未选择"), enabled = editable,
            onClick = { backingPicker.launch(arrayOf("audio/*")) })
        if (state.backing != null) ArrowPreference(title = tr("移除伴奏"), enabled = editable,
            onClick = { player.stop(); project.removeBacking() })
    }
}

@Composable
internal fun CoverControls(project: CoverProject, state: CoverState, app: UiState, editable: Boolean, player: ClipPlayer) {
    val context = LocalContext.current
    var selectVoice by remember { mutableStateOf(false) }
    var editConversion by remember { mutableStateOf(false) }
    var editVocalFx by remember { mutableStateOf(false) }
    val pitch = state.conversion.pitchShift
    val mix = state.mix
    val setPitch: (Float) -> Unit = { value ->
        player.stop()
        project.setPitch(value)
    }
    SmallTitle(tr("音色与音高"))
    Card(Modifier.fillMaxWidth().padding(coverPad)) {
        ArrowPreference(title = tr("变声音色"), summary = state.voice?.let { ModelStore.voiceLabel(context, it) }
            ?: tr("先在「实时」页导入或下载音色"), enabled = editable && app.liveVoices.isNotEmpty(), onClick = { selectVoice = true })
        CoverSlider(tr("主唱音高"), tr("{0} 半音", fmtSigned(pitch)),
            tr("拖动滑块或点数值输入") + if (state.separate) " · " + tr("伴奏和和声保持原调") else "",
            pitch, -24f..24f, 0.1f, tr("半音"), editable, setPitch)
        if (abs(pitch) > 12f) Text(tr("超过 ±12 半音：音高超出模型常见范围，可能失真、发虚"),
            fontSize = 12.sp, color = MiuixTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (preset in listOf(-12f, 0f, 12f)) {
                TextButton(tr("{0} 半音", fmtSigned(preset)), enabled = editable, onClick = { setPitch(preset) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    colors = if (pitch == preset) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors())
            }
        }
        ArrowPreference(title = tr("主唱转换参数"), summary = tr("检索、音高纠错与动态"), enabled = editable,
            onClick = { editConversion = true })
    }

    if (state.source != null) {
        SmallTitle(tr("片段试听"))
        Card(Modifier.fillMaxWidth().padding(coverPad)) {
            if (state.maxPreviewStart > 0.1f) {
                CoverSlider(tr("试听起点"), tr("%.1f 秒").format(state.startSecond), tr("从这里起试听 15 秒"),
                    state.startSecond, 0f..state.maxPreviewStart, 0.1f, tr("秒"), editable) {
                    player.stop()
                    project.setPreviewStart(it)
                }
            }
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.separate) {
                    val isolated = state.isolatedPreview
                    TextButton(when {
                        player.isPlaying("isolated") -> tr("停止")
                        isolated != null -> tr("试听分离人声")
                        else -> tr("提取人声片段")
                    }, enabled = editable && state.separatorReady, onClick = {
                        if (isolated != null) player.toggle(context, "isolated", isolated)
                        else { player.stop(); project.prepareVocalPreview() }
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp))
                }
                TextButton(tr("生成试听"), onClick = { player.stop(); project.render(short = true) },
                    enabled = editable && state.ready, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp))
                val original = state.original
                val preview = state.preview
                if (original != null && preview != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(if (player.isPlaying("original")) tr("停止") else tr("试听原声"),
                            enabled = editable, onClick = { player.toggle(context, "original", original) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp))
                        TextButton(if (player.isPlaying("preview")) tr("停止") else tr("试听换声片段"),
                            enabled = editable, onClick = { player.toggle(context, "preview", preview) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp))
                    }
                }
            }
        }

        SmallTitle(tr("混音"))
        Card(Modifier.fillMaxWidth().padding(coverPad)) {
            CoverSlider(tr("主唱音量"), "${fmtSigned(mix.vocalDb)} dB", null, mix.vocalDb, -24f..12f, 0.5f, "dB", editable) { gain ->
                player.stop()
                project.tuneMix { it.copy(vocalDb = gain) }
            }
            if (state.hasBacking) {
                CoverSlider(if (state.separate) tr("伴奏与和声音量") else tr("伴奏音量"), "${fmtSigned(mix.backingDb)} dB",
                    null, mix.backingDb, -24f..12f, 0.5f, "dB", editable) { gain ->
                    player.stop()
                    project.tuneMix { it.copy(backingDb = gain) }
                }
            }
            val pan = (mix.vocalPan * 100f).roundToInt().toFloat()
            CoverSlider(tr("主唱声像"), "${fmtSigned(pan)}%", tr("负值偏左，正值偏右"), pan, -100f..100f, 1f, "%", editable) { percent ->
                player.stop()
                project.tuneMix { it.copy(vocalPan = percent / 100f) }
            }
            val maxOffset = CoverMixSettings.MAX_VOCAL_OFFSET_MS.toFloat()
            CoverSlider(tr("主唱时间偏移"), tr("{0} 毫秒", fmtSigned(mix.vocalOffsetMs.toFloat())), tr("正值让主唱晚一些进入"),
                mix.vocalOffsetMs.toFloat(), -maxOffset..maxOffset, 1f, tr("毫秒"), editable) { ms ->
                player.stop()
                project.tuneMix { it.copy(vocalOffsetMs = ms.roundToInt()) }
            }
            if (state.backing != null) {
                CoverSlider(tr("伴奏起点偏移"), tr("{0} 毫秒", fmtSigned(mix.backingOffsetMs.toFloat())), tr("正值让伴奏晚一些进入"),
                    mix.backingOffsetMs.toFloat(), -3000f..3000f, 10f, tr("毫秒"), editable) { ms ->
                    player.stop()
                    project.tuneMix { it.copy(backingOffsetMs = ms.roundToInt()) }
                }
            }
            ArrowPreference(title = tr("主唱后期处理"),
                summary = if (mix.vocalFx.enabled) tr("噪声门、压缩器与均衡器") else tr("关"),
                enabled = editable, onClick = { editVocalFx = true })
            if (mix != CoverMixSettings()) ArrowPreference(title = tr("恢复默认混音"), enabled = editable, onClick = {
                player.stop()
                project.tuneMix { CoverMixSettings() }
            })
        }
    }

    if (editConversion && editable) CoverSettingsDialog(tr("主唱转换参数"), { editConversion = false }) {
        val hasIndex = remember(state.voice, app.liveVoices) { state.voice?.let { ModelStore.hasIndex(context, it) } == true }
        CoverConversionOptions(state.conversion, hasIndex) { change ->
            player.stop()
            project.tuneConversion(change)
        }
    }
    if (editVocalFx && editable) CoverSettingsDialog(tr("主唱后期处理"), { editVocalFx = false }) {
        PostFxPreferences(mix.vocalFx, tr("应用于成品和导出的主唱轨")) { change ->
            player.stop()
            project.tuneMix { it.copy(vocalFx = change(it.vocalFx)) }
        }
    }
    if (selectVoice && editable) WindowDialog(show = true, title = tr("变声音色"), onDismissRequest = { selectVoice = false }) {
        LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(app.liveVoices, key = { it }) { voice ->
                val name = ModelStore.voiceLabel(context, voice)
                TextButton(if (voice == state.voice) tr("{0}（已选）", name) else name,
                    onClick = { player.stop(); project.setVoice(voice); selectVoice = false },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp))
            }
        }
    }
}

@Composable
private fun CoverSettingsDialog(title: String, dismiss: () -> Unit, content: @Composable () -> Unit) {
    WindowDialog(show = true, title = title, onDismissRequest = dismiss) {
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f, fill = false).heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                content()
            }
            TextButton(tr("完成"), onClick = dismiss, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                colors = ButtonDefaults.textButtonColorsPrimary())
        }
    }
}

@Composable
private fun CoverConversionOptions(settings: CoverConversion, hasIndex: Boolean,
                                   tune: ((CoverConversion) -> CoverConversion) -> Unit) {
    if (hasIndex) {
        LabeledSlider(tr("检索比例（index）"), if (settings.indexRate == 0f) tr("关") else "%.2f".format(settings.indexRate),
            tr("越高越像原音色、口音和原声漏出越少，但咬字可能变糊；默认 0.3"), settings.indexRate, 0f..1f, steps = 19) { rate ->
            tune { it.copy(indexRate = snapTo(rate, 0.05f)) }
        }
        if (settings.indexRate > 0f) {
            LabeledSlider(tr("无声段保护"), if (settings.protect >= 0.5f) tr("关") else "%.2f".format(settings.protect),
                tr("检索开着时，没有音高的字头、辅音和呼吸声少用检索特征，减少咬字发糊、气声被唱出音调。越小保护越强，0.5 为关闭；检索比例为 0 时不起作用。默认 0.33"),
                settings.protect, 0f..0.5f, steps = 49) { protect ->
                tune { it.copy(protect = snapTo(protect, 0.01f)) }
            }
        }
    } else {
        Text(tr("当前音色没有检索索引：导入模型时把 .index 和 .pth 一起选上即可"), fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary, modifier = Modifier.padding(16.dp))
    }
    SwitchPreference(title = tr("音高跳变纠错"), summary = tr("修正孤立的八度误判，保留连续的旋律变化"),
        checked = settings.correctOctaves, onCheckedChange = { enabled -> tune { it.copy(correctOctaves = enabled) } })
    val follow = (settings.envelopeFollow * 100f).roundToInt().toFloat()
    CoverSlider(tr("主唱动态跟随"), "${follow.roundToInt()}%", tr("越高越贴近分离主唱的强弱变化"),
        follow, 0f..100f, 1f, "%", true) { percent -> tune { it.copy(envelopeFollow = percent / 100f) } }
    if (settings != CoverConversion()) ArrowPreference(title = tr("恢复默认参数"), onClick = { tune { CoverConversion() } })
}

@Composable
internal fun CoverProgress(project: CoverProject, state: CoverState, modifier: Modifier) {
    Card(modifier) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.busy) {
                if (state.progress >= 0f) LinearProgressIndicator(progress = state.progress) else LinearProgressIndicator()
                val progress = if (state.progress < 0f) state.stage else "${state.stage} ${(state.progress * 100).roundToInt()}%"
                Text(progress, fontSize = 14.sp)
                TextButton(tr("取消"), onClick = project::cancel, enabled = !state.cancelling,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp))
            }
            state.error?.let { Text(it, color = MiuixTheme.colorScheme.error, fontSize = 14.sp) }
        }
    }
}

@Composable
internal fun CoverExportDialog(project: CoverProject, state: CoverState, dismiss: () -> Unit) {
    val bitrates = listOf(96, 128, 192, 256)
    var bitrate by remember { mutableStateOf(192) }
    WindowDialog(show = true, title = tr("导出与分享"), onDismissRequest = dismiss) {
        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            fun run(kind: CoverExport, send: Boolean = false) {
                dismiss()
                project.export(kind, send, bitrateKbps = bitrate)
            }
            TextButton(tr("导出立体声 WAV"), onClick = { run(CoverExport.MIX) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp))
            WindowDropdownPreference(title = tr("M4A 比特率"), items = bitrates.map { "$it kbps" },
                selectedIndex = bitrates.indexOf(bitrate), onSelectedIndexChange = { bitrate = bitrates[it] })
            TextButton(tr("导出立体声 M4A"), onClick = { run(CoverExport.M4A) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp))
            TextButton(tr("导出换声主唱 WAV"), onClick = { run(CoverExport.VOCAL) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp))
            if (state.hasBacking) TextButton(
                if (state.separate) tr("导出伴奏与和声 WAV") else tr("导出伴奏 WAV"),
                onClick = { run(CoverExport.BACKING) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp))
            TextButton(tr("分享 WAV"), onClick = { run(CoverExport.MIX, send = true) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp))
        }
    }
}

@Composable
private fun CoverSlider(title: String, label: String, hint: String?, value: Float,
                        range: ClosedFloatingPointRange<Float>, step: Float, unit: String, enabled: Boolean,
                        update: (Float) -> Unit) {
    var number by remember { mutableStateOf(false) }
    LabeledSlider(title, label, hint, value, range, enabled = enabled, onValueClick = { number = true }) {
        update(snapTo(it, step).coerceIn(range.start, range.endInclusive))
    }
    if (number && enabled) NumberInputDialog(title, unit, value, range.start, range.endInclusive, step, { number = false }, update)
}
