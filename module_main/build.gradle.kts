plugins {
    id("cutmangax.library")
    alias(compose.plugins.about.libraries)
    alias(app.plugins.kotlin.compose.compiler)
    alias(app.plugins.kotlin.serialization)
}

android {
    namespace = AppConfigs.module_main_namespace
    resourcePrefix = AppConfigs.main_resource_prefix
    buildFeatures.viewBinding = true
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
