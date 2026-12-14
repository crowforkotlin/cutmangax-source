# 未完成项（待办清单）

> 由项目主人在 2026-11-13 整理，按此清单继续推进；完成一项就把这段删掉或标记完成。
> 本文档只记录“还没做完的功能”，不是变更日志。

> **当前优先级**：第〇节「阅读记录上传」马上要做，其余按各节顺序推进。


## 〇、~~马上要做：阅读记录上传~~ **已完成**

- 阅读同步：参考官方 3.0.9 客户端分析，锁定 OkHttp `HTTP/1.1`（避免 HTTP/2 自动小写化 `X-Auth-*` 请求头），并在登录态阅读漫画（`ComicViewModel.syncReadProgressToServer` 触发 `/api/v3/comic/{pathword}/chapter2/{uuid}` on `api.*`）与离线缓存阅读轻小说（`BookViewModel.syncNovelReadProgress`）时同步记录阅读进度到服务端；
- 登录时保留本地进度。章节表按账号、类型和作品区分，书架切换账号后重读内存缓存。SettingsRoute 只清理当前账号的对应类型。
- ReadingSync 为登录账号保留每部作品最新的待同步章节或卷，网络错误时延迟重试，主界面恢复时再次处理未完成项。游客记录不上传。
- Room 4 → 5 只匹配唯一的同书同章页记录来确定漫画账号。其余无账号章节、旧版轻小说卷内位置和无账号备份章节归入游客。3 → 4 补零时间戳。更早的 1、2 版仍沿用旧版重建策略。

## 一、设置与外壳

1. ~~**漫画 / 小说的设置项**~~ **已完成**：`NovelSettingsScreen` 已补齐完整阅读与排版设置（翻页模式、双栏、点击/音量键翻页、滚动行数、字号、行距、段间距、页边距、首行缩进、对齐、主题），`ComicSettingsScreen` 新增「章节列表默认倒序」，`InterfaceSettingsScreen` 新增「列表网格列数」与「详情页字号」。
2. ~~**侧滑栏（抽屉）的功能迁移**~~ **已完成**：主壳已移除侧滑栏，我的 / 下载 / 历史 / 设置已整合至右上角头像与设置中心。
3. ~~**字体字号与样式自定义**~~ **已完成**：字体清单、详情页字号档位、网格列数及小说排版自定义已接通。

## 二、首页

4. ~~**Banner 与专题系列的宽屏适配 / 宽屏设计**~~ **已完成**：`HomeScreen.BannerHost` 在 `>= 600dp` 宽屏下按原图比例居中圆角展示并限制高度；`HomeBody.Topic` 在宽屏下改为紧凑双列卡片网格（同时 `Recommend` 改用 `snapshotFlow` 真正监听横向滚动触底预取）。
5. ~~**推荐漫画「更多」页的内容获取**~~ **已完成**：`HomeViewModel` 在 `/api/v3/recs` 推荐池耗尽后自动切换至 `/api/v3/comics?ordering=-popular` 真分页兜底并按 `pathWord` 去重；`RecommendRoute` 改用 `snapshotFlow` 监听滚动触底与稳定 `key`。

## 三、浏览 / 书架 / 番剧

6. ~~番剧页筛选与排序入口~~ **已完成**：番剧已并入浏览页的第三个 tab（`AnimeBrowsePane`），
   三行筛选为「类别 / 年份 / 排序 + 站点按钮」，站点选择与番剧账号初始化也在这个 tab 里；
   原番剧一级页与底栏入口已删除。

## 四、详情页

7. ~~**番剧详情页与漫画 / 轻小说详情页统一**~~ **已完成**：`AnimeInfoScreen` 新增 `>= 840dp` 宽屏左右双栏版式（左栏封面+元数据+按钮+标签+简介，右栏下拉刷新剧集网格），窄屏同步统一主色「开始观看」操作按钮与分隔线。
8. ~~**番剧详情的 tag 可点击**~~ **已完成**：已新增 `ANIME_CATEGORY` 目的地与 `AnimeCategoryScreen` 支持按标签浏览与排序。
9. ~~**漫画 / 小说的设置项**~~ **已完成**：同第 1 条，已在设置页与详情页接通。

## 五、下载

10. ~~**下载功能整体需要完善（UI、接口、抽屉「下载」页、条目显示逻辑、以及整套关联链路）**~~ **已完成**：已补齐下载队列状态机与失败重试/限流/离线分支、下载管理页按书聚合轻小说并支持查看缓存空间占用与一键清理、详情页已缓存标识与纯离线阅读链路。

11. ~~**离线阅读功能不可用**：已验证的缺口是断网无法进「小说详情页」；需要 `NovelDownloadStore.readBookInfo` 公开 + 详情页 `offlineOnly` 分支，用本地卷 meta 重建详情与卷列表。~~ ✅ 已完成：`NovelDownloadStore` 补齐 `info.json` 与 `book.json` 读取/按书聚合；`NovelInfoRoute` / `NovelDownloadRoute` 支持 `offlineOnly` 与断网自动回退；下载管理页按书聚合轻小说并离线进详情。

## 六、阅读器

12. ~~**阅读器未重构**~~ **已完成**：漫画阅读器控件层（`reader/chrome/`）与底层画布/手势缩放/评论弹层（`reader/canvas/`、`ComicActivity`）已全面重构为 Jetpack Compose 实现（覆盖条漫、经典单章、竖向翻页、横向单页 LTR/RTL、双列 LTR/RTL），并移除旧 Fragment / RecyclerView / SubsamplingScaleImageView / XML DrawerLayout 实现。
13. ~~**小说阅读器没有控件**~~ **已完成**：`reader/novel/` 已重构为 Compose 版 `NovelReaderScreen`（含分页、目录、字号、主题与取色控件）。
14. ~~**小说正文显示不全**~~ **已过时 / 已解决**：旧版 `NovelTextRvAdapter` 已移除，现由 Compose 版 `NovelReaderScreen` 直接渲染完整分段列表。
15. ~~**阅读位置记忆**~~ **已完成**：已实现 `NovelProgressStore`（MMKV 按 `pathword + volumeId` 保存并恢复滚动段位 / 逐页页码），`NovelInfoRoute` 与阅读器已联动 `mChapterEntity`。
16. ~~**漫画取页额度**~~ **已完成 / 已规避**：全量章节取图统一走 `mapi.*` 的 `/api/v3/comic/{pathword}/chapter/{uuid}`，不依赖 `chapter2download` 下载额度也不受 `chapter2` 5 页试读限制；同时 `NetworkModule` 已按官方客户端对齐 `HTTP/1.1` 请求头规范，`/chapter2/` 仅保留给登录态同步阅读记录使用。

---

## 七、待修 Bug

### 17. ~~平板从详情返回后，列表位置偏移大约一个条目高度~~ **已完成**

修复方式：`AppRoot` 已改为「一级页面常驻 + 二级全屏覆盖栈」两层架构：一级三个标签页与窄屏底栏 / 宽屏侧栏常驻保留，内容区宽高与组合树不随进入/退出二级页而销毁或缩放，彻底消除返回时的列表重排与位置漂移；系统返回键逐层回退二级栈，全部退出后恢复一级页（支持从非起始标签退回起始标签）。

### 18. 使用搜索后，详情页出现“请下载官方 app”提示且元数据获取失败

**现象**：

- 只要**使用过搜索**（不是“连续搜索”，第一次搜索就可能触发），之后进入条目详情页就会出现
  “请下载官方 app”的服务器提示，同时详情页元数据（`GetComicInfo` / `GetNovelInfo`）获取失败；
- **与是否登录无关**：未登录状态同样触发；
- 提示来自服务器返回，不是本地判定。

**目前的怀疑**（都还没验证，不要当成结论）：

- 更像**搜索接口本身出了问题**（接口变更、参数 / 签名不再被接受、返回体结构变化等），
  而不是单纯的频率限制；
- 也可能是搜索请求带上了不该带的头或参数，导致账号（或游客身份）被标记。

**相关代码位置**：

- 搜索接口常量：`lib_mangax/src/main/kotlin/com/crow/mangax/model/MangaXStrings.kt`
  的 `ComicSearch = "/api/v3/search/comic"`、`NovelSearch = "/api/v3/search/books"`、
  `HotManga_Search = "api/v3/search/cartoon?platform=1&free_type=1"`；
- 请求头与主机重写：`app/src/main/kotlin/com/crow/cutmangax/model/di/NetworkModule.kt`。

**待办方向**（方向未定，先取证）：

1. **重新抓取搜索接口**：对比实际请求（URL、query、请求头、签名）与官方 App 的差异，
   确认是接口变了、还是我们发的内容不对；
2. 用同一个账号 / 游客身份分别验证：搜索之后立刻请求详情接口，看是否必然失败、失败返回体的原文是什么；
3. 确认触发范围：只影响详情元数据，还是搜索、分类、下载等其它接口也一起异常；
4. 拿到证据后再决定是接口适配、参数修正、还是加节流 / 退避；
5. 界面上先把这类失败与普通网络错误区分开（现在只显示“下载官方 app”，用户无法判断发生了什么）。

**2026-11-17 取证结论**：根因是**主机错配**，与搜索无关。

- 详情/章节路径在 `api.*` 上恒返回 `code:210` +「請到官網更新最新APP…」，
  与是否先搜索、是否登录、请求头组合都无关（同一天内重复请求结果一致）；
- 同一 `path_word` 走 `mapi.*` 返回 `code:200` 与完整 `comic`/`groups`；
- 因此"用过搜索才坏"只是巧合：用户通常在搜索之后才点进详情页，实际是每次点详情都会失败；
- 已按主机分组修复（`PmxApi=4` → `URL.CopyMangaDetail`），详情/章节/图片不再走列表主机。
  复测顺序「搜索 → 详情 → 小说搜索 → 小说详情」全部 `code:200`。

**仍待验证**：`GetNovelInfo` 在详情组主机上返回 HTML，小说走列表主机是正确的；
若将来出现"小说详情失败"，先查列表主机白名单，而不是复用详情组。

### 19. ~~书架页换排序方式后，列表会自动滚动到「原来首屏那本书」的位置~~ **已完成**

修复方式：已删除 `StabilizeGridScroll.kt` 并移除书架页与浏览页的全部调用（顺带清理 `AppRoot.kt` 残留注释）；切换排序或筛选时直接 `scrollToItem(0)` 回到顶部，从详情页返回保留 `rememberLazyGridState` 原生位置。
### 21. ~~登录后顶栏头像要进过「个人信息」页才更新~~ **已修复**

修复方式：`MineIntent.GetMineInfo` 的 dispatcher 是空实现，真正拉账号信息的是
`MineIntent.GetAccountUpdateInfo`。登录成功后补发这个意图，回包成功时调用
`MangaXViewModel.reloadAccount()`（优先读数据库账号）把带头像的账号写回 `mAccount`。

现象：登录 / 注册成功后回到一级页面，顶栏仍显示默认头像（`base_icon_app`）或旧头像；
进一次「个人信息」页（会拉一次账号信息）再返回，头像才变成真实头像。

已经查到的链路：

- `LoginRoute` / `RegisterRoute` 成功后调用 `globalVm.updateAccount(account)`（同一个
  `BaseViewModelStore` 实例），它写 token / 用户名偏好，并把账号写进
  `copymanga_account_table`（`mMineDao.updateAccount`）；
- `AppRoot` 的 `account` 来自 `MangaXViewModel.mAccount`，`rememberAvatar(account?.mIcon)`
  再异步加载头像；
- 已尝试：`AppRoot` 在路由变化时调用 `MangaXViewModel.reloadAccount()`，且该函数已改为
  优先读数据库账号（`mMineDao.findAccount`）、再退回 DataStore。**仍未生效**。

待查方向：① 登录成功后 `mAccount` 的 `mIcon` 是否为空（登录回包可能不带头像地址，
要再请求账号信息才有）；② `rememberAvatar`/`loadIcon` 是否依赖某个在「个人信息」页
才被初始化的东西；③ 在 `updateAccount` 与 `reloadAccount` 临时打日志对比 `mIcon` 值。

### 22. ~~书架 / 番剧 tab 下拉刷新没有可见反馈~~ **已完成**

修复方式：书架页与番剧浏览页下拉刷新不再直接重建 `Pager` 流（避免列表瞬间清零白闪及 `loadState.refresh` 复位），改为调用现有 `LazyPagingItems.refresh()` 并用 `snapshotFlow` 等待 `Loading` 结束且保证最短可见反馈时长。
### 23. ~~番剧详情页的 tag 可点击（做到与漫画 / 轻小说一致）~~ **已完成**

漫画 / 轻小说的做法：详情页点 tag → `AppRoot` 里 `navigate("category/comic?...theme=<pathword>&title=<名字>")`
→ 打开独立的分类结果页（`CategoryRoute`），返回即回详情页。

番剧目前没有对应的分类页，需要补一套同构的东西：

1. `AppRoute` 增加 `ANIME_CATEGORY`（route + pattern + `theme` / `title` 两个参数）；
2. `AnimeInfoScreen` 的 `ThemeTag` 加 `clickable`，`AnimeInfoRoute` 透传 `onThemeClick(themeName, pathWord)`
   （`Cartoon.theme` 里已经有 `path_word`）；
3. `AppRoot` 注册 `ANIME_CATEGORY` 目的地，`AnimeInfoRoute` 的 tag 点击走 `navigate(...)`；
4. 新建 `AnimeCategoryScreen`：顶栏显示 tag 名 + 返回；列表复用 `AnimeBrowsePane` 里抽出的结果列表，
   固定 `theme = 传入的 path_word`，保留排序（年份可选）；
5. `AnimeService.getAnimHome` 的 `theme` 参数已就绪，`AnimeViewModel.setTheme` + 分页源可直接用。

注意：不要用"切回浏览页 tab 并预选类别"的做法 —— 那会覆盖用户在浏览页选的筛选，返回语义也不清楚。
## 附：已完成但容易被误认为未完成的

- 详情页两层吸附（按钮常驻 + 标签停在下方）、旋屏错位修复；
- 浏览页合并漫画 / 轻小说、筛选 chips 与排序；
- **浏览页轻小说的类别标签已生效**：`NovelPane.apply()` → `vm.setNovelTheme` → `repository.getNovelHome(theme)`（原“只有全部”一条已完成）；
- 详情页标签切换缓存（分组 / 分段切回不再请求）；
- **背景已引入主题表面色层次**：`MangaXPalette` 的 surface 系列按种子色着色（原「只有纯白 / 纯黑」一条已完成）；
- **浏览页漫画 / 小说的 tag 可点击**，跳到分类页并支持排序（番剧详情仍未做，见第 8 条）；
- **书架页已按浏览页重做**：顶栏「书架 + 搜索」、漫画 / 小说左右标签页、排序行（更新时间 / 收藏时间 / 阅读时间 + 升降序）、
  两个标签页都用自适应网格；
- **下载页已统一**：漫画与小说下载页同一套顶栏 / 标签 / 条目，`DownloadItemRow` 用 `Downloading(fraction)` 显示进度
  （功能层面的完善见第 10 条）；
- 小说按卷下载页（与漫画下载页同版式）；
- 小说阅读器缓存优先（断网可读已缓存卷）；
- 首页推荐横滑 + 「更多」页。
