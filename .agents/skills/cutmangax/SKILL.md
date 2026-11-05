---
name: cutmangax
description: 维护 cutmangax 安卓客户端（Kotlin、Compose、Koin、Moshi、OkHttp，含 OpenCC JNI 与 NDK/CMake 原生构建）。适用于修改模块代码、修复接口契约与请求签名、调整简繁转换、升级依赖或对齐 16 KB 页大小、编写或审查本仓库注释时。
metadata:
  author: cutmangax
  version: "1.0"
---

# cutmangax 仓库技能

适用于本仓库的所有改动。下文路径相对仓库根目录。

## 执行策略

默认只做实现，不跑校验。用户要求「实现 / 修复 / 重构 / 按计划执行」不构成运行 Gradle、Lint、类型检查、单元测试、打包、`adb`、NDK/CMake 构建或屏幕截图等操作的授权。只有用户明确点名某条命令或某个校验范围时才执行，且不扩大范围。

阅读文件、搜索代码、`git status` / `git diff` 属于实现所需的检查，不算校验。最终回复须把「实现状态」与「校验状态」分开写，未运行的项写「未运行」并给出带工作目录的命令。

## 项目速览

| 项 | 值 | 来源 |
| --- | --- | --- |
| applicationId / namespace | `com.crow.cutmangax` | `buildSrc/src/main/kotlin/AppConfigs.kt` |
| versionName / versionCode | `2.1.1-fix-6` / `217` | 同上 |
| minSdk / targetSdk / compileSdk | 23 / 33 / 36 | 同上 |
| NDK / buildTools | `30.0.16248370` / `36.0.0` | 同上 |
| AGP / Kotlin / Gradle | 9.3.0 / 2.4.0（内置）/ 9.5.0 | `gradle/app.versions.toml`、`gradle/wrapper/gradle-wrapper.properties` |
| ABI | 仅 `arm64-v8a`（`splits.abi.include`） | `app/build.gradle.kts` |
| flavor / buildType | `online`、`dev` / `debug`、`release` | `app/build.gradle.kts` |

任务名形如 `:app:assembleOnlineRelease`。

## 参考文档路由

只读当前任务需要的文档。

| 文档 | 何时读 |
| --- | --- |
| [`references/project-layout.md`](references/project-layout.md) | 确认模块归属、包名、SourceSet、产物路径、依赖注入与下载/离线阅读代码位置 |
| [`references/api-contract.md`](references/api-contract.md) | 改请求头、签名、主机白名单、`PmxApi` 分支，或排查 `code:error` / `code:210` / JSON 解析失败 |
| [`references/native-build.md`](references/native-build.md) | 改 `lib_mangax` 的 CMake/NDK、OpenCC 简繁转换、原生库，或处理 16 KB 页对齐 |
| [`references/comment-style.md`](references/comment-style.md) | 新增或重写注释、KDoc、文件头 |

## 硬性约束

1. **注释用中文，写「为什么」**。不复述代码，不记录迁移历史，不猜测库行为。风格见 `references/comment-style.md`。
2. **不提交本地密钥**。`local.properties`、`*.jks`、`*.keystore` 已在 `.gitignore`。`app/build.gradle.kts` 从 `local.properties` 读取 `key.path`、`key.store.password`、`key.password`、`key.alias`：四项齐全才启用发布签名；只给 `key.path` 而缺其余三项会在配置阶段报错；四项全缺时 `assembleDebug` 使用 AGP 默认 debug 密钥，只有 release 打包会失败并提示缺什么。
3. **OpenCC 是 git submodule，固定在 tag ver.1.1.9**，源码不按本仓库风格改写。改动只允许落在 `lib_mangax/CMakeLists.txt` 与独立配置头 `src/main/jni/chinese_convert/opencc_config.h`；升版本前先读 `references/native-build.md` 的版本对照表。
4. **网络路径只有一处拦截器**：`app/src/main/kotlin/com/crow/cutmangax/model/di/NetworkModule.kt` 的 `addInterceptor` 重写主机并注入鉴权头；路径常量集中在 `lib_mangax/src/main/kotlin/com/crow/mangax/model/MangaXStrings.kt` 的 `URL` 对象。新增接口先改 `URL`，不要在业务层拼字符串主机名。
5. **响应模型的容错有两条路径**，改动前先确认走哪条：Retrofit 响应体走 `LenientConverterFactory`；`MainHeaderResp` 这类经 `toTypeEntity` 解析的走 `Any?.sanitiseJsonNulls()`。见 `references/api-contract.md`。
6. **原生库与 ABI 绑定**。`libChineseConverter.so`、`libDigest.so` 由 `lib_mangax` 构建；ABI 列表只在 `app/build.gradle.kts` 的 `splits.abi.include` 中维护，库模块不支持 `splits`。
7. **AGP 9 内置 Kotlin**。任何模块都不再应用 `org.jetbrains.kotlin.android`，也不再使用 `kotlinOptions` / `composeOptions`；JVM 目标由 `compileOptions.targetCompatibility` 推导。应用 `org.jetbrains.kotlin.android` 会让构建直接失败。

## 工作流

1. 判断改动属于 UI/业务、网络契约、原生构建、注释规范中的哪一类，读对应参考文档。
2. 在仓库里核对实际路径与符号，不要依赖本文档或旧注释的表述。
3. 做最小完整改动：迁移所有调用点，删除被替换的死代码，不留兼容别名。
4. 检查最终 diff；校验默认不运行。
