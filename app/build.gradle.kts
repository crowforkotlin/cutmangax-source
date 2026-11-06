import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.io.BufferedOutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.Security
import java.util.Base64
import java.util.Properties
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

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
 * 计算签名证书的 SHA-256，用于运行期完整性自检。
 *
 * 为什么在配置阶段算：签名由 keystore 决定，打包之前就已确定，所以这里能直接得出结果。
 * 原实现校验 `classes.dex` 的 CRC，那个值只有打包末尾才存在，才需要"打包→回填→再打包"。
 *
 * 拿不到 keystore（未配置或命令失败）时返回空串，客户端据此跳过校验——
 * 宁可让本地调试构建不做自检，也不要把它误判成被篡改。
 */
fun signingCertificateSha256(): String {
    val store: File = releaseStoreFile ?: return ""
    val password: String = releaseStorePassword ?: return ""
    val alias: String = releaseKeyAlias ?: return ""
    return try {
        // 用 JKS 而不是从扩展名推断：文件常叫 *.keystore，那不是 KeyStore 的类型名。
        // PKCS12 也能被 JKS provider 读取（JDK 12+ 自动识别），所以统一走 JKS 最稳。
        val keyStore = KeyStore.getInstance("JKS")
        store.inputStream().use { stream -> keyStore.load(stream, password.toCharArray()) }
        val certificate = keyStore.getCertificate(alias)
        if (certificate == null) {
            ""
        } else {
            MessageDigest.getInstance("SHA-256")
                .digest((certificate as java.security.cert.X509Certificate).encoded)
                .joinToString("") { byte -> "%02x".format(byte) }
        }
    } catch (error: Exception) {
        // 拿不到就返回空串：客户端会跳过自检，本地调试构建不该被误判成被篡改
        ""

    }
}

android {

    // 标识应用程序命名空间 （应用商店上的唯一标识符）
    namespace = AppConfigs.namespace

    // 配置构建功能相关的选项
    buildFeatures {

        // 开启 ViewBinding
        viewBinding = true

        // 开启 BuildConfig 生成：AGP 9 起默认关闭，而 app 的 flavor 使用 buildConfigField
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

        // 调试版本
        debug {

            // 关闭代码压缩
            isMinifyEnabled = false

            // 关闭资源深度压缩
            isShrinkResources = false

            isJniDebuggable = false
            isProfileable = false

            // 有发布密钥时沿用发布签名，便于覆盖安装；未配置时用 AGP 默认 debug 密钥
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
        }

        // 发行版本
        release {

            // 开启代码压缩
            isMinifyEnabled = true

            // 开启资源深度压缩
            isShrinkResources = true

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

    // （产品口味） 是一个抽象的概念，表示应用程序的不同版本
    productFlavors {

        // 维度 抽象的概念，表示应用程序的不同版本
        flavorDimensions.add(AppConfigs.flavor_dimension)

        // 正式线上版本
        create(AppConfigs.flavor_online) {

            // 指定维度
            dimension = AppConfigs.flavor_dimension

            // 版本名后缀
            versionNameSuffix = versionName

            // 是否使用线上环境
            buildConfigField("boolean", "IS_ONLINE_ENV", "true")

            // 完整性自检的期望值；空串表示构建时拿不到，客户端据此跳过校验
            buildConfigField("String", "SIGNING_SHA256", "\"${signingCertificateSha256()}\"")
        }

        // 开发版本
        create(AppConfigs.flavor_dev) {

            // 指定维度
            versionNameSuffix = ".dev.debug"
            applicationIdSuffix = ".dev.debug"
            dimension = AppConfigs.flavor_dimension
            versionCode = AppConfigs.version_code_dev
            versionName = AppConfigs.version_name_dev

            // 是否使用线上环境
            buildConfigField("boolean", "IS_ONLINE_ENV", "false")

            // dev 变体可能用 debug 密钥签名，签名哈希与线上包不同，单独注入
            buildConfigField("String", "SIGNING_SHA256", "\"${signingCertificateSha256()}\"")

            // 设置APK名
//            setProperty("archivesBaseName", "PasteMangaX Debug-$versionName")
        }
    }
}

// 请求 release 打包但未配置发布密钥时提前失败，避免产出未签名的 release APK。
// 放在配置阶段之外，assembleDebug 不受影响。
gradle.taskGraph.whenReady {

    if (hasReleaseSigning) return@whenReady

    val releasePackagingTasks = allTasks.filter { task ->
        task.project.path == project.path &&
            task.name.startsWith("package") &&
            task.name.contains("Release", ignoreCase = true)
    }

    if (releasePackagingTasks.isNotEmpty()) {
        throw GradleException(
            "打包 release 需要发布密钥：请在 local.properties 配置 key.path、key.store.password、key.password、key.alias"
        )
    }
}

dependencies {

    // 引入lib_base库
    implementation(project(":lib_base"))

    // 引入lib_mangax库
    implementation(project(":lib_mangax"))

    // 模块 主页
    implementation(project(":module_main"))

    // 完整性校验的算法一致性测试（不依赖 Android 运行时）
    testImplementation(app.junit.junit)
}

//afterEvaluate { doApkFinishedJob() }

tasks.register("ApkFinishedJob") {
    doApkFinishedJob("online", "release")
//    doApkFinishedJob("online", "debug")
//    doApkFinishedJob("dev", "release")
//    doApkFinishedJob("dev", "debug")
}

fun doApkFinishedJob(flavor: String, buildType: String) {
    fun unzip(zipFile: File, targetDirectory: File) {
        ZipInputStream(FileInputStream(zipFile)).use { zis ->
            generateSequence { zis.nextEntry }.forEach { zipEntry ->
                val outputFile = File(targetDirectory, zipEntry.name)
                if (zipEntry.isDirectory) {
                    if (!outputFile.isDirectory && !outputFile.mkdirs()) {
                        throw RuntimeException("Failed to create directory ${outputFile.absolutePath}")
                    }
                } else {
                    outputFile.parentFile?.mkdirs()
                    BufferedOutputStream(FileOutputStream(outputFile)).use { output ->
                        zis.copyTo(output)
                    }
                }
                zis.closeEntry()
            }
        }
    }

    runCatching {
        println(" ----------------------- ")
        val file = project.file("$flavor/$buildType")
        val zipDir = File(file, "zip")
        val unZipDir = File(file, "unZip")
        if (!zipDir.exists()) zipDir.mkdir() else zipDir.deleteRecursively()
        if (!unZipDir.exists()) unZipDir.mkdir() else unZipDir.deleteRecursively()
        file.list()?.forEach {
            if (it.endsWith(".apk")) {
                val apk = File(file, it)
                val zip = File(zipDir, it.replace(".apk", ".zip"))
                if (!zip.exists()) apk.copyTo(zip)
                var apkRealFileName = ""
                val apkListName = apk.name.split("-")
                val apkNameSize = apkListName.size - 1
                apkListName.forEachIndexed { index, s ->
                    val hasRelease = s.startsWith(buildType)
                    if (s != "universal" && s != flavor && !hasRelease) {
                        apkRealFileName += if(index == apkNameSize) s else "$s-"
                    } else {
                        if (hasRelease) {
                            if (apkRealFileName.last() == '-') {
                                apkRealFileName = apkRealFileName.removeSuffix("-") + ".apk"
                            } else {
                                apkRealFileName += ".apk"
                            }
                        }
                    }
                }
                apk.renameTo(File(file, apkRealFileName))
            }
        }

        // 解压zip文件

        zipDir.list()?.forEach { zipFileName ->
            if (zipFileName.endsWith(".zip")) {
                val zipFile = File(zipDir, zipFileName)
                val abiDir = File(unZipDir, zipFileName.removeSuffix(".zip"))
                unzip(zipFile, abiDir)
                val crc = ZipFile(zipFile).getEntry("classes.dex").crc
                val bytes = zipFile.length()
                val kilobytes = bytes / 1024
                val megabytes = kilobytes / 1024.0
                val formattedMegabytes = String.format("%.2f", megabytes)
                println("$zipFileName --- $crc --- ${Base64.getEncoder().encodeToString(crc.toString().toByteArray())} --- ${formattedMegabytes}MB")
            }
        }
        println(" ----------------------- ")


    }
        .onFailure { println(it.stackTraceToString()) }


}

fun String.encrypt() : String? {
    val secret = "QMMJDfSBrpeHnbm6"
    try {
        Security.addProvider(BouncyCastleProvider())
        val cipher = Cipher.getInstance("AES/ECB/PKCS7Padding", "BC")
        val secretKey = SecretKeySpec(secret.toByteArray(charset("UTF-8")), "AES")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        return Base64.getEncoder().encodeToString(cipher.doFinal(this.toByteArray(charset("UTF-8"))))
    } catch (e: Exception) {
        println("Error while encrypting: $e")
    }
    return null
}

fun String.decrypt() : String? {
    try {
        val secret = "QMMJDfSBrpeHnbm6"
        Security.addProvider(BouncyCastleProvider())
        val cipher = Cipher.getInstance("AES/ECB/PKCS7Padding", "BC")
        val secretKey = SecretKeySpec(secret.toByteArray(charset("UTF-8")), "AES")
        cipher.init(Cipher.DECRYPT_MODE, secretKey)
        return String(cipher.doFinal(Base64.getDecoder().decode(this)))
    } catch (e: Exception) {
        println("Error while decrypting: $e")
    }
    return null
}

fun processFileNames(fileNames: List<String>, versionName: String): List<String> {
    return fileNames.map { fileName ->
        processFileName(fileName, versionName)
    }
}

fun processFileName(fileName: String, versionName: String): String {
    // Step 1: Remove the last segment after the last '-' but before the '.'
    val baseName = fileName.substringBeforeLast('-') + "." +fileName.substringAfterLast('.')

    // Step 2: Replace 'app-online' and 'app-dev' with 'PasteMangaX-${versionName}'
    val replacedName = baseName
        .replace("app-online", "PasteMangaX-$versionName")
        .replace("app-dev", "PasteMangaX-$versionName")

    // Step 3: Remove '-universal-' if it exists
    return replacedName.replace("-universal", "")
}