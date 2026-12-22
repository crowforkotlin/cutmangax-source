# 项目结构

所有路径相对仓库根目录。

## 模块与职责

| 模块 | 职责 | 关键入口 |
| --- | --- | --- |
| `app` | 应用外壳：Koin 容器、OkHttp/Retrofit、崩溃页、下载与更新服务 | `com/crow/cutmangax/MainApplication.kt`、`model/di/NetworkModule.kt` |
| `lib_base` | 通用扩展、Json 实例、DataStore、MMKV、基类 ViewModel/Adapter | `com/crow/base/tools/extensions/JsonExt.kt`、`DataStoreExt.kt`、`application/BaseApp.kt` |
| `lib_mangax` | 拷贝漫画的模型、路径常量、签名、JNI 简繁转换、本地 Room 数据库 | `model/MangaXStrings.kt`、`model/MangaXPreferencesConfig.kt`、`tools/digest/CopyMangaSigner.kt`、`tools/language/` |
| `module_main` | 主页、设置、历史、更新、应用级 Repository | `ui/compose/settings/SettingsRoute.kt`、`network/AppRepository.kt` |
| `module_home` | 首页推荐与专题 | `ui/compose/HomeBody.kt` |
| `module_discover` | 分类检索 | `ui/viewmodel/DiscoverViewModel.kt` |
| `module_bookshelf` | 书架 | `ui/viewmodel/BookshelfViewModel.kt` |
| `module_book` | 漫画/小说详情、阅读器、章节下载、离线阅读 | `ui/activity/ComicActivity.kt`、`ui/activity/NovelReaderActivity.kt`、`ui/viewmodel/comic/ComicChapterLoader.kt` |
| `module_mine` | 登录、注册、个人资料 | `ui/compose/LoginRoute.kt` |
| `module_anime` | 番剧列表与播放 | `ui/compose/AnimeInfoRoute.kt` |

`module_lolicon` 在 `settings.gradle.kts` 中被注释掉，不参与构建。

## 分层约定

每个业务模块统一为：

```
module_x/src/main/kotlin/com/crow/module_x/
├── model/          entity、resp（@Serializable 数据类）、intent、source
├── network/        XxxService（Retrofit 接口）+ XxxRepository
└── ui/             activity、fragment、adapter、viewmodel、compose、view
```

- 依赖注入用 Koin，模块工厂在 `app/.../model/di/`（`FactoryModule`、`ViewModelModule`、`ServiceModule`）。
- 每个模块暴露 `xxxModule`（Koin module），在 `app` 里汇总。
- 业务层不直接持有 `OkHttpClient`，只用 `Retrofit.create(XxxService::class.java)`。

## 构建变体与产物

- 只有 buildType：`debug`、`release`。**没有 product flavor**——曾经的 `online` / `dev`
  差异只有 `IS_ONLINE_ENV` 一个字段，而这个字段从未被任何代码读取，白搭两层变体。
- APK 输出在 `app/build/outputs/apk/<buildType>/`，文件名由 `project.base.archivesName`
  （默认 `app`）与 variant 名拼成，例如 `app-debug.apk`、`app-universal-release.apk`。
  `defaultConfig` 里没有可用的 `archivesBaseName`：AGP 9 已删除该扩展属性，改名请用 Gradle 的 `base { archivesName = ... }`。
- `release`：`isMinifyEnabled` + `isShrinkResources` + `isDebuggable = false`，规则在 `app/proguard-rules.pro`。
- `debug`：不混淆、`isDebuggable = true`；使用 debug 签名与独立包名后缀 `.phase1`。
- 任务名：`:app:assembleDebug`、`:app:assembleRelease`。

## 关键常量位置

| 内容 | 文件 |
| --- | --- |
| applicationId、版本号、SDK、NDK、ABI | `buildSrc/src/main/kotlin/AppConfigs.kt` |
| 插件与依赖版本 | `gradle/app.versions.toml`、`gradle/libs.versions.toml`、`gradle/compose.versions.toml` |
| 接口主机与路径 | `lib_mangax/.../model/MangaXStrings.kt` |
| 请求头 | `lib_mangax/.../model/MangaXPreferencesConfig.kt`（`_mCopyHeader`、`_mHotHeader`） |
| 签名与 UA | `lib_mangax/.../tools/digest/CopyMangaSigner.kt` |
| 简繁转换词典清单 | `lib_mangax/src/main/assets/opencc_data/`（22 个 `.ocd2`、14 个 `.json`，另有 0 字节的 `zFinished2` 标记文件） |

## 已删除内容

`README.cutmangax.md` 曾记录 2026-11 重建过程，其中的脚本路径（`reverse-tooling/`、
`copymanga_rea/`）不在本仓库。该文件已删除，有效信息已并入本技能：
接口契约见 `api-contract.md`，原生构建与 16 KB 见 `native-build.md`。

## 构建脚本现状（AGP 9.3）

| 事项 | 现状 | 原因 |
| --- | --- | --- |
| Kotlin 插件 | 不再应用 `org.jetbrains.kotlin.android` | AGP 9 内置 Kotlin（`android.builtInKotlin=true`），再应用会让构建直接失败 |
| `kotlinOptions` / `composeOptions` | 已全部删除 | AGP 9 不再暴露；`jvmTarget` 由 `compileOptions.targetCompatibility` 推导，Compose 编译器随 `kotlin.plugin.compose` 提供 |
| `targetSdk` | 只在 `:app` 声明 | AGP 9 的 `LibraryBaseFlavor` 去掉了 `targetSdk` |
| `splits` | 只在 `:app` 声明 | 库模块不参与 ABI 拆分；`lib_mangax` 原有的 `splits` 块已删除 |
| `buildFeatures.buildConfig` | 在 `:app`、`:lib_base`、`:lib_mangax` 显式开启 | AGP 9 默认关闭，但三处都有 `buildConfigField` |
| `testApi` / `androidTestApi` | 改为 `testImplementation` / `androidTestImplementation` | AGP 9 删除这两个配置 |
| OpenCC | git submodule，固定 `ver.1.4.2` | 版本对照与换版本步骤见 `native-build.md` |
| `sourceSets` | 业务目录使用默认值 | 仅通过 `com.android.build.api.dsl.LibraryExtension` 为迁移测试添加 schemas 资产，避免旧版 AGP API 类型转换失败。 |
| `multiDexEnabled` / `androidx.multidex` | 已删除 | minSdk 23 上 multidex 由系统原生支持；AGP 9 会警告该依赖多余，`MultiDex.install()` 也已一并移除 |
| 发布签名 | 四项 `key.*` 齐全才启用 | 密钥属本地私有配置；缺失时 `assembleDebug` 仍可构建，仅 release 打包失败并说明缺哪项 |
| `android.enableJetifier` | 默认关闭 | 已移除 SmartRefreshLayout |
| 新的 Kotlin 语法限制 | 构造参数不能写 `inline`；`PackageInfo.versionName`、`signingInfo`、`signatures` 均可空 | Kotlin 2.4 / targetSdk 35 的可空标注 |

## 公共构建与网络

- Android 库共用 `buildSrc/src/main/kotlin/cutmangax.library.gradle.kts`。仅保留引用生成绑定的模块的 ViewBinding 开关。
- `NetworkModule.kt` 中的 `publicHttp` 只供配置与站点探测，不能附加业务认证头。公告的并发合并在 `AppRepository`。
- `BaseMviViewModel.requestState` 保存最近一次请求状态。每个页面用单一消费者接收 `effects`，不可把导航、提示放进可重放状态。
