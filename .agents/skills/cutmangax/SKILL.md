---
name: cutmangax
description: 维护 cutmangax 安卓客户端（Kotlin、Compose、Koin、kotlinx.serialization、OkHttp，含 OpenCC JNI 与 NDK/CMake 原生构建）。适用于修改模块代码、修复接口契约与请求签名、调整简繁转换、升级依赖或对齐 16 KB 页大小、编写或审查本仓库注释时。
metadata:
  author: cutmangax
  version: "1.0"
---

# cutmangax 仓库技能

适用于本仓库的所有改动。下文路径相对仓库根目录。

## 执行策略

默认只做实现，不跑校验。用户要求「实现 / 修复 / 重构 / 按计划执行」不构成运行 Gradle、Lint、类型检查、单元测试、打包、`adb`、NDK/CMake 构建或屏幕截图等操作的授权。只有用户明确点名某条命令或某个校验范围时才执行，且不扩大范围。

阅读文件、搜索代码、`git status` / `git diff` 属于实现所需的检查，不算校验。最终回复须把「实现状态」与「校验状态」分开写，未运行的项写「未运行」并给出带工作目录的命令。

## 禁止模拟器

**不创建、不启动、不重启模拟器**（`emulator -avd`、`avdmanager create`、Android Studio 的 AVD 启动、`gradlew installDebug` 触发的自动部署），也不假定模拟器存在。

原因：模拟器占用大量内存与 CPU、启动慢、镜像版本与真机行为不同；本项目的所有验证都可以在主机上完成（native 代码直接交叉编译并在主机跑核心逻辑，见 `references/native-build.md`）。

只有用户在当前对话里明确说过「可以创建模拟器」「可以运行模拟器」或点名某个 AVD 时才例外；授权只对当次任务有效，不跨轮次沿用。真机操作同样需要用户明确点名具体命令。

替代手段优先顺序：

1. 主机交叉编译：`aarch64-linux-android23-clang` 编译 native 核心，`nm -D` 检查 JNI 符号。
2. 主机编译核心逻辑（不依赖 JNI 的 `.c`）直接跑，见 `lib_mangax/src/main/jni/signature/config_signature_core.c`。
3. 纯 Kotlin 逻辑用 `kotlinc -script` 或临时 JVM 工程跑。
4. 以上都不可行时停止并说明原因，不要用「启动模拟器验证」补上。

## 仓库边界与提交身份

本仓库只托管在 GitHub（`origin`），**不设**指向 gitee/gitlab 的 remote。
把源码仓和配置仓混在一个 remote 里，会让整份源码历史流进公开的配置仓库。

| 仓库 | 位置 | author |
| --- | --- | --- |
| 源码 | 本仓库，remote 只有 `origin` | 作者本人身份，继承全局 git 配置 |
| 配置 | `/home/crowf/develop/github/cut-remote` | `wuya <wuya@noreply.invalid>`，仓库级配置 |

配置仓库的 `origin` 是一个 remote 挂两个 pushurl（gitee + gitlab），
`git push origin main` 会依次推两处；任一失败即视为失败，不要只补一个。

`wuya@noreply.invalid` 是刻意选的无意义域名：两个平台都不要求邮箱可达，
但要避免把真实邮箱写进公开提交历史。**不要**把它改成 GitHub noreply 地址，
那会把两个身份关联起来；**也不要**在本仓库设仓库级 `user.*`，那会把作者身份也覆盖掉。

## 配置数据在**另一个仓库**

配置 JSON 不在本仓库。它有自己的 Git 仓库，一次 push 同时进 gitee 与 gitlab：

| 项 | 值 |
| --- | --- |
| 本地路径 | `/home/crowf/develop/github/cut-remote` |
| 远端 | `https://gitee.com/badwuya/ccc.git`、`https://gitlab.com/crowforkotlin/cut-repo.git`（同一个 remote 两个 pushurl） |
| 客户端读取 | `raw/main/` |
| 内容 | `site.json`、`notice.json`、`update.json`、`changelog.json`、`header-copy.json`、`header-hot.json`、`group.json`、`img/` |
| 存储形态 | 仓库里是 **ChaCha20-Poly1305 密文**，不是明文 JSON；明文副本 `*.json.plain` 只存在本地 |
| 签名 | 每份密文配一个 `<name>.json.sig`，Ed25519 分离签名 |
| 私钥 | 仓库外 `../.cutmangax-secrets/wuya-2.seed`；**永不入库、永不进 app** |
| 公钥与对称密钥 | 都编译进 `libSignature.so`，见 `lib_mangax/src/main/jni/signature/` |
| 客户端顺序 | 先验签（`config_signature_core.c`），再解密（`config_cipher.c`），缺一不可 |
| 日常操作 | 在那个仓库里跑 `./scripts/remote.sh`（check / sign / status / commit） |
| 触发 | `/home/crowf/develop/github/qq-trigger`（QQ 机器人），见 `references/qq-trigger.md` |

**两个仓库的身份不同，不要混**：

| 仓库 | author | 说明 |
| --- | --- | --- |
| `cutmangax-source`（本仓库） | 作者本人身份，走全局 git 配置 | 不设仓库级 `user.name` / `user.email` |
| `cut-remote`（配置仓库） | `wuya <wuya@noreply.invalid>` | 仓库级配置，只影响这个仓库 |

本仓库**不要**添加指向 gitee/gitlab 的 remote：那会把整份源码历史推到公开配置仓。

配置加密只用于混淆。新版封装使用 CMX2 和随机 nonce，旧客户端无法读取。先确认目标客户端已兼容，再切换发布工具；需支持旧客户端时保留旧配置地址。不要在配置中保存密码、访问令牌或私钥。

配置仓库的操作流程如下。

```bash
./scripts/remote.sh unseal    # 密文 → *.json.plain
# ...编辑 *.json.plain...
./scripts/remote.sh commit "<msg>"   # 加密 → 签名 → 校验 → 提交 → 双推
```

`commit` 任一步失败即停，并且会阻止 `*.json.plain` 进暂存区。
**只改明文不重新 seal，客户端拿到的是旧内容**；只 seal 不重签，验签失败——两种都表现为"配置没生效"。

签名域是 `"cutmangax.config.v1"\0<文件名>\0<文件字节>`，三处实现必须一致：

| 位置 | 文件 |
| --- | --- |
| native | `lib_mangax/src/main/jni/signature/config_signature_core.c` 的 `config_signature_build_message` |
| 签名 CLI | `tools/config-signer/config-crypt.mjs` 的 `signingMessage` |
| 机器人 | `qq-trigger/src/config-sign.js` |

## 项目速览

| 项 | 值 | 来源 |
| --- | --- | --- |
| applicationId / namespace | `com.crow.cutmangax` | `buildSrc/src/main/kotlin/AppConfigs.kt` |
| versionName / versionCode | `1.0.3` / `4` | 同上。版本号从 1 起算，每次发版 +1 |
| minSdk / targetSdk / compileSdk | 23 / 35 / 37 | 同上 |
| NDK / buildTools | `30.0.16248370` / `36.0.0` | 同上 |
| AGP / Kotlin / Gradle | 9.3.0 / 2.4.21 / 9.9.4 | `buildSrc/build.gradle.kts`、`gradle/app.versions.toml`、`gradle/wrapper/gradle-wrapper.properties` |
| ABI | arm64-v8a、x86_64 独立包及 universal 通用包 | `app/build.gradle.kts` |
| buildType | `debug`（独立签名，包名后缀 .phase1）、`release`（无 product flavor） | `app/build.gradle.kts` |

任务名：`:app:assembleDebug` / `:app:assembleRelease`。

## 参考文档路由

只读当前任务需要的文档。

| 文档 | 何时读 |
| --- | --- |
| [`references/project-layout.md`](references/project-layout.md) | 确认模块归属、包名、SourceSet、产物路径、依赖注入与下载/离线阅读代码位置 |
| [`references/api-contract.md`](references/api-contract.md) | 改请求头、签名、主机白名单、`PmxApi` 分支，或排查 `code:error` / `code:210` / JSON 解析失败 |
| [`references/native-build.md`](references/native-build.md) | 改 `lib_mangax` 的 CMake/NDK、OpenCC 简繁转换、原生库，或处理 16 KB 页对齐 |
| [`references/comment-style.md`](references/comment-style.md) | 新增或重写注释、KDoc、文件头 |
| [`references/config-pipeline.md`](references/config-pipeline.md) | 改配置 JSON、签名/验签、密钥轮换、站点来源，或排查「配置没生效 / 验签失败」 |
| [`references/qq-trigger.md`](references/qq-trigger.md) | 改 QQ 机器人的指令、签名下发、与配置仓库的联动 |
| [`docs/signing.md`](../docs/signing.md) | 换密钥库、配置发布签名、排查 `AppIntegrity` 自检失败或 PKCS#12 / JKS 格式问题 |
| [`docs/large-screen.md`](../docs/large-screen.md) | 改横屏/平板/折叠屏适配：信箱化（两侧黑边）、导航栏形态、窗口宽度分档、横屏 insets、网格列数 |

## 硬性约束

1. **注释用中文，写「为什么」**。不复述代码，不记录迁移历史，不猜测库行为。风格见 `references/comment-style.md`。
2. **不提交本地密钥**。`local.properties`、`*.jks`、`*.keystore`、`*.p12` 已在 `.gitignore`。`app/build.gradle.kts` 从 `local.properties` 读取 `key.path`、`key.store.password`、`key.password`、`key.alias`：四项齐全才启用发布签名；只给 `key.path` 而缺其余三项会在配置阶段报错；四项全缺时 `assembleDebug` 使用 AGP 默认 debug 密钥，只有 release 打包会失败并提示缺什么。
3. **OpenCC 是 git submodule，固定在 tag ver.1.4.2**，源码不按本仓库风格改写，也不打补丁（1.4.x 无需 `opencc_config.h`）。改动只允许落在 `lib_mangax/CMakeLists.txt`、`Android.mk`/`Application.mk` 与 `ChineseConverter.cpp`；换版本必须同时改 `.gitmodules`、CMake 源清单与 `assets/opencc_data`，步骤与版本对照见 `references/native-build.md`。
4. **网络路径只有一处拦截器**：`app/src/main/kotlin/com/crow/cutmangax/model/di/NetworkModule.kt` 的 `addInterceptor` 重写主机并注入鉴权头；路径常量集中在 `lib_mangax/src/main/kotlin/com/crow/mangax/model/MangaXStrings.kt` 的 `URL` 对象。新增接口先改 `URL`，不要在业务层拼字符串主机名。
5. **响应模型的容错有两条路径**，改动前先确认走哪条：Retrofit 响应体走 `LenientConverterFactory`；远程配置这类经 `toTypeEntity` 解析的走 `Any?.sanitiseJsonNulls()`。见 `references/api-contract.md`。
6. **原生库与 ABI 绑定**。`libChineseConverter.so`、`libSignature.so` 由 `lib_mangax` 构建；ABI 列表只在 `app/build.gradle.kts` 的 `splits.abi.include` 中维护，库模块不支持 `splits`。`libDigest.so` 已删除，不要再引用 `Digest.` 或 `getDigestA/B`。
7. **AGP 9 内置 Kotlin**。任何模块都不再应用 `org.jetbrains.kotlin.android`，也不再使用 `kotlinOptions` / `composeOptions`；JVM 目标由 `compileOptions.targetCompatibility` 推导。应用 `org.jetbrains.kotlin.android` 会让构建直接失败。
8. **私钥永不进 app、永不进仓库**。配置签名用 Ed25519，app 只有公钥；任何"把私钥编译进 so 以便本地解密"的做法都是错误的——那等于把签名权交给任何能反编译的人。
9. **远程配置未验签就不可用**。`ConfigRepository` 只返回验签通过的结果；新增配置项必须走同一条链路，不允许为了"先跑起来"绕过验签或把验签改成可开关。
10. **提交前必须确认改动是 LF，不能把整文件换成 CRLF**。本仓库的 Kotlin / Markdown 源文件是 LF；PowerShell 的 `WriteAllLines`、`Set-Content`、`Out-File` 默认写 `\r\n`，用它改一个文件会把每一行都变成"删除+新增"，提交里出现几百行假 diff，真正改动被淹没，review 与二分定位都会失效。

  做法：

  - 改文件用能保留原行尾的方式（按文本读写、明确用 `\n` 拼行），不要用 `WriteAllLines`；
  - 写完后核对：`git ls-files --eol <file>` 看 `w/` 列，或 `git diff --numstat` 看行数是否符合预期；
  - 已经写成 CRLF 的，转回 LF 再提交：

     ```powershell
     $p='<file>'
     $t=[System.IO.File]::ReadAllText($p).Replace("`r`n","`n")
     [System.IO.File]::WriteAllBytes($p, [System.Text.UTF8Encoding]::new($false).GetBytes($t))
     ```

  - 提交前的最终检查：`git show --stat HEAD` 里单个文件的行数应当与改动规模相符，出现"整文件重写"先查行尾，再查是否误改了缩进。

## 工作流

1. 判断改动属于 UI/业务、网络契约、原生构建、配置签名、注释规范中的哪一类，读对应参考文档。
2. 在仓库里核对实际路径与符号，不要依赖本文档或旧注释的表述。
3. 做最小完整改动：迁移所有调用点，删除被替换的死代码，不留兼容别名。
4. 检查最终 diff；校验默认不运行。

## 提交

```
<type>(<scope>): <中文摘要>
```

`type` 取 `feat` / `fix` / `refactor` / `build` / `docs` / `chore`；`scope` 用模块名（`lib_mangax`、`module_main`）或 `config`。正文写动机与影响，不写"完成""迁移完毕"这类过程描述。

本仓库只推 `origin`。配置仓库的推送在它自己的目录里做，见上文「仓库边界与提交身份」。

## 交付 APK

每更新一版都要给用户一个可安装的 release APK，交付目录 `D:\1`，命名：

```
cutmangax-<versionName>-user-<abi>-<yyyyMMddHHmmss>.apk   每次构建留档
cutmangax-<versionName>-user-<abi>.apk                    最新一份的固定别名
```

一条命令完成（版本号默认从 `AppConfigs.kt` 的 `version_name_release` 读）：

```bat
powershell -ExecutionPolicy Bypass -File scripts\build-user-apk.ps1
```

- 版本号升级仍手改 `buildSrc/src/main/kotlin/AppConfigs.kt`（`version_code_release` 必须递增，否则装不上）。
- 脚本默认在 `w/` 里构建：这台机器上 java 进程的令牌写不了主源码目录的 ACL，Gradle 会在
  `buildSrc/.gradle/buildOutputCleanup` 报 AccessDenied；脚本先把源码镜像到 `w/` 再构建。
  换机器或 ACL 修好后可用 `-InPlace`。
- 只改文档/注释也要交付时同样跑这条命令；构建日志落在 `.toolchain/build-user-*.log`。
