# 接口契约

服务端主机与路径、请求头、签名、以及响应解析的三条容错路径都在这里。改动前先读对应源码，不要只信本文。

## 主机与路径

常量在 `lib_mangax/src/main/kotlin/com/crow/mangax/model/MangaXStrings.kt` 的 `URL` 对象。

主机分成**两组**，不是主备关系。同一路径在两组上的行为不同，按接口职责分流：

| 组 | 白名单 | 提供 | 不提供 |
| --- | --- | --- | --- |
| 列表组 `api.*` | `api.copy202602.com`、`api.copy202601.com`、`api.copy-manga.com`、`api.copy2000.online`、`api.mangacopy.com` | 首页、列表、搜索、筛选项、专题、排行、推荐、小说、`member/*`、`roasts`、`comments` | 详情（`results: null`）、章节表（`total: 0`）、章节图片（`results: null`） |
| 详情组 `mapi.*` | `mapi.elfgjfghkk.club`、`mapi.fgjfghkkcenter.club`、`mapi.fgjfghkk.club`、`mapi.hotmangasg.com`、`mapi.hotmangasd.com`、`mapi.hotmangasf.com` | 详情（`comic`+`groups`）、章节表、章节图片、`query` | 首页（HTML）、小说、`member` 下的路径（HTML） |

2026-11-17 实测依据：

- 在 `api.*` 上抽查 6 个作品，`/api/v3/comic2/{pw}` 全部 `results: null`，
  章节表 `total: 0`，章节图片 `results: null`；同一 `path_word` 在 `mapi.*` 上结构完整。
- `api.manga2026.xyz` 是详情组的别名，`/api/v3/h5/homeIndex2` 与小说路径返回 HTML，
  所以它**不在**列表组白名单里。
- 六个 `mapi.*` 内容一致，冷启动偶发返回裸 `error`（非 JSON），重试即恢复。

常量与读取方式：

- `URL.CANDIDATE_COPY_HOSTS` / `URL.CANDIDATE_COPY_DETAIL_HOSTS` 是两张**回退**列表：
  远程列表全部探不通时按顺序试它们，不是远程地址的准入白名单。
- `URL.setCopyMangaUrl` 与 `setCopyDetailUrl` 只做**语法**校验
  （`CopySiteResolver.isValidHost`），真正的准入判断是 `CopySiteResolver.resolve`
  的探测：该主机 `/api/v3/system/network2` 是否返回带 `code` 的 JSON 对象。
  白名单化的旧实现让远程配置永远改不了站点，服务端换域名只能发版。
- `URL.CopyManga`（列表）与 `URL.CopyMangaDetail`（详情）是两个变量，
  偏好项分别是 `mCopyMangaSite` 与 `mCopyDetailSite`。**不要合并**：
  合并会把详情请求打到只提供列表的主机上。
- 动态站点列表仍来自 `/api/v3/system/network2`，回写走 `saveCopyMangaSite()`。
- 路径常量直接以 `/api/v3/...` 开头，不含查询串的主机冲突参数。

探测头必须带全 `user-agent` + `platform` + `version` + `accept` + `webp`：
2026-11-17 实测 `mapi.*` 缺 `webp` 即返回裸 `error`，
少任何一个必需头都会让所有详情主机被判死、`URL.CopyMangaDetail` 永远停在旧值。

## 请求头

`lib_mangax/.../model/MangaXPreferencesConfig.kt` 的 `_mCopyHeader` 是列表组请求头；
`mCopyDetailHeader` 是它的派生副本（只把 `PmxApi` 换成 `4`），**不要**再维护第二张可变表——
`region`、`authorization`、远程头补丁都只改 `_mCopyHeader` 一处。`_mHotHeader` 是番剧站点请求头。

字段与取值来源：

| 头 | 值 | 说明 |
| --- | --- | --- |
| `user-agent` | `CopyMangaSigner.SAFARI_UA` | 浏览器串。实测 `COPY/3.1.1`、Android Chrome 串也能通过 |
| `platform` | `1` | 见下节。`platform: 3` 会让首页区块全空 |
| `version` | `CopyMangaSigner.CLIENT_VERSION` | 当前 `3.1.1`（官方 `appVersion/last` 下发值） |
| `referer` | `com.copymanga.app-3.1.1` | 与 `version` 成对；实测可省略，保留为贴合官方包 |
| `accept` | `*/*` | **mapi 侧的必需头**，缺失返回裸 `error` |
| `webp` | `1` | **mapi 侧的必需头**。是否真的切成 WebP 取决于 UA，见下 |
| `authorization` | `Token <mCopyToken>` | 登录后由 `saveCopyToken()` 写入 |
| `region`、`deviceinfo`、`device`、`umstring`、`pseudoid` | 见源码 | 不参与判定，保留为贴合官方包 |
| `PmxApi` | `1` / `4` | 内部标记，由拦截器消费后删除，不会到达服务端 |

2026-11-17 二分结果：`mapi.*` 上 **`accept` + `platform` + `version` + `webp` 缺一不可**，
少任何一个都返回 HTTP 200 + 裸字符串 `error`（不是 JSON）。`api.*` 侧宽松得多，
但两组共用同一份头表，所以这四项必须同时存在于默认头里。

### webp 与 UA 的耦合

图片 URL 末段的格式由 `webp` 决定，但只有在 UA 不被识别为"不支持 webp 的浏览器"时才生效：

| UA | `webp: 0` | `webp: 1` |
| --- | --- | --- |
| `COPY/3.1.1` | `.jpg.h1500x.jpg` | `.jpg.h1500x.webp` |
| `Mozilla/5.0 (Linux; Android 14) Chrome/120 …` | `.jpg.h1500x.jpg` | `.jpg.h1500x.webp` |
| `CopyMangaSigner.SAFARI_UA`（iPhone Safari 串） | `.jpg.h1500x.jpg` | `.jpg.h1500x.jpg` |

Safari 串拿不到 webp：服务端按 UA 判能力，iPhone Safari 被视为不支持。
同一张图 `h1500x` 档实测 jpg 609,127 B / webp 537,312 B（省 12%），
且 webp 那侧是从图片域直取的 RIFF 字节，不是返回的 URL 写错。

当前默认 UA 是 Safari 串，因此实际拿 jpg。改成 `COPY/<version>` 或 Android Chrome 串
可以让 `webp: 1` 生效，但那会改变服务端对整站的判定，换之前要重跑上面的头矩阵。

`source=copyApp`、`dt=<yyyy.MM.dd>` 会导致所有接口返回 `{"code":"error"}`，已移除。

### platform 与 version

2026-11-17 实测（列表组主机，`/api/v3/h5/homeIndex2`）：

| `platform` | `version` | 结果 |
| --- | --- | --- |
| `1` | `2025.08.08`、`2024.04.28`、`2.9.9`、`3.1.1` | `code:200`，`recComics.total=1491` |
| `2` | 任意 | 同 `1` |
| `3` | `3.1.1` / `3.0.9` | `code:200`，但 `banners`/`recComics`/`hotComics`/`newComics` 全为空 |
| `3` | `3.1.2` 及以上 | `code:210` 强制升级 |

`platform: 3` 是官方客户端当前使用的值，但它对首页做数据裁切，且版本窗口会随下发值上移。
`platform: 1` 在实测中拿到完整内容且不挑 `version`，因此**保持 `1`**。

远程下发头：`MainApplication.onCreate` 读取 `MangaXPreferencesConfig.readCopyHeader()`，
按 `mRemoveKey` / `mAppendKey` 改写 `_mCopyHeader`。新增字段要同时评估这条覆盖路径。

## 签名

`lib_mangax/.../tools/digest/CopyMangaSigner.kt`：

- 密钥 = `APP_KEY_PREFIX + APP_BUILD_TIME`，共 32 字节。
- `X-Auth-Timestamp` 与 `tapString` 为 Unix 秒；`X-Auth-Signature` 是 `tapString` 的 HMAC-SHA256 小写十六进制。
- 三个头**必须逐请求生成**，在 `NetworkModule` 的 `addInterceptor` 的 `"1"` / `"4"` 分支注入；
  放进静态头表会导致时间戳过期。
- 服务端当前不校验：同一请求"正确签名 / 错误签名 / 不带签名"返回完全一致。

`lib_mangax/.../tools/digest/DigestLib.cpp` 的签名与 CRC 校验已移除（重建包必然不匹配），
`isDigest` 返回 `JNI_TRUE`；AES 私钥解密路径保留，因此 `libDigest.so` 仍是必需依赖。

## PmxApi 分支

`app/.../model/di/NetworkModule.kt` 的拦截器按请求头 `PmxApi` 分流：

| 值 | 行为 |
| --- | --- |
| `0` | 原样发出 |
| `1` | 注入签名头，把主机改写成 `URL.CopyManga`（或代理地址），补 `host` 头，移除 `PmxApi` 与 `x-api-key` |
| `2` | 主机改写为 `URL.HotManga` |
| `3` | 移除 `PmxApi`；`.apk` 路径套下载进度包装 |
| `4` | 注入签名头，主机改写为 `URL.CopyMangaDetail`，移除 `PmxApi` 与 `x-api-key` |
| 其它/缺省 | 图片与直连请求；启用图片代理时加 `x-api-key` |

改主机或路径时只改这张表与 `URL` 常量，不要在业务代码里 `replace("api...")`。

## 分页上限

三个上限互不相同，且超限行为不一致，**不能只按一种方式处理**：

| 接口 | `limit` 上限 | 超限行为 | 不传 |
| --- | --- | --- | --- |
| `/api/v3/comics`、`/api/v3/books` | 50 | 静默截到 50，`code` 仍 200 | 20 |
| `/api/v3/search/comic`、`/api/v3/search/books` | 30 | `code:210` + "請確認輸入值小於或等於 30" | 20 |
| `/api/v3/topic/{pw}/contents` | 30 | `code:210` | 20 |
| `/api/v3/comic/{pw}/group/{g}/chapters` | 500 | `code:210` + "…小於或等於 500" | 20 |

静默截断比报错更危险：Paging 按请求条数推进 `offset`，被截掉的部分会被跳过，列表出现空洞。
因此三个上限都在仓库层收口：`HomeRepository.SEARCH_LIMIT_MAX` / `TOPIC_LIMIT_MAX`、
`DiscoverRepository.COMIC_LIMIT_MAX` / `NOVEL_LIMIT_MAX`、`BookRepository.CHAPTER_LIMIT_MAX`。

`offset` 超过 `total` 返回空 `list` 且 `total` 保持正确值。

## 详情与章节

`/api/v3/comic2/{pathWord}` 的 `results`：

```
comic{ name, path_word, alias, cover, brief, author[], popular,
       datetime_updated, last_chapter, free_type, region, reclass,
       males[], females[], parodies[], clubs[], channel, theme[],
       status, restrict, b_404, b_hidden, ban, close_comment, close_roast,
       seo_baidu, uuid }
groups{ "default": {path_word, count, name} }
is_lock, is_login, is_vip, is_mobile_bind, popular
```

`groups` 是对象而非数组，键即 `path_word`；`default` 应优先。

章节项：`uuid, name, index, count, size, ordered, prev, next, type, comic_id,
comic_path_word, group_id, group_path_word, datetime_created, news`。

章节图片 `/api/v3/comic/{pw}/chapter/{uuid}` 的 `results.chapter`：

```
uuid, name, index, size, ordered, prev, next, contents[{url}], count,
comic_id, comic_path_word, group_path_word, datetime_created, img_type?, is_long?
```

**没有 `words` 字段**（2026-11 实测）。`words` 是"这张图排第几"的索引表，
`ComicChapterLoader.createChapterPages` 曾直接 `words.zip(contents)`，
缺字段会得到空页面列表——整章渲染成占位图。现在缺字段时按 `0..n-1` 补齐。

`size` 与 `contents` 长度相等（实测 30 = 30）。游客与登录用户拿到同样的页数：
旧的 `chapter2download`（需 token）与 `chapter2`（游客 5 张试读）在详情组主机上都已 404，
已删除，不再按登录态分支。

图片 URL 形如 `https://ss.mangafunb.fun/s/{pathWord}/{seg}/{id}.jpg.h1500x.jpg`。
单字母子域与路径首段一致（`sm`↔`/m/`、`sw`↔`/w/`、`sz`↔`/z/`）。

服务端有两套尺寸档位前缀，**改写时必须都覆盖**（`getImageUrlByResolution`）：

| 前缀 | 出现位置 | 示例 |
| --- | --- | --- |
| `c800x` / `c1200x` / `c1500x` | 封面、列表图 | `.../cover/1672668771.jpg.c800x.jpg` |
| `h800x` / `h1200x` / `h1500x` | 章节图 | `.../1672668991030003.jpg.h1500x.jpg` |

只匹配 `c` 前缀会让漫画阅读器的分辨率设置完全不生效（章节图恒为服务端默认 `h1500x`）。
实测同一张图：`h800x` 149KB / `h1200x` 203KB / `h1500x` 203KB（原图档位），
`h2048x`、`h300x`、`c2048x`、`w1500x` 都是 404，所以档位只在 800/1200/1500 中取值，越界回退 1500。

`format` 随请求头 `webp` 切换（`1`→`webp`，`0`→`jpg`）。图片域不校验 UA、不接受 API 头，
也不要求 `platform`/`version`；三种档位在 `webp` 下都返回真实 WebP（RIFF）字节。

## 响应解析

服务端会省略或显式置空模型声明为非空的成员。三条路径各有归属，改错位置会导致修复失效：

1. **模型默认值**：`lib_mangax`、`module_book` 等模块的 `resp` 数据类统一给默认值，例如
   `ComicInfoResp.mComic: ComicInfoResult? = null`、`Author.mName: String = ""`。
   新增数据类必须给默认值并标注 `@Serializable`；kotlinx.serialization 不提供默认值的属性视为必填，缺字段会直接抛 `MissingFieldException`。
2. **Retrofit 响应体**：`lib_mangax/.../network/okhttp/LenientJsonAdapter.kt` 的
   `LenientConverterFactory`。先按原样解析，失败后丢弃 null、用 `JsonTreeCoercer` 补齐缺失成员再重试一次。
3. **`toTypeEntity` 解析路径**（如 `MainHeaderResp`）：`lib_base/.../extensions/JsonExt.kt` 的
   `Any?.sanitiseJsonNulls()` 递归删除 null 成员，让默认值生效。

`code` 可能是数字 `200` 或字符串 `"200"`；列表类接口的 `list`/`total` 也可能被发成字符串。
`/api/v3/comic2/{pw}` 在列表组主机上返回 `code:200` + `results:null`，要当作"该主机不提供详情"，
不是"作品不存在"；作品不存在是 `code:210` + "該作品已下架或已合并…"。

`JsonTreeCoercer` 通过构造参数上的 `@Json(name = ...)` 与字段注解两处取 JSON 名；给成员改名时要两处都核对。

## 已实测的服务端行为

2026-11-17 的探测结论（脚本不在本仓库，结论保留供排查）：

- `platform=1` + Safari UA：`homeIndex2`、`comics`、`search/comic`、`h5/filter/*`、
  `topics`、`ranks`、`recs`、`books`、`book/{pw}`、`roasts`、`comments` 全部 `code=200`。
- `/api/v3/recs` 必须带 `pos`（缺了返回 `code:210` "位置信息不能爲空"）；`pos=0` 返回空池。
- `member/*` 无 token 一律 401：`Authentication credentials were not provided.`
- 单独加 `source=copyApp` 或 `dt=<yyyy.MM.dd>`：所有端点返回 `code=error`。
- 路径里带 `?platform=3` 会与请求头冲突并触发 `code:210`，已从搜索接口移除。
- `X-Auth-*` 当前不被校验，但官方客户端始终发送，因此保留。
- `code:210` 也可能是服务端按时间窗口的概率性限流，与请求头无关；同日同 IP 多次请求后会自行恢复。

## 常见故障定位

| 现象 | 先看 |
| --- | --- |
| 全站 `{"code":"error"}` | `_mCopyHeader` 是否被远程配置塞回 `source`/`dt` |
| 首页区块全空但 `code` 是 200 | `platform` 是否被改成 `3` |
| 详情页空白、章节列表空 | 请求是否走了列表组主机（应为 `PmxApi=4` → `URL.CopyMangaDetail`） |
| 阅读器整章占位图 | 响应是否缺 `words`，`ComicChapterLoader` 的补齐逻辑是否被改动 |
| 列表出现空洞 | 分页 `limit` 是否超过静默截断上限（`/comics` 50） |
| `code:210` | 路径是否残留 `platform=3`；搜索 `limit` 是否 >30；章节 `limit` 是否 >500 |
| `JsonDataException: Required value ... missing` | 对应数据类是否缺默认值；是否需要 `JsonTreeCoercer` 补齐 |
| `JsonDataException: Non-null value ... was null` | 该成员是否应改可空，或让 null 丢弃逻辑覆盖到 |
| 图片 403/空 | 图片代理开关 `mApiImageProxyEnable` 与 `mApiSecret` 长度（≥20） |
