plugins {
    id("cutmangax.library")
    alias(app.plugins.kotlin.compose.compiler)
    alias(app.plugins.kotlin.serialization)
}

android {
    namespace = AppConfigs.module_home_namespace
    resourcePrefix = AppConfigs.home_resource_prefix
}

dependencies {

    // 引入lib_base库
    implementation(project(":lib_base"))

    // 引入lib_mangax库
    implementation(project(":lib_mangax"))

    // Coil Compose Alpha Version
    implementation(compose.coil)

    // 用线上抓下来的响应做解析回归；没有模拟器时这是唯一能验证模型与接口是否对齐的手段
    testImplementation(app.junit.junit)

    // Compose 版分页：collectAsLazyPagingItems
    implementation(app.androidx.paging.compose)

    // 推荐页 recs 池取完之后，用它继续提供可无限下滑的热门列表
    implementation(project(":module_discover"))

    // 搜索页的「番剧」标签要读番剧搜索的分页流（AnimeViewModel.mSearchPageFlow）
    implementation(project(":module_anime"))
}
