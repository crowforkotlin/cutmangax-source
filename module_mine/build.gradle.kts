plugins {
    id("cutmangax.library")
    alias(app.plugins.android.ksp)
    alias(app.plugins.kotlin.compose.compiler)
    alias(app.plugins.kotlin.serialization)
}

android {
    namespace = AppConfigs.module_mine_namespace
    resourcePrefix = AppConfigs.mine_resource_prefix
}

dependencies {
    testImplementation(app.junit.junit)

    // 引入lib_base库
    implementation(project(":lib_base"))

    // 引入lib_mangax库
    implementation(project(":lib_mangax"))

    implementation(libs.luksiege.ucrop)
}
