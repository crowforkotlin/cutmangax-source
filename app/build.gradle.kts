import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.io.BufferedOutputStream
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
    alias(app.plugins.android.kotlin)
    alias(app.plugins.android.ksp)
    alias(app.plugins.kotlin.compose.compiler)
}

android {

    // 标识应用程序命名空间 （应用商店上的唯一标识符）
    namespace = AppConfigs.namespace

    // 配置构建功能相关的选项
    buildFeatures(Action {

        // 开启 ViewBinding
        viewBinding = true
    })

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

        // 启用MultiDex
        multiDexEnabled = true

        // NDK默认配置
        ndk {

            // NDK VERSION 设置23 和 MINSDK 23保持一致
            ndkVersion = AppConfigs.ndk_version

            // 设置支持的SO库架构 'x86', 'armeabi-v7a', 'x86_64', 'arm64-v8a'
//            abiFilters += listOf("x86", "x86_64", "armeabi-v7a", "arm64-v8a")
        }

        setProperty("archivesBaseName", "PasteMangaX-$versionName")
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
            include("x86", "x86_64", "armeabi-v7a", "arm64-v8a")
        }
    }

    // 配置签名
    signingConfigs {
        register("release") {
            val properties = Properties()
            properties.load(project.rootProject.file("local.properties").inputStream())
            storeFile = File(properties["key.path"].toString())
            storePassword = properties["key.store.password"].toString()
            keyPassword = properties["key.password"].toString()
            keyAlias = properties["key.alias"].toString()
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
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
//            isDebuggable = !isDebugOptimize

            // 配置签名
            signingConfig = signingConfigs.getByName("release")
  /*          val debuggable = true

            // 关闭代码压缩
            isMinifyEnabled = !debuggable

            // 关闭资源深度压缩
            isShrinkResources = false

            // 开启调试
            isDebuggable = debuggable

            // 配置签名
            if(!debuggable) {
                proguardFiles(
                    getDefaultProguardFile(AppConfigs.proguard_android_optimize_txt),
                    AppConfigs.proguard_rules_pro
                )

                signingConfig = signingConfigs.getByName("release")
            }*/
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

            // 配置签名
            signingConfig = signingConfigs.getByName("release")
        }
    }

    // Android Gradle 构建时的编译选项
    compileOptions {

        // 源代码兼容性 Java 11 （使用Java 11特性）
        sourceCompatibility = JavaVersion.VERSION_11

        // 目标代码兼容性 Java 11 （指定可运行的Java版本兼容性）
        targetCompatibility = JavaVersion.VERSION_11
    }

    // 配置Compose 选项
    composeOptions {

        // 设置 Kotlin Compose 编译器扩展的版本 （Important）
        kotlinCompilerExtensionVersion = compose.versions.compiler.get()
    }


    // 配置 Kotlin 编译器
    kotlinOptions {

        // 目标Jvm版本， 编译器生成的字节码可在目标版本上运行
        jvmTarget = AppConfigs.jvm_target

        // 指定编译器的命令行参数 可启用额外功能
        freeCompilerArgs = AppConfigs.free_compile_args
    }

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

            // 设置APK名
//            setProperty("archivesBaseName", "PasteMangaX Debug-$versionName")
        }
    }
}

dependencies {

    // 引入lib_base库
    implementation(project(":lib_base"))

    // 引入lib_mangax库
    implementation(project(":lib_mangax"))

    // 模块 主页
    implementation(project(":module_main"))

    // 引入MultiDex依赖
    implementation(app.androidx.multidex)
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