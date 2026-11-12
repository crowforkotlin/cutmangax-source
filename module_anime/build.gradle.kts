plugins {
    alias(app.plugins.android.library)
    alias(app.plugins.kotlin.compose.compiler)
    alias(app.plugins.kotlin.serialization)
}

android {

    // 配置构建功能相关的选项
    buildFeatures {

        // 开启 ViewBinding
        viewBinding = true
    }

    // 应用程序的默认配置信息
    defaultConfig {

        // 编译SDK 版本
        compileSdk = AppConfigs.compile_sdk_version

        // 标识应用程序命名空间 （应用商店上的唯一标识符）
        namespace = AppConfigs.module_anime_namespace

        // 资源前缀（所有资源前缀必须添加）
        resourcePrefix = AppConfigs.anime_resource_prefix

        // 构建工具版本
        buildToolsVersion = AppConfigs.build_tools_version

        // 兼容最小版本的SDK
        minSdk = AppConfigs.min_sdk_version

        // 指定运行测试的工具
        testInstrumentationRunner = AppConfigs.test_instrumentation_runner
    }

    // Android Gradle 构建时的编译选项
    compileOptions {

        // 源代码兼容性 Java 11 （使用Java 11特性）
        sourceCompatibility = JavaVersion.VERSION_11

        // 目标代码兼容性 Java 11 （指定可运行的Java版本兼容性）
        targetCompatibility = JavaVersion.VERSION_11
    }

}

dependencies {

    // 引入lib_base库
    implementation(project(":lib_base"))

    // 引入lib_mangax库
    implementation(project(":lib_mangax"))

    // 番剧详情页封面用 Compose 版 Coil 加载
    implementation(compose.coil)

    implementation(app.androidx.media3.exoplayer)
    implementation(app.androidx.media3.exoplayer.hls)
    implementation(app.androidx.media3.exoplayer.dash)
    implementation(app.androidx.media3.ui)

    // Compose 版分页：collectAsLazyPagingItems
    implementation(app.androidx.paging.compose)
}