package com.taocrypt.micmask.ui2

import com.taocrypt.micmask.QnnPack
import com.taocrypt.micmask.tr

import com.taocrypt.micmask.Prefs
import com.taocrypt.micmask.PitchCurvePreset

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.taocrypt.micmask.HubertSource
import com.taocrypt.micmask.LivePitch
import com.taocrypt.micmask.LiveRvc
import com.taocrypt.micmask.MainViewModel
import com.taocrypt.micmask.UiState
import com.taocrypt.micmask.repo.ModelRepo
import com.taocrypt.micmask.ui2.glass.FloatingBottomBar
import com.taocrypt.micmask.ui2.glass.FloatingBottomBarItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Mic
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.window.WindowDialog
import kotlin.math.roundToInt

// ------------------------------------------------------------------ 外观设置（存 prefs "ui"）

private val KeyColors get() = listOf(tr("壁纸取色") to null, tr("蓝") to Color(0xFF3482FF), tr("绿") to Color(0xFF36D167),
    tr("紫") to Color(0xFF7C4DFF), tr("橙") to Color(0xFFFF5722), tr("粉") to Color(0xFFE91E63), tr("青") to Color(0xFF00BCD4))

private class UiPrefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("ui", 0)
    var mode by mutableIntStateOf(sp.getInt("mode", 0))          // 0 跟随系统 1 浅色 2 深色
    var monet by mutableStateOf(sp.getBoolean("monet", true))
    var key by mutableIntStateOf(sp.getInt("key", 0))
    var glass by mutableStateOf(sp.getBoolean("glass", true))
    var oled by mutableStateOf(sp.getBoolean("oled", false))     // 深色时背景纯黑
    fun save() = sp.edit().putInt("mode", mode).putBoolean("monet", monet).putInt("key", key).putBoolean("glass", glass).putBoolean("oled", oled).apply()
    fun controller(): ThemeController {
        val m = when (mode) {
            1 -> if (monet) ColorSchemeMode.MonetLight else ColorSchemeMode.Light
            2 -> if (monet) ColorSchemeMode.MonetDark else ColorSchemeMode.Dark
            else -> if (monet) ColorSchemeMode.MonetSystem else ColorSchemeMode.System
        }
        return if (monet) ThemeController(m, keyColor = KeyColors.getOrNull(key)?.second, paletteStyle = ThemePaletteStyle.TonalSpot)
        else ThemeController(m)
    }
}

/** 深色 + 纯黑开启时，把背景/表面换成 #000，卡片用极深灰保持层次（OLED 省电） */
@Composable
private fun OledTheme(controller: ThemeController, oled: Boolean, content: @Composable () -> Unit) {
    MiuixTheme(controller = controller) {
        val base = MiuixTheme.colorScheme
        if (oled && base.background.luminance() < 0.5f) {
            val black = Color.Black
            MiuixTheme(colors = base.copy(background = black, surface = black, surfaceVariant = black,
                surfaceContainer = Color(0xFF121212), surfaceContainerHigh = Color(0xFF1A1A1A),
                surfaceContainerHighest = Color(0xFF222222)), content = content)
        } else content()
    }
}

private enum class MainTab(val label: () -> String, val title: () -> String, val icon: ImageVector) {
    LIVE({ tr("实时") }, { tr("实时变声") }, Icons.Outlined.Mic),
    FILE({ tr("文件") }, { tr("文件变声") }, Icons.Outlined.AudioFile),
    SETTINGS({ tr("设置") }, { tr("设置") }, Icons.Outlined.Settings),
}

private enum class LiveTuning(val title: () -> String, val summary: () -> String) {
    QUALITY({ tr("音质与音色") }, { tr("静音门限、检索及输入和输出降噪") }),
    PERFORMANCE({ tr("性能与延迟") }, { tr("性能测试、档位与线程") }),
    BACKEND({ tr("推理后端") }, { tr("HuBERT、RMVPE、声码器与音高算法") }),
    EXPERIMENTAL({ tr("实验功能") }, { tr("音色微调与调度诊断") }),
}

private enum class SubScreen(val title: () -> String) {
    AUDIO({ tr("音频与目标应用") }),
    SOUND_EFFECTS({ tr("声音效果") }),
    TARGETS({ tr("目标应用") }),
    MODULE_TARGETS({ tr("进程内供音目标应用") }),
    VOICEPRINT({ tr("声纹识别") }),
    OVERLAY({ tr("悬浮窗") }),
    REPOSITORY({ tr("模型仓库") }),
    REPO_SOURCES({ tr("仓库管理") }),
    FILE_MODELS({ tr("句级模型") }),
    FILE_PARAMS({ tr("文件变声参数") }),
    THEME({ tr("外观") }),
    TROUBLESHOOT({ tr("故障排查") }),
    LOGS({ tr("日志") }),
    MANUAL({ tr("使用教程") }),
    ABOUT({ tr("关于 MicMask") }),
    DISCLAIMER({ tr("免责声明") }),
    REFERENCES({ tr("参考项目") }),
    MIRRORS({ tr("下载镜像") }),
    PRIVACY({ tr("隐私说明") }),
    FEEDBACK({ tr("反馈问题") }),
}

@Composable
fun V2App(vm: MainViewModel) {
    val ctx = LocalContext.current
    val ui = remember { UiPrefs(ctx) }
    val controller = remember(ui.mode, ui.monet, ui.key) { ui.controller() }
    OledTheme(controller, ui.oled) {
        val isLight = MiuixTheme.colorScheme.background.luminance() >= 0.5f
        val window = (ctx as? Activity)?.window
        SideEffect {
            window?.let { w -> WindowCompat.getInsetsController(w, w.decorView).apply {
                isAppearanceLightStatusBars = isLight; isAppearanceLightNavigationBars = isLight } }
        }
        val st by vm.state.collectAsStateWithLifecycle()
        // toast 改由 MainViewModel 统一弹出（后台/悬浮窗也显示）
        LaunchedEffect(st.error) { st.error?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show(); vm.clearError() } }

        var mainTab by rememberSaveable { mutableStateOf(MainTab.LIVE) }
        var tuning by rememberSaveable { mutableStateOf<LiveTuning?>(null) }
        var pages by rememberSaveable { mutableStateOf(arrayListOf<SubScreen>()) }
        var manualJump by rememberSaveable { mutableStateOf<String?>(null) }
        val rootState = rememberSaveableStateHolder()
        val subState = rememberSaveableStateHolder()
        fun open(page: SubScreen) {
            tuning = null
            if (pages.lastOrNull() != page) pages = ArrayList(pages + page)
        }
        fun goToTab(tab: MainTab) {
            tuning = null
            manualJump = null
            pages = arrayListOf()
            mainTab = tab
        }
        fun back() {
            if (pages.isNotEmpty()) {
                if (pages.last() == SubScreen.MANUAL) manualJump = null
                pages = ArrayList(pages.dropLast(1))
            } else {
                mainTab = MainTab.LIVE
            }
        }

        val shared by com.taocrypt.micmask.SharedIn.uris.collectAsStateWithLifecycle()
        LaunchedEffect(shared) {
            if (shared.isEmpty()) return@LaunchedEffect
            val list = shared
            com.taocrypt.micmask.SharedIn.uris.value = emptyList()
            when (vm.handleShared(list)) {
                "file" -> goToTab(MainTab.FILE)
                "voices" -> goToTab(MainTab.LIVE)
                else -> Unit
            }
        }
        val previewVisible = pages.lastOrNull() == SubScreen.REPOSITORY
        LaunchedEffect(previewVisible) { if (!previewVisible) vm.stopVoicePreview() }
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        DisposableEffect(lifecycle, vm) {
            val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) vm.stopVoicePreview() }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                vm.stopVoicePreview()
            }
        }
        LaunchedEffect(mainTab, pages) { com.taocrypt.micmask.L.i("打开页面：${pages.lastOrNull() ?: mainTab}") }
        BackHandler(enabled = pages.isNotEmpty() || mainTab != MainTab.LIVE, onBack = ::back)

        // 子页面：从右侧推入 + 主页轻微后退变暗；返回时反向（仿 MIUI 页面转场）
        AnimatedContent(
            targetState = pages,
            contentKey = { it.lastOrNull() },
            transitionSpec = {
                val forward = targetState.size > initialState.size
                val dur = 380
                val ease = CubicBezierEasing(0.2f, 0.9f, 0.1f, 1f)
                if (forward) {
                    (slideInHorizontally(tween(dur, easing = ease)) { it } + fadeIn(tween(dur / 2))) togetherWith
                        (slideOutHorizontally(tween(dur, easing = ease)) { -it / 4 } + fadeOut(tween(dur, easing = ease), 0.6f))
                } else {
                    (slideInHorizontally(tween(dur, easing = ease)) { -it / 4 } + fadeIn(tween(dur, easing = ease), 0.6f)) togetherWith
                        (slideOutHorizontally(tween(dur, easing = ease)) { it } + fadeOut(tween(dur / 2)))
                }.apply { targetContentZIndex = if (forward) 1f else 0f }
            },
            label = "sub",
        ) { stack ->
            val page = stack.lastOrNull()
            Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.background)) {
                if (page == null) {
                    MainTabs(
                        vm, st, ui, mainTab, rootState,
                        onTab = ::goToTab,
                        onTune = { tuning = it },
                        open = ::open,
                    )
                } else subState.SaveableStateProvider(page.name) {
                    SubPage(page.title(), ::back) {
                        when (page) {
                            SubScreen.AUDIO -> AudioSettings(vm, st, ::open)
                            SubScreen.SOUND_EFFECTS -> SettingsPanel {
                                SettingsGroup(tr("后期处理")) { PostFxPreferences(vm) }
                            }
                            SubScreen.TARGETS -> WhitelistPage(vm)
                            SubScreen.MODULE_TARGETS -> WhitelistPage(vm, zyg = true, restart = st.zygRestart)
                            SubScreen.VOICEPRINT -> SettingsPanel {
                                var mode by remember { mutableIntStateOf(vm.vpMode()) }
                                Card(Modifier.fillMaxWidth().padding(PagePad)) { VoiceprintCard(vm, st, mode) { mode = it } }
                            }
                            SubScreen.OVERLAY -> OverlaySettings(vm, st)
                            SubScreen.REPOSITORY -> RepositoryPage(vm, st) { open(SubScreen.REPO_SOURCES) }
                            SubScreen.REPO_SOURCES -> SettingsPanel { RepoSetting(vm, st) }
                            SubScreen.FILE_MODELS -> FileModelsPage(vm, st) { open(SubScreen.REPO_SOURCES) }
                            SubScreen.FILE_PARAMS -> FileParamsPage(vm, st)
                            SubScreen.THEME -> ThemePage(ui)
                            SubScreen.TROUBLESHOOT -> TroubleshootPage(vm, ::open)
                            SubScreen.LOGS -> LogPage(vm)
                            SubScreen.MANUAL -> ManualPage(manualJump)
                            SubScreen.ABOUT -> AboutPage(vm,
                                openMirrors = { open(SubScreen.MIRRORS) },
                                openDisclaimer = { open(SubScreen.DISCLAIMER) },
                                openRefs = { open(SubScreen.REFERENCES) },
                                openPrivacy = { open(SubScreen.PRIVACY) },
                                openFeedback = { open(SubScreen.FEEDBACK) },
                            )
                            SubScreen.DISCLAIMER -> DisclaimerPage()
                            SubScreen.REFERENCES -> RefsPage()
                            SubScreen.MIRRORS -> com.taocrypt.micmask.update.MirrorPage()
                            SubScreen.PRIVACY -> PrivacyPage()
                            SubScreen.FEEDBACK -> FeedbackPage(st.aiTier, st.speakerMode)
                        }
                    }
                }
            }
        }
        tuning?.let { group ->
            androidx.compose.runtime.key(group) {
                LiveTuningDialog(vm, st, group) { tuning = null }
            }
        }
        com.taocrypt.micmask.update.UpdateDialog(st.liveOn)
        if (st.echoAsk) {
            WindowDialog(show = true, title = tr("外放回音提醒"), onDismissRequest = { vm.echoHintDone(false) }) {
                Text(tr("两人同时开麦时，对方说的话被你这边又变声传了出去，而且声音越来越尖？\n\n外放时对方声音会被麦克风收进去再变声送回，形成回音。每绕一圈就再变一次调，所以越来越尖。请戴耳机，或关闭耳返、调高静音门限。\n\n只要有一方戴耳机，越绕越尖的循环就会断开；两人都戴效果最好。"), fontSize = 14.sp)
                top.yukonga.miuix.kmp.basic.TextButton(tr("知道了"), onClick = { vm.echoHintDone(false) }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary())
                top.yukonga.miuix.kmp.basic.TextButton(tr("不再提示"), onClick = { vm.echoHintDone(true) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
        // alpha.32：这台手机的系统不允许 shell（Shizuku / adb）注入麦克风
        if (st.shellNoRouteAsk) {
            WindowDialog(show = true, title = tr("这台手机不能用 Shizuku 注入"), onDismissRequest = { vm.dismissShellNoRoute() }) {
                Text(tr("这台手机的系统没有给 shell（Shizuku / adb 启动的服务）音频路由权限（MODIFY_AUDIO_ROUTING），MicMask 没法把变声送进其他应用的麦克风，反复点开始也不会成功。\n\n解决办法：\n· 手机已 ROOT：刷入 MicMask 模块，在「设置 → 运行模式」开启「系统权限模式」（ROOT 模式注入时同样降为 shell 身份，单开 ROOT 模式通常也不行）。\n· 没有 ROOT：可以用普通模式（外放录播）。\n\n已记住这个结果：之后在当前模式下点开始会直接显示这条说明，不再启动注入。切换运行模式、升级 App 或在「设置 → 故障排查 → 重置换源」后会重新检测。"), fontSize = 14.sp)
                top.yukonga.miuix.kmp.basic.TextButton(tr("知道了"), onClick = { vm.dismissShellNoRoute() }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary())
                top.yukonga.miuix.kmp.basic.TextButton(tr("查看说明"), onClick = {
                    vm.dismissShellNoRoute()
                    manualJump = Md.slug(com.taocrypt.micmask.inject.ShellRouteGate.MANUAL_HEADING)
                    open(SubScreen.MANUAL)
                }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                top.yukonga.miuix.kmp.basic.TextButton(tr("下载模块"), onClick = {
                    vm.dismissShellNoRoute()
                    openUrl(ctx, AboutLinks.SITE_MODULE)
                }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
        // alpha.32：装的是第三方 Shizuku 兼容版，它启动注入进程后会立即退出（自启也不行）
        if (st.shizukuCompatAsk) {
            WindowDialog(show = true, title = tr("当前 Shizuku 不是官方版"), onDismissRequest = { vm.dismissShizukuCompat() }) {
                Text(tr("这台手机装的是第三方 Shizuku 兼容版，不是 RikkaApps 的官方 Shizuku。它启动 MicMask 的注入进程后会立即退出（日志里是「ClassNotFoundException: moe.shizuku.api.BinderContainer」），MicMask 换用自启方式也没有成功，反复点开始不会好。\n\n解决办法：卸载这个兼容版，安装官方 Shizuku（RikkaApps 出品，从 GitHub 或 Google Play 下载），启动后回到 MicMask 重新授权。\n\n已记住这个结果：之后在 Shizuku 模式下点开始会直接显示这条说明，不再启动注入。换装官方 Shizuku 后重新授权、切换运行模式、升级 App 或在「设置 → 故障排查 → 重置换源」后会重新检测。"), fontSize = 14.sp)
                top.yukonga.miuix.kmp.basic.TextButton(tr("知道了"), onClick = { vm.dismissShizukuCompat() }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary())
                top.yukonga.miuix.kmp.basic.TextButton(tr("查看说明"), onClick = {
                    vm.dismissShizukuCompat()
                    manualJump = Md.slug(com.taocrypt.micmask.inject.ShizukuCompatGate.MANUAL_HEADING)
                    open(SubScreen.MANUAL)
                }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
        // latency-help：「延迟太高？」自检弹窗（状态行按钮 / 反馈分流打开）
        LatencyHelpDialog(vm)
        DownloadNetHintDialog { open(SubScreen.REPO_SOURCES) }
        if (st.monSpeakerAsk) {
            WindowDialog(show = true, title = tr("外放时打开耳返？"), onDismissRequest = { vm.monSpeakerDone(false) }) {
                Text(tr("现在没有戴耳机。耳返会从扬声器放出变声后的声音，再被麦克风收进去，容易啸叫或产生回音，对方也会听到。建议先戴耳机。"), fontSize = 14.sp)
                top.yukonga.miuix.kmp.basic.TextButton(tr("取消"), onClick = { vm.monSpeakerDone(false) }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary())
                top.yukonga.miuix.kmp.basic.TextButton(tr("仍然打开"), onClick = { vm.monSpeakerDone(true) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
        if (st.baseMissDialog && !st.importing) {
            WindowDialog(show = true, title = tr("还缺基础模型"), onDismissRequest = { vm.dismissBaseDialog() }) {
                Text(tr("HuBERT 和 RMVPE 随 APK 内置。请检查存储空间，或在推理后端选择可用模型。"), fontSize = 14.sp)
                TextButton(tr("推理后端"), onClick = {
                    vm.dismissBaseDialog()
                    tuning = LiveTuning.BACKEND
                },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp), colors = ButtonDefaults.textButtonColorsPrimary())
            }
        }
        st.benchDialog?.let { msg ->
            WindowDialog(show = true, title = tr("性能测试结果"), onDismissRequest = { vm.dismissBenchDialog() }) {
                Text(msg, fontSize = 14.sp)
                TextButton(tr("知道了"), onClick = { vm.dismissBenchDialog() }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    colors = ButtonDefaults.textButtonColorsPrimary())
            }
        }
        if (st.importing && st.importTotal > 0) {
            WindowDialog(show = true, title = tr("正在导入模型"), summary = "${st.importDone}/${st.importTotal}  ${st.importName}") {
                LinearProgressIndicator(progress = st.importDone.toFloat() / st.importTotal.coerceAtLeast(1))
            }
        }
        // 首启同意弹窗：等导入弹窗、更新弹窗都结束再弹（启动后稍等一下，让启动时的更新检查先出结果）
        val updShow by com.taocrypt.micmask.update.Updater.dialog.collectAsStateWithLifecycle()
        val updForced by com.taocrypt.micmask.update.Updater.forced.collectAsStateWithLifecycle()
        var consentNeed by remember { mutableStateOf(com.taocrypt.micmask.BeaconHub.consentNeeded(ctx)) }
        var settled by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { kotlinx.coroutines.delay(1500); settled = true }
        val otherDialog = tuning != null || st.importing || updShow || updForced != null
        // 阻断公告（停服维护）优先于同意弹窗与其他公告；变声中不打断，停止后再弹（期间不能开始新的变声，见 MainViewModel.toggleLive）
        val blockShown = BeaconBlockDialog(blocked = !settled || otherDialog || st.liveOn)
        BeaconConsentDialog(show = consentNeed && settled && !otherDialog && !blockShown) { consentNeed = false }
        // dialog 公告：同意之后、变声中不弹
        BeaconNoticeDialogs(blocked = !settled || consentNeed || otherDialog || st.liveOn || blockShown)
    }
}

@Composable
private fun MainTabs(
    vm: MainViewModel,
    st: UiState,
    ui: UiPrefs,
    tab: MainTab,
    stateHolder: SaveableStateHolder,
    onTab: (MainTab) -> Unit,
    onTune: (LiveTuning) -> Unit,
    open: (SubScreen) -> Unit,
) {
    val floating = Build.VERSION.SDK_INT >= 33
    val surface = MiuixTheme.colorScheme.background
    val backdrop = rememberLayerBackdrop { drawRect(surface); drawContent() }
    val currentTab by rememberUpdatedState(tab)
    val selectedIndex: () -> Int = remember { { currentTab.ordinal } }
    Scaffold(
        topBar = { SmallTopAppBar(title = tab.title()) },
        bottomBar = {
            if (!floating) NavigationBar {
                MainTab.entries.forEach { item ->
                    NavigationBarItem(selected = tab == item, onClick = { onTab(item) }, icon = item.icon, label = item.label())
                }
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { pad ->
        val bottom = if (floating) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 92.dp else 16.dp
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().then(if (floating) Modifier.layerBackdrop(backdrop) else Modifier)
                .padding(top = pad.calculateTopPadding(), bottom = if (floating) 0.dp else pad.calculateBottomPadding())
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                stateHolder.SaveableStateProvider(tab.name) {
                    when (tab) {
                        MainTab.LIVE -> LazyColumn(Modifier.fillMaxSize().overScrollVertical(), contentPadding = PaddingValues(bottom = bottom)) {
                            voicePage(vm, st, onTune, open)
                        }
                        MainTab.FILE -> FilePage(vm, st, bottom, { open(SubScreen.FILE_MODELS) }, { open(SubScreen.FILE_PARAMS) })
                        MainTab.SETTINGS -> LazyColumn(Modifier.fillMaxSize().overScrollVertical(), contentPadding = PaddingValues(bottom = bottom)) {
                            settingsPage(vm, st, open)
                        }
                    }
                }
            }
            if (floating) FloatingBottomBar(
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                selectedIndex = selectedIndex,
                onSelected = { index -> onTab(MainTab.entries[index]) },
                backdrop = backdrop,
                tabsCount = MainTab.entries.size,
                isBlurEnabled = ui.glass,
                isGaussianBlurEnabled = !ui.glass,
            ) {
                MainTab.entries.forEach { item ->
                    FloatingBottomBarItem(onClick = { onTab(item) }, selected = tab == item,
                        modifier = Modifier.defaultMinSize(minWidth = 64.dp)) {
                        Icon(item.icon, null)
                        Text(item.label(), fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun SubPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(topBar = {
        SmallTopAppBar(title = title, navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.padding(start = 12.dp)) { Icon(MiuixIcons.Back, tr("返回")) }
        })
    }) { pad ->
        Box(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding())
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            content()
        }
    }
}

private val PagePad = PaddingValues(horizontal = 12.dp)
private val Summary @Composable get() = MiuixTheme.colorScheme.onSurfaceVariantSummary

// ------------------------------------------------------------------ AI 变声主控卡

@Composable
private fun HeroCard(vm: MainViewModel, st: UiState) {
    val active = st.liveOn
    val primary = MiuixTheme.colorScheme.primary
    val onPrimary = MiuixTheme.colorScheme.onPrimary
    val cSpec = tween<androidx.compose.ui.graphics.Color>(420)
    val c1 by animateColorAsState(if (active) primary else MiuixTheme.colorScheme.surfaceContainer, cSpec, label = "c1")
    val c2 by animateColorAsState(if (active) primary.copy(alpha = 0.65f) else MiuixTheme.colorScheme.surfaceContainer, cSpec, label = "c2")
    val bg = Brush.linearGradient(listOf(c1, c2))
    val fg by animateColorAsState(if (active) onPrimary else MiuixTheme.colorScheme.onSurface, cSpec, label = "fg")
    val fg2 by animateColorAsState(if (active) onPrimary.copy(alpha = 0.8f) else Summary, cSpec, label = "fg2")
    Card(Modifier.fillMaxWidth().padding(PagePad).padding(top = 4.dp, bottom = 12.dp).animateContentSize(), insideMargin = PaddingValues(0.dp)) {
        Column(Modifier.background(bg).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(if (active) onPrimary.copy(alpha = 0.2f) else primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center) {
                    Icon(MiuixIcons.Mic, null, tint = if (active) onPrimary else primary)
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(if (active) tr("正在变声") else tr("未运行"),
                        fontWeight = FontWeight.Bold, fontSize = 20.sp, color = fg)
                    val target = vm.whitelist()
                    Text(if (st.speakerMode) tr("外放模式 · 扬声器播放，对方也会听到原声") else if (vm.scopeAuto()) tr("自动识别录音应用 · {0}", if (st.liveAec) tr("通话录音") else tr("原始麦克风")) else if (target.isEmpty()) tr("未选目标应用 · 仅本机试听") else tr("目标 {0} 个应用 · {1}", target.size, if (st.liveAec) tr("通话录音") else tr("原始麦克风")),
                        fontSize = 13.sp, color = fg2)
                }
            }
            val currentVoice = when {
                st.voicePending.isNotEmpty() -> tr("正在切换到 {0}…", vm.voiceLabel(st.voicePending))
                st.liveVoice.isEmpty() -> tr("音色 {0}", tr("未安装"))
                else -> tr("音色 {0}", vm.voiceLabel(st.liveVoice))
            }
            Text(currentVoice, fontSize = 13.sp, color = fg2)
            if (st.liveBench.contains("NPU 校验") && st.voicePending.isEmpty()) Text(
                if (st.liveBench.contains("音质可能下降")) tr("该音色的 NPU 声码器校验未通过，已改用 CPU 整图声码器，音质可能下降。可以在「实时 → 推理后端」试用 NEON")
                else tr("该音色的 NPU 声码器校验未通过，已改用 NEON fp16 声码器（CPU 负载更高）。若出现卡顿，把档位改成省电"),
                fontSize = 12.sp, color = fg2)
            if (st.speakerMode && !active) {
                Text(tr("普通模式（录播）：按住下方按钮录一句，松手自动转换并从扬声器播放；悬浮窗里也能按住录音。"),
                    fontSize = 12.sp, color = fg2)
                return@Column
            }
            if (active && st.livePerf.isNotEmpty()) {
                var details by rememberSaveable { mutableStateOf(false) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(st.livePerf + if (details) "  ▴" else "  ▾",
                        Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { details = !details }
                            .defaultMinSize(minHeight = 48.dp).padding(vertical = 8.dp),
                        fontSize = 13.sp, color = fg, fontWeight = FontWeight.Medium)
                    Box(Modifier.clip(RoundedCornerShape(8.dp)).clickable { LatencyHelpUi.open() }
                        .defaultMinSize(minHeight = 48.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                        Text(tr("延迟太高？"), fontSize = 12.sp, color = fg2)
                    }
                }
                st.liveMsg.lines().filter { it.startsWith("⚠") }.forEach { Text(it, fontSize = 12.sp, color = fg2) }
                if (details) {
                    if (st.liveBench.isNotEmpty()) Text(st.liveBench, fontSize = 12.sp, color = fg2)
                    Text(st.livePerfDetail, fontSize = 12.sp, color = fg2)
                }
            } else if (st.liveMsg.isNotEmpty()) Text(st.liveMsg, fontSize = 12.sp, color = fg2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Button(
                onClick = { vm.toggleLive() },
                enabled = !st.liveBenching,
                modifier = Modifier.fillMaxWidth(),
                colors = if (active) ButtonDefaults.buttonColors(color = onPrimary) else ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(if (active) tr("停止") else tr("开始"), fontWeight = FontWeight.SemiBold, color = if (active) primary else onPrimary)
            }
        }
    }
    if (st.speakerMode && !active) ClipRecorder(vm, st)
    if (active) HoldToRecord(vm, st)
}

/** 录播（外放模式）：按住录音，松手转换；上滑取消 */
@Composable
private fun ClipRecorder(vm: MainViewModel, st: UiState) {
    val ctx = LocalContext.current
    val primary = MiuixTheme.colorScheme.primary
    var cancel by remember { mutableStateOf(false) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) Toast.makeText(ctx, tr("需要麦克风权限才能录音"), Toast.LENGTH_LONG).show()
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val cancelPx = with(density) { 72.dp.toPx() }
    val enabled = !st.clipBusy
    val rec = st.recording
    val bgc by animateColorAsState(when { !enabled -> MiuixTheme.colorScheme.surfaceContainer; cancel -> Color(0xFFE5484D)
        rec -> primary; else -> primary.copy(alpha = 0.12f) }, label = "clipc")
    val fgc = if (rec || cancel) MiuixTheme.colorScheme.onPrimary else if (enabled) primary else Summary
    Box(Modifier.fillMaxWidth().padding(PagePad).padding(bottom = 12.dp).height(64.dp)
        .clip(RoundedCornerShape(32.dp)).background(bgc)
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown()
                if (vm.state.value.recording) return@awaitEachGesture
                if (!vm.hasMicPermission()) { perm.launch(android.Manifest.permission.RECORD_AUDIO); return@awaitEachGesture }
                cancel = false; vm.clipStart()
                var released = false
                try {
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        cancel = (down.position.y - c.position.y) > cancelPx
                        if (!c.pressed) break
                        c.consume()
                    }
                    released = true
                    if (cancel) vm.clipCancel() else vm.clipStop()
                } finally {
                    if (!released) vm.clipCancel()
                    cancel = false
                }
            }
        }, contentAlignment = Alignment.Center) {
        Text(when {
            st.clipBusy -> "${st.clipStage} ${(st.clipProgress * 100).roundToInt()}%"
            cancel -> tr("松开取消")
            rec -> tr("录音中 %d:%02d · 松手转换，上滑取消").format(st.recElapsedMs / 60000, st.recElapsedMs / 1000 % 60)
            else -> tr("按住 录一句")
        }, color = fgc, fontWeight = FontWeight.SemiBold)
    }
    if (st.clipBusy) LinearProgressIndicator(progress = st.clipProgress, modifier = Modifier.padding(PagePad).padding(bottom = 12.dp))
}

@Composable
private fun HoldToRecord(vm: MainViewModel, st: UiState) {
    val primary = MiuixTheme.colorScheme.primary
    var pressed by remember { mutableStateOf(false) }
    var cancel by remember { mutableStateOf(false) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val cancelPx = with(density) { 72.dp.toPx() }
    val scale by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.96f else 1f, label = "hold")
    val bgc by animateColorAsState(when { cancel -> Color(0xFFE5484D)
        pressed -> primary; else -> primary.copy(alpha = 0.12f) }, label = "holdc")
    val fgc = if (pressed || cancel) MiuixTheme.colorScheme.onPrimary else primary
    Box(Modifier.fillMaxWidth().padding(PagePad).padding(bottom = 12.dp).height(56.dp).graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp)).background(bgc)
        .pointerInput(vm) {
            awaitEachGesture {
                val down = awaitFirstDown()
                pressed = true; cancel = false; vm.holdPreview(true)
                var released = false
                try {
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        cancel = (down.position.y - c.position.y) > cancelPx
                        if (!c.pressed) break
                        c.consume()
                    }
                    released = true
                    vm.holdPreview(false, cancel)
                } finally {
                    if (!released) vm.holdPreview(false, true)
                    pressed = false
                    cancel = false
                }
            }
        }, contentAlignment = Alignment.Center) {
        Text(when { cancel -> tr("松开取消"); pressed -> tr("录制中 {0}s · 松手回放，上滑取消", st.previewLeft)
            st.previewPhase == 2 -> tr("转换中…"); st.previewPhase == 3 -> tr("播放中 {0}s · 按住重录", st.previewLeft); else -> tr("按住 录制预览") },
            color = fgc, fontWeight = FontWeight.SemiBold)
    }
}

private fun LazyListScope.voicePage(
    vm: MainViewModel,
    st: UiState,
    onTune: (LiveTuning) -> Unit,
    open: (SubScreen) -> Unit,
) {
    if (com.taocrypt.micmask.BeaconHub.banners.isNotEmpty()) item(key = "beacon_banners") { BeaconBanners() }
    item(key = "slot_banner") { BeaconSlotBanner(st.liveOn) }
    item(key = "live_control") { HeroCard(vm, st) }
    if (!st.speakerMode || !st.liveOn) item(key = "live_mode_monitor") {
        Card(Modifier.fillMaxWidth().padding(PagePad)) {
            if (st.speakerMode) {
                PermModePreferences(vm, st, open)
            } else {
                SwitchPreference(checked = st.liveMonitor, onCheckedChange = { vm.requestLiveMonitor(it) }, title = tr("实时耳返"),
                    summary = tr("变声后的声音送到耳机"))
            }
        }
    }
    item(key = "live_tuning") {
        SmallTitle(tr("音高与音量"))
        Card(Modifier.fillMaxWidth().padding(PagePad)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                var pitchInput by remember { mutableStateOf(false) }
                val pitch = st.aiPitch
                val semitones = pitch.semitones
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("音高偏移"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Text(if (pitch.speechPitch != null) tr("自适应音高") else tr("{0} 半音", fmtSigned(semitones)),
                        color = Summary, modifier = Modifier.clickable { pitchInput = true })
                }
                Slider(value = semitones.coerceIn(-24f, 24f), onValueChange = { vm.setAiPitch(pitch.copy(semitones = snapTo(it, 0.1f), speechPitch = null)) }, valueRange = -24f..24f)
                if (kotlin.math.abs(semitones) > 12f) Text(tr("超过 ±12 半音：音高超出模型常见范围，可能失真、发虚"), fontSize = 12.sp, color = MiuixTheme.colorScheme.error)
                if (pitchInput) NumberInputDialog(tr("音高偏移"), tr("半音"), semitones, -24f, 24f, 0.1f, { pitchInput = false }) { vm.setAiPitch(pitch.copy(semitones = it, speechPitch = null)) }
                SchedChips(listOf(LivePitch.MALE_TO_FEMALE to tr("男声→女声"), LivePitch() to tr("同性别"),
                    LivePitch.FEMALE_TO_MALE to tr("女声→男声")), pitch, { selected -> vm.setAiPitch(selected.copy(pitchCurve = pitch.pitchCurve)) })
                Text(tr("音高曲线 · 按原声基频微调"), fontWeight = FontWeight.SemiBold)
                CurveEditor(
                    values = pitch.pitchCurve,
                    minValue = -6f,
                    maxValue = 6f,
                    step = 0.5f,
                    labels = LivePitch.CURVE_HZ.map { it.toInt().toString() },
                    unit = " st",
                    description = tr("音高曲线。横轴为原声基频 Hz，纵轴为音高微调半音。拖动节点调整。"),
                ) { values -> vm.setAiPitch(pitch.copy(pitchCurve = values)) }
                SchedChips(
                    listOf(
                        PitchCurvePreset.FLAT.offsets to tr("平直"),
                        PitchCurvePreset.SOFT.offsets to tr("柔和"),
                        PitchCurvePreset.EXPRESSIVE.offsets to tr("起伏增强"),
                    ),
                    pitch.pitchCurve,
                ) { values -> vm.setAiPitch(pitch.copy(pitchCurve = values)) }
                Text(tr("微调叠加在当前音高偏移上，默认平直；可拖动曲线节点或选预设。"), fontSize = 12.sp, color = Summary)
                Column { GainBody(vm, st.aiGain) }
            }
        }
    }
    localVoices(vm, st, openRepo = { open(SubScreen.REPOSITORY) }, openBackend = { onTune(LiveTuning.BACKEND) })
    item(key = "live_tuning_settings") {
        SettingsGroup(tr("模型与推理")) {
            LiveTuning.entries.forEach { group ->
                ArrowPreference(title = group.title(), summary = group.summary(), onClick = { onTune(group) })
            }
        }
    }
    item(key = "slot_home_bottom") { BeaconSlotCard("home_bottom", st.liveOn, Modifier.fillMaxWidth().padding(PagePad).padding(top = 12.dp)) }
}

@Composable
private fun GainBody(vm: MainViewModel, db: Float) {
            var input by remember { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("音量增益"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                // 第 6 轮：−24 ~ +24 dB、0.5 dB；点数值可直接输入
                Text("${fmtSigned(db)} dB", color = Summary, modifier = Modifier.clickable { input = true })
                if (db != 0f) Text(tr("  重置"), fontSize = 13.sp, color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.clickable { vm.setAiGain(0f) })
            }
            Slider(value = db, onValueChange = { vm.setAiGain(snapTo(it, 0.5f)) },
                valueRange = com.taocrypt.micmask.GAIN_MIN..com.taocrypt.micmask.GAIN_MAX)
            Text(tr("对方听着太小声就调高；声音发炸、破音就调低。开着变声也能实时调。高增益时输出由限幅器压住峰值，不会硬削波。点数值可直接输入。"), fontSize = 12.sp, color = Summary)
            if (input) NumberInputDialog(tr("音量增益"), "dB", db, com.taocrypt.micmask.GAIN_MIN, com.taocrypt.micmask.GAIN_MAX, 0.5f, { input = false }) { vm.setAiGain(it) }
}

@Composable
private fun LiveTuningDialog(vm: MainViewModel, st: UiState, group: LiveTuning, onDismiss: () -> Unit) {
    WindowDialog(show = true, title = group.title(), onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (group) {
                    LiveTuning.QUALITY -> SoundQualitySettings(vm, st)
                    LiveTuning.PERFORMANCE -> PerformanceSettings(vm, st)
                    LiveTuning.BACKEND -> BackendSettings(vm, st)
                    LiveTuning.EXPERIMENTAL -> ExperimentalSettings(vm, st)
                }
            }
            TextButton(tr("完成"), onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                colors = ButtonDefaults.textButtonColorsPrimary())
        }
    }
}

@Composable
private fun PerformanceSettings(vm: MainViewModel, st: UiState) {
    Card(Modifier.fillMaxWidth()) { BenchControls(vm, st) }
    SettingsGroup(tr("档位与线程"), modifier = Modifier) {
        // 显示顺序和保存的档位值不同。
        val tiers = listOf(0, 3, 1, 2)
        WindowDropdownPreference(items = listOf(tr("自动"), tr("高级 0.25s"), tr("标准 0.3s"), tr("省电 0.5s")),
            selectedIndex = tiers.indexOf(st.aiTier).coerceAtLeast(0), title = tr("档位"),
            summary = when (st.aiTier) {
                3 -> tr("比标准再快约 0.1 秒：用标准档模型每 0.25 秒推一次，算力多约 20%。只建议高端旗舰；跟不上会自动退回标准 0.3s")
                1 -> tr("手机跟不上会断音，且不会自动降档")
                2 -> tr("延迟多约 0.2 秒，算力省约 40%，发热少")
                else -> tr("按测速选能跑稳的最低延迟档，频繁断音时自动降到省电")
            }, onSelectedIndexChange = { vm.setAiTune(tier = tiers[it]); vm.commitAiTune() })
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            val cores = Runtime.getRuntime().availableProcessors()
            Row(Modifier.padding(top = 14.dp)) { Text(tr("特征线程"), Modifier.weight(1f), fontSize = 14.sp); Text("${st.aiFeatTh}", color = Summary) }
            Slider(value = st.aiFeatTh.toFloat(), onValueChange = { vm.setAiTune(feat = it.roundToInt()) }, valueRange = 1f..8f, steps = 6,
                onValueChangeFinished = { vm.commitAiTune() })
            Row(Modifier.padding(top = 8.dp)) { Text(tr("合成线程"), Modifier.weight(1f), fontSize = 14.sp); Text("${st.aiSynTh}", color = Summary) }
            Slider(value = st.aiSynTh.toFloat(), onValueChange = { vm.setAiTune(syn = it.roundToInt()) }, valueRange = 1f..8f, steps = 6,
                onValueChangeFinished = { vm.commitAiTune() })
            Text(tr("本机系统报告 {0} 个可用核心。保持默认 3 / 4 时会按本机核心自动调小，一般不用改。要手动改的话：特征和合成两段同时在跑，加起来别超过大核数；拿不准就点「性能测试」让它比较。改档位或线程会重新加载模型，变声中会停顿几秒", cores),
                fontSize = 12.sp, color = Summary)
        }
    }
}

@Composable
private fun BenchControls(vm: MainViewModel, st: UiState) {
    val idle = !st.liveBenching && !st.benchTuning && !st.liveOn
    ArrowPreference(title = if (st.liveBenching) tr("测试中…") else if (st.benchTuning) tr("试线程中…") else tr("性能测试"),
        summary = if (st.liveOn) tr("变声中不可修改，先关闭变声") else tr("测试当前音色并自动选择推理配置"),
        enabled = idle, onClick = { vm.runLiveBench() })
    if (com.taocrypt.micmask.CpuPin.mediaTek && vm.aiSchedPr3()) {
        ArrowPreference(title = tr("清除当前测速配置"), enabled = idle, onClick = { vm.calibrateVoice(true) })
    }
}

@Composable
private fun SoundQualitySettings(vm: MainViewModel, st: UiState) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(Modifier.padding(top = 14.dp)) { Text(tr("静音门限"), Modifier.weight(1f), fontSize = 14.sp); Text("${st.aiGate.roundToInt()} dB", color = Summary) }
            Slider(value = st.aiGate, onValueChange = { vm.setAiTune(gate = it.roundToInt().toFloat()) }, valueRange = -75f..com.taocrypt.micmask.LiveRvc.GATE_MAX, steps = 34,
                onValueChangeFinished = { vm.commitAiTune() })
            Text(tr("低于它的声音不送进模型（省电、去底噪）。越高越容易把说话当成静音：字被吞就调低，环境吵、有杂音才调高。默认 -60"), fontSize = 12.sp, color = Summary)

            var idx by remember(vm.aiResetGen.intValue) { mutableStateOf(vm.aiIndex()) }
            val hasIdx = remember(st.liveVoice, st.liveVoices) { vm.voiceHasIndex() }
            if (hasIdx) {
                Row(Modifier.padding(top = 14.dp)) { Text(tr("检索比例（index）"), Modifier.weight(1f), fontSize = 14.sp)
                    Text(if (idx <= 0.01f) tr("关") else "%.2f".format(idx), color = Summary) }
                Slider(value = idx, onValueChange = { idx = (it * 20).roundToInt() / 20f; vm.setAiIndex(idx) }, valueRange = 0f..1f, steps = 19,
                    onValueChangeFinished = { vm.commitAiTune() })
                Text(tr("越高越像原音色、口音和原声漏出越少，但咬字可能变糊；默认 0.3"),
                    fontSize = 12.sp, color = Summary)
                if (idx > 0.01f) {
                    // 无声段保护（RVC protect）：检索开启时清音 / 辅音 / 呼吸帧少用检索特征；0.5 = 关闭
                    var prot by remember(vm.aiResetGen.intValue) { mutableStateOf(vm.aiProtect()) }
                    Row(Modifier.padding(top = 14.dp)) { Text(tr("无声段保护"), Modifier.weight(1f), fontSize = 14.sp)
                        Text(if (prot >= 0.5f) tr("关") else "%.2f".format(prot), color = Summary) }
                    Slider(value = prot, onValueChange = { prot = ((it * 100).roundToInt() / 100f).coerceIn(0f, 0.5f); vm.setAiProtect(prot) }, valueRange = 0f..0.5f, steps = 49,
                        onValueChangeFinished = { vm.commitAiTune() })
                    Text(tr("检索开着时，没有音高的字头、辅音和呼吸声少用检索特征，减少咬字发糊、气声被唱出音调。越小保护越强，0.5 为关闭；检索比例为 0 时不起作用。默认 0.33"),
                        fontSize = 12.sp, color = Summary)
                }
            } else {
                Text(tr("当前音色没有检索索引：导入模型时把 .index 和 .pth 一起选上即可"),
                    Modifier.padding(top = 12.dp), fontSize = 12.sp, color = Summary)
            }
            var dnIn by remember(vm.aiResetGen.intValue) { mutableStateOf(vm.aiDnIn()) }
            SwitchPreference(checked = dnIn, onCheckedChange = { dnIn = it; vm.setAiDnIn(it) }, title = tr("输入降噪"),
                summary = tr("送进模型前先压掉持续的底噪（风扇、电流声），免得被模型「唱」出来。改用无障碍录音后系统降噪不生效时尤其有用。实验功能，默认关"))
            var dnOut by remember(vm.aiResetGen.intValue) { mutableStateOf(vm.aiDnOut()) }
            SwitchPreference(checked = dnOut, onCheckedChange = { dnOut = it; vm.setAiDnOut(it) }, title = tr("输出降噪"),
                summary = tr("对变声后的声音再降一次噪，去掉合成出来的嘶声。可能让声音略发闷。实验功能，默认关"))
        }
    }
    SettingsGroup(tr("输出音色"), modifier = Modifier) { PostFxPreferences(vm) }
    SettingsGroup(tr("模型导入"), modifier = Modifier) {
        Column(Modifier.padding(bottom = 12.dp)) {
            // 导入 .index 时保留多少条检索向量：1 万（默认，与旧版一致）/ 3 万 / 全部（按本机内存自动限制）
            var icap by remember(vm.aiResetGen.intValue) { mutableIntStateOf(vm.indexCap()) }
            val limits = listOf(10000, 30000, Int.MAX_VALUE)
            WindowDropdownPreference(items = listOf(tr("1 万"), tr("3 万"), tr("全部")),
                selectedIndex = limits.indexOf(icap).coerceAtLeast(0), title = tr("检索条数上限（导入时）"),
                onSelectedIndexChange = { icap = limits[it]; vm.setIndexCap(icap) })
            val capMax = remember { vm.indexCapMaxV2() }
            Text(tr("越多越像原音色，占内存越多（v2 约每 1 万条 30 MB）；改后需重新导入 .index 才生效。默认 1 万") +
                (if (icap == Int.MAX_VALUE) tr("；「全部」按本机内存自动限制，本机最多约 {0} 条（v2）", capMax / 1000 * 1000) else ""),
                fontSize = 12.sp, color = Summary, modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable
private fun BackendSettings(vm: MainViewModel, st: UiState) {
    Card(Modifier.fillMaxWidth()) {
        HubertPreference(vm, st)
        var voc by remember(st.liveBench, vm.aiResetGen.intValue) { mutableIntStateOf(vm.aiVocoder()) }
        var hubNpu by remember(st.hubertSource, st.liveBench, vm.aiResetGen.intValue) { mutableStateOf(vm.aiHubNpu()) }
        val neonOk = remember { vm.neonVocoderSupported() }
        val npuArch = remember { vm.npuArch() }
        var npuHave by remember { mutableStateOf(vm.npuInstalled()) }
        // 回到前台时重新查一次：组件目录被清理软件删掉后显示「未下载」，而不是等到加载时报错
        val npuLife = androidx.lifecycle.compose.LocalLifecycleOwner.current
        androidx.compose.runtime.DisposableEffect(npuLife) {
            val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
                if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME && npuArch != null && !vm.npuBusy()) npuHave = vm.npuInstalled()
            }
            npuLife.lifecycle.addObserver(obs)
            onDispose { npuLife.lifecycle.removeObserver(obs) }
        }
        val vocoders = listOf(tr("自动"), "ORT", "NEON") + if (npuArch != null) listOf("NPU") else emptyList()
        WindowDropdownPreference(items = vocoders, selectedIndex = voc.coerceIn(vocoders.indices), title = tr("声码器"),
            summary = when (voc) {
                1 -> tr("ONNX Runtime 整图推理（原来的方式）")
                2 -> if (!neonOk) tr("本机 CPU 不支持 fp16 运算，会改用 ORT") else tr("合成器最后一段改用原生 fp16 计算，音质更接近原模型；首次使用要处理模型几秒")
                3 -> if (npuHave) tr("合成器最后一段交给骁龙 NPU；每个音色首次使用要编译约 10 秒，出错自动改用 CPU") else tr("还没下载 NPU 组件，先用 CPU")
                else -> tr("加载时各方式都测一次，选最快的")
            },
            onSelectedIndexChange = { voc = it; vm.setAiVocoder(it); vm.commitAiTune() })
        F0Algo(vm)
        RmvpePreference(vm, st)
        if (npuArch != null) {
            SwitchPreference(checked = hubNpu, enabled = vm.hubertNpuSupported(), onCheckedChange = { hubNpu = it; vm.setAiHubNpu(it); vm.commitAiTune() }, title = tr("HuBERT 用 NPU"),
                summary = if (!vm.hubertNpuSupported()) tr("自定义 HuBERT 使用 CPU")
                    else if (!npuHave) tr("还没下载 NPU 组件，先用 CPU")
                    else tr("首次使用会编译 HuBERT。输出校验通过且快于 CPU 时，才用骁龙 NPU 提取特征"))
            NpuPack(vm, npuArch, npuHave) { npuHave = it }
        }
    }
}

@Composable
private fun ExperimentalSettings(vm: MainViewModel, st: UiState) {
    SettingsGroup(tr("音色微调"), modifier = Modifier) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            var rms by remember(vm.aiResetGen.intValue) { mutableStateOf(vm.aiRms()) }
            Row(Modifier.padding(top = 14.dp)) { Text(tr("响度跟随"), Modifier.weight(1f), fontSize = 14.sp)
                Text(if (rms <= 0.01f) tr("关") else "%.2f".format(rms), color = Summary) }
            Slider(value = rms, onValueChange = { rms = (it * 20).roundToInt() / 20f; vm.setAiRms(rms) }, valueRange = 0f..1f, steps = 19,
                onValueChangeFinished = { vm.commitAiTune() })
            Text(tr("让变声后的音量起伏跟着原声走，轻声说话也轻；越高越贴原声。默认关"), fontSize = 12.sp, color = Summary)
            var fmt by remember(vm.aiResetGen.intValue) { mutableStateOf(vm.aiFormant()) }
            // 滑块按 0.1 取整
            fun setFmt(v: Float) { fmt = ((v * 10).roundToInt() / 10f).coerceIn(-6f, 6f); vm.setAiFormant(fmt) }
            Row(Modifier.padding(top = 14.dp)) { Text(tr("共振峰"), Modifier.weight(1f), fontSize = 14.sp)
                Text(if (kotlin.math.abs(fmt) < 0.05f) tr("关") else "%+.1f".format(fmt), color = Summary) }
            Slider(value = fmt, onValueChange = { setFmt(it) }, valueRange = -6f..6f,
                onValueChangeFinished = { vm.commitAiTune() })
            Text(tr("音高不变，只改声音的厚薄：往右更细更亮，往左更厚更沉。实验功能，默认 0"), fontSize = 12.sp, color = Summary)
            var formantAlgo by remember(vm.aiResetGen.intValue) { mutableIntStateOf(vm.aiFormantAlgo()) }
            Text(tr("共振峰算法"), Modifier.padding(top = 10.dp), fontSize = 14.sp)
            SchedChips(listOf(LiveRvc.FORMANT_PSOLA to "PSOLA", LiveRvc.FORMANT_ENV to tr("包络（实验）")), formantAlgo) {
                formantAlgo = it
                vm.setAiFormantAlgo(it)
            }
            Text(
                if (formantAlgo == LiveRvc.FORMANT_ENV) tr("实验：保留音高，也处理清辅音。开启偏移会增加 CPU 开销和约 30 ms 延迟")
                else tr("默认算法：只处理有声部分，开销低，无额外延迟"),
                modifier = Modifier.padding(top = 6.dp), fontSize = 12.sp, color = Summary,
            )
            var pl by remember(vm.aiResetGen.intValue) { mutableStateOf(vm.aiPhaseLock()) }
            SwitchPreference(checked = pl, onCheckedChange = { pl = it; vm.setAiPhaseLock(it) }, title = tr("相位锁定"),
                summary = tr("让每段合成的声音首尾相位接上，减轻块与块之间的轻微「嗒嗒」声。实验功能，切换会重新加载模型"))
        }
    }
    SettingsGroup(tr("调度诊断"), modifier = Modifier) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            SchedDiag(vm, st)
            if (vm.neonVocoderSupported() && com.taocrypt.micmask.rvcCanUseNeon(vm.aiVocoder())) {
                var fused by remember(vm.aiResetGen.intValue) { mutableStateOf(vm.aiFusedNeon()) }
                SwitchPreference(checked = fused, onCheckedChange = {
                        fused = it
                        vm.setAiFusedNeon(it)
                        vm.commitAiTune()
                    },
                    title = tr("NEON 合并计算（实验）"),
                    summary = tr("实验功能，默认关，一般不需要打开。把合成声音的几步计算合成一步，可能少卡一点、延迟低一点。"))
            }
        }
    }
}

@Composable
private fun HubertPreference(vm: MainViewModel, st: UiState) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importHubert(uri)
    }
    val enabled = vm.canChangeFeatureModels(st)
    val choices = buildList {
        add(HubertSource.BUILTIN to tr("内置 HuBERT（FP32）"))
        if (vm.hasHubert(HubertSource.CUSTOM)) add(HubertSource.CUSTOM to tr("自定义 HuBERT"))
        if (vm.hasHubert(HubertSource.LEGACY)) add(HubertSource.LEGACY to tr("兼容版 HuBERT（INT8）"))
    }
    WindowDropdownPreference(
        items = choices.map { it.second },
        selectedIndex = choices.indexOfFirst { it.first == st.hubertSource }.coerceAtLeast(0),
        title = tr("HuBERT 模型"),
        summary = when {
            !enabled -> tr("空闲时可切换 HuBERT")
            !vm.hasHubert(st.hubertSource) -> tr("HuBERT 模型不可用，请重新导入或检查存储空间")
            st.hubertSource != HubertSource.LEGACY && vm.hasHubert(HubertSource.LEGACY) -> tr("实时变声如果断音，可试试兼容版 INT8")
            else -> tr("实时、录播和文件变声共用此模型")
        },
        enabled = enabled,
        onSelectedIndexChange = { vm.selectHubert(choices[it].first) },
    )
    ArrowPreference(
        title = tr("导入自定义 HuBERT"),
        summary = tr("选择单个 ONNX 文件，验证通过后启用"),
        enabled = enabled,
        onClick = { picker.launch(arrayOf("*/*")) },
    )
}

@Composable
private fun RmvpePreference(vm: MainViewModel, st: UiState) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importRmvpe(uri)
    }
    val enabled = vm.canChangeFeatureModels(st)
    val choices = buildList {
        add(tr("内置 RMVPE（INT8）"))
        if (vm.hasCustomRmvpe()) add(tr("自定义 RMVPE"))
    }
    WindowDropdownPreference(
        items = choices,
        selectedIndex = if (st.rmvpeCustom && choices.size > 1) 1 else 0,
        title = tr("RMVPE 模型"),
        summary = when {
            !enabled -> tr("空闲时可切换 RMVPE")
            !vm.hasRmvpe() -> tr("RMVPE 模型不可用，请重新导入或检查存储空间")
            else -> tr("实时、录播和文件变声共用此模型")
        },
        enabled = enabled,
        onSelectedIndexChange = { vm.selectRmvpe(it == 1) },
    )
    ArrowPreference(
        title = tr("导入自定义 RMVPE"),
        summary = tr("选择单个 ONNX 文件，验证通过后启用"),
        enabled = enabled,
        onClick = { picker.launch(arrayOf("*/*")) },
    )
}

/**
 * alpha.31 调度诊断（实验功能里）：调度方式、输入积压处理、绑大核、ADPF、NPU 过载退 NEON。
 * 默认值跟着「实际生效的调度方式」走：自动 = 天玑走 PR #3 调度，其余机型（骁龙等）走 27 版调度
 */
@Composable
private fun SchedDiag(vm: MainViewModel, st: UiState) {
    var gen by remember { mutableIntStateOf(0) }
    val g = gen + vm.aiResetGen.intValue
    val mode = remember(g) { vm.aiSchedMode() }
    val pr3 = remember(g) { vm.aiSchedPr3() }
    val backlog = remember(g) { vm.aiBacklog() }
    val mtk = com.taocrypt.micmask.CpuPin.mediaTek
    Text(tr("排查卡顿、延迟、咬字变差用。本机默认：{0}。改调度方式会重新加载模型", if (mtk) tr("天玑，走 PR #3 调度（积压 3 块、静音优先）") else tr("非天玑，走 27 版调度（积压不处理）")),
        fontSize = 12.sp, color = Summary)
    Text(tr("调度方式"), Modifier.padding(top = 10.dp), fontSize = 14.sp)
    SchedChips(listOf(0 to tr("自动"), 1 to tr("27 版调度"), 2 to tr("PR #3 调度")), mode) { vm.setAiSchedMode(it); gen++ }
    Text(tr("当前生效：{0}。27 版调度 = 和 2.1.1-alpha.27 一样：绑大核、处理跟不上时丢块补静音、不用测速配置；PR #3 调度 = 天玑优化：交给系统调度、用联合测速配置、积压与起播缓冲处理",
        if (pr3) tr("PR #3 调度") else tr("27 版调度")), fontSize = 12.sp, color = Summary, modifier = Modifier.padding(top = 6.dp))
    Text(tr("输入积压处理"), Modifier.padding(top = 10.dp), fontSize = 14.sp)
    SchedChips(listOf(0 to tr("关"), 1 to tr("1.5 块"), 2 to tr("3 块")), backlog) { vm.setAiBacklog(it); gen++ }
    Text(tr("处理跟不上、录音越积越多时怎么办。积压超过 1.5 块就先压缩句间停顿（只删静音），超过上限才丢最旧的说话段。关 = 不处理（27 版行为），延迟可能越来越大。本路径默认：{0}",
        if (com.taocrypt.micmask.RvcSched.defaultBacklog(pr3) == com.taocrypt.micmask.RvcBacklog.OFF) tr("关") else tr("3 块")),
        fontSize = 12.sp, color = Summary, modifier = Modifier.padding(top = 6.dp))
    var pin by remember(g) { mutableStateOf(vm.aiPin()) }
    SwitchPreference(checked = pin, onCheckedChange = { pin = it; vm.setAiPin(it); gen++ }, title = tr("推理绑大核（允许测速比较核心分配）"),
        summary = tr("27 版调度：开着就把推理固定在大核上（和 2.1.1-alpha.27 一样），关掉交给系统安排。PR #3 调度平时交给系统安排；测速时开着才允许比较几种核心分配。默认开；改后原有测速结果不再适用"))
    var adpf by remember(g) { mutableStateOf(vm.aiAdpfTight()) }
    SwitchPreference(checked = adpf, onCheckedChange = { adpf = it; vm.setAiAdpfTight(it); gen++ }, title = tr("性能提示收紧目标（ADPF）"),
        summary = tr("开：告诉系统每块推理要在块长的 60% 内做完，系统更少主动降频，但更热；关：目标为整块（27 版行为）。本路径默认：{0}。即时生效", if (com.taocrypt.micmask.RvcSched.defaultAdpfTight(pr3)) tr("开") else tr("关")))
    if (vm.npuArch() != null) {
        var grey by remember(g) { mutableStateOf(vm.aiNpuGrey()) }
        SwitchPreference(checked = grey, onCheckedChange = { grey = it; vm.setAiNpuGrey(it); gen++ }, title = tr("NPU 校验不够时退 NEON"),
            summary = tr("NPU 声码器校验差一点（15–20 dB）没通过时，先试 NEON fp16（跟得上才用），否则用 ORT。关 = 27 版行为（直接按测速选）。只对骁龙 NPU 有用。本路径默认：{0}。下次加载模型生效", if (com.taocrypt.micmask.RvcSched.defaultNpuGrey(pr3)) tr("开") else tr("关")))
    }
    // alpha.31：只有走 PR #3 调度时测速配置才会被用到（27 版调度不读它），所以 27 版路径下不显示
    if (!mtk && pr3) {
        Text(tr("实验：CPU／NEON 联合测速（默认不需要）"), Modifier.padding(top = 12.dp), fontSize = 14.sp)
        Text(tr("用一段内置人声把线程数、核心分配和声码器的几种组合都试一遍，挑最不卡的一组。只在你点按钮时运行，结果只对当前音色和当前设置有效；需要先停止变声。用了反而更卡，就点「清除当前测速配置」回到原来的自动方式"),
            fontSize = 12.sp, color = Summary)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(tr("CPU／NEON 实验测速"), onClick = { vm.calibrateVoice(false) }, enabled = !st.liveBenching && !st.benchTuning && !st.liveOn,
                modifier = Modifier.weight(1f))
            TextButton(tr("清除当前测速配置"), onClick = { vm.calibrateVoice(true) }, enabled = !st.liveBenching && !st.benchTuning && !st.liveOn,
                modifier = Modifier.weight(1f))
        }
    }
}

/** 一组互斥的快捷选项。 */
@Composable
private fun <T> SchedChips(items: List<Pair<T, String>>, sel: T, onPick: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (i, t) ->
            val on = sel == i
            Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                .background(if (on) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.secondaryContainer)
                .selectable(selected = on, role = Role.RadioButton, onClick = { onPick(i) })
                .defaultMinSize(minHeight = 48.dp).padding(4.dp), contentAlignment = Alignment.Center) {
                Text(t, fontSize = 12.sp, textAlign = TextAlign.Center,
                    color = if (on) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSecondaryContainer)
            }
        }
    }
}

/** 音高算法（2.1.1-alpha.27）：RMVPE（默认）/ FCPE（更快、模型小，需额外下载约 15 MB，音色可能略有不同） */
@Composable
private fun F0Algo(vm: MainViewModel) {
    val prog by vm.fcpeProgress.collectAsStateWithLifecycle()
    val miss by vm.fcpeMiss.collectAsStateWithLifecycle()
    var fcpe by remember(vm.aiResetGen.intValue) { mutableStateOf(vm.aiF0Fcpe()) }
    var have by remember { mutableStateOf(vm.fcpeReady()) }
    var busy by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(BasicComponentDefaults.InsideMargin)) {
        Text(tr("音高算法"), fontSize = 14.sp)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(false to "RMVPE", true to "FCPE").forEach { (v, t) ->
                val on = fcpe == v
                Box(Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (on) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.secondaryContainer)
                    .clickable {
                        // 模型只从已添加的模型仓库下载：一个仓库都没有就直接提示去添加（仍用 RMVPE）
                        if (v && !vm.fcpeReady()) { if (vm.hasRepo()) ask = true else vm.fcpeMiss.value = true; return@clickable }
                        fcpe = v; vm.setAiF0(v)
                    }, contentAlignment = Alignment.Center) {
                    Text(t, fontSize = 13.sp, maxLines = 1,
                        color = if (on) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSecondaryContainer)
                }
            }
        }
        Text(when {
            busy -> prog ?: tr("准备下载…")
            prog != null -> prog!!
            fcpe -> tr("FCPE：提取音高更快（约为 RMVPE 的 1/4）、模型小，冷启动更快；和 RMVPE 有少量音高差别，个别音色可能听起来略不同，不满意就切回 RMVPE。变声中切换即时生效")
            else -> tr("RMVPE：默认，最稳，与大多数 RVC 音色训练时用的一致")
        }, fontSize = 12.sp, color = Summary, modifier = Modifier.padding(top = 6.dp))
        if (have && !busy) Text(tr("删除 FCPE 模型"), Modifier.padding(top = 4.dp).clip(RoundedCornerShape(6.dp)).clickable {
            vm.fcpeDelete(); have = false; fcpe = false
        }.padding(vertical = 4.dp), fontSize = 13.sp, color = MiuixTheme.colorScheme.primary)
    }
    if (ask) {
        top.yukonga.miuix.kmp.window.WindowDialog(show = true, title = tr("下载 FCPE 音高模型"), onDismissRequest = { ask = false }) {
            Text(tr("FCPE 需要从已添加的模型仓库额外下载约 15 MB 的模型（MIT 许可，来自 CNChTu/FCPE，由 MicMask 转成 ONNX 并量化），下载后校验完整性，只存在本机。"), fontSize = 14.sp)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                top.yukonga.miuix.kmp.basic.TextButton(tr("取消"), onClick = { ask = false }, modifier = Modifier.weight(1f))
                top.yukonga.miuix.kmp.basic.TextButton(tr("下载"), onClick = {
                    ask = false; busy = true
                    vm.fcpeDownload { ok -> busy = false; have = ok; if (ok) { fcpe = true; vm.setAiF0(true) } }
                }, modifier = Modifier.weight(1f), colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary())
            }
        }
    }
    // 仓库里拿不到 FCPE：口径同「还缺基础模型」，仍用 RMVPE
    miss?.let { noRepo ->
        top.yukonga.miuix.kmp.window.WindowDialog(show = true, title = tr("还缺 FCPE 模型"), onDismissRequest = { vm.dismissFcpeMiss() }) {
            Text(if (noRepo) tr("FCPE 音高模型要从模型仓库下载，这台手机上还没有添加（或已全部关闭）模型仓库。\n\n请先到「实时 → 模型仓库 → 仓库管理」添加官方模型仓库，再回来选 FCPE。现在仍用 RMVPE。")
                 else tr("已添加的模型仓库里没有 FCPE 音高模型。\n\n请先到「实时 → 模型仓库 → 仓库管理」添加官方模型仓库（官方仓库提供 FCPE），再回来选 FCPE。现在仍用 RMVPE。"), fontSize = 14.sp)
            top.yukonga.miuix.kmp.basic.TextButton(tr("知道了"), onClick = { vm.dismissFcpeMiss() }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary())
        }
    }
}

/** 骁龙 NPU 组件：同意高通许可后从官方 Maven 仓库下载，本项目不托管 */
@Composable
private fun NpuPack(vm: MainViewModel, arch: String, have: Boolean, setHave: (Boolean) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prog by vm.npuProgress.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf(false) }
    val mb = remember(arch) { QnnPack.downloadBytes(arch) shr 20 }
    Row(Modifier.fillMaxWidth().padding(BasicComponentDefaults.InsideMargin), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(tr("NPU 组件"), fontSize = 14.sp)
            Text(when {
                busy -> prog ?: tr("准备下载…")
                have -> tr("已安装（高通 QNN {0}，{1}）", QnnPack.VERSION, arch)
                prog != null -> prog!!
                else -> tr("约 {0} MB，从官方 Maven 仓库下载{1}", mb, if (QnnPack.verified(arch)) "" else tr("；本机芯片未经实测"))
            }, fontSize = 12.sp, color = Summary)
        }
        val label = when { busy -> tr("取消"); have -> tr("删除"); else -> tr("下载") }
        Text(label, Modifier.clip(RoundedCornerShape(8.dp)).clickable {
            when {
                busy -> vm.npuCancel()
                have -> { vm.npuDelete(); setHave(false) }
                else -> ask = true
            }
        }.padding(horizontal = 10.dp, vertical = 6.dp), fontSize = 14.sp, color = MiuixTheme.colorScheme.primary)
    }
    if (ask) {
        top.yukonga.miuix.kmp.window.WindowDialog(show = true, title = tr("下载 NPU 组件"), onDismissRequest = { ask = false }) {
            Text(tr("NPU 加速需要高通 QNN 运行库（{0} MB）。它由高通按自己的许可发布，不属于 MicMask 的开源部分；App 会直接从 Maven Central 或其国内镜像下载官方包，逐个校验后只存在本机。", mb),
                fontSize = 14.sp)
            Text(tr("继续即表示你同意高通的许可条款（禁止逆向等）。"), fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
            Text(tr("查看许可"), Modifier.padding(top = 8.dp).clip(RoundedCornerShape(6.dp)).clickable { openUrl(ctx, QnnPack.LICENSE_URL) }.padding(vertical = 4.dp),
                fontSize = 14.sp, color = MiuixTheme.colorScheme.primary)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                top.yukonga.miuix.kmp.basic.TextButton(tr("取消"), onClick = { ask = false }, modifier = Modifier.weight(1f))
                top.yukonga.miuix.kmp.basic.TextButton(tr("同意并下载"), onClick = {
                    ask = false; busy = true
                    vm.npuDownload { ok -> busy = false; setHave(ok) }
                }, modifier = Modifier.weight(1f), colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary())
            }
        }
    }
}

// ------------------------------------------------------------------ AI 变声

private fun LazyListScope.localVoices(vm: MainViewModel, st: UiState, openRepo: () -> Unit, openBackend: () -> Unit) {
    item(key = "local_voices_title") { SmallTitle(tr("本地音色")) }
    if (st.liveVoices.isEmpty()) item(key = "voice_empty") {
        Card(Modifier.fillMaxWidth().padding(PagePad)) {
            Text(tr("还没有音色"), Modifier.padding(16.dp), color = Summary)
        }
    }
    if (st.liveVoices.isNotEmpty()) item(key = "base-miss") {
        val miss = remember(st.liveVoices, st.dlId, st.importing, st.modelItems) { vm.baseMissing() }
        if (miss) Card(Modifier.fillMaxWidth().padding(PagePad).padding(bottom = 8.dp)) {
            ArrowPreference(title = tr("还缺基础模型"), summary = tr("检查 HuBERT 和 RMVPE"), onClick = openBackend)
        }
    }
    if (st.liveVoices.isNotEmpty()) item(key = "voices") {
        // 音色过多时折叠：超过 8 个只显示前 6 个（选中的音色总会显示）+「展开全部」，阈值说明见 VoiceFold
        var expanded by rememberSaveable { mutableStateOf(false) }
        val all = st.liveVoices
        val shown = com.taocrypt.micmask.VoiceFold.visible(all, st.liveVoice, expanded)
        ReorderList(shown, key = { it }, onMove = { a, b ->
            val (f, t) = com.taocrypt.micmask.VoiceFold.fullMove(all, shown, a, b)
            vm.moveVoice(f, t)
        }) { v, handle, _ -> VoiceItem(vm, st, v, handle) }
        if (com.taocrypt.micmask.VoiceFold.folds(all.size)) {
            Text(if (expanded) tr("收起") else tr("展开全部（共 {0} 个，已隐藏 {1} 个）", all.size, all.size - shown.size),
                fontSize = 14.sp, color = MiuixTheme.colorScheme.primary, fontWeight = FontWeight.Medium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(PagePad).padding(bottom = 8.dp).clip(RoundedCornerShape(12.dp))
                    .clickable { expanded = !expanded }.padding(vertical = 10.dp))
        }
    }
    item(key = "voice_sources") { VoiceSources(vm, st, openRepo) }
}

@Composable
private fun RepositoryPage(vm: MainViewModel, st: UiState, openSources: () -> Unit) {
    LaunchedEffect(Unit) {
        val current = vm.state.value
        if (current.repoModels.isEmpty() && current.repos.any { it.on }) vm.refreshRepo()
    }
    LazyColumn(Modifier.fillMaxSize().navigationBarsPadding().overScrollVertical(), contentPadding = PaddingValues(bottom = 16.dp)) {
        repositoryPage(vm, st, openSources)
    }
}

private fun LazyListScope.repositoryPage(vm: MainViewModel, st: UiState, openSources: () -> Unit) {
    item(key = "repository_controls") {
        Card(Modifier.fillMaxWidth().padding(PagePad).padding(bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArrowPreference(title = tr("仓库管理"), modifier = Modifier.weight(1f),
                    summary = if (st.repos.isEmpty()) tr("添加一个你信任的模型仓库") else tr("{0}/{1} 个启用", st.repos.count { it.on }, st.repos.size),
                    onClick = openSources)
                if (st.repos.any { it.on }) IconButton(onClick = { vm.refreshRepo(com.taocrypt.micmask.repo.RepoRefreshGate.Kind.MANUAL) },
                    enabled = !st.repoLoading, modifier = Modifier.padding(end = 8.dp), minHeight = 48.dp, minWidth = 48.dp) {
                    Icon(MiuixIcons.Refresh, tr("刷新"))
                }
            }
        }
    }
    if (st.repoMsg.isNotEmpty() || st.repoLoading) item {
        Text(if (st.repoLoading) tr("正在获取…") else st.repoMsg, Modifier.padding(horizontal = 28.dp, vertical = 4.dp), fontSize = 13.sp, color = Summary)
    }
    if (st.repoModels.isNotEmpty()) item { RepoTabs(vm, st) }
    if (st.repoModels.any { it.preview.isNotEmpty() }) item(key = "repo_preview_bar") { RepoPreviewBar(vm, st) }
    val shown = repoFiltered(st).filter { it.gender == st.repoTab }
    if (st.repoModels.isNotEmpty() && shown.isEmpty()) item {
        Text(if (st.repoQuery.isNotBlank()) tr("没有找到「{0}」", st.repoQuery.trim()) else tr("这个分类下还没有模型"), Modifier.padding(horizontal = 28.dp, vertical = 8.dp), fontSize = 13.sp, color = Summary)
    }
    // 推荐位 repo_list（alpha92）：用户未关闭的全部显示。priority 降序、同优先级按 weight 随机（BeaconHub.slots）；
    // 第 3 个音色后插第 1 条、之后每隔 5 个音色插一条；插入点用完后剩下的依次追加到最后一个音色之后；
    // 音色不足 3 个（含 0 个）时全部放在已有音色之后。仓库加载中/出错（含未配置）不显示。
    val repoSlots = if (st.liveOn || st.repoLoading || !st.repoOk) emptyList() else com.taocrypt.micmask.BeaconHub.slots("repo_list")
    var from = 0
    var at = 3
    var n = 0
    while (n < repoSlots.size && at <= shown.size) {
        val sl = repoSlots[n]
        items(shown.subList(from, at), key = { "r_${it.id}" }) { m -> RepoItem(vm, st, m) }
        item(key = "slot_repo_list_${sl.id}_$n") {
            BeaconSlotRepoItem(sl, "repo_list", st.liveOn, Modifier.fillMaxWidth().padding(PagePad).padding(bottom = 8.dp))
        }
        from = at
        at += 5
        n++
    }
    items(shown.subList(from, shown.size), key = { "r_${it.id}" }) { m -> RepoItem(vm, st, m) }
    while (n < repoSlots.size) {
        val sl = repoSlots[n]
        item(key = "slot_repo_list_${sl.id}_$n") {
            BeaconSlotRepoItem(sl, "repo_list", st.liveOn, Modifier.fillMaxWidth().padding(PagePad).padding(bottom = 8.dp))
        }
        n++
    }
}

/** 搜索词 + 仓库筛选后的仓库模型（分类之前） */
private fun repoFiltered(st: UiState): List<com.taocrypt.micmask.repo.ModelRepo.RModel> {
    val q = st.repoQuery.trim()
    return st.repoModels.filter { m ->
        (st.repoFilter.isEmpty() || m.repo == st.repoFilter) &&
            (q.isEmpty() || m.name.contains(q, true) || m.id.contains(q, true) || m.author.contains(q, true) || m.desc.contains(q, true))
    }
}

/** 模型仓库：搜索框、按仓库筛选（多于一个仓库时）、女声 / 男声 / 其他分类（各带数量） */
@Composable
private fun RepoTabs(vm: MainViewModel, st: UiState) {
    TextField(value = st.repoQuery, onValueChange = { vm.setRepoQuery(it) }, label = tr("搜索模型"), singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp))
    val srcs = st.repoModels.map { it.repo }.distinct()
    if (srcs.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (u in listOf("") + srcs) {
            val sel = st.repoFilter == u
            val label = if (u.isEmpty()) tr("全部仓库") else st.repos.firstOrNull { it.url == u }?.label ?: u.substringAfter("://")
            Text(label, Modifier.clip(RoundedCornerShape(12.dp))
                .background(if (sel) MiuixTheme.colorScheme.primary.copy(alpha = 0.15f) else MiuixTheme.colorScheme.surfaceContainer)
                .clickable { vm.setRepoFilter(u) }.padding(horizontal = 12.dp, vertical = 6.dp),
                fontSize = 13.sp, maxLines = 1, color = if (sel) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceContainer)
        }
    }
    val base = repoFiltered(st)
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((k, label) in listOf("male" to tr("男声"), "female" to tr("女声"), "anime" to tr("动漫"), "other" to tr("其他"))) {
            val sel = st.repoTab == k
            val n = base.count { it.gender == k }
            Text("$label $n", Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                .background(if (sel) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.surfaceContainer)
                .clickable { vm.setRepoTab(k) }.padding(vertical = 8.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontSize = 14.sp,
                fontWeight = if (sel) FontWeight.Medium else FontWeight.Normal,
                color = if (sel) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurfaceContainer)
        }
    }
}

/** 模型仓库试听：选「男声原素材 / 女声原素材」（记住上次选择）、播原声对比、说明（仓库里有试听才显示） */
@Composable
private fun RepoPreviewBar(vm: MainViewModel, st: UiState) {
    val VP = com.taocrypt.micmask.repo.VoicePreview
    val src = vm.prevSrc.value
    val ps = st.repoPreviewSource
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("试听素材"), fontSize = 13.sp, color = Summary)
            for ((k, label) in listOf(VP.MALE to tr("男声原素材"), VP.FEMALE to tr("女声原素材"))) {
                val sel = src == k
                Text(label, Modifier.clip(RoundedCornerShape(12.dp))
                    .background(if (sel) MiuixTheme.colorScheme.primary.copy(alpha = 0.15f) else MiuixTheme.colorScheme.surfaceContainer)
                    .clickable { vm.setVpSrc(k) }.padding(horizontal = 12.dp, vertical = 6.dp),
                    fontSize = 13.sp, maxLines = 1, color = if (sel) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceContainer)
            }
            Spacer(Modifier.weight(1f))
            // 原声对比：播当前所选素材转换前的录音
            if (ps?.clips?.containsKey(src) == true) {
                val tok = VP.token(null, src)
                val on = vm.prevPlaying.value == tok; val loading = vm.prevLoading.value == tok
                Text(when { loading -> tr("下载中…"); on -> tr("■ 停止"); else -> tr("▶ 原声") }, Modifier.clip(RoundedCornerShape(12.dp))
                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.15f))
                    .clickable { vm.toggleVoicePreview(null, src) }.padding(horizontal = 12.dp, vertical = 6.dp),
                    fontSize = 13.sp, maxLines = 1, color = MiuixTheme.colorScheme.primary)
            }
        }
        if (ps != null && vm.prevPlaying.value == VP.token(null, src)) LinearProgressIndicator(progress = vm.prevProgress.floatValue, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        Text(tr("按默认参数离线生成，与实时效果略有差别；数字为音调（半音）。仅在本机播放。"),
            Modifier.padding(top = 4.dp), fontSize = 11.sp, color = Summary)
    }
}

@Composable
private fun VoiceSources(vm: MainViewModel, st: UiState, openRepo: () -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.importModelFiles(uris)
    }
    Card(Modifier.fillMaxWidth().padding(PagePad).padding(bottom = 12.dp)) {
        ArrowPreference(title = tr("导入模型"), summary = tr("从手机选择音色模型文件"), enabled = !st.importing,
            onClick = { picker.launch(arrayOf("*/*")) })
        ArrowPreference(title = tr("模型仓库"), onClick = openRepo)
    }
}

@Composable
private fun VoiceItem(vm: MainViewModel, st: UiState, v: String, handle: Modifier = Modifier) {
    var actions by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    val sel = v == st.liveVoice
    val primary = MiuixTheme.colorScheme.primary
    Card(Modifier.fillMaxWidth().padding(PagePad).padding(bottom = 8.dp), onClick = { vm.setLiveVoice(v) },
        insideMargin = PaddingValues(0.dp)) {
        Row(Modifier.padding(start = 2.dp, end = 4.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            val label = vm.voiceLabel(v)
            val pinned = v in st.voicePins
            // 拖动把手：长按震动后上下拖排序
            Text("⋮⋮", handle.padding(horizontal = 8.dp, vertical = 10.dp), fontSize = 16.sp, color = Summary)
            Box(Modifier.size(42.dp).clip(CircleShape).background(if (sel) primary else primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Text(label.take(1), fontWeight = FontWeight.Bold, color = if (sel) MiuixTheme.colorScheme.onPrimary else primary)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(label, fontWeight = FontWeight.SemiBold, color = if (sel) primary else MiuixTheme.colorScheme.onSurface)
                val compat = remember(v, st.liveVoices) { vm.isCompatVoice(v) }
                val loading = v == st.voicePending
                if (loading) {
                    Text(tr("正在切换 · {0}", st.voiceStage.ifEmpty { tr("准备中…") }), fontSize = 12.sp, color = primary)
                    Spacer(Modifier.height(6.dp))
                    top.yukonga.miuix.kmp.basic.LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(end = 8.dp))
                } else
                Text("${if (compat) tr("兼容模式 · ") else ""}${if (pinned) tr("已置顶 · ") else ""}${if (sel) tr("使用中 · ") else ""}%.1f MB".format(vm.voiceSizeMb(v)), fontSize = 12.sp, color = Summary)
            }
            IconButton(onClick = { actions = true }, minHeight = 48.dp, minWidth = 48.dp) {
                Icon(Icons.Outlined.MoreVert, tr("音色操作"))
            }
        }
    }
    if (actions) WindowDialog(show = true, title = vm.voiceLabel(v), onDismissRequest = { actions = false }) {
        ArrowPreference(title = if (v in st.voicePins) tr("取消置顶") else tr("置顶"), onClick = { vm.togglePinVoice(v); actions = false })
        ArrowPreference(title = tr("编辑音色名称"), onClick = { actions = false; renaming = true })
        ArrowPreference(title = tr("分享"), onClick = { actions = false; exporting = true })
        ArrowPreference(title = tr("删除音色"), onClick = { actions = false; deleting = true })
    }
    if (exporting) VoiceExportDialog(vm, v) { exporting = false }
    if (renaming) {
        var text by remember(v) { mutableStateOf(vm.voiceLabel(v)) }
        WindowDialog(show = true, title = tr("编辑音色名称"), onDismissRequest = { renaming = false }) {
            Column {
                TextField(value = text, onValueChange = { text = it }, label = tr("显示名称"), singleLine = true)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(tr("取消"), onClick = { renaming = false }, modifier = Modifier.weight(1f))
                    TextButton(tr("保存"), onClick = { vm.renameVoice(v, text); renaming = false }, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.textButtonColorsPrimary())
                }
            }
        }
    }
    if (deleting) {
        WindowDialog(show = true, title = tr("删除音色"), summary = tr("删除「{0}」的全部模型文件？", vm.voiceLabel(v)), onDismissRequest = { deleting = false }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(tr("取消"), onClick = { deleting = false }, modifier = Modifier.weight(1f))
                TextButton(tr("删除"), onClick = { vm.deleteVoice(v); deleting = false }, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary())
            }
        }
    }
}

/**
 * 导出音色（phone15）：存成「导入模型」能直接导入的 zip（SAF 保存或系统分享）。
 * 导出前提示版权；可选带上基础模型（HuBERT / RMVPE）。QNN 库与本机缓存不打包（见 MainViewModel.voiceExportFiles）。
 */
@Composable
private fun VoiceExportDialog(vm: MainViewModel, v: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var withBase by remember { mutableStateOf(false) }
    val mb = remember(withBase) { vm.voiceExportBytes(v, withBase) / 1048576f }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        // 先关弹窗再 launch 会让这个 launcher 随弹窗一起注销，选完位置收不到结果：SAF 已建好空文件，导出却从没开始（0 B zip）
        if (uri != null) vm.exportVoiceTo(v, uri, withBase)
        onDismiss()
    }
    WindowDialog(show = true, title = tr("导出音色"),
        summary = tr("请勿传播未经授权的角色/真人音色。导出的 zip 可在另一台手机「导入模型」直接导入（含显示名与检索索引），本机测速与 NPU 缓存不会打包。"),
        onDismissRequest = onDismiss) {
        Column {
            Text(tr("「{0}」约 {1} MB", vm.voiceLabel(v), "%.1f".format(mb)), fontSize = 14.sp)
            SwitchPreference(checked = withBase, onCheckedChange = { withBase = it }, title = tr("同时打包基础模型"),
                summary = tr("HuBERT / RMVPE，约 210 MB；对方还没有基础模型时才需要"))
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(tr("保存到文件"), onClick = { saver.launch(vm.voiceExportName(v)) }, modifier = Modifier.weight(1f))
                TextButton(tr("分享"), onClick = {
                    onDismiss()
                    vm.exportVoiceForShare(v, withBase) { f ->
                        if (f != null) runCatching {
                            val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
                            val send = Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, uri)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            send.clipData = android.content.ClipData.newRawUri(f.name, uri)
                            ctx.startActivity(Intent.createChooser(send, tr("分享音色")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
                        }.onFailure { com.taocrypt.micmask.L.w("导出音色：唤起分享失败 ${it.message}") }
                    }
                }, modifier = Modifier.weight(1f), colors = ButtonDefaults.textButtonColorsPrimary())
            }
        }
    }
}

// ------------------------------------------------------------------ 设置

/** 悬浮窗外观：悬浮球大小/透明度、控制窗大小/透明度（悬浮窗监听配置变化即时重建） */
@Composable
private fun FloatLookSettings() {
    val ctx = LocalContext.current
    val sp = remember { com.taocrypt.micmask.Prefs.main(ctx) }
    var ball by remember { mutableStateOf(sp.getInt("lf_ball_dp", 45).toFloat()) }
    var ballA by remember { mutableStateOf(sp.getFloat("lf_ball_alpha", 0.9f)) }
    var scale by remember { mutableStateOf(sp.getFloat("lf_panel_scale", 0.85f)) }
    var panelA by remember { mutableStateOf(sp.getFloat("lf_panel_alpha", 1f)) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        @Composable fun row(t: String, v: String, value: Float, range: ClosedFloatingPointRange<Float>, on: (Float) -> Unit, done: () -> Unit) {
            Row(Modifier.padding(top = 6.dp)) { Text(t, Modifier.weight(1f), fontSize = 14.sp); Text(v, fontSize = 13.sp, color = Summary) }
            Slider(value = value, onValueChange = on, valueRange = range, onValueChangeFinished = done)
        }
        row(tr("悬浮球大小"), "${ball.roundToInt()} dp", ball, 32f..80f, { ball = it.roundToInt().toFloat() }) { sp.edit().putInt("lf_ball_dp", ball.roundToInt()).apply() }
        row(tr("悬浮球不透明度"), "${(ballA * 100).roundToInt()}%", ballA, 0.2f..1f, { ballA = (it * 20).roundToInt() / 20f }) { sp.edit().putFloat("lf_ball_alpha", ballA).apply() }
        row(tr("控制窗内容缩放"), "${(scale * 100).roundToInt()}%", scale, 0.7f..1.5f, { scale = (it * 20).roundToInt() / 20f }) { sp.edit().putFloat("lf_panel_scale", scale).apply() }
        row(tr("控制窗不透明度"), "${(panelA * 100).roundToInt()}%", panelA, 0.3f..1f, { panelA = (it * 20).roundToInt() / 20f }) { sp.edit().putFloat("lf_panel_alpha", panelA).apply() }
        var ah by remember { mutableStateOf(sp.getBoolean("lf_autohide", true)) }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(tr("收起后自动贴边半隐藏"), fontSize = 14.sp); Text(tr("3 秒不操作，悬浮球缩进屏幕边缘一半"), fontSize = 12.sp, color = Summary) }
            Switch(checked = ah, onCheckedChange = { ah = it; sp.edit().putBoolean("lf_autohide", it).apply() })
        }
        Text(tr("点模式按钮启动，再点一次停止；拖动悬浮球可贴边。控制窗右下角「⤡」长按后拖动，可自由调宽和高；双击「⤡」恢复默认大小。"), fontSize = 12.sp, color = Summary, modifier = Modifier.padding(vertical = 6.dp))
        Text(tr("恢复默认"), Modifier.clip(RoundedCornerShape(8.dp)).clickable {
            // 一次性写入，悬浮窗只重建一次；窗口宽高也一并恢复
            sp.edit().remove("lf_ball_dp").remove("lf_ball_alpha").remove("lf_panel_scale").remove("lf_panel_alpha")
                .remove("lf_autohide").remove("lf_panel_w").remove("lf_panel_h").apply()
            ball = 45f; ballA = 0.9f; scale = 0.85f; panelA = 1f; ah = true
        }.padding(vertical = 4.dp), fontSize = 14.sp, color = MiuixTheme.colorScheme.primary)
    }
}

/**
 * 设置页「声纹」：下拉选 关 / 声纹门限（CAM++）/ 声纹聚焦（Alkove），二者互斥，默认关；只作用于 AI 实时变声。
 * 门限：录入声纹（约 10 秒）、阈值、删除；聚焦：Timbre 学习声纹（约 8 秒）、删除，未注册时按就近人声运行。
 */
@Composable
private fun VoiceprintCard(vm: MainViewModel, st: UiState, mode: Int, setMode: (Int) -> Unit) {
    val prog by vm.vpProgress.collectAsStateWithLifecycle()
    var gen by remember { mutableIntStateOf(0) }
    val data = remember(gen) { vm.vpData() }
    val model = remember(gen, prog) { vm.vpModelReady() }
    val fTime = remember(gen) { vm.focusPrintTime() }
    val fModel = remember(gen, prog) { vm.focusModelsReady() }
    var thr by remember { mutableFloatStateOf(vm.vpThr()) }
    var permFor by remember { mutableIntStateOf(1) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) vm.toast(tr("需要麦克风权限才能录音"))
        else if (permFor == 2) vm.focusEnroll { gen++ } else vm.vpEnroll { gen++ }
    }
    val busy = prog != null
    val fmt = { t: Long -> java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(t)) }
    WindowDropdownPreference(items = listOf(tr("关"), tr("声纹门限"), tr("声纹聚焦（Alkove）")), selectedIndex = mode, title = tr("声纹模式"),
        summary = when (mode) {
            1 -> when {
                data == null -> tr("未录入声纹，录入后生效。像你本人的声音正常变声，旁人说话变声后压低 20 dB（AI 实时变声）")
                !model -> tr("打开时会下载声纹模型（约 27 MB）")
                else -> tr("像你本人的声音正常变声，旁人说话变声后压低 20 dB（AI 实时变声）。叠加在静音门限之后")
            }
            2 -> when {
                !fModel -> tr("选择时会下载声纹聚焦模型（约 4.5 MB）")
                fTime == null -> tr("未注册声纹：按就近人声运行，保留离麦克风最近、最响的人声。注册后只保留你的声音（AI 实时变声）")
                else -> tr("只保留你的声音，压低旁人说话和背景声后再变声（AI 实时变声）")
            }
            else -> tr("默认关闭。声纹门限：不像你的声音压低 20 dB；声纹聚焦：从混杂的声音里只留下你的声音再变声")
        },
        enabled = !busy,
        onSelectedIndexChange = { m -> if (m != mode) vm.setVpMode(m) { r -> setMode(r); gen++ } })
    if (busy && mode == 0) Text(prog ?: "", Modifier.padding(horizontal = 16.dp, vertical = 4.dp), fontSize = 12.sp, color = Summary)
    if (mode == 1) {
        // 2.1.1-alpha.6：变声中也能录入，走实时链路（与打分同一录音源 / 设备 / 系统处理，分数更准）；未变声时仍在 App 内用机身麦录
        ArrowPreference(title = if (data == null) tr("录入声纹") else tr("重新录入声纹"),
            summary = prog ?: when {
                data == null && st.liveOn -> tr("变声中录入（推荐）：用平常的音量连续说约 {0} 秒，直接取实时链路的声音", com.taocrypt.micmask.Voiceprint.ENROLL_S)
                data == null -> tr("在安静环境用平常的音量连续说约 {0} 秒。建议开着变声录入，分数更准", com.taocrypt.micmask.Voiceprint.ENROLL_S)
                data.source == com.taocrypt.micmask.Voiceprint.SRC_LIVE -> tr("已录入（变声中） · {0}", fmt(data.time))
                else -> tr("已录入（未变声时） · {0}。开着变声重新录入，分数更准", fmt(data.time))
            },
            onClick = {
                if (busy) vm.vpCancelEnroll()
                else if (!vm.hasMicPermission()) { permFor = 1; perm.launch(android.Manifest.permission.RECORD_AUDIO) }
                else vm.vpEnroll { gen++ }
            })
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row { Text(tr("放行阈值"), Modifier.weight(1f), fontSize = 14.sp)
                Text(tr("放行 {0} / 压低 {1}", "%.2f".format(thr), "%.2f".format(com.taocrypt.micmask.VpDecision.thresholds(thr).second)), color = Summary) }
            Slider(value = thr, onValueChange = { thr = (it * 20).roundToInt() / 20f; vm.setVpThr(thr) }, valueRange = 0.1f..0.7f, steps = 11,
                onValueChangeFinished = { vm.commitAiTune() })
            Text(tr("相似度（近两次平均）高于放行阈值判为本人；低于压低阈值（放行 − 0.07）判为旁人，变声后的声音压低 20 dB；两者之间保持上一判定，本人说完再放行 0.7 秒。本人的字被压低就调低，旁人声音漏进来就调高。默认 {0}", "%.2f".format(com.taocrypt.micmask.SpeakerGate.DEFAULT_THR)), fontSize = 12.sp, color = Summary)
            // after-211：按录入后本人说话时实测的相似度给建议阈值，一键采用；不自动改
            if (data != null) VpSuggestRow(vm, st, gen, thr) { thr = it }
        }
        if (data != null && !busy) ArrowPreference(title = tr("删除声纹"), summary = tr("删除录入的声纹并关闭声纹门限"),
            onClick = { vm.vpDelete(); setMode(0); gen++ })
    }
    if (mode == 2) {
        ArrowPreference(title = if (fTime == null) tr("注册声纹（Alkove）") else tr("重新注册声纹（Alkove）"),
            summary = prog ?: if (fTime == null) tr("可选。在安静环境用平常的音量连续说约 {0} 秒，学够自动结束", com.taocrypt.micmask.AlkoveStore.ENROLL_S)
                else tr("已注册 · {0}", fmt(fTime)),
            enabled = !st.liveOn,
            onClick = {
                if (busy) vm.vpCancelEnroll()
                else if (!vm.hasMicPermission()) { permFor = 2; perm.launch(android.Manifest.permission.RECORD_AUDIO) }
                else vm.focusEnroll { gen++ }
            })
        if (st.liveOn) Text(tr("变声中不能录入，先关闭变声"), Modifier.padding(horizontal = 16.dp), fontSize = 12.sp, color = Summary)
        if (fTime != null && !busy) ArrowPreference(title = tr("删除声纹（Alkove）"), summary = tr("删除后按就近人声运行"),
            onClick = { vm.focusDelete(); gen++ })
    }
}

/** 声纹门限建议阈值（after-211）：变声中每 5 秒向注入进程取一次录入后本人语音的相似度，攒够后显示建议值和「采用」 */
@Composable
private fun VpSuggestRow(vm: MainViewModel, st: UiState, gen: Int, thr: Float, apply: (Float) -> Unit) {
    var sug by remember(gen) { mutableStateOf(vm.vpSuggestion(refresh = false)) }
    LaunchedEffect(gen, st.liveOn) {
        while (st.liveOn) {
            sug = withContext(Dispatchers.IO) { vm.vpSuggestion(refresh = true) }
            kotlinx.coroutines.delay(5000)
        }
    }
    val s = sug
    Column(Modifier.padding(top = 8.dp)) {
        if (s == null) {
            if (st.liveOn) Text(tr("建议阈值：开着声纹门限正常说话，攒够 {0} 次你本人语音的相似度后在这里给出", com.taocrypt.micmask.VpSuggest.MIN_SAMPLES), fontSize = 12.sp, color = Summary)
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("建议放行阈值 {0}", "%.2f".format(s.thr)), Modifier.weight(1f), fontSize = 14.sp)
            if (kotlin.math.abs(s.thr - thr) >= 0.001f)
                top.yukonga.miuix.kmp.basic.TextButton(tr("采用"), onClick = { apply(s.thr); vm.vpApplySuggestion(s.thr) })
            else Text(tr("已采用"), color = Summary)
        }
        Text(tr("根据录入后你本人说话时实测的 {0} 次相似度（低分位 {1}、中位 {2}）减去余量 {3} 得出，范围 {4}–{5}；只在你点「采用」时修改。录入后这段时间旁人说话多的话，建议值会偏低",
            s.n, "%.2f".format(s.low), "%.2f".format(s.median), "%.2f".format(com.taocrypt.micmask.VpSuggest.MARGIN),
            "%.2f".format(com.taocrypt.micmask.VpSuggest.LO), "%.2f".format(com.taocrypt.micmask.VpSuggest.HI)), fontSize = 12.sp, color = Summary)
        if (s.clamp < 0) Text(tr("你本人的相似度偏低，建议值已到下限：建议在平时使用的环境里开着变声重新录入声纹"), fontSize = 12.sp, color = Summary)
    }
}

private fun LazyListScope.settingsPage(vm: MainViewModel, st: UiState, open: (SubScreen) -> Unit) {
    item(key = "live_settings") {
        SettingsGroup(tr("实时变声")) {
            PermModePreferences(vm, st, open)
            ArrowPreference(title = SubScreen.AUDIO.title(), summary = tr("生效范围、麦克风与通话处理"), onClick = { open(SubScreen.AUDIO) })
            ArrowPreference(title = SubScreen.SOUND_EFFECTS.title(), summary = tr("噪声门、压缩器与均衡器"),
                onClick = { open(SubScreen.SOUND_EFFECTS) })
            ArrowPreference(title = SubScreen.VOICEPRINT.title(), summary = when (vm.vpMode()) {
                1 -> tr("声纹门限")
                2 -> tr("声纹聚焦")
                else -> tr("已关")
            }, onClick = { open(SubScreen.VOICEPRINT) })
            ArrowPreference(title = SubScreen.OVERLAY.title(), summary = if (st.liveFloat) tr("已开启") else tr("已关"),
                onClick = { open(SubScreen.OVERLAY) })
        }
    }
    item(key = "app_settings") {
        SettingsGroup(tr("应用")) {
            ArrowPreference(title = SubScreen.THEME.title(), summary = tr("主题、配色与语言"), onClick = { open(SubScreen.THEME) })
            BackupRestorePreference(vm, st)
        }
    }
    item(key = "help_settings") {
        SettingsGroup(tr("帮助与维护")) {
            ArrowPreference(title = SubScreen.MANUAL.title(), summary = tr("安装、模式、AI 变声与常见问题"), onClick = { open(SubScreen.MANUAL) })
            ArrowPreference(title = SubScreen.TROUBLESHOOT.title(), summary = tr("日志、音频还原与重置"), onClick = { open(SubScreen.TROUBLESHOOT) })
            ArrowPreference(title = SubScreen.ABOUT.title(), summary = tr("v{0} · 更新、反馈、赞赏", com.taocrypt.micmask.BuildConfig.VERSION_NAME), onClick = { open(SubScreen.ABOUT) })
        }
    }
}

@Composable
private fun SettingsPanel(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(top = 8.dp, bottom = 24.dp),
        content = content)
}

@Composable
private fun SettingsGroup(title: String, modifier: Modifier = Modifier.padding(PagePad), content: @Composable () -> Unit) {
    Column {
        SmallTitle(title)
        Card(modifier.fillMaxWidth()) { content() }
    }
}

@Composable
private fun AudioSettings(vm: MainViewModel, st: UiState, open: (SubScreen) -> Unit) = SettingsPanel {
    SettingsGroup(tr("目标应用")) {
        val n = vm.whitelist().size
        var auto by remember { mutableStateOf(vm.scopeAuto()) }
        WindowDropdownPreference(items = listOf(tr("自动识别"), tr("手动选择")), selectedIndex = if (auto) 0 else 1, title = tr("生效范围"),
            summary = if (st.liveOn) tr("变声中不可修改，先关闭变声") else if (auto) tr("任何应用开始录音都会变声，不用选应用") else tr("只对下面选中的目标应用变声"),
            enabled = !st.liveOn, onSelectedIndexChange = { auto = it == 0; vm.setScopeAuto(auto) })
        if (!auto) ArrowPreference(title = tr("目标应用"), summary = if (st.liveOn) tr("变声中不可修改，先关闭变声") else if (n == 0) tr("未选择，只做本机试听") else tr("已选 {0} 个应用", n),
            enabled = !st.liveOn, onClick = { open(SubScreen.TARGETS) })
    }
    SettingsGroup(tr("麦克风")) {
        var mic by remember(vm.aiResetGen.intValue) { mutableIntStateOf(vm.aiMic()) }
        val micCtx = LocalContext.current
        // phone15：「蓝牙耳机」需要 BLUETOOTH_CONNECT（API 31+）：选择时申请，拒绝就不切换
        // 2.1.4-alpha.2 B1：第一次选「蓝牙耳机」弹一次说明（蓝牙麦 = 通话模式，视频 / 音乐变单声道）
        var btHint by remember { mutableStateOf(false) }
        val btPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (ok) { mic = 3; vm.setAiMic(3); if (!vm.btMicHintSeen()) btHint = true }
            else android.widget.Toast.makeText(micCtx, tr("没有蓝牙权限，无法使用蓝牙耳机麦克风"), android.widget.Toast.LENGTH_LONG).show()
        }
        WindowDropdownPreference(items = listOf(tr("自动"), tr("机身麦"), tr("耳机麦"), tr("蓝牙耳机")), selectedIndex = mic, title = tr("输入通道"),
            summary = when (mic) {
                1 -> tr("始终使用机身麦克风"); 2 -> tr("使用耳机麦克风，未连接时用机身")
                3 -> tr("使用蓝牙耳机麦克风（通话音质，约 16 kHz），断开时自动回退") + vm.btInputNames().let { if (it.isEmpty()) tr("（当前未连接）") else "（$it）" } +
                    tr("。期间耳机处于通话模式，播放的视频 / 音乐会变成单声道、音质下降，建议用机身麦")
                else -> tr("连接耳机时自动使用耳机麦克风")
            },
            onSelectedIndexChange = {
                if (it == 3 && !vm.btConnectGranted()) btPerm.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
                else { mic = it; vm.setAiMic(it); if (it == 3 && !vm.btMicHintSeen()) btHint = true }
            })
        if (mic == 3) {
            var lazy by remember { mutableStateOf(vm.btLazy()) }
            SwitchPreference(checked = lazy, onCheckedChange = { lazy = it; vm.setBtLazy(it) }, title = tr("按需占用"),
                summary = if (lazy) tr("已开：目标应用停止录音 3 秒后释放蓝牙通话链路，视频 / 音乐恢复立体声；开麦时先用机身麦顶上，约 0.5–1.5 秒后切到蓝牙麦")
                else tr("已关：变声期间一直占用蓝牙通话链路（开头不会混入机身麦，但视频 / 音乐一直是单声道）"))
        }
        if (btHint) WindowDialog(show = true, title = tr("蓝牙耳机麦克风"), onDismissRequest = { btHint = false; vm.setBtMicHintSeen() }) {
            Text(tr("用蓝牙耳机的麦克风时，系统会让耳机进入通话模式：期间播放的视频、音乐会变成单声道，音质也明显下降（只有约 16 kHz）。这是蓝牙通话协议的限制，不是 MicMask 的问题。"), fontSize = 14.sp)
            Text(tr("建议：输入通道用机身麦，耳机只用来听。一定要用蓝牙麦时，可打开下面的「按需占用」，只在目标应用录音时占用通话链路。"), fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary, modifier = Modifier.padding(top = 8.dp))
            TextButton(tr("改用机身麦"), onClick = { btHint = false; vm.setBtMicHintSeen(); mic = 1; vm.setAiMic(1) },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            TextButton(tr("知道了"), onClick = { btHint = false; vm.setBtMicHintSeen() }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                colors = ButtonDefaults.textButtonColorsPrimary())
        }
    }
    SettingsGroup(tr("通话处理")) {
        SwitchPreference(checked = st.liveAec, onCheckedChange = { if (it != st.liveAec) vm.toggleLiveAecAnywhere() }, title = tr("降噪模式"),
            summary = (if (st.liveAec) tr("已开：回声消除 + 降噪") else tr("已关：原始麦克风，音质优先")) + if (st.liveOn) tr("（切换会重启变声）") else "")
        var aecOn by remember { mutableStateOf(vm.aecMode() != 0) }
        SwitchPreference(checked = aecOn, onCheckedChange = { aecOn = it; vm.setAecMode(if (it) 1 else 0) }, title = tr("回声消除"),
            summary = if (aecOn) tr("实验功能，已开：消除耳返/录制预览外放进麦克风的回声；通话录音源的系统回声消除确实生效时、或耳返关闭时自动旁路。消不掉 QQ 等应用外放出来的对方声音，外放请戴耳机") else tr("实验功能，默认关闭。外放耳返时可打开试试"))
        var cr by remember { mutableStateOf(vm.callRecycle()) }
        SwitchPreference(checked = cr, onCheckedChange = { cr = it; vm.setCallRecycle(it) }, title = tr("通话接管"),
            summary = tr("通话开始后对方无声时，自动重新接管"))
        var rc by remember { mutableStateOf(vm.recCompat()) }
        SwitchPreference(checked = rc, onCheckedChange = { rc = it; vm.setRecCompat(it) }, title = tr("兼容录音"),
            summary = tr("录音失败时自动启用，打开则始终使用"))
    }
}

@Composable
private fun OverlaySettings(vm: MainViewModel, st: UiState) = SettingsPanel {
    Card(Modifier.fillMaxWidth().padding(PagePad)) {
        SwitchPreference(checked = st.liveFloat, onCheckedChange = { vm.setLiveFloat(it) }, title = tr("启用悬浮窗"),
            summary = tr("单击展开 · 双击打开 App · 长按关闭"))
    }
    if (st.liveFloat) SettingsGroup(tr("悬浮窗外观")) { FloatLookSettings() }
}

@Composable
private fun TroubleshootPage(vm: MainViewModel, open: (SubScreen) -> Unit) = SettingsPanel {
    SettingsGroup(tr("音频与服务")) {
        ArrowPreference(title = tr("音频还原"), summary = tr("应用没声音时点这里还原"), onClick = { vm.repairAudio() })
        ArrowPreference(title = tr("停止注入"), summary = tr("变声停不下来时点这里"), onClick = { vm.forceStopInjectors() })
        var askReset by remember { mutableStateOf(false) }
        ArrowPreference(title = tr("重置换源"), summary = tr("某个应用一直没声音时点这里重试"), onClick = { askReset = true })
        if (askReset) WindowDialog(show = true, title = tr("重置换源"), onDismissRequest = { askReset = false }) {
            Text(tr("清掉本机记住的换源结果（哪些应用换录音方式无效、通话录音方式会被抢占），下次变声重新判定。确定重置？"), fontSize = 14.sp)
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(tr("取消"), onClick = { askReset = false }, modifier = Modifier.weight(1f))
                TextButton(tr("重置"), onClick = { askReset = false; vm.clearSwitchRecords() }, modifier = Modifier.weight(1f), colors = ButtonDefaults.textButtonColorsPrimary())
            }
        }
    }
    SettingsGroup(tr("应用维护")) {
        ArrowPreference(title = SubScreen.LOGS.title(), summary = tr("查看、筛选、导出日志"), onClick = { open(SubScreen.LOGS) })
        var bw by remember { mutableStateOf(vm.batteryWhitelisted()) }
        ArrowPreference(title = tr("电池白名单"), summary = if (bw) tr("已加入。只影响 App 进程（界面、悬浮窗），不影响 shell 注入进程里的变声推理") else tr("未加入，点此一键加入。只影响 App 进程（界面、悬浮窗），对 shell 注入进程里的变声推理无效，切后台卡顿通常不是它造成的"),
            onClick = { vm.addBatteryWhitelist { bw = it } })
        var resetTune by remember { mutableStateOf(false) }
        ArrowPreference(title = tr("恢复默认变声参数"), summary = tr("重置实时变声的推理、检索与降噪设置"),
            onClick = { resetTune = true })
        if (resetTune) WindowDialog(show = true, title = tr("恢复默认变声参数"), onDismissRequest = { resetTune = false }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(tr("取消"), onClick = { resetTune = false }, modifier = Modifier.weight(1f))
                TextButton(tr("重置"), onClick = { resetTune = false; vm.resetAiTune() }, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary())
            }
        }
    }
}

@Composable
private fun RepoSetting(vm: MainViewModel, st: UiState) {
    // editing：null 不显示；"" 新增；其它为正在编辑的仓库地址
    var editing by remember { mutableStateOf<String?>(null) }
    // 添加 / 改成官方仓库（地址含 Taocrypt/MicMask）后弹一次说明
    var officialNote by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().padding(PagePad)) {
        Column(Modifier.padding(vertical = 8.dp)) {
            if (st.repos.isEmpty()) Text(tr("还没有模型仓库。仓库为社区维护，请只添加你信任、有权使用的仓库。"),
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp), fontSize = 13.sp, color = Summary)
            ReorderList(st.repos, key = { it.url }, onMove = { a, b -> vm.moveRepo(a, b) }) { r, handle, dragging ->
                Row(Modifier.fillMaxWidth()
                    .background(if (dragging) MiuixTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
                    .clickable { editing = r.url }.padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("⋮⋮", handle.padding(horizontal = 10.dp, vertical = 10.dp), fontSize = 16.sp, color = Summary)
                    Column(Modifier.weight(1f)) {
                        Text(r.label, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            color = if (r.on) MiuixTheme.colorScheme.onSurface else Summary)
                        if (r.name.isNotBlank()) Text(r.url.substringAfter("://"), fontSize = 12.sp, color = Summary, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    Switch(checked = r.on, onCheckedChange = { vm.toggleRepo(r.url, it) })
                }
            }
            Text(tr("长按 ⋮⋮ 震动后拖动排序，靠上的仓库优先；点一项可改备注名或删除。"), Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                fontSize = 12.sp, color = Summary)
            TextButton(tr("添加仓库"), onClick = { editing = "" }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                colors = ButtonDefaults.textButtonColorsPrimary())
        }
    }
    editing?.let { old ->
        val cur = st.repos.firstOrNull { it.url == old }
        var url by remember(old) { mutableStateOf(cur?.url.orEmpty()) }
        var name by remember(old) { mutableStateOf(cur?.name.orEmpty()) }
        // after-211：保存前先检查清单；有错误 / 不规范时留在对话框里提示，可改地址或「仍然添加」
        var checking by remember(old) { mutableStateOf(false) }
        var chk by remember(old) { mutableStateOf<com.taocrypt.micmask.repo.ModelRepo.Check?>(null) }
        var chkFor by remember(old) { mutableStateOf("") }
        var fixedFrom by remember(old) { mutableStateOf("") }
        // 剪贴板自动填入的提示（只在新增时读一次剪贴板）
        var clipNote by remember(old) { mutableStateOf("") }
        // 非官方仓库保存前的风险确认：非 null = 正在确认这个地址
        var riskFor by remember(old) { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(old) {
            if (cur != null) return@LaunchedEffect
            when (val f = vm.repoClipFill()) {
                is com.taocrypt.micmask.repo.RepoShare.Fill.Filled -> { url = f.url; if (f.name.isNotEmpty()) name = f.name; clipNote = tr("已从剪贴板填入") }
                is com.taocrypt.micmask.repo.RepoShare.Fill.Exists -> clipNote = tr("剪贴板里的仓库已添加")
                else -> {}
            }
        }
        fun saveAndNote(u: String) {
            vm.saveRepo(cur?.url, u, name)
            if (com.taocrypt.micmask.repo.OfficialRepo.isOfficial(u) && (cur == null || !com.taocrypt.micmask.repo.OfficialRepo.isOfficial(cur.url))) officialNote = true
            editing = null
        }
        // 新增或改了地址、且不是官方仓库：先确认风险再保存
        fun confirmSave(u: String) {
            if (!com.taocrypt.micmask.repo.OfficialRepo.isOfficial(u) && (cur == null || u.trim() != cur.url)) riskFor = u else saveAndNote(u)
        }
        val risk = riskFor
        WindowDialog(show = true, title = if (risk != null) tr("添加非官方仓库") else if (cur == null) tr("添加模型仓库") else tr("编辑模型仓库"),
            summary = if (risk != null) null else tr("仓库为社区维护，请只添加你信任、有权使用的仓库"),
            onDismissRequest = { if (riskFor != null) riskFor = null else editing = null }) {
            if (risk != null) Column {
                Text(tr("该仓库由第三方维护，MicMask 无法审核其内容，可能含未经授权或有版权的音色、错误或有害的文件。请只添加你信任、有权使用的仓库，使用后果自行承担。"),
                    fontSize = 14.sp)
                TextButton(tr("我已了解风险，继续添加"), onClick = { riskFor = null; saveAndNote(risk) }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                TextButton(tr("取消"), onClick = { riskFor = null }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    colors = ButtonDefaults.textButtonColorsPrimary())
            } else Column {
                TextField(value = name, onValueChange = { name = it.take(20) }, label = tr("备注名（可空）"), singleLine = true)
                Spacer(Modifier.height(8.dp))
                TextField(value = url, onValueChange = { url = it; chk = null; fixedFrom = ""; clipNote = "" }, label = tr("仓库地址或 models.json 链接"), singleLine = true)
                if (clipNote.isNotEmpty()) Text(clipNote, fontSize = 12.sp, color = Summary, modifier = Modifier.padding(top = 6.dp))
                if (fixedFrom.isNotEmpty()) Text(tr("已自动修正地址（原来是 {0}）", fixedFrom), fontSize = 12.sp, color = Summary, modifier = Modifier.padding(top = 6.dp))
                if (checking) Text(tr("正在检查仓库…"), fontSize = 12.sp, color = Summary, modifier = Modifier.padding(top = 6.dp))
                chk?.let { c ->
                    val red = Color(0xFFE5484D)
                    if (c.error.isNotEmpty()) Text("✕ " + c.error, fontSize = 12.sp, color = red, modifier = Modifier.padding(top = 6.dp))
                    else {
                        Text("✓ " + c.summary, fontSize = 12.sp, color = Summary, modifier = Modifier.padding(top = 6.dp))
                        c.warnings.forEach { Text("⚠ " + it, fontSize = 12.sp, color = Color(0xFFE8A33D), modifier = Modifier.padding(top = 2.dp)) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (cur != null) TextButton(tr("删除"), onClick = { vm.removeRepo(old); editing = null }, modifier = Modifier.weight(1f))
                    else TextButton(tr("取消"), onClick = { editing = null }, modifier = Modifier.weight(1f))
                    // 已检查过当前地址且有问题 → 按钮变「仍然添加」/「仍然保存」，再点直接存
                    val flagged = chk != null && chkFor == url.trim() && (chk!!.error.isNotEmpty() || chk!!.warnings.isNotEmpty())
                    TextButton(if (flagged) (if (cur == null) tr("仍然添加") else tr("仍然保存")) else tr("保存"), onClick = {
                        if (flagged) { confirmSave(url) }
                        // 只改备注名不重新检查
                        else if (cur != null && url.trim() == cur.url) { vm.saveRepo(cur.url, url, name); editing = null }
                        else { checking = true; chk = null
                            // after-211：协议头写错、多空格、中文标点等先自动修正，并把修正后的地址回填到输入框
                            val u = com.taocrypt.micmask.repo.ModelRepo.normalizeInput(url)
                            if (u != url.trim()) { fixedFrom = url.trim(); url = u }
                            scope.launch { val c = vm.checkRepo(cur?.url, u); checking = false; chk = c; chkFor = u
                                if (c.error.isEmpty() && c.warnings.isEmpty()) { confirmSave(u) } } }
                    }, enabled = url.isNotBlank() && !checking,
                        modifier = Modifier.weight(1f), colors = ButtonDefaults.textButtonColorsPrimary())
                }
                // 分享 / 复制已保存的仓库（用已保存的备注名和地址）
                if (cur != null) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(tr("分享"), onClick = { vm.shareRepo(cur) }, modifier = Modifier.weight(1f))
                    TextButton(tr("复制"), onClick = { vm.copyRepo(cur) }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
    if (officialNote) WindowDialog(show = true, title = tr("关于官方模型仓库"), onDismissRequest = { officialNote = false }) {
        Column {
            listOf(
                tr("官方仓库的音色模型来自社区维护，仅供试用，不保证变声效果；想要更好的效果，可以自己导入音色模型。"),
                tr("本项目不提供任何额外的音色模型，尤其是未经授权或有版权的模型。如果你有已获授权的音色，欢迎到仓库提交 PR 投稿；也可以按仓库规范自建仓库使用。"),
                tr("MicMask 完全开源免费，相关免责声明见仓库 README。"),
            ).forEach { Text(it, fontSize = 13.sp, color = Summary, modifier = Modifier.padding(bottom = 8.dp)) }
            TextButton(tr("知道了"), onClick = { officialNote = false }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.textButtonColorsPrimary())
        }
    }
}

@Composable
private fun ThemePage(ui: UiPrefs) {
    val ctx = LocalContext.current
    SettingsPanel {
        SmallTitle(tr("语言"))
        Card(Modifier.fillMaxWidth().padding(PagePad)) {
            WindowDropdownPreference(items = listOf(tr("跟随系统"), "简体中文", "English"),
                selectedIndex = com.taocrypt.micmask.I18n.lang.coerceIn(0, 2), title = tr("界面语言"),
                summary = tr("日志始终为中文"),
                onSelectedIndexChange = { v ->
                    if (v != com.taocrypt.micmask.I18n.lang) {
                        com.taocrypt.micmask.I18n.set(ctx, v)
                        com.taocrypt.micmask.LiveService.refresh(ctx)
                        (ctx as? android.app.Activity)?.recreate()
                    }
                })
        }
        SmallTitle(tr("主题"))
        Card(Modifier.fillMaxWidth().padding(PagePad)) {
            WindowDropdownPreference(items = listOf(tr("跟随系统"), tr("浅色"), tr("深色")), selectedIndex = ui.mode, title = tr("深浅色"),
                onSelectedIndexChange = { ui.mode = it; ui.save() })
            SwitchPreference(checked = ui.oled, onCheckedChange = { ui.oled = it; ui.save() }, title = tr("纯黑背景"),
                summary = tr("深色模式下背景改为纯黑，OLED 屏更省电"), enabled = ui.mode != 1)
            WindowDropdownPreference(items = listOf(tr("默认配色")) + KeyColors.map { it.first },
                selectedIndex = if (ui.monet) ui.key.coerceIn(KeyColors.indices) + 1 else 0, title = tr("配色"),
                onSelectedIndexChange = { index ->
                    ui.monet = index != 0
                    if (ui.monet) ui.key = index - 1
                    ui.save()
                })
        }
        SmallTitle(tr("底栏"))
        Card(Modifier.fillMaxWidth().padding(PagePad)) {
            SwitchPreference(checked = ui.glass, onCheckedChange = { ui.glass = it; ui.save() }, title = tr("液态玻璃"),
                summary = if (Build.VERSION.SDK_INT >= 33) tr("关闭后改用高斯模糊") else tr("需要 Android 13 及以上"),
                enabled = Build.VERSION.SDK_INT >= 33)
        }
    }
}

@Composable
private fun RepoItem(vm: MainViewModel, st: UiState, m: ModelRepo.RModel) {
    val busy = st.dlId == m.id
    val installed = remember(st.liveVoices, m.id, st.dlId) { vm.repoInstalled(m) }
    // 已装但缺部分合成器（如只有 0.5 s 档）：显示「缺 N 个文件」，按钮改为补全、只下缺的
    val missing = remember(st.liveVoices, m.id, st.dlId) { vm.repoMissing(m) }
    Column {
    Card(Modifier.fillMaxWidth().padding(PagePad).padding(bottom = 8.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(m.name, fontWeight = FontWeight.SemiBold)
                    val meta = listOfNotNull(m.author.takeIf { it.isNotBlank() }?.let { tr("作者 {0}", it) },
                        if (m.totalSize > 0) "%.0f MB".format(m.totalSize / 1048576f) else null,
                        if (installed && missing > 0) tr("缺 {0} 个文件", missing) else if (installed) tr("已安装") else null,
                        // 多仓库时标出来源
                        st.repos.takeIf { r -> r.count { it.on } > 1 }?.firstOrNull { it.url == m.repo }?.label).joinToString(" · ")
                    if (meta.isNotEmpty()) Text(meta, fontSize = 12.sp, color = Summary)
                }
                IconButton(onClick = { vm.downloadRepoModel(m, onlyMissing = missing > 0) }, enabled = st.dlId == null && !st.liveOn) {
                    Icon(if (installed && missing == 0) MiuixIcons.Refresh else MiuixIcons.Download,
                        if (missing > 0) tr("补全") else if (installed) tr("重新下载") else tr("下载"))
                }
            }
            if (m.desc.isNotBlank()) Text(m.desc, fontSize = 13.sp, color = Summary)
            if (m.license.isNotBlank()) Text(tr("授权：{0}", m.license), fontSize = 12.sp, color = Summary)
            RepoPreviewRow(vm, m)
            if (busy) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = st.dlProgress, modifier = Modifier.padding(end = 8.dp))
                Text("%.0f%%  %s".format(st.dlProgress * 100, st.dlName), fontSize = 12.sp,
                    color = Summary)
            }
        }
    }
    // 推荐位 model_download：下载中显示在该音色卡片下方，下载结束（busy=false）自动收起
    if (busy) BeaconSlotCard("model_download", st.liveOn, Modifier.fillMaxWidth().padding(PagePad).padding(bottom = 8.dp))
    }
}


/** 音色卡片里的试听按钮：播所选素材（缺了就用另一段）转换后的版本，显示音调；播放中显示进度、再点停止 */
@Composable
private fun RepoPreviewRow(vm: MainViewModel, m: ModelRepo.RModel) {
    val VP = com.taocrypt.micmask.repo.VoicePreview
    val key = VP.pickKey(vm.prevSrc.value, m.preview.keys) ?: return
    val c = m.preview[key] ?: return
    val tok = VP.token(m.id, key)
    val on = vm.prevPlaying.value == tok
    val loading = vm.prevLoading.value == tok
    val primary = MiuixTheme.colorScheme.primary
    val label = (if (key == VP.MALE) tr("男声原素材 {0}", VP.pitchText(c.pitch)) else tr("女声原素材 {0}", VP.pitchText(c.pitch)))
    Row(Modifier.padding(top = 6.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(when { loading -> tr("下载中…"); on -> tr("■ 停止"); else -> tr("▶ 试听") }, Modifier.clip(RoundedCornerShape(10.dp))
            .background(if (on) primary else primary.copy(alpha = 0.15f))
            .clickable { vm.toggleVoicePreview(m, key) }.padding(horizontal = 10.dp, vertical = 4.dp),
            fontSize = 12.sp, color = if (on) MiuixTheme.colorScheme.onPrimary else primary)
        Text(label + if (c.duration > 0) " · %.0f s".format(c.duration) else "", Modifier.padding(start = 8.dp).weight(1f), fontSize = 12.sp, color = Summary, maxLines = 1)
    }
    if (on) LinearProgressIndicator(progress = vm.prevProgress.floatValue, modifier = Modifier.padding(top = 6.dp, end = 8.dp))
}

// ------------------------------------------------------------------ 白名单选择

private class AppInfo(val pkg: String, val label: String, val icon: ImageBitmap?, val installed: Long, val system: Boolean, val game: Boolean = false)

@Composable
private fun WhitelistPage(vm: MainViewModel, zyg: Boolean = false, restart: List<String> = emptyList()) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs.main(ctx) }
    var all by remember { mutableStateOf<List<AppInfo>?>(null) }
    // zyg=true：进程内供音的白名单（模块 Zygisk 只在这些应用里加载），与 AudioPolicy 的目标应用分开
    var sel by remember { mutableStateOf(if (zyg) vm.zygTargets() else vm.whitelist()) }
    var q by remember { mutableStateOf("") }
    // 排序：0=名称（默认） 1=安装时间（新→旧）；记住上次选择（新键 wlSort2，旧 wlSort 的 0/1 含义相反，弃用）
    var sort by remember { mutableStateOf(prefs.getInt("wlSort2", 0)) }
    var showSys by remember { mutableStateOf(prefs.getBoolean("wlSystem", false)) }
    // 方向：安装时间默认新→旧，名称默认 A→Z；再点一次当前项切换
    var desc by remember { mutableStateOf(prefs.getBoolean("wlDesc2", sort == 1)) }
    LaunchedEffect(Unit) {
        if (zyg) vm.checkZygRestart()
        all = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val launchable = pm.queryIntentActivities(launch, PackageManager.MATCH_ALL).map { it.activityInfo.packageName }.toSet()
            pm.getInstalledPackages(0).mapNotNull { pi ->
                val ai = pi.applicationInfo ?: return@mapNotNull null
                if (pi.packageName == ctx.packageName) return@mapNotNull null
                // round7 N12：uid < 10000 的系统应用（系统电话 com.android.phone / incallui 等）注入接管不了，不列出（已选中的保留以便取消）
                if (ai.uid < android.os.Process.FIRST_APPLICATION_UID && pi.packageName !in sel) return@mapNotNull null
                val sys = (ai.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (ai.flags and android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                // 默认只列有桌面图标的用户应用；勾选「系统应用」后列出全部（含系统、无图标的），已选中的始终保留
                AppInfo(pi.packageName, ai.loadLabel(pm).toString(),
                    runCatching { ai.loadIcon(pm).toBitmap(96, 96).asImageBitmap() }.getOrNull(),
                    pi.firstInstallTime, sys || pi.packageName !in launchable,
                    @Suppress("DEPRECATION") (ai.category == android.content.pm.ApplicationInfo.CATEGORY_GAME || (ai.flags and android.content.pm.ApplicationInfo.FLAG_IS_GAME) != 0))
            }
        }
    }
    val collator = remember { java.text.Collator.getInstance(java.util.Locale.CHINA) }
    Column(Modifier.fillMaxSize()) {
        TextField(value = q, onValueChange = { q = it }, label = tr("搜索应用"), singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            val primary = MiuixTheme.colorScheme.primary
            Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(MiuixTheme.colorScheme.secondaryContainer).padding(3.dp)) {
                listOf(tr("名称"), tr("安装时间")).forEachIndexed { i, t ->
                    val on = sort == i
                    val bg by animateColorAsState(if (on) primary else Color.Transparent, label = "wlsort")
                    Box(Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(10.dp)).background(bg)
                        .clickable {
                            if (on) desc = !desc else { sort = i; desc = i == 1 }
                            prefs.edit().putInt("wlSort2", sort).putBoolean("wlDesc2", desc).apply()
                        },
                        contentAlignment = Alignment.Center) {
                        Text(if (on) t + if (desc) " ↓" else " ↑" else t, fontSize = 13.sp, maxLines = 1, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (on) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }
            Row(Modifier.padding(start = 12.dp).clip(RoundedCornerShape(10.dp))
                .clickable { showSys = !showSys; prefs.edit().putBoolean("wlSystem", showSys).apply() }.padding(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Checkbox(state = ToggleableState(showSys), onClick = { showSys = !showSys; prefs.edit().putBoolean("wlSystem", showSys).apply() })
                Text(tr("系统应用"), fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp))
            }
        }
        val src = all
        if (src == null) Text(tr("正在读取应用列表…"), Modifier.padding(24.dp))
        else {
            val asc: Comparator<AppInfo> = if (sort == 1) compareBy { it.installed }
                else Comparator { x, y -> collator.compare(x.label, y.label) }
            val byOrder = if (desc) asc.reversed() else asc
            // 已选的置顶，其余按所选方式排
            val list = src.filter { (showSys || !it.system || it.pkg in sel) &&
                    (q.isBlank() || it.label.contains(q, true) || it.pkg.contains(q, true)) }
                .sortedWith(compareBy<AppInfo> { it.pkg !in sel }.then(byOrder))
            val fmt = remember { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA) }
            if (zyg) Text(tr("进程内供音只在勾选的应用里加载（默认不选任何应用）。已在运行的应用需重启后生效；游戏的反作弊可能检测到进程内加载的代码。"),
                fontSize = 12.sp, color = Summary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            // round10：勾选 / 保存后检测正在运行、加入白名单前就已启动的目标 → 提示需重启，并提供一键重启（root am force-stop）
            if (zyg && restart.isNotEmpty()) {
                val names = restart.joinToString("、") { p -> src.firstOrNull { it.pkg == p }?.label ?: p }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("需重启这些应用才能生效：{0}", names), fontSize = 12.sp, color = MiuixTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    TextButton(tr("一键重启"), onClick = { vm.restartZygTargets() }, modifier = Modifier.padding(start = 8.dp))
                }
            }
            Text(tr("{0} 个应用", list.size) + if (sel.isNotEmpty()) tr(" · 已选 {0} 个置顶", sel.size) else "", fontSize = 12.sp, color = Summary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            LazyColumn(Modifier.weight(1f)) {
                items(list, key = { it.pkg }) { a ->
                    val on = a.pkg in sel
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (a.icon != null) Image(a.icon, null, Modifier.size(40.dp)) else Spacer(Modifier.size(40.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(a.label + (if (a.system) tr(" · 系统") else "") + (if (zyg && a.game) tr(" · 游戏（反作弊风险）") else ""), fontWeight = FontWeight.Medium)
                            Text("${a.pkg} · ${fmt.format(java.util.Date(a.installed))}", fontSize = 11.sp, color = Summary, maxLines = 1)
                        }
                        Checkbox(state = ToggleableState(on), onClick = {
                            sel = if (!on) sel + a.pkg else sel - a.pkg
                            if (zyg) {
                                vm.setZygTargets(sel)
                                // 游戏：进程内供音会把代码加载进它的进程，反作弊可能检测到
                                if (!on && a.game) android.widget.Toast.makeText(ctx, tr("{0} 是游戏：进程内供音会把代码加载进游戏进程，可能被反作弊检测，请自行斟酌", a.label), android.widget.Toast.LENGTH_LONG).show()
                                else if (!on) vm.toast(tr("已加入；若该应用正在运行，需重启它才生效"))
                            } else vm.setWhitelist(sel)
                        })
                    }
                }
            }
        }
    }
}


@Composable
private fun PermModePreferences(vm: MainViewModel, st: UiState, open: (SubScreen) -> Unit) {
    val modes = listOf(tr("Shizuku 模式"), tr("ROOT 模式"), tr("普通模式")) +
        if (st.privAvail || st.privMode) listOf(tr("系统权限模式")) else emptyList()
    val selected = when {
        st.privMode -> 3
        st.speakerMode -> 2
        st.rootMode -> 1
        else -> 0
    }
    WindowDropdownPreference(items = modes, selectedIndex = selected, title = tr("运行模式"),
        summary = when {
            st.liveOn -> tr("变声中不能切换，先关闭变声。")
            st.privMode -> tr("由系统权限启动实时变声，无需 Shizuku 或 Root 授权")
            st.speakerMode -> tr("普通模式：按住录音，松手后转换并播放 AI 变声结果。扬声器外放时对方可能同时听到原声。")
            st.rootMode -> tr("ROOT 模式：不需要 Shizuku，用 su 拉起注入服务（降为 shell 身份），功能与 Shizuku 模式相同。实验功能，没在 Magisk 上测过。")
            else -> tr("Shizuku 模式：把实时 AI 变声直接送进目标应用的麦克风。")
        }, enabled = !st.liveOn,
        onSelectedIndexChange = { if (it == 3) vm.setPrivMode(true) else vm.setPermMode(it) })
    // 进程内供音（模块 Zygisk 部分）：检测到模块或用户开过才显示
    if (st.zygAvail || st.zygMode) {
        WindowDropdownPreference(items = listOf(tr("关"), tr("开启")), selectedIndex = if (st.zygMode) 1 else 0, title = tr("进程内供音（模块）"),
            summary = when {
                st.liveOn -> tr("变声中不可修改，先关闭变声")
                !st.zygAvail -> tr("不可用：") + com.taocrypt.micmask.inject.MicInjector.zygUnavailableWhy()
                com.taocrypt.micmask.inject.MicInjector.zygModuleMismatch != null -> com.taocrypt.micmask.inject.MicInjector.zygModuleMismatch!!
                st.zygMode && st.zygTargets.isEmpty() -> tr("已开启，但还没选目标应用：未选时仍走 AudioPolicy 注入")
                st.zygMode -> tr("已开启：变声直接送进所选应用的录音读取，不走 AudioPolicy 注入；不可用时自动回退")
                else -> tr("模块已生效，可开启")
            },
            enabled = !st.liveOn, onSelectedIndexChange = { vm.setZygMode(it == 1) })
        if (st.zygMode) ArrowPreference(title = tr("进程内供音目标应用"),
            summary = if (st.liveOn) tr("变声中不可修改，先关闭变声") else if (st.zygTargets.isEmpty()) tr("未选择（默认空）")
                else if (st.zygRestart.isNotEmpty()) tr("已选 {0} 个应用；{1} 个正在运行，需重启才生效（点进去可一键重启）", st.zygTargets.size, st.zygRestart.size)
                else tr("已选 {0} 个应用；已在运行的应用需重启才生效", st.zygTargets.size),
            enabled = !st.liveOn, onClick = { open(SubScreen.MODULE_TARGETS) })
    }
}
