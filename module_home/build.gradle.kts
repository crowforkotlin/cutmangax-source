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
        namespace = AppConfigs.module_home_namespace

        // 资源前缀（所有资源前缀必须添加）
        resourcePrefix = AppConfigs.home_resource_prefix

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

    // Coil Compose Alpha Version
    implementation(compose.coil)

    // pager for compose
    implementation(compose.accompanist.pager)

    // 用线上抓下来的响应做解析回归；没有模拟器时这是唯一能验证模型与接口是否对齐的手段
    testImplementation(app.junit.junit)

    // Compose 版分页：collectAsLazyPagingItems
    implementation(app.androidx.paging.compose)

    // 推荐页 recs 池取完之后，用它继续提供可无限下滑的热门列表
    implementation(project(":module_discover"))

    // 搜索页的「番剧」标签要读番剧搜索的分页流（AnimeViewModel.mSearchPageFlow）
    implementation(project(":module_anime"))
}