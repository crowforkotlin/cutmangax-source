plugins {
    id("cutmangax.library")
    alias(app.plugins.kotlin.compose.compiler)
    alias(app.plugins.kotlin.serialization)
}

android {
    namespace = AppConfigs.module_anime_namespace
    resourcePrefix = AppConfigs.anime_resource_prefix
    buildFeatures.viewBinding = true
}

dependencies {
    testImplementation(app.junit.junit)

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
