plugins {
    alias(app.plugins.android.library)
    alias(app.plugins.android.ksp)
    alias(app.plugins.kotlin.compose.compiler)
    alias(app.plugins.kotlin.serialization)
}

android {

    // 标识应用程序命名空间 （应用商店上的唯一标识符）
    namespace = AppConfigs.base_namespace

    // 配置构建功能相关的选项
    buildFeatures {

        // 开启 ViewBinding
        viewBinding = true

        // 开启 BuildConfig 生成：AGP 9 起默认关闭，而 defaultConfig 使用 buildConfigField
        buildConfig = true
    }

    defaultConfig {

        buildConfigField("String", "APPLICATION_ID", "\"${AppConfigs.application_id}\"")
        buildConfigField("String", "VERSION_NAME", "\"${AppConfigs.version_name}\"")
        buildConfigField("int", "VERSION_CODE", "${AppConfigs.version_code}")

        // 资源前缀（所有资源前缀必须添加）
        resourcePrefix = AppConfigs.base_resource_prefix

        // 编译的SDK版本
        compileSdk = AppConfigs.compile_sdk_version

        // 兼容最小版本的SDK
        minSdk = AppConfigs.min_sdk_version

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

    // 引入App下libs文件下的所有Jar包
    api(fileTree("dir" to "libs", "include" to "*.jar"))

    api(app.androidx.core)
    api(app.androidx.activity)
    api(app.androidx.appcompat)
    api(app.androidx.material)
    api(app.androidx.constraintlayout)
    api(app.androidx.lifecycle.service)
    api(app.androidx.lifecycle.runtime.ktx)
    api(app.androidx.lifecycle.livedata.ktx)
    api(app.androidx.lifecycle.viewmodel.ktx)
    api(app.androidx.datastore.preferences)
    api(app.androidx.paging.runtime.ktx)
    api(app.androidx.paging.common.ktx)
    api(app.androidx.core.splashscreen)
    api(app.androidx.room.ktx)
    api(app.androidx.room.runtime)
    api(app.androidx.swiperefreshlayout)

    api(app.androidx.navigation.ui.ktx)
    api(app.androidx.navigation.fragment.ktx)
    // 外壳换成 Compose 后 NavHost 需要 navigation-compose；所有模块统一从 lib_base 拿到
    api(app.androidx.navigation.compose)

    api(libs.kotlin.coroutines.core)
    api(libs.kotlin.stdlib)
    // kotlinx.serialization 是本项目的唯一 JSON 实现，通过 api 暴露给所有模块。
    api(libs.kotlinx.serialization.json)
    api(libs.okhttp)
    api(libs.okhttp.logging.interceptor)
    api(libs.retrofit)
    api(libs.retrofit.converter.kotlinx.serialization)
    api(libs.koin.android)
    api(libs.koin.androidx.navigation)
    // Compose 目的地里用 koinViewModel() 取 ViewModel；Fragment 那套 by viewModel() 在 Compose 不可用
    api(libs.koin.androidx.compose)
    api(libs.logger)
    api(libs.lottie)
    api(libs.luksiege.picture.selector)
    api(libs.refresh.layout.kernel)
    api(libs.refresh.header.material)
    api(libs.coil)
    api(libs.coil.okhttp)
    api(libs.mmkv)

    api(compose.androidx.activity)
    api(compose.androidx.material3)
    api(compose.androidx.material)
    api(compose.androidx.ui.tooling)
    api(compose.androidx.ui.util)
    api(compose.androidx.material.icons.extended)
    api(compose.accompanist.systemuicontroller)


    // 调试工具（LeakCanary 内存快照、Glance 数据库查看器）已移除：
    // 它们会申请通知权限、常驻一条 "Leaks" 通知，并把调试入口暴露到桌面，
    // 这与"给用户使用的版本"冲突。需要排查内存/数据库时再临时加回。
    debugApi(compose.androidx.ui.tooling)
    // AGP 9 移除了 testApi/androidTestApi，改用对应的实现配置
    testImplementation(app.junit.junit)
    androidTestImplementation(app.androidx.test.junit)
    androidTestImplementation(app.androidx.test.junit.ktx)
    androidTestImplementation(app.androidx.test.espresso.core)
}