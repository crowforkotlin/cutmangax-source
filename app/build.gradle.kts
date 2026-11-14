import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.Properties

plugins {
    alias(app.plugins.android.application)
    alias(app.plugins.android.ksp)
    alias(app.plugins.kotlin.compose.compiler)
    alias(app.plugins.kotlin.serialization)
}

// 本地签名配置缺失时的取值约定：只配置 key.path 而缺少其余三项视为配置错误。
val localProperties: Properties = Properties().apply {

    // 文件在仓库根目录，不是 :app 目录
    val file = rootProject.file("local.properties")

    if (file.isFile) file.inputStream().use { load(it) }
}

// key.path 允许相对仓库根目录
val releaseStoreFile: File? = localProperties.getProperty("key.path")
    ?.takeIf { it.isNotBlank() }
    ?.let { rootProject.file(it) }

val releaseStorePassword: String? = localProperties.getProperty("key.store.password")
val releaseKeyPassword: String? = localProperties.getProperty("key.password")
val releaseKeyAlias: String? = localProperties.getProperty("key.alias")

// 只给了 key.path 却缺密码或别名，说明是写了一半的配置，直接报错而不是产出坏签名
if (releaseStoreFile != null &&
    listOf(releaseStorePassword, releaseKeyPassword, releaseKeyAlias).any { it.isNullOrBlank() }
) {
    error("local.properties 已配置 key.path，但缺少 key.store.password / key.password / key.alias 中的某一项")
}

// release 打包是否具备签名条件
val hasReleaseSigning: Boolean = releaseStoreFile != null

/**
 * 发布证书在打包前已确定，直接计算指纹即可注入运行期校验。
 *
 * 仅未配置发布密钥时返回空串供 debug 使用；配置错误必须报错，避免关闭自检。
 */
fun signingCertificateSha256(): String {
    val store: File = releaseStoreFile ?: return ""
    val password = requireNotNull(releaseStorePassword)
    val alias = requireNotNull(releaseKeyAlias)
    return try {
        // 不写死 "JKS"：这个重载按文件内容自动识别格式，PKCS12 与 JKS 都能读。
        // JKS 是私有格式，keytool 已建议迁移到 PKCS12；写死 JKS 会在换格式时静默读错。
        val keyStore = KeyStore.getInstance(store, password.toCharArray())
        if (!keyStore.isKeyEntry(alias)) {
            throw GradleException("key.alias 必须指向 APK 签名私钥条目")
        }
        val certificate = keyStore.getCertificate(alias) as? X509Certificate
            ?: throw GradleException("key.alias 未对应 X.509 发布签名证书")
        MessageDigest.getInstance("SHA-256")
            .digest(certificate.encoded)
            .joinToString("") { byte -> "%02x".format(byte) }
    } catch (error: Exception) {
        throw GradleException("无法读取发布签名证书，请检查 local.properties 中的签名配置", error)
    }
}

val releaseSigningSha256: String = signingCertificateSha256()

android {

    // 标识应用程序命名空间 （应用商店上的唯一标识符）
    namespace = AppConfigs.namespace

    // 配置构建功能相关的选项
    buildFeatures {

        // 开启 ViewBinding
        viewBinding = true

        // AGP 9 默认不生成 BuildConfig，签名自检需要读取其中的证书指纹。
        buildConfig = true
    }

    // 应用程序的默认配置信息
    defaultConfig {

        // 编译SDK 版本
        compileSdk = AppConfigs.compile_sdk_version

        // 构建工具版本
        buildToolsVersion = AppConfigs.build_tools_version

        // 标识应用程序ID （设备上的唯一标识符）
        applicationId = AppConfigs.application_id

        // 兼容最小版本的SDK
        minSdk = AppConfigs.min_sdk_version

        // 兼容目标版本的SDK
        targetSdk = AppConfigs.target_sdk_version

        // 指定应用程序的内部版本号 （和外部版本号依赖）
        versionCode = AppConfigs.version_code

        // 指定应用程序的外部版本号 （和内部版本号依赖）
        versionName = AppConfigs.version_name

        // 指定运行测试的工具
        testInstrumentationRunner = AppConfigs.test_instrumentation_runner

        // debug 配置了发布密钥时也沿用发布签名，各变体必须使用同一个期望指纹。
        buildConfigField("String", "SIGNING_SHA256", "\"$releaseSigningSha256\"")

        // NDK默认配置
        ndk {

            // NDK VERSION 设置23 和 MINSDK 23保持一致
            ndkVersion = AppConfigs.ndk_version

            // 设置支持的SO库架构 'x86', 'armeabi-v7a', 'x86_64', 'arm64-v8a'
//            abiFilters += listOf("x86", "x86_64", "armeabi-v7a", "arm64-v8a")
        }

        // 产物基名来自 Gradle 的 project.base.archivesName（默认等于工程名 app），
        // 原 archivesBaseName 扩展属性不会影响 APK 命名，AGP 9 下已删除。
    }

    // 打包时提供不同CPU架构的APK
    splits {
        abi {

            // 清除ABI的所有配置
            reset()

            // 启用
            isEnable = true

            // 不集成 到单独一个APK，由于架构有4个，会增加APK体积
            isUniversalApk = true
            include("arm64-v8a")
        }
    }

    // 发布签名：密钥属于本地私有配置，缺失时不能让 assembleDebug 也失败。
    // 有 key.path 才写 storeFile 等四项；debug 回落到 AGP 默认 debug 密钥，
    // release 由下方的 taskGraph 检查在真正打包时报错。
    signingConfigs {
        create("release") {

            if (releaseStoreFile != null) {

                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyPassword = releaseKeyPassword
                keyAlias = releaseKeyAlias

                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }
    val isDebugOptimize = true
    lint {
        if (isDebugOptimize) {
            checkAllWarnings = false
            checkReleaseBuilds = false
            checkTestSources = false
            checkGeneratedSources = false
            checkDependencies = false
            ignoreTestSources = true
            ignoreWarnings = true
            ignoreTestFixturesSources = true
        }
    }
    // 应用程序的构建类型
    buildTypes {

        // 调试版本：不混淆、可调试
        debug {

            // 关闭代码压缩
            isMinifyEnabled = false

            // 关闭资源深度压缩
            isShrinkResources = false

            // 显式开启调试：默认值虽是 true，但写在配置里才不会被别处覆盖而不自知
            isDebuggable = true

            isJniDebuggable = false
            isProfileable = false

            // 有发布密钥时沿用发布签名，便于覆盖安装；未配置时用 AGP 默认 debug 密钥
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
        }

        // 发行版本：混淆 + 关闭调试
        release {

            // 开启代码压缩（含名称混淆）
            isMinifyEnabled = true

            // 开启资源深度压缩
            isShrinkResources = true

            // 关闭调试：debuggable=true 会让任何持有 adb 的人附加调试器、
            // 读取内存里的主密钥与配置明文，等于把前面那套加密自证作废
            isDebuggable = false

            // 添加ProGuard配置，优化发行版性能
            proguardFiles(
                getDefaultProguardFile(AppConfigs.proguard_android_optimize_txt),
                AppConfigs.proguard_rules_pro
            )

            // 未配置发布密钥时保持未签名；只有真正请求 release 打包时才由下方 taskGraph 检查报错
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
        }
    }

    // Android Gradle 构建时的编译选项
    compileOptions {

        // 源代码兼容性 Java 11 （使用Java 11特性）
        sourceCompatibility = JavaVersion.VERSION_11

        // 目标代码兼容性 Java 11 （指定可运行的Java版本兼容性）
        targetCompatibility = JavaVersion.VERSION_11
    }

    // Compose 与 Kotlin 编译器选项：Compose 编译器随 Kotlin 2.4.0 的
    // org.jetbrains.kotlin.plugin.compose 提供，不再需要 composeOptions 的扩展版本；
    // jvmTarget 由 AGP 内置 Kotlin 从 compileOptions.targetCompatibility 推导（11）。
}

// release 打包必须有发布证书指纹，避免产出未签名或未启用自检的 APK / AAB。
// 放在配置阶段之外，assembleDebug 不受影响。
gradle.taskGraph.whenReady {

    val releasePackagingTasks = allTasks.filter { task ->
        task.project.path == project.path &&
            task.name.startsWith("package") &&
            task.name.contains("Release", ignoreCase = true)
    }

    if (releasePackagingTasks.isNotEmpty() && releaseSigningSha256.isBlank()) {
        throw GradleException(
            "打包 release 需要发布密钥：请在 local.properties 配置 key.path、key.store.password、key.password、key.alias"
        )
    }
}

dependencies {

    // Material3 adaptive 的导航套壳（底栏/侧栏切换由库统一处理，内容宽度稳定）
implementation(compose.androidx.material3.adaptive.navigation.suite)

// 引入lib_base库
    implementation(project(":lib_base"))

    // 引入lib_mangax库
    implementation(project(":lib_mangax"))

    // 模块 主页
    implementation(project(":module_main"))

    // 完整性校验的算法一致性测试（不依赖 Android 运行时）
    testImplementation(app.junit.junit)
}
