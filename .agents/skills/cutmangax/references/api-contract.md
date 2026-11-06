# 接口契约

服务端主机与路径、请求头、签名、以及响应解析的三条容错路径都在这里。改动前先读对应源码，不要只信本文。

## 主机与路径

常量在 `lib_mangax/src/main/kotlin/com/crow/mangax/model/MangaXStrings.kt` 的 `URL` 对象。

- 允许的主机：`api.copy202602.com`、`api.manga2026.xyz`（`CANDIDATE_COPY_HOSTS`）。
  `URL.setCopyMangaUrl()` 只接受白名单内的主机；`URL.isUsableCopySite()` 做归一化后大小写不敏感比较。
- 动态站点列表来自 `/api/v3/system/network2`，回写走 `MangaXPreferencesConfig.saveCopyMangaSite()`。
- 路径常量直接以 `/api/v3/...` 开头，不含查询串的主机冲突参数。

## 请求头

`lib_mangax/.../model/MangaXPreferencesConfig.kt` 的 `_mCopyHeader` 是拷贝站点请求头，`_mHotHeader` 是番剧站点请求头。

字段与取值来源：

| 头 | 值 | 说明 |
| --- | --- | --- |
| `user-agent` | `CopyMangaSigner.SAFARI_UA` | 服务端按大小写敏感子串黑名单判定，不要改成 `Kotlin/...` 或 `COPY/...` |
| `platform` | `1` | 只有 `1` 全通；`3` 需要与旧 `version` 成对 |
| `version` | `CopyMangaSigner.CLIENT_VERSION` | 与 `platform` 成对，当前 `2025.08.08` |
| `authorization` | `Token <mCopyToken>` | 登录后由 `saveCopyToken()` 写入 |
| `region`、`webp`、`referer`、`accept`、`deviceinfo`、`device`、`umstring`、`pseudoid` | 见源码 | 实测均可保留 |
| `PmxApi` | `1` | 内部标记，由拦截器消费后删除，不会到达服务端 |

`source=copyApp`、`dt=<yyyy.MM.dd>` 会导致所有接口返回 `{"code":"error"}`，已移除。

远程下发头：`MainApplication.onCreate` 读取 `MangaXPreferencesConfig.readCopyHeader()`，按 `mRemoveKey` / `mAppendKey` 改写 `_mCopyHeader`。新增字段要同时评估这条覆盖路径。

## 签名

`lib_mangax/.../tools/digest/CopyMangaSigner.kt`：

- 密钥 = `APP_KEY_PREFIX + APP_BUILD_TIME`，共 32 字节。
- `X-Auth-Timestamp` 与 `tapString` 为 Unix 秒；`X-Auth-Signature` 是 `tapString` 的 HMAC-SHA256 小写十六进制。
- 三个头**必须逐请求生成**，在 `NetworkModule` 的 `addInterceptor` 的 `"1"` 分支注入；放进静态头表会导致时间戳过期。

`lib_mangax/.../tools/digest/DigestLib.cpp` 的签名与 CRC 校验已移除（重建包必然不匹配），`isDigest` 返回 `JNI_TRUE`；AES 私钥解密路径保留，因此 `libDigest.so` 仍是必需依赖。

## PmxApi 分支

`app/.../model/di/NetworkModule.kt` 的拦截器按请求头 `PmxApi` 分流：

| 值 | 行为 |
| --- | --- |
| `0` | 原样发出 |
| `1` | 注入签名头，把主机改写成 `URL.CopyManga`（或代理地址），补 `host` 头，移除 `PmxApi` 与 `x-api-key` |
| `2` | 主机改写为 `URL.HotManga` |
| `3` | 移除 `PmxApi`；`.apk` 路径套下载进度包装 |
| 其它/缺省 | 图片与直连请求；启用图片代理时加 `x-api-key` |

改主机或路径时只改这张表与 `URL` 常量，不要在业务代码里 `replace("api...")`。

## 响应解析

服务端会省略或显式置空模型声明为非空的成员。三条路径各有归属，改错位置会导致修复失效：

1. **模型默认值**：`lib_mangax`、`module_book` 等模块的 `resp` 数据类统一给默认值，例如
   `ComicInfoResp.mComic: ComicInfoResult? = null`、`Author.mName: String = ""`。
   新增数据类必须给默认值并标注 `@Serializable`；kotlinx.serialization 不提供默认值的属性视为必填，缺字段会直接抛 `MissingFieldException`。
2. **Retrofit 响应体**：`lib_mangax/.../network/okhttp/LenientJsonAdapter.kt` 的
   `LenientConverterFactory`。先按原样解析，失败后丢弃 null、用 `JsonTreeCoercer` 补齐缺失成员再重试一次。
3. **`toTypeEntity` 解析路径**（如 `MainHeaderResp`）：`lib_base/.../extensions/JsonExt.kt` 的
   `Any?.sanitiseJsonNulls()` 递归删除 null 成员，让默认值生效。

`JsonTreeCoercer` 通过构造参数上的 `@Json(name = ...)` 与字段注解两处取 JSON 名；给成员改名时要两处都核对。

## 已实测的服务端行为

2026-11 的探测结论（脚本不在本仓库，结论保留供排查）：

- `platform=1` + Safari UA + `version=2025.08.08`：`/api/v3/h5/homeIndex2` 等端点返回 `code=200`。
- 单独加 `source=copyApp` 或 `dt=<yyyy.MM.dd>`：所有端点返回 `code=error`。
- `platform=3` + `version=2.3.1`：返回 `code:210`（强制升级）。
- 路径里带 `?platform=3` 会与请求头冲突并触发 `code:210`，已移除。
- `X-Auth-*` 当前不被校验，但官方客户端始终发送，因此保留。
- `code:210` 也可能是服务端按时间窗口的概率性限流，与请求头无关。

## 常见故障定位

| 现象 | 先看 |
| --- | --- |
| 全站 `{"code":"error"}` | `_mCopyHeader` 是否被远程配置塞回 `source`/`dt`；UA 是否被改成 Kotlin/COPY |
| `code:210` | 路径是否残留 `platform=3`；`version` 与 `platform` 是否成对 |
| `JsonDataException: Required value ... missing` | 对应数据类是否缺默认值；是否需要 `JsonTreeCoercer` 补齐 |
| `JsonDataException: Non-null value ... was null` | 该成员是否应改可空，或让 null 丢弃逻辑覆盖到 |
| 图片 403/空 | 图片代理开关 `mApiImageProxyEnable` 与 `mApiSecret` 长度（≥20） |
