package com.taocrypt.micmask.ui2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.taocrypt.micmask.MainViewModel
import com.taocrypt.micmask.tr
import micmask.core.PostFxPreset
import micmask.core.PostFxSettings
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Composable
internal fun PostFxPreferences(vm: MainViewModel) {
    val fx by vm.postFx.collectAsState()
    PostFxPreferences(fx, tr("应用于实时变声、耳返和普通模式录播的变声输出"), update = vm::updatePostFx)
}

@Composable
internal fun PostFxPreferences(
    fx: PostFxSettings,
    summary: String,
    enabled: Boolean = true,
    update: ((PostFxSettings) -> PostFxSettings) -> Unit,
) {
    SwitchPreference(
        title = tr("启用后期处理"),
        summary = summary,
        checked = fx.enabled,
        enabled = enabled,
        onCheckedChange = { on -> update { it.copy(enabled = on) } },
    )
    if (!fx.enabled) return

    SwitchPreference(title = tr("五段均衡器"), checked = fx.eqEnabled, enabled = enabled,
        onCheckedChange = { on -> update { it.copy(eqEnabled = on) } })
    val presets = PostFxPreset.entries
    val names = presets.map { it.label() }
    WindowDropdownPreference(
        title = tr("均衡器预设"),
        items = if (fx.eqPreset == null) names + tr("自定义") else names,
        selectedIndex = fx.eqPreset?.ordinal ?: presets.size,
        enabled = enabled,
        onSelectedIndexChange = { i -> presets.getOrNull(i)?.let { preset -> update { it.withPreset(preset) } } },
    )
    Text(tr("音色 EQ 曲线 · 拖动节点调节"), Modifier.padding(horizontal = 16.dp, vertical = 6.dp), fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    CurveEditor(
        values = fx.eqGains,
        minValue = -12f,
        maxValue = 12f,
        step = 0.5f,
        labels = PostFxPreset.frequencies.map { if (it < 1000) "$it" else "${it / 1000}k" },
        unit = " dB",
        description = tr("五段均衡器曲线。横轴为频率，纵轴为增益。拖动节点调整。"),
        modifier = Modifier.padding(horizontal = 16.dp),
        enabled = enabled,
    ) { gains -> update { it.copy(eqPreset = null, eqGains = gains) } }
    PostFxPreset.frequencies.forEachIndexed { band, hz ->
        val title = if (hz < 1000) "$hz Hz" else "${hz / 1000} kHz"
        PostFxSlider(title, fx.eqGains[band], -12f..12f, 0.5f, "%+.1f dB", enabled) { gain ->
            update { it.withBandGain(band, gain) }
        }
    }

    SwitchPreference(title = tr("噪声门"), summary = tr("压低变声后低于阈值的声音"), checked = fx.gateEnabled, enabled = enabled,
        onCheckedChange = { on -> update { it.copy(gateEnabled = on) } })
    PostFxSlider(tr("噪声门阈值"), fx.gateThresholdDb, -80f..-20f, 1f, "%.0f dB", enabled) { db ->
        update { it.copy(gateThresholdDb = db) }
    }

    SwitchPreference(title = tr("压缩器"), summary = tr("压低超过阈值的声音，缩小音量差异"), checked = fx.compressorEnabled, enabled = enabled,
        onCheckedChange = { on -> update { it.copy(compressorEnabled = on) } })
    PostFxSlider(tr("压缩器阈值"), fx.compressorThresholdDb, -60f..0f, 1f, "%.0f dB", enabled) { db ->
        update { it.copy(compressorThresholdDb = db) }
    }
    PostFxSlider(tr("压缩比"), fx.compressorRatio, 1f..20f, 0.5f, "%.1f : 1", enabled) { ratio ->
        update { it.copy(compressorRatio = ratio) }
    }

    PostFxSlider(tr("后期输出增益"), fx.outputGainDb, -12f..12f, 0.5f, "%+.1f dB", enabled) { db ->
        update { it.copy(outputGainDb = db) }
    }
}

private fun PostFxPreset.label(): String = when (this) {
    PostFxPreset.FLAT -> tr("平直")
    PostFxPreset.VOCAL_FRONT -> tr("人声前倾")
    PostFxPreset.WARM -> tr("温暖饱满")
    PostFxPreset.BRIGHT -> tr("清晰明亮")
    PostFxPreset.DE_NASAL -> tr("消除鼻音")
    PostFxPreset.THICK -> tr("低沉厚实")
}

@Composable
private fun PostFxSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    format: String,
    enabled: Boolean,
    onCommit: (Float) -> Unit,
) {
    var draft by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row {
            Text(title, Modifier.weight(1f).padding(end = 8.dp), fontSize = 14.sp)
            Text(format.format(draft), fontSize = 14.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
        Slider(
            value = draft,
            onValueChange = { draft = (it / step).roundToInt() * step },
            onValueChangeFinished = { onCommit(draft) },
            valueRange = range,
            enabled = enabled,
            steps = ((range.endInclusive - range.start) / step).roundToInt() - 1,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { contentDescription = title },
        )
    }
}
