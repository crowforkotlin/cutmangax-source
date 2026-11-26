# 未完成项（待办清单）

> 由项目主人在 2026-11-13 整理，按此清单继续推进；完成一项就把这段删掉或标记完成。
> 本文档只记录“还没做完的功能”，不是变更日志。

> **当前优先级**：第〇节「阅读记录上传」马上要做，其余按各节顺序推进。


## 〇、马上要做：阅读记录上传

### 优先项

- 抓接口，保证阅读记录能上传到服务器；
- 登录后用服务器记录覆盖 / 清空本地记录，应用服务器记录；
- 保证继续阅读、书架 NEW 等依赖阅读进度的功能适配正常。
## 一、设置与外壳

1. **漫画 / 小说的设置项**还没做（阅读器偏好以外的详情 / 列表相关设置）。
2. ~~**侧滑栏（抽屉）的功能迁移**~~ **已完成**：主壳已移除侧滑栏，我的 / 下载 / 历史 / 设置已整合至右上角头像与设置中心。
3. **字体字号与样式自定义**（样式微调持续补充，字体清单与详情页缩放已可用）。

## 二、首页

4. **Banner 与专题系列的宽屏适配 / 宽屏设计**：现在只做了高度上限，宽屏下仍未按“紧凑多列”的版面重排。
5. **推荐漫画「更多」页的内容获取**：当前用 `recs` 接口分批（池子约 12 条）+ 去重，滚到底就没有了；需要能真正分页的接口（或改成榜单接口兜底）。

## 三、浏览 / 书架 / 番剧

6. ~~番剧页筛选与排序入口~~ **已完成**：番剧已并入浏览页的第三个 tab（`AnimeBrowsePane`），
   三行筛选为「类别 / 年份 / 排序 + 站点按钮」，站点选择与番剧账号初始化也在这个 tab 里；
   原番剧一级页与底栏入口已删除。

## 四、详情页

7. **番剧详情页与漫画 / 轻小说详情页统一**（版面、按钮行、标签行、简介区）。
8. ~~**番剧详情的 tag 可点击**~~ **已完成**：已新增 `ANIME_CATEGORY` 目的地与 `AnimeCategoryScreen` 支持按标签浏览与排序。
9. **漫画 / 小说的设置项**（同第 1 条，归一到一起做）。

## 五、下载

10. **下载功能整体需要完善（UI、接口、抽屉「下载」页、条目显示逻辑、以及整套关联链路）**。
    现状是各个零件都有，但成体系的部分没打磨：
    - 抽屉里的「下载」入口页面：只有基础列表，缺少与下载管理应有的信息组织（分组 / 进度 / 暂停 / 错误 / 存储占用等）；
    - 条目显示逻辑：`DownloadItemRow` 的几种状态（Idle / Selected / Downloaded / Downloading）与真实任务状态没有完全对齐，
      失败、取消、断点续传等情况的显示缺少明确口径；
    - 接口：下载相关请求的失败重试、限流、并发控制、断网行为没有统一处理；
    - 关联链路：下载任务与书架 / 详情页 / 离线阅读 / 阅读器之间的联动（下载后是否立刻可用、失败如何回到页面提示）需要串起来验证。
    建议先定义一张「下载状态机 + 各页面显示契约」，再统一 UI 与接口，不要在单点上补。

11. ~~**离线阅读功能不可用**：已验证的缺口是断网无法进「小说详情页」；需要 `NovelDownloadStore.readBookInfo` 公开 + 详情页 `offlineOnly` 分支，用本地卷 meta 重建详情与卷列表。~~ ✅ 已完成：`NovelDownloadStore` 补齐 `info.json` 与 `book.json` 读取/按书聚合；`NovelInfoRoute` / `NovelDownloadRoute` 支持 `offlineOnly` 与断网自动回退；下载管理页按书聚合轻小说并离线进详情。

## 六、阅读器（控件层已 Compose 化，底层待继续打磨）

12. ~~**阅读器未重构**~~ **部分完成**：漫画阅读器工具栏/设置面板（`reader/chrome/`）已迁移至 Compose 并启用，底层画布仍保留 Fragment + RecyclerView/ViewPager 实现。
13. ~~**小说阅读器没有控件**~~ **已完成**：`reader/novel/` 已重构为 Compose 版 `NovelReaderScreen`（含分页、目录、字号、主题与取色控件）。
14. **小说正文显示不全**（实测）：进入某卷某章时正文只到“章首划两下就到底”，
    只能靠「下一章」翻页；而同一份缓存再次打开、或先切到下一章再回来，正文又完整。
    已排除的两点：① `renderVolume` 的切片数据（`Volume.contents` 的 `startLines/endLines`）
    在下载 meta 里是完整的；② 首帧空白（已加 `recycler.post { notifyDataSetChanged() }` 缓解）。
    怀疑方向：`NovelTextRvAdapter` 用单 item 承载整章（`getItemCount()` 在 `mBody` 为空时返回 0），
    与 RecyclerView 测量 / 滚动恢复互相影响；也可能与阅读位置恢复（`mCurrentIndex`）错位有关。
15. **阅读位置记忆**与上述缺陷耦合：`NovelInfoRoute` 打开阅读器时固定传 `0`
    （原先误传 `volume.index` 导致「第 n 卷打开第 n 章」），
    真正的“续读位置”需要阅读器把进度写回 `MangaXChapterEntity` 后再读出来。
16. **漫画取页额度**：官方把下载次数限制加在 `chapter2download` 上，
    而阅读接口 `chapter2` 在登录态也只返回部分页（实测 5 页），
    所以「绕开官方下载额度」需要重新设计取图路径（章节页 HTML 或图片 CDN 直取），
    不属于改一个方法能解决的范围。

---

## 七、待修 Bug

### 17. 平板从条目详情返回后，列表位置偏移大约一个条目高度

**现象**：浏览页（漫画 / 轻小说）、书架页、番剧页都有。手机窄屏未观察到，平板横屏与竖屏都能复现。
**步骤**：平板滑到列表中段 → 点任意条目进详情 → 返回，画面相对离开时错开约一行
（原先只是“看起来像回滚”，实际是位置没落在原处）。

**当时观察到的事实**（供后续排查参考，未做最终结论）：

- 外壳在宽屏用 `NavigationRail`，二级页面隐藏导航栏时内容区尺寸会变化一次；
  把套壳改成常驻（不随页面显隐）的那一版，实测位置不再偏移，但详情页也会显示导航栏，
  体验上不可接受，因此该改法已撤回。
- 返回时目标页会重新组合，分页列表首帧 `itemCount` 为 0，此刻网格无法落到目标位置。
- 截图对比看，偏移量与一个条目高度接近，横屏竖屏都存在。

**尝试过的几种做法**（都留在 `git log` 里，代码中现有的是最后一种）：

| 做法 | 位置 |
| --- | --- |
| `rememberLazyGridState` / `rememberSaveable(saver = LazyGridState.Saver)` 保存状态 | 已回退 |
| 进程内记忆首个可见项 + `DisposableEffect` 保存 + `delay` 二次校正 | 已回退 |
| 数据回来后按条目标识（pathword / 数据 hash）`requestScrollToItem` 重定位 | 已替换 |
| 按“条目 + 滚动比例（offset / itemHeight）”重定位，并监听 `viewportSize` 变化 | 当前代码：`lib_mangax/src/main/kotlin/com/crow/mangax/tools/extensions/StabilizeGridScroll.kt`，接在浏览页两个 pane、书架页、番剧页 |

这几种做法在实机上都没有复现出“位置完全不变”的效果，但**不能据此认为思路无效** ——
更可能是实现没写对（例如恢复时机、offset 换算、与分页补齐 / 外壳动画的先后顺序），
排查时建议先确认以下几点再决定是否换方案：

1. 返回时目标页的实际组合顺序：`items` 何时由 0 变为 N，恢复调用发生在它之前还是之后；
2. 恢复时 `state.layoutInfo.visibleItemsInfo` 是否已有条目、`size.height` 是否正确；
3. 宽屏侧栏动画（`ChromeDuration = 260ms`）是否在恢复之后又改变了一次视口尺寸；
4. 分页流是否在返回时被重建（重建会清空已加载数据，位置自然就没了）；
5. 直接把“首个可见项”打印出来（index + key + offset），对比离开前与返回后的值，比按现象猜更可靠。

**若确认是结构性问题**，可以考虑把一级页面与二级页面拆成两层导航栈（一级层常驻、二级页面覆盖在上面），
让返回时列表根本不重建。注意：此前按两层栈实现过一版，引入了「tag 页返回重新加载」和
「从二级页返回直接跳回主页」两个回归，已整体回滚；重做时要一并处理返回键归属
（抽屉 > 二级栈 > 一级回起始页）。

**补充（2026-11-15）**：为这一问题引入的 StabilizeGridScroll 实测没有解决这里的偏移，反而带出了第 19 条（换排序后自动滚动）；
现在代码里靠 500ms 暂停窗口压住。结论是不要继续在这条路上叠补丁，按上面的结构方案重做。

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

### 19. 书架页换排序方式后，列表会自动滚动到「原来首屏那本书」的位置

**现象**（当前版本仍存在）：书架-轻小说页在某个排序下把书 A 排在首屏第一个；切换排序方式后，
列表会强行滚动，使 A 仍出现在视野里并落在某一栏的第一个（A 在新排序里排第 x 栏就下滚到第 x 栏，
在末尾则滑到底部）。漫画页同样有这段逻辑，但多数情况下不触发，看起来"正常"。

**原因**：这不是独立 bug，而是第 17 条（宽屏返回位置偏移）的补偿逻辑带来的副作用。
为修 17 引入的 `lib_mangax/.../tools/extensions/StabilizeGridScroll.kt` 会记住"首个可见条目"的标识，
在 `itemCount` / 视口尺寸变化后按标识重新定位；换排序属于"数据整体被换掉但条目还是那些"，
于是它忠实地把原来那本书滚回视野。漫画页之所以常常看不到，是因为记下的条目恰好不在新排序的首屏里、
反查失败而放弃了恢复——属于数据巧合，不是设计上避开了。

**当前代码里的临时处理**：`StabilizeGridScroll` 增加了 `resetKey`（书架页传 `sort|ascending`），
在 resetKey 变化后的 500ms 内既不记录也不恢复，用时间窗口把副作用压住。
这是补丁，不是机制：两个 tab 的行为仍不对称，且该稳定器对第 17 条本身实测无效。

**建议方向**：把这套补偿逻辑摘掉（浏览、书架、番剧三处调用 + `StabilizeGridScroll.kt` 一并删），
行为回到系统默认（`rememberLazyGridState` 内部就是 `rememberSaveable`）+ 换排序回顶部；
第 17 条按那里写的正经方案（两层导航栈 / 自研页面栈）再解，不要继续叠补丁。
注意：漫画与轻小说共用一个排序状态，切到漫画改排序再切回轻小说 tab 也会走同一条路径。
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

### 22. 书架 / 番剧 tab 下拉刷新没有可见反馈

现象：下拉刷新时只看到内容“白一下再重新出现”，没有下拉指示器或页内转圈；
漫画 / 轻小说 tab 有反馈。

已尝试：给 `PullToRefreshBox` 的 `isRefreshing` 加最短显示时长（350ms），无效。
待查方向：`PullToRefreshBox` 的 `onRefresh` 是否真的被触发（下拉手势是否被内层列表吃掉），
以及 `LazyPagingItems.refresh()` 是否让 `loadState.refresh` 真的经历 `Loading` 状态。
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
