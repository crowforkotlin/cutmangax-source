plugins {
    alias(app.plugins.android.library)
    alias(app.plugins.android.kotlin)
    alias(app.plugins.kotlin.compose.compiler)
}

android {

    // 配置构建功能相关的选项
    buildFeatures {

        // 开启 ViewBinding
        viewBinding = true
    }

    // 应用程序的默认配置信息
    defaultConfig {

        compileSdk = AppConfigs.compile_sdk_version

        namespace = AppConfigs.module_lolicon_namespace

        buildToolsVersion = AppConfigs.build_tools_version

        minSdk = AppConfigs.min_sdk_version

        targetSdk = AppConfigs.target_sdk_version

        testInstrumentationRunner = AppConfigs.test_instrumentation_runner
    }

    compileOptions {

        sourceCompatibility = JavaVersion.VERSION_11

        targetCompatibility = JavaVersion.VERSION_11
    }

    composeOptions {

        kotlinCompilerExtensionVersion = compose.versions.compiler.get()
    }

    kotlinOptions {

        jvmTarget = AppConfigs.jvm_target

        freeCompilerArgs = AppConfigs.free_compile_args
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


}