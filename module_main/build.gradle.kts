plugins {
    alias(app.plugins.android.library)
    alias(compose.plugins.about.libraries)
    alias(app.plugins.kotlin.compose.compiler)
    alias(app.plugins.kotlin.serialization)
}

android {

    // 配置构建功能相关的选项
    buildFeatures {

        // 开启 ViewBinding；Compose 在应用 kotlin.plugin.compose 后自动启用
        viewBinding = true
    }

    // 应用程序的默认配置信息
    defaultConfig {

        // 编译SDK 版本
        compileSdk = AppConfigs.compile_sdk_version

        // 标识应用程序命名空间 （应用商店上的唯一标识符）
        namespace = AppConfigs.module_main_namespace

        // 资源前缀（所有资源前缀必须添加）
        resourcePrefix = AppConfigs.main_resource_prefix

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

    implementation(compose.about.libraries)
    implementation(compose.about.libraries.core)

    // 历史页卡片用 Compose 版 Coil 加载封面
    implementation(compose.coil)

    api(project(":module_home"))
    api(project(":module_discover"))
    api(project(":module_bookshelf"))
    api(project(":module_book"))
    api(project(":module_mine"))
    api(project(":module_anime"))
//    api(project(":module_lolicon"))

    // test: UpdatePolicyTest checks skip-version rules for the update dialog
    testImplementation(app.junit.junit)

    // Compose 版分页：collectAsLazyPagingItems
    implementation(app.androidx.paging.compose)
}
