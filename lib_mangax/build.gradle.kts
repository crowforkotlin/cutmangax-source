plugins {
    id("cutmangax.library")
    alias(app.plugins.android.ksp)
    alias(app.plugins.kotlin.compose.compiler)
    alias(app.plugins.kotlin.serialization)
}

ksp {
    arg("room.schemaLocation", file("schemas").absolutePath)
}

extensions.configure<com.android.build.api.dsl.LibraryExtension> {
    sourceSets.getByName("androidTest").assets.srcDir("schemas")
}

android {


    // 标识应用程序命名空间 （应用商店上的唯一标识符）
    namespace = AppConfigs.lib_mangax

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
        resourcePrefix = AppConfigs.mangax_resource_prefix

        // NDK默认配置
        ndk {

            // NDK VERSION 设置23 和 MINSDK 23保持一致
            ndkVersion = AppConfigs.ndk_version

            // 设置支持的SO库架构 'x86', 'armeabi-v7a', 'x86_64', 'arm64-v8a'
//            abiFilters += listOf("x86", "x86_64", "armeabi-v7a", "arm64-v8a")
        }
    }

    // NDK BUILD构建配置
    externalNativeBuild {
        cmake {
            path = file("CMakeLists.txt")
        }
    }

}

dependencies {
    androidTestImplementation(app.androidx.test.runner)
    androidTestImplementation(app.androidx.test.junit)
    androidTestImplementation(app.androidx.room.testing)

    // 引入App下libs文件下的所有Jar包
    api(fileTree("dir" to "libs", "include" to "*.jar"))

    // Base 库
    implementation(project(":lib_base"))

    api(libs.subsampling.scale.image.view)

    // ksp for room
    ksp(app.androidx.room.compiler)

    // 解析与验签的单元测试；这些路径不依赖 Android 运行时
    testImplementation(app.junit.junit)

    // 共享卡片（ComicListCard）用 Compose 版 Coil 加载封面
    implementation(compose.coil)

    // 标签页切换的左右滑动动画（TabSlideContent）用 AnimatedContent，属 compose.animation
    implementation(compose.androidx.animation)
}
