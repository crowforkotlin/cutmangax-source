plugins {
    alias(app.plugins.kotlin.compose.compiler) apply false
    alias(app.plugins.kotlin.serialization) apply false
}

val ktlintCli = configurations.create("ktlintCli") {
    attributes.attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.SHADOWED))
}

dependencies {
    ktlintCli("com.pinterest.ktlint:ktlint-cli:1.7.1")
}

tasks.register<JavaExec>("ktlintCheck") {
    group = "verification"
    classpath = ktlintCli
    mainClass.set("com.pinterest.ktlint.Main")
    args("*/src/**/*.kt", "!**/build/**", "!**/jni/**")
}
