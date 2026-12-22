plugins {
    id("com.android.library")
}

android {
    compileSdk = AppConfigs.compile_sdk_version
    buildToolsVersion = AppConfigs.build_tools_version
    defaultConfig {
        minSdk = AppConfigs.min_sdk_version
        testInstrumentationRunner = AppConfigs.test_instrumentation_runner
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}
