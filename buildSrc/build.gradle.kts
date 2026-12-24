plugins {
    `kotlin-dsl`
}

repositories {
    google()
    mavenCentral()
}
dependencies {
    implementation("com.android.tools.build:gradle:9.3.0")
    // AGP 会带入较旧的 Kotlin 插件，Android 编译器须与项目标准库和 Compose 保持一致。
    runtimeOnly("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
}
