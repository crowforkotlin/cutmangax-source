# 外壳迁移到 Compose（Navigation Compose）施工说明

> 这份文档写给"接手的人或下一个会话"：不需要翻聊天记录，只看仓库就能继续。
> 最后更新：2026-11-13（二级页面全部搬完、外壳清理进行中）

## 〇、术语与命名约定

- **本项目说的「小说」= 日本轻小说（light novel）**，不是泛指网络小说 / 出版物小说。
- **用户可见文案统一写「轻小说」**：字符串资源、设置项、对话框、toast 都不要出现单独的「小说」二字。
  存量已统一（`discover_novel`、`home_novel`、`bookshelf_novel`、下载页 tab、设置页文案等）。
- **代码标识沿用 `novel`**（`NovelRoute`、`GetNovelHome`、`novel` 变量名等），不必为了叫法一致去改成
  `lightNovel`：一次大范围改名收益低、风险高，且服务端接口字段本身就是 `book` / `novel` 口径。
- 新增资源命名照既有风格：`模块_用途_novel`（如 `bookshelf_novel`、`discover_novel`），不要新造 `light_novel` 一类的名字。
- 只有「漫画 / 轻小说」这种成对出现的场合才写全称，单独指代时一律「轻小说」。
## 一、当前状态

| 项 | 状态 |
| --- | --- |
| 所有页面的 **UI** | 已经是 Compose（`*Screen.kt`），可原样保留 |
| 一级页面宿主 | Compose 目的地：`HomeRoute`、`BrowseRoute`（漫画 + 轻小说 + 番剧三个 tab）、`BookshelfRoute` |
| 二级页面宿主 | 全部是 Compose 目的地：漫画/轻小说详情、下载管理、漫画下载、小说下载、历史、设置、我的、登录/注册、搜索、专题、番剧详情、图片预览、推荐漫画 |
| 应用外壳 | Compose：`MainActivity` 的 contentView 直接是 `ComposeView`，`setContent { AppRoot() }` |
| 阅读器 / 播放器 | 独立 Activity（`ComicActivity`、`NovelReaderActivity`、`AnimeActivity`），**本次不迁** |
| 剩余工作 | `AnimeDiscoverScreen` 内嵌的 `SearchLayer` 仍待拆出；功能待办见 [todo.md](todo.md) |

目标：外壳换成 `MainActivity.setContent { AppRoot() }`，导航换成 Navigation Compose 的 `NavHost`，
页面宿主逻辑从 Fragment 搬进 ViewModel + Composable。

## 二、为什么现在不能"只换外壳"

`NavHost`（Compose 版）不能承载 Fragment 目的地。换外壳必须同时把页面搬成 Composable，
否则页面全部失去宿主。所以这是一次**不可分**的整体迁移，中间态 App 不可用。

历史教训：之前把外壳换成 ComposeView 崩溃 `Size(2147483647 x 224)`，原因是 ComposeView 被
View 父容器按 `UNSPECIFIED` 测量。**在 Activity 层 `setContent` 就没有 View 父容器**，
这个崩溃不会发生——这是本次方案成立的前提。

## 三、施工顺序（每步都要能编译）

1. **依赖与骨架**（已完成）
   - 加 `androidx.navigation:navigation-compose`（版本对齐现有 `androidx-navigation = 2.8.1`）
   - `MainActivity.setContent { AppRoot() }`
   - `AppRoot`：`ModalNavigationDrawer` + `NavigationBar` + `NavigationRail`（宽屏）+ `NavHost`
   - 首页已接入（`HomeRoute` → `HomeScreen`），其余目的地是占位 Composable
   - 新增 `koin-androidx-compose`：Compose 目的地里用 `koinViewModel()` 取 ViewModel，
     Fragment 那套 `by viewModel()` 在 Compose 里不可用
   - 全局面板 VM（`MangaXViewModel`）必须用 `viewModelStoreOwner = BaseViewModelStore` 取，
     否则和 `MainActivity.mMangaXVm` 不是同一个实例，公告 / 更新事件收不到
2. **首页**（已完成）：`HomeFragment` 的逻辑搬进 `HomeRoute`，`NavHost("home")` 调 `HomeScreen`；
   页面状态（刷新 / 错误标记）留在 Composable 的 `remember`，`HomeViewModel` 只负责数据与意图
3. **发现 / 书架 / 番剧**（已完成）：`DiscoverComicRoute`、`DiscoverNovelRoute`、`BookshelfRoute`、
   `AnimeRoute`。要点：
   - 分页流在 Route 层 `collectAsLazyPagingItems()`，列表宿主只负责渲染。不要沿用 Fragment 那套
     「列表宿主把刷新入口 / 条目数写回宿主对象」的写法：回调写进 Compose 状态会在每次重组后
     生成新 lambda 再触发重组；条目数用 `var itemCount by remember { mutableStateOf(0) }` +
     `SideEffect` 同步，观察者在回包里读的是当前值（直接捕获局部 val 会永远读到进入时的 0）。
   - 抽屉「轻小说」入口不再走「先切漫画 Tab 再翻面」：新增目的地 `discover/novel`，底栏选中态
     用路由前缀匹配（`discover/` 共享 `discover` 项）。
   - `DiscoverNovelScreen` 的顶栏改为 `WindowInsets(0,0,0,0)`：状态栏内边距由外壳 Scaffold 统一给，
     原来它作为独立页面自己吃内边距。
4. **搜索**（已完成）：独立目的地 `search?tab=comic|novel|anime`，三个标签共用一页，
   关键词 / 标签 / 筛选都用 `rememberSaveable`，删掉了 `searchOpen` 页内状态
5. **详情 / 下载 / 历史 / 设置 / 我的**（已完成）：`ComicInfoRoute` / `NovelInfoRoute` /
   `DownloadManagerRoute` / `ComicDownloadRoute` / `NovelDownloadRoute` / `HistoryRoute` /
   `SettingsRoute` / `MineRoute` / `LoginRoute` / `RegisterRoute` / `TopicRoute` / `AnimeInfoRoute`
6. **返回键**（已完成）：抽屉打开先关抽屉；各二级目的地用 `BackHandler` 回上一页
7. **清理**（已基本完成）：
   - 已删：`BookStickyStack` / `BookCollapsingHeader` / `BookStickyBlock`（吸附的多轮中间实现）、
     旧 View 版 `DiscoverComicRoute` / `DiscoverNovelRoute`、搜索页排查开关 `SEARCH_DIAGNOSTICS`、
     小说详情页死代码 `downloadCurrentVolume()`、30 个旧页面 Fragment / `BookInfoViews` / `NovelActivity`、
     旧导航图 XML、`SmartRefreshLayout` 遗留布局与依赖、以及 `android.enableJetifier=true`（Crash 页改用 `enableEdgeToEdge`）
   - 待删：`AnimeDiscoverScreen` 内嵌的 `SearchLayer`（入口已改为独立搜索页，删除需联动调整 `AnimeViewModel` 的搜索分页流）与部分零散旧适配器/弹窗视图

## 四、每步的验收

- `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/build-user-apk.ps1` 编译通过
- 出包到 `D:\1`，装到实机验：能启动、能切 Tab、抽屉能开、宽屏有侧栏、返回正常
- 每步一个中文提交（`feat(workspace): …`）

## 五、构建环境（本机）

- 构建脚本：`scripts/build-user-apk.ps1`（内部 robocopy 到 `w/` 再构建，**不要**在仓库根直接跑 Gradle）
- 工具链：`.toolchain/jdk`、`.toolchain/gradle-home`、`.toolchain/sdk`；`TMP/TEMP` 必须指向 `.toolchain/tmp`
- 版本号：构建用 `1.0.1 (2)`，**出验证包不改 versionName/versionCode**
- 产物：`D:\1\cutmangax-1.0.1-user-arm64-v8a-<时间戳>.apk` + 无时间戳别名
- 联网拉依赖需走代理：`127.0.0.1:7890`（Gradle 代理已写进 `GRADLE_USER_HOME/gradle.properties`）
- git 走代理：`git -c http.proxy=http://127.0.0.1:7890 pull/push origin main`
- 提交身份：`OomikuoO <52987193+OomikuoO@users.noreply.github.com>`

## 六、已经踩过的坑（别重犯）

| 坑 | 现象 | 结论 |
| --- | --- | --- |
| 外壳用 ComposeView 嵌在 View 容器里 | `Size(2147483647 x 224)` 崩溃 | 必须在 Activity 层 `setContent` |
| `stickyHeader` 编译不过 | `Unresolved reference` | 需要 `@OptIn(ExperimentalFoundationApi::class)` |
| 意图只实现带 lambda 的重载 | `IllegalStateException: Please use an overloaded function with a lambda`（专题详情崩过） | `input(intent) { }` 不能省 lambda |
| 独立 Activity 里调用 `findNavController()` | `View ... does not have a NavController set`（小说详情从下载页进入时崩） | 已给 `navigate/navigateBack` 加回退 |
| 详情页整页滚动导致误触发下拉刷新 | 下滑变刷新 | Compose 列表不参与 View 嵌套滚动，需按状态开关刷新 |
| 行尾被 PowerShell 改成 CRLF | 整文件假 diff | 改文件时保留原行尾（仓库是 LF） |
| `w/` 是增量镜像，不删除源里已删的文件 | 仓库删掉的旧布局仍留在 `w/` 继续生成 binding，把死 import 掩盖成"能编译"；清理后 HEAD 直接报 `Unresolved reference` | 怀疑编译问题时先删 `w/` 里对应模块的目录再构建 |
| `ViewBinding { ComposeView(this) }` 的 SAM 写法 | 编译过、运行不崩，但整屏纯白 | SAM lambda 每次调用都 new 新实例：`setContentView` 挂上第一个，`initView` 里 `mBinding.root` 拿到第二个没挂载的实例，`setContent` 设在了不可见的 View 上。用 `lazy` 持有唯一 ComposeView，`getRoot()` 恒定返回它（提交 2a9f5cd） |

## 七、许可证注意

第三方项目的代码可能带 **GPL-3.0** 等传染性许可。可以参考它的**结构与写法思路**，**不要复制代码**，
否则本项目需要按 GPL-3.0 分发。

## 八、可复用资产

- 共享卡片：`lib_mangax/.../ui/compose/card/ComicListCard.kt`
- 详情页组件：`module_book/.../ui/compose/`（`BookCoverCard`、`BookMetaBlock`、`BookActionRow`、`BookDescBlock`、`BookTabRow`、`ChapterItemCard`、`CommentSheet`）
- 窗口分档：`lib_base/.../tools/extensions/WindowSizeClasses.kt`、`lib_mangax/.../MangaXAdaptive.kt`
- 构建脚本：`scripts/build-user-apk.ps1`
