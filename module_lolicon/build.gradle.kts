plugins {
    id("cutmangax.library")
    alias(app.plugins.kotlin.compose.compiler)
}

android {
    namespace = AppConfigs.module_lolicon_namespace
    buildFeatures.viewBinding = true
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
