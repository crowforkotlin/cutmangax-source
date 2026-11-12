# 横屏 / 大屏适配

平板、折叠屏展开态横屏时，应用只占屏幕中间一条、左右两侧留黑边。这不是布局没写满，
而是系统把「锁定了方向」的应用**信箱化（letterbox）**了。本文记录根因、适配规则和代码位置。

## 一、根因：方向锁会被系统信箱化

- Android 12L（API 32）起，窗口宽度 ≥ 600dp 时，声明了 `android:screenOrientation` 的
  Activity 会被按该方向的比例居中显示，两侧（或上下）留黑边。
- 本项目 `targetSdk = 33`，没有豁免；要到 Android 16（API 36）系统才直接忽略方向锁。
- 所以**先解除方向锁**，再谈布局：黑边是窗口级的，任何 `fillMaxWidth` / `match_parent`
  都改不了它。

## 二、适配规则

### 1. 方向：manifest 不写死，运行时按设备类别决定

| 位置 | 规则 |
| --- | --- |
| `AndroidManifest.xml` | 不写 `android:screenOrientation`；写 `android:resizeableActivity="true"` |
| `MainActivity` | 完全跟随系统方向（横屏即横屏） |
| `ComicActivity` | 只有手机（屏幕最短边 < 600dp）在首次创建时锁竖屏 |
| `AnimeActivity` | 只有手机在首次创建时请求横屏；大屏跟随设备 |
| 阅读器「旋转」按钮 | 大屏不响应（请求反向方向又会被信箱化），手机保持原行为 |

判据用 `BaseWindowSize.isLargeScreen()`（屏幕最短边），**不要**用当前窗口宽度：
手机横屏时窗口宽度也 ≥ 600dp，但它是手机，仍需要锁方向。

### 2. 形态判据用窗口宽度，不用 `Configuration.orientation`

分屏、自由窗口、折叠屏展开后，`orientation` 和真实可用宽高会脱钩。
判断「要不要换布局」只看窗口宽度（`BaseWindowSize.isWide()`，断点 600dp）。

### 3. 导航：宽窗口用侧边栏，窄窗口用底部栏

- 布局 `app_fragment_main.xml` 里同时放了 `NavigationRailView` 和 `BottomNavigationView`，
  两者共用 `main_container_bottom_menu`。
- `MainFragment.applyAdaptiveNavigation()` 按窗口宽度只显示其中一个，并且只给当前可见的
  那个接 `NavController`（两个都接线会各自响应点击）。
- 横屏手机也走侧边栏：横屏时高度本来就紧张，再压一条底栏，列表只剩几行。

### 4. 网格列数

统一走 `MangaXGrid.resolveColumns(context)`：用户设置 2~6 列时用设置值，否则按
「每列至少 108dp」自适应。新增网格不要再写死 `spanCount` / `GridCells.Fixed(3)`。

### 5. Insets：横屏挖孔在左右两侧

- 主界面用 `immersionSafePadding`（`systemBars ∪ displayCutout`）而不是只取 `systemBars`，
  否则内容会压进横屏时位于侧边的挖孔。
- 侧边导航栏吃 `top/left/bottom`，底部导航栏吃 `bottom`，内容区吃 `top/right`（没有侧边栏时
  还要吃 `left`）；每个方向只让一个视图消费，避免重复内边距。
- `MainActivity` 调 `immerureCutoutCompat(window)` 允许窗口画进挖孔区域。不开启时系统会在
  挖孔那一侧留一条黑边，看起来同样像「没铺满」。

### 6. 旋转重建

**不要**给 Activity 加 `android:configChanges="orientation|screenSize"`。本项目是
View + Compose 混合，网格列数、导航形态都在视图创建时算一次，禁止重建就不会重算。

## 三、参考：animeko（D:\animeko-main）的做法

| 主题 | animeko | 本项目取舍 |
| --- | --- | --- |
| 方向锁 | 手机 Activity 无方向声明，只有 TV flavor 锁横屏 | 同样解除；手机改为运行时请求 |
| `resizeableActivity` / `maxAspectRatio` | 都不声明 | 显式写 `resizeableActivity="true"` 表意 |
| `configChanges` | 纯 Compose，声明 `screenSize|smallestScreenSize|screenLayout|orientation` 避免重建 | **不照抄**：View 布局与列数需要重建重算 |
| 尺寸分类 | `currentWindowAdaptiveInfo()` + `WindowSizeClass` | 轻量版 `BaseWindowSize`（600dp 断点） |
| 导航形态 | `AniNavigationSuiteDefaults.calculateLayoutType()`：高度 compact 且宽度 ≥ medium → Rail | `BaseWindowSize.isWide()` → Rail |
| Insets | `AniWindowInsets.forTopAppBar()` 把 `displayCutout` union 进来 | `immersionSafePadding` |
| 播放器方向 | 只有进出全屏才 `requestedOrientation`，退出回 `UNSPECIFIED` | 手机进播放器请求横屏，大屏不请求 |
| 折叠屏 | `WindowPosture.isTabletop` 时播放器上下分栏 | 未实现（需要 `androidx.window` 依赖） |
| 内容最大宽度 | 列表内容 `widthIn(max = 1300.dp)` 居中 | 未实现：列表靠列数自适应 |

## 四、代码索引

| 文件 | 作用 |
| --- | --- |
| `app/src/main/AndroidManifest.xml` | 解除方向锁、声明 `resizeableActivity` |
| `app/src/main/res/layout/app_fragment_main.xml` | 侧边栏 + 底部栏双形态布局 |
| `app/.../ui/fragment/MainFragment.kt` | 按窗口宽度切换导航形态、按边分派 insets |
| `app/.../ui/activity/MainActivity.kt` | 允许画进挖孔区域 |
| `lib_base/.../tools/extensions/AdaptiveExt.kt` | `BaseWindowSize`：窗口宽度 / 最短边 / 宽窗口判断 |
| `lib_base/.../tools/extensions/StatusBarExt.kt` | `immersionSafePadding`：systemBars + displayCutout |
| `module_book/.../ui/activity/ComicActivity.kt` | 阅读器只在手机锁竖屏 |
| `module_book/.../ui/fragment/comic/reader/*.kt` | 阅读器旋转按钮在大屏不响应 |
| `module_anime/.../ui/activity/AnimeActivity.kt` | 播放器只在手机请求横屏；resizeMode 按真实方向取 |
| `lib_mangax/.../tools/extensions/MangaXGrid.kt` | 网格列数（已有实现，新网格复用） |

## 五、验证

```bat
cd /d D:\cutmangax-source-main
gradlew.bat :app:assembleDebug
```

手动检查点（平板或折叠屏展开态、横屏）：

1. 主界面铺满整屏，左右无黑边；导航在左侧，列表列数变多。
2. 旋转到竖屏：导航回到底部，列数减少，无残留 padding。
3. 漫画阅读器：竖持不再被信箱化；「旋转」按钮不改变方向。
4. 番剧播放器：跟随设备方向，全屏按钮不改变方向。
5. 带挖孔的设备横屏：内容不被挖孔遮挡，也不出现挖孔侧的黑边。

## 六、尺寸分档：WindowSizeClass（参考 animeko）

### 为什么不用 ScreenMatch 等比缩放

ScreenMatch 按屏幕最小宽度等比放大所有 dimen 和 sp：sw600dp 时 `base_dp20` = 33.3dp、
`base_sp15` = 25sp，整屏控件和字号一起放大。Material 的推荐做法是尺寸保持不变，
靠分档改变留白和布局结构 —— animeko 就是这么做的（仓库里没有 screenMatch.properties、
没有 `values-sw*dp`、没有 `dimens.xml`，只有 Compose 固定 dp + WindowSizeClass）。

**已做的处理**：删掉 `lib_base/src/main/res/values-sw{533,592,600,640}dp`，
并在 `screenMatch.properties` 的 `ignore_dp` 里排除这些档位（防止插件再生成）。
≥533dp 的设备因此回退到 `values/dimens.xml`（1:1 dp），手机档位保持不变。

### 分档定义与用法

- 分档类：`lib_base/.../tools/extensions/WindowSizeClasses.kt` 的 `WindowSizeClass`，
  断点与 Material 3 一致：宽 600 / 840 / 1200 / 1600，高 480 / 900。
- View 层：`context.windowSizeClass()`；Compose 层：`rememberWindowSizeClass()`。
- 留白：`paneHorizontalPadding`（手机 16dp、宽窗口 24dp）、`cardHorizontalPadding` 等，
  与 animeko 的 `WindowSizeClasses.kt` 取值一致。
- `BaseWindowSize` 保留原有函数名，内部全部委托给 `WindowSizeClass`，避免阈值散落。

判定示例：

```kotlin
val sizeClass = requireContext().windowSizeClass()
val useRail = sizeClass.isWidthAtLeastMedium           // 底栏 ↔ 侧栏
val tall = !sizeClass.isHeightCompact                  // 横屏手机高度不足
```

**新代码不要再往 ScreenMatch 里加尺寸**，页面留白用上面的分档值；XML 布局里的
`@dimen/base_dpN` 保持不变（它是 1:1 基准值）。