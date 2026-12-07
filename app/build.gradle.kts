import java.util.Properties
import java.io.FileInputStream
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.taocrypt.micmask"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.taocrypt.micmask"
        minSdk = 26
        targetSdk = 34
        versionCode = 194
        versionName = "2.1.4-alpha.2"
        // Beacon 后台（公告 / 推荐位 / 匿名统计 / 反馈）：CI 从 Secrets 注入，源码与本地构建为空 → SDK 关闭
        fun env(k: String) = (System.getenv(k) ?: "").replace("\\", "").replace("\"", "")
        buildConfigField("String", "BEACON_URL", "\"${env("BEACON_URL")}\"")
        buildConfigField("String", "BEACON_APP_ID", "\"${env("BEACON_APP_ID")}\"")
        buildConfigField("String", "BEACON_KEY", "\"${env("BEACON_KEY")}\"")
        ndk {
            // 只出 arm64-v8a（ONNX Runtime 与原生声码器 libmicmask_vocoder.so）
            abiFilters += listOf("arm64-v8a")
        }
        externalNativeBuild {
            cmake {
                // libc++ 静态链进 libmicmask_vocoder.so，不额外带 libc++_shared.so
                arguments += listOf("-DANDROID_STL=c++_static")
            }
        }
    }

    // 原生 NEON fp16 声码器（app/src/main/cpp，内核移植自 nasuiyile/mobile-rvc，MIT）
    ndkVersion = "28.2.13676358"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    // 签名：读 -PsigningProps=xxx.properties（storeFile/storePassword/keyAlias/keyPassword）
    val signingProps = (project.findProperty("signingProps") as String?)?.let { path ->
        Properties().apply { FileInputStream(path).use { load(it) } }
    }
    signingConfigs {
        if (signingProps != null) create("taocrypt") {
            storeFile = file(signingProps.getProperty("storeFile"))
            storePassword = signingProps.getProperty("storePassword")
            keyAlias = signingProps.getProperty("keyAlias")
            keyPassword = signingProps.getProperty("keyPassword")
            storeType = "pkcs12"
        }
    }
    buildTypes {
        if (signingProps != null) {
            getByName("debug") { signingConfig = signingConfigs.getByName("taocrypt") }
            getByName("release") { signingConfig = signingConfigs.getByName("taocrypt") }
        }
    }

    lint {
        // CI 发版不因 lint 中断
        checkReleaseBuilds = false
        abortOnError = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }


    buildFeatures {
        compose = true
        // 调试通路（AUTORUN 自动跑）依赖 BuildConfig.DEBUG
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/DEPENDENCIES"
        }
        jniLibs {
            useLegacyPackaging = true
        }
    }

    androidResources {
        noCompress += listOf("onnx", "bin", "data")
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":beacon"))

    implementation(platform("androidx.compose:compose-bom:2026.03.01"))
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("top.yukonga.miuix.kmp:miuix-ui:0.9.4")
    implementation("top.yukonga.miuix.kmp:miuix-icons:0.9.4")
    implementation("top.yukonga.miuix.kmp:miuix-blur:0.9.4")
    implementation("top.yukonga.miuix.kmp:miuix-preference:0.9.4")
    // 文件变声的录音和播放按钮使用扩展图标。
    implementation("androidx.compose.material:material-icons-extended")

    // Shizuku：以 shell 身份跑「麦克风注入」服务（AudioPolicy MIX_ROLE_INJECTOR）
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")

    // ONNX Runtime Android（带 QNN EP 的版本，只有 arm64-v8a）。
    // 高通 QNN 运行库（com.qualcomm.qti:qnn-runtime）不随 App 分发：其许可不允许单独分发，且与 GPL 合并分发有冲突；
    // 用户需要 NPU 时在 App 内同意许可后从官方 Maven 仓库按需下载（QnnPack.kt）。
    implementation("com.microsoft.onnxruntime:onnxruntime-android-qnn:1.29.0") { exclude(group = "com.qualcomm.qti") }

    // 软件回声消除（WebRTC AEC3，可选功能默认关）：Kotlin/JNI 绑定，钉死非滚动版本。
    // 注意 README 写的 cn.enaium.webrtc:webrtc-aec3-kmp 坐标不存在；AAR 带 4 个 ABI 的 .so，上面 abiFilters 只留 arm64-v8a，
    // 发布的 .so 带调试段（约 12 MB），靠 CI 装了 NDK 时 AGP 的 strip 降到约 1.5 MB。许可见 NOTICE.md
    implementation("cn.enaium.webrtc.aec3:webrtc-aec3-kmp-android:1.0.3")

    // 声纹聚焦（Alkove Focus，可选功能默认关，Apache-2.0）：钉 0.5.0。AAR 带 arm64-v8a / x86_64 两个 .so，abiFilters 只留 arm64-v8a。
    // 模型（.alk）不打包，运行时按 AlkoveStore 里钉的 revision 下载；升级 SDK 时同步更新 AlkoveStore.MODELS。许可见 NOTICE.md
    implementation("ai.alkove:alkove:0.5.0")

    testImplementation("junit:junit:4.13.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

// 使用教程、默认 HuBERT / RMVPE 和可选的其余 RVC 资源。
abstract class PrepareAssets @javax.inject.Inject constructor(
    private val files: org.gradle.api.file.FileSystemOperations,
) : DefaultTask() {
    @get:InputFile abstract val manual: RegularFileProperty
    @get:InputFile abstract val hubert: RegularFileProperty
    @get:InputFile abstract val hubertLicense: RegularFileProperty
    @get:InputFile abstract val rmvpe: RegularFileProperty
    @get:InputFile abstract val rmvpeLicense: RegularFileProperty
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val models: ConfigurableFileCollection
    @get:OutputDirectory abstract val output: DirectoryProperty

    @TaskAction fun prepare() {
        files.sync {
            into(output.get().asFile)
            from(manual)
            from(hubert) { into("hubert") }
            from(hubertLicense) { into("hubert"); rename { "LICENSE.txt" } }
            from(rmvpe) { into("rmvpe") }
            from(rmvpeLicense) { into("rmvpe"); rename { "LICENSE.txt" } }
            from(models) { into("models") }
        }
        writeDigest(output.file("hubert/hubert_fp16.onnx").get().asFile)
        writeDigest(output.file("rmvpe/rmvpe_q8.onnx").get().asFile)
    }

    private fun writeDigest(model: File) {
        val digest = MessageDigest.getInstance("SHA-256")
        model.inputStream().use { input ->
            val buffer = ByteArray(1 shl 20)
            while (true) {
                val size = input.read(buffer)
                if (size < 0) break
                digest.update(buffer, 0, size)
            }
        }
        File(model.path + ".sha256").writeText(digest.digest().joinToString("") { "%02x".format(it) })
    }
}
val prepareAssets = tasks.register<PrepareAssets>("prepareAssets") {
    manual.set(rootProject.layout.projectDirectory.file("docs/manual.md"))
    hubert.set(rootProject.layout.projectDirectory.file("model_assets/hubert_fp16.onnx"))
    hubertLicense.set(rootProject.layout.projectDirectory.file("notices/RVC-MIT.txt"))
    rmvpe.set(rootProject.layout.projectDirectory.file("model_assets/rmvpe_q8.onnx"))
    rmvpeLicense.set(rootProject.layout.projectDirectory.file("notices/Apache-2.0.txt"))
    if (providers.gradleProperty("bundleModels").orNull.toBoolean()) {
        models.from(rootProject.layout.projectDirectory.dir("model_assets/models").asFileTree)
    }
}
androidComponents {
    onVariants { v -> v.sources.assets?.addGeneratedSourceDirectory(prepareAssets, PrepareAssets::output) }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}