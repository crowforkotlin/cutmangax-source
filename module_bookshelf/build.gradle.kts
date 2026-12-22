plugins {
    id("cutmangax.library")
    alias(app.plugins.kotlin.compose.compiler)
    alias(app.plugins.kotlin.serialization)
}

android {
    namespace = AppConfigs.module_bookshelf_namespace
    resourcePrefix = AppConfigs.bookshelf_resource_prefix
    buildFeatures.viewBinding = true
}

dependencies {
    testImplementation(app.junit.junit)

    // 引入lib_base库
    implementation(project(":lib_base"))

    // 引入lib_mangax库
    implementation(project(":lib_mangax"))

    // 书架卡片用 Compose 版 Coil 加载封面
    implementation(compose.coil)

    // Compose 版分页：collectAsLazyPagingItems
    implementation(app.androidx.paging.compose)
}
