# cutmangax

以 [crowforkotlin/cutmangax-source](https://github.com/crowforkotlin/cutmangax-source) 为基准重建的拷贝漫画安卓客户端。
框架代码保留原样，只做「能编译 + 能连上当前服务端 + 应用名改为 cutmangax」这三类必要改动。

- 基准仓库：`https://github.com/crowforkotlin/cutmangax-source`
- 基准提交：`34d8c43506c8422b912ab7a13e2216f3fff61550`（`refs/heads/main`）
- 工作副本：`C:\Users\34632\Desktop\qwe\cutmangax-source`

---

## 一、产物

| 项 | 值 |
| --- | --- |
| 包名 | `com.crow.cutmangax` |
| 应用名 | `cutmangax`（debug 变体显示 `cutmangax\ndebug`） |
| versionCode / versionName | 217 / `2.1.1-fix-6` |
| minSdk / targetSdk / compileSdk | 23 / 33 / 34 |
| ABI | `arm64-v8a`（原项目同时出 x86/x86_64/armeabi-v7a，本次只出 arm64） |
| 打包的原生库 | `libChineseConverter.so`（OpenCC 简繁转换）、`libDigest.so`、`libmmkv.so`、`libdatastore_shared_counter.so`、`libandroidx.graphics.path.so` |

debug：
`app/build/outputs/apk/online/debug/cutmangax-2.1.1-fix-6-online-arm64-v8a-debug.apk`
release：
`app/build/outputs/apk/online/release/`

（架构看 release 输出目录的实际文件名。）

---

## 二、为什么需要改动

`cutmangax-source` 的默认配置针对的是 2024 年前后的服务端状态，对当前
`api.copy202602.com` 会产生三类可复现的失败，全部用实测定位：

### 2.1 请求头被业务层拒绝（`{"code":"error"}`）

原 `_mCopyHeader` 含这些字段：

```
user-agent: COPY/2.3.1     platform: 3     source: copyApp
referer: com.copymanga.app-2.3.1           version: 2.3.1
dt: <yyyy.MM.dd>           x-api-key: ""
umstring / pseudoid / deviceinfo / device / webp / accept / region / authorization
```

用一个「已知可用基线 + 逐个加字段」的对照实验
（`reverse-tooling/api-probes/header_isolate.py`）测出：

| 加上的字段 | `/api/v3/h5/homeIndex2` 结果 |
| --- | --- |
| （仅基线：Safari UA + platform=1 + version=2025.08.08） | `code=200` |
| `source=copyApp` | **`error`** |
| `dt=<yyyy.MM.dd>` | **`error`** |
| `user-agent=Kotlin/2.0.20 (kotlin:io)` | **`error`** |
| `platform=3` + `version=2.3.1` | **`code:210`**（强制升级） |
| `user-agent=COPY/2.3.1` | `code=200` |
| `authorization=Token `（空）、`region=1`、`webp=1`、`referer=com.copymanga.app-2.5.0`、`accept=*/*`、`deviceinfo`、`device`、`x-api-key=""`、`umstring`、`pseudoid` | 全部 `code=200` |

结论与逆向包 `02_接口Header需求清单.md` 的规则一致：UA 黑名单是区分大小写的子串匹配，
`platform` 是接口白名单且只有 `1` 全通。

### 2.2 签名

原客户端依赖 `libDigest.so`（JNI）计算请求签名。逆向包把签名算法完全还原：

- 密钥不硬编码在 so 里，来自明文资源 `assets/flutter_assets/.env`，由 dotenv 插值拼成 32 字节；
- 签名函数是 `libapp.so` 中**唯一**加载 `X-Auth-Timestamp` / `X-Auth-Signature` 的函数（入口 `0x308ac4`）；
- `0x308adc` 两次 `sdiv /1000` → 时间戳为 Unix 秒；
- `0x308c58` 分配 HMAC 上下文、`0x6a31a4` 播种 SHA-256 IV → 摘要是 SHA-256（SHA-512 独有低位字在 so 中计数为 0）；
- 输出是小写十六进制而非 base64。

本次把它实现为纯 Kotlin `CopyMangaSigner`，与框架原有的 `libDigest.so` 并存
（`libDigest.so` 仍用于解密远程下发的 RSA 私钥）。

### 2.3 路径里的 `platform=3` 查询参数

`MangaXStrings.URL` 里 6 个路径写成 `...?platform=3`。查询参数与请求头的
`platform: 1` 冲突，实测必然触发 `code:210`。全部 6 处已移除。

### 2.4 原生防篡改代码会在启动时杀死进程

`lib_mangax/src/main/jni/digest/DigestLib.cpp` 的三个导出函数（`getDigestA`、
`getDigestB`、`isDigest`）在返回前都做同一件事：

```cpp
jint app_sign     = std::stoi(Base64Util::base64_decodestring(app_signature_hash_code_string));
jlong app_dex_crc = std::stoll(Base64Util::base64_decodestring(app_dex_crc_string));
bool isDigest = (check_signature(env, instance, context, app_sign) == 1)
                && getCrc(env, instance, context) == app_dex_crc;
if (!isDigest) { int *ptr = nullptr; *ptr = 1; }   // 故意空指针写 → SIGSEGV
```

硬编码期望值在 `DigestSignature.h`：

```
app_packageName         = "com.crow.pastemanga"
app_signature_hash_code = -566025696      (LTU2NjAyNTY5Ng)
app_dex_crc             = 1812646246      (MTgxMjY0NjI0Ng)
```

`MainApplication.onCreate` 会调用 `Digest.initialize(this)` → `isDigest(...)`，
所以自签名、包名已改、classes.dex 已重新生成的 APK **一定会在启动时崩溃**。
（顺带核对：官方 3.0.9 客户端 `classes.dex` 的 CRC 是 `-95162705`，与该硬编码值无关。）

处理方式：删除三处校验与三处故意崩溃，JNI 符号名不变，
`Digest.getDigestA/getDigestB/isDigest` 仍可正常解析；`isDigest` 改为返回 `JNI_TRUE`，
并在注释里说明校验改由 Kotlin 侧负责。这样 `MainService` 的
AES 解密路径仍然可用，远程更新提示与公告弹窗不需要额外改动。
脚本：`reverse-tooling/local-env/patch_digest_native.py`。

---

## 三、实际改动清单

脚本可复现：`reverse-tooling/local-env/rename_package.py`、`patch_framework.py`、`rename_app.py`。

| 文件 | 改动 |
| --- | --- |
| `buildSrc/src/main/kotlin/AppConfigs.kt` | `application_id` → `com.crow.cutmangax` |
| `lib_base/src/main/res/values/strings.xml` | `base_app_name` → `cutmangax` |
| `lib_base/src/debug/res/values/strings.xml` | 同上（debug 变体） |
| `app/build.gradle.kts` | `archivesBaseName` → `cutmangax-$versionName`；ABI splits 只保留 `arm64-v8a` |
| `lib_mangax/build.gradle.kts` | ABI splits 只保留 `arm64-v8a` |
| `lib_mangax/.../model/MangaXStrings.kt` | `CopyManga01` → `api.copy202602.com`；`CopyManga02` → `api.manga2026.xyz`；移除 6 处 `?platform=3` |
| `lib_mangax/.../model/MangaXPreferencesConfig.kt` | `_mCopyHeader`：UA → Safari；`platform` → `1`；`version` → `2025.08.08`；`referer` → `com.copymanga.app-2.5.0`；**删除** `source` 与 `dt` |
| `lib_mangax/.../tools/digest/CopyMangaSigner.kt` | **新增**。纯 Kotlin 的 HMAC-SHA256 签名、tapString、MD5、密钥常量 |
| `app/.../model/di/NetworkModule.kt` | 在 `PmxApi=1` 分支进入前注入 `X-Auth-Timestamp` / `tapString` / `X-Auth-Signature`（时间戳必须每请求新鲜，不能放进静态头表） |
| `app/src/main/kotlin/com/crow/pastemanga/**` → `com/crow/cutmangax/**` | 包名迁移（20 个文件），同步修正 `app_fragment_main.xml`、`app_nav_main_activity.xml` 里的全限定类名 |
| `lib_mangax/src/main/jni/digest/DigestLib.cpp` | 删除三处签名/CRC 校验与三处故意空指针写（见 §2.4），`isDigest` 返回 `JNI_TRUE` |
| `app/proguard-rules.pro` | 新增 `-keep class com.crow.mangax.tools.digest.CopyMangaSigner { *; }` |
| `local.properties` | 新增本机 `sdk.dir` 与签名配置（见下） |

原始文件备份：`app/build.gradle.kts.orig`、`lib_mangax/build.gradle.kts.orig`。

### 3.1 本地签名配置

`app/build.gradle.kts` 的 `signingConfigs.release` 从 `local.properties` 读密钥：

```properties
sdk.dir=C\:\\Users\\34632\\Desktop\\qwe\\.tools\\android-sdk
key.path=C\:\\Users\\34632\\Desktop\\qwe\\cutmangax-source\\cutmangax.keystore
key.store.password=cutmangax
key.password=cutmangax
key.alias=cutmangax
```

keystore 由 `keytool` 生成（PKCS12、RSA 2048、有效期 10000 天）。这只是本地自签，用于安装验证。

---

## 四、构建环境与步骤

| 组件 | 版本 | 说明 |
| --- | --- | --- |
| JDK | 17 | 本机 `java` 默认指向 JDK 23，与 Gradle 8.9 不兼容，必须显式设置 `JAVA_HOME` |
| Gradle | 8.9 | |
| AGP | 8.6.1 | 项目自带 `gradle/app.versions.toml` |
| Kotlin | 2.0.0 | |
| NDK | 23.2.8568313 | 项目 `AppConfigs.ndk_version` 指定 |
| CMake | 3.22.1 | |
| Android SDK | platforms;android-34、build-tools;34.0.0、platform-tools | |

### 4.1 OpenCC 子模块

`lib_mangax` 通过 CMake 把 OpenCC 编成静态库再链进 `libChineseConverter.so`。
仓库里的 `lib_mangax/src/main/jni/chinese_convert/OpenCC` 是空目录，必须补齐：

1. 取 **OpenCC `ver.1.1.6` 标签**（不要用 master，master 的
   `deps` 里是 `marisa-0.3.1`，而 `CMakeLists.txt` 引用的是 `marisa-0.2.6` 与
   `darts-clone-0.32`，路径对不上）：

   ```
   https://github.com/BYVoid/OpenCC/archive/refs/tags/ver.1.1.6.zip
   ```

2. 解压到 `lib_mangax/src/main/jni/chinese_convert/OpenCC`；
3. 把 `deps/darts-clone` 改名为 `deps/darts-clone-0.32`；
4. 删除 `OpenCC/src/Common.hpp` 里的 `#include "opencc_config.h"`
   （该头文件只有在把 OpenCC 当顶层 CMake 工程时才生成）。

### 4.2 构建命令

```bash
export JAVA_HOME="C:/Program Files/Java/jdk-17"
export ANDROID_HOME="<sdk>"
cd cutmangax-source
gradle :app:assembleOnlineDebug      # 或 :app:assembleOnlineRelease
```

本机实测：debug 构建成功；release 构建见 `reverse-tooling/build-logs/cutmangax-release.log`。

---

## 五、接口契约验证

`reverse-tooling/api-probes/cutmangax_contract_check.py` 按**改动后的完整请求头**
逐条请求 `https://api.copy202602.com`，2026-11-04 实测：

| 用例 | 路径 | 结果 |
| --- | --- | --- |
| home | `/api/v3/h5/homeIndex2` | 200 / code=200 |
| comics | `/api/v3/comics?free_type=1&ordering=-datetime_updated` | 200 / code=200 |
| newest | `/api/v3/update/newest` | 200 / code=200 |
| ranks | `/api/v3/ranks` | 200 / code=200 |
| topics | `/api/v3/topics` | 200 / code=200 |
| filterTags | `/api/v3/h5/filter/comic/tags?type=1` | 200 / code=200 |
| search | `/api/v3/search/comic?q=ELDEN` | 200 / code=200 |
| detail | `/api/v3/comic2/{pw}` | 200 / code=200 |
| comicQuery | `/api/v3/comic2/{pw}/query` | 200 / code=200 |
| chapters | `/api/v3/comic/{pw}/group/default/chapters` | 200 / code=200 |
| chapterImages | `/api/v3/comic/{pw}/chapter/{uuid}` | 200 / code=200 |
| chapterImages2 | `/api/v3/comic/{pw}/chapter2/{uuid}` | 200 / code=200 |
| network2 | `/api/v3/system/network2` | 200 / code=200 |
| appVersion | `/api/v3/system/appVersion/last` | 200 / code=200 |
| systemConfig | `/api/v3/system/config/2020/3` | 200 / code=200 |
| memberInfo | `/api/v3/member/info` | 401（未登录，符合预期） |

签名交叉验证：对同一时间戳 `1791799353`，JVM 侧
`reverse-tooling/local-env/sig_verify/SigVerify.java` 与逆向包
`copymanga_rea/app/copymanga_crypto/copymanga_crypto.py` 得到相同摘要
`13c903f18488add355696bbfd5a6d21e1a36d49d646249ef84dcc4fc22fff986`。

---

## 六、逆向包提供了什么

`copymanga_rea/app/`（对官方 `copymanga.release_20260622_3.0.9.apk` 的静态分析）：

| 产物 | 结论 | 用在本项目哪里 |
| --- | --- | --- |
| `ex/assets/flutter_assets/.env` | 32 字节密钥由明文资源插值得到 | `CopyMangaSigner.APP_KEY_VALUE` |
| `01_逆向KEY的完整流程.md` | 签名入口 `0x308ac4`、HMAC、SHA-256、秒级时间戳、小写 hex | `CopyMangaSigner.sign()` |
| `02_接口Header需求清单.md` | `platform` 与 `version` 必须成对；`platform=1` 全通；UA 黑名单区分大小写；`X-Auth-*` 服务端当前不校验但客户端照发 | `MangaXPreferencesConfig._mCopyHeader` + `NetworkModule` 注入 |
| `blutter_out/pp.txt` | 85 条 `/api/v3/**` 路径字面量 | 与 `MangaXStrings.URL` 交叉核对 |

逆向出的路径集合与 `MangaXStrings.URL` 完全一致（含 `/api/v3/comic2/`、
`/api/v3/comic/.../chapter2/`、`/api/v3/h5/filter/comic/tags`、`/api/v3/roasts` 等）。

---

## 七、已知限制

1. **只出 `arm64-v8a`**。原项目的 ABI splits 含 4 个架构，OpenCC 的 4 架构 NDK 编译耗时过长，
   本次只保留 arm64。要恢复 4 架构：把 `app/build.gradle.kts` 与 `lib_mangax/build.gradle.kts`
   里的 `include("arm64-v8a")` 改回 `include("x86", "x86_64", "armeabi-v7a", "arm64-v8a")`。
2. **未在设备上运行**。验证到「编译通过 + 原生库打包 + 按完整请求头的接口实测」为止，
   未执行 `adb install`，未点过界面。
3. **登录未用真实账号验证**。框架的登录逻辑是
   `Base64("$password-$salt")` + `salt = Random.nextInt(10000)`，与官方客户端的提交形状一致，
   但没有可用凭据做端到端登录。
4. **远程下发的头配置可能覆盖本次改动**。`MainApplication` 启动时会拉取远程
   `copyHeader` 并 `append/remove` 到 `_mCopyHeader`。如果远程配置重新塞回
   `source=copyApp` 或 `dt`，请求会再次被拒。`MainHeaderResp` 的加载点在
   `MainApplication.onCreate` 的 `readCopyHeader()` 分支。
5. **服务端 `code:210` 仍有概率出现**。该错误是服务端按时间窗口的概率性限流，
   与请求头无关；`02` 文档 §三 的对照实验也确认 `X-Auth-*` 不是门禁。
6. **`version` 头固定为 `2025.08.08`**。`/api/v3/system/appVersion/last` 当前下发 `3.1.0`，
   若服务端收紧 `version` 校验，需要同步调整 `CopyMangaSigner.CLIENT_VERSION`。

---

## 八、相关目录

| 路径 | 内容 |
| --- | --- |
| `../reverse-tooling/api-probes/` | 接口探测、头字段隔离实验、契约验证脚本 |
| `../reverse-tooling/build-logs/` | 各次构建的完整输出 |
| `../reverse-tooling/local-env/` | 三个改动脚本、签名交叉验证程序 |
| `../copymanga_rea/` | 逆向包解压内容（密钥、签名流程、blutter 产物、原始 APK） |
| `../.tools/` | 本机 Gradle 8.9、Android SDK/NDK/CMake、依赖缓存 |
