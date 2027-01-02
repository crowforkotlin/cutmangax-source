# 远程配置

客户端内置对称密钥，配置加密只提供混淆。禁止存放密码、访问令牌或服务端私钥。发布来源由 Ed25519 对整个文件的签名确认。

新版工具每次封装均生成随机 nonce。客户端兼容旧格式。**先分发兼容客户端，再切换配置发布工具**。旧客户端无法读取 CMX2，需要继续维护旧配置地址或完成升级后再更换。密钥轮换需与发布端协调。

客户端远程配置。**仓库里放的是密文，不是明文 JSON。**

每份配置三件套：

| 文件 | 内容 | 是否入库 |
| --- | --- | --- |
| `<name>.json` | ChaCha20-Poly1305 密文（`CMX2 + 12 字节随机 nonce + 密文 + 16 字节标签`） | ✅ |
| `<name>.json.sig` | 对密文字节的 Ed25519 分离签名 | ✅ |
| `<name>.json.plain` | 明文，供阅读与 review | ❌ 已在 `.gitignore` |

客户端顺序固定：先验签，再解密。密钥与公钥都编译在 `libSignature.so` 里。

直接浏览配置仓库时只会看到二进制文件。客户端源码包含解密材料，因此拥有源码或客户端的人均可读取内容。
服务端凭据和其他机密不应随配置分发。


客户端读取地址：

- `https://gitee.com/badwuya/ccc/raw/main/`
- `https://gitlab.com/crowforkotlin/cut-repo/-/raw/main/`

## 文件

| 文件 | 用途 |
| --- | --- |
| `site.json` | 两组 API 主机：`sites`（列表组）+ `detail_sites`（详情组）、优先级、是否需要魔法 |
| `notice.json` | 公告 |
| `update.json` | 最新版本与强制更新阈值 |
| `changelog.json` | 历史版本 |
| `header-copy.json` | 拷贝站点请求头补丁 |
| `header-hot.json` | 番剧站点请求头补丁 |
| `group.json` | 关于页交流群号与跳转链接 |
| `img/comic_error.png` | 章节空页占位图（不参与签名） |

### 软件更新

客户端在主界面进入前台时检查版本，前台停留期间也会按时复查。一次完整检查成功后间隔 4 小时，只有一个来源可用时 15 分钟后再试，两个来源都失败时 5 分钟后再试。间隔保存在当前进程内。设置页可以关闭自动检查，也可以随时手动检查，包括查看已忽略的版本。

两条来源独立查询，公告请求和版本检查互不阻塞。

- 签名配置继续先验签再解密。只有这里的 `force` 和 `force_version_code` 能要求升级。需要强制升级时，使用签名配置指定的版本。
- [GitHub 正式版](https://github.com/crowforkotlin/cutmangax-source/releases/latest)可单独提供可选升级。发布为最新正式版后，不需要再通过机器人登记才能被支持双来源的客户端发现。旧客户端、公告、强制策略和历史列表仍依赖原有配置。

**发布正式版时**请使用 `v主版本.次版本.修订号` 标签，在该标签对应的 `AppConfigs.kt` 中递增内部版本号，保持版本名与标签一致。发布说明可写 `<!-- cutmangax-version-code: 6 -->`，其中数字须与实际 APK 的 `versionCode` 一致。也兼容原有的“内部版本号为”加反引号数字的写法。未标注时从同一标签的构建文件读取，不使用主分支推测已发布版本。

上传正式签名 APK，名称使用 `cutmangax-<版本名>-<架构>.apk` 或 `app-<架构>-release.apk`。架构可选 `arm64-v8a`、`x86_64`、`universal`。建议保留通用包，并随包上传 `SHA256SUMS.txt`，每行写 64 位十六进制摘要、两个空格和文件名。公开接口返回限流状态时，客户端会尝试读取随包清单和标签中的构建版本。

客户端按 `versionCode` 判断升级。同版本优先保留已签名的说明、下载方式和已有摘要。公开来源仅接受项目仓库的正式版安装包，优先匹配设备架构。自动检查不下载 APK。用户选择应用内下载后，客户端核对可用摘要、包名、内部版本号与签名证书，再交给系统确认安装。独立调试包与正式包的应用 ID 不同，不能互相覆盖。

### site.json 的两组主机

两组**不是主备**，是职责不同的两个后端。把详情主机写进 `sites` 会让首页整页空掉，
把列表主机写进 `detail_sites` 会让详情永远 `results: null`。

```json
{
  "sites": [
    { "name": "api.copy202602.com", "url": "https://api.copy202602.com", "level": 1 }
  ],
  "detail_sites": [
    { "name": "mapi.hotmangasg.com", "url": "https://mapi.hotmangasg.com", "level": 1 }
  ]
}
```

客户端只做语法校验（`CopySiteResolver.isValidHost`），是否真的可用由探测决定：
启动时对每个候选请求 `/api/v3/system/network2`，返回 JSON 对象且带 `code` 才采用。
所以远程下发**可以**引入新域名，不需要发版——但一个返回 HTML 的域名会被探测挡掉。

### 请求头补丁

`header-copy.json` / `header-hot.json` 的结构：

```json
{ "remove": ["news"], "append": { "version": "3.1.1" }, "region": null }
```

生效方式是**替换而非累加**：客户端按默认值重建头表再套用本文件。
因此"上一次下发过、这次没再下发"的键等于被撤销，不需要额外补 `remove`。

三个键不能被远程改写（会被静默忽略）：`authorization`（登录态）、`PmxApi`（拦截器分流标记）。

### group.json

关于页的交流群入口配置，所有字段均可选，缺省或为空时回退客户端本地资源默认值：

```json
{
  "name": "闲聊、技术都可加群交流、非常欢迎^_^",
  "qq": "554131516",
  "url": "https://qun.qq.com/universal-share/share?ac=1&authKey=J%2FXqy%2BpQRJ53rofg7Bq4OZS0zsIgsjdwCiDY2CiF%2FfNZlpQ4SsR9rIv7SqTGhdRa&busi_data=eyJncm91cENvZGUiOiI1NTQxMzE1MTYiLCJ0b2tlbiI6Ilo0Nk9ORkkxRjZoa2N0WFlhREpFSlNyNW1BUVpnVkdhQXJDVWIxNFF4Z2JTMmo2bFBuSzV4R2RhL0MrWWNkeUoiLCJ1aW4iOiIzMDQ4NTA1OTExIn0%3D&data=nEffZdb70QToEyX_G2R2W1iKHjxvpiK_Rh7TF7Xi4OvLZRnHhgBzNtH_WCiW37DRXHW5nBrFPk-kAUrPueHAsw&svctype=4&tempid=h5_group_info"
}
```

交流群行仅在 `qq` 非空时接管（避免线上旧版无 `qq` 的频道配置覆盖客户端新群号）；`qq` 为纯数字时界面展示为 `Group : <群号>`，复制时保留纯群号；同时提供合法 `url`（`http(s)` / `mqqapi` / `mqqopensdkapi`）时点击优先打开加群链接，长按仍复制群号。

### 用 QQ 指令改这两份配置

不在电脑前时走 Bot 指令，写入的仍是同一套 `.json` + `.sig`：

```
/site list
/site add list api.example.com
/site add detail mapi.example.com
/site level detail mapi.example.com 1
/site del list api.example.com
/site clear detail

/header show copy
/header set copy version 3.1.1
/header del copy version
/header region copy 1
/header clear copy
```

`/site add` 的 `level` 自动排到末尾，避免未验证的新主机抢占现有优先级。


## 改配置

**用脚本，不要手工签名。** 手工流程有两个必踩的坑：只改 JSON 忘了重签、或提交时漏掉
`.sig`。两者都会让客户端判验签失败并回退内置默认值，表现成"配置没生效"，很难查。

```bash
./scripts/remote.sh unseal           # 密文 → *.json.plain（改之前先跑）
# ...编辑 *.json.plain...
./scripts/remote.sh seal             # 明文 → 密文 + 签名
./scripts/remote.sh check            # 验签 + 解密 + JSON 合法（不写文件）
./scripts/remote.sh status           # 明文是否比密文新
./scripts/remote.sh commit "chore(remote): 站点列表更新"
```

`commit` 依次执行：加密 → 签名 → 验签解密 → 检查配对 → 检查明文未入库 → 提交 → 推 gitee 与 gitlab。
任一步失败即停，不会留下"提交了但没重新加密"的状态。

脚本默认操作的配置目录是 `../cut-remote`，可用 `CUTMANG_CONFIG_REPO` 指向别处。
私钥默认读 `../.cutmangax-secrets/wuya-2.seed`，可用 `CUTMANG_SIGN_SEED_FILE` 覆盖；
对称主密钥默认读 `../.cutmangax-secrets/config-master.key`，可用 `CUTMANG_MASTER_KEY_FILE`
或 `CUTMANG_MASTER_KEY` 覆盖。

两把钥匙职责不同，不能混：

| 钥匙 | 用途 | 泄漏后果 |
| --- | --- | --- |
| `wuya-2.seed`（Ed25519） | 签 `*.json.sig` | 攻击者能签出客户端认可的配置，**等同于拿到发布权** |
| `config-master.key`（对称） | seal/unseal `*.json` | 只能解密仓库里的密文，不能伪造签名 |

主密钥已经不再写死在签名工具里：本仓库将来公开时，历史里的常量等于永久泄漏。
客户端那一份只能编译进 `config_cipher.c`——离线验签解密必须自带，没有别的选择。

签名工具在 `tools/config-signer/`，首次使用需 `npm --prefix tools/config-signer install`。

## 提交身份

配置仓库（`../cut-remote`）固定 `wuya <wuya@noreply.invalid>`，写在它自己的 `.git/config`，
不改全局配置。本仓库用作者自己的身份，两者不能混。

## 只推送什么

配置仓库只放：`*.json`（密文）、`*.json.sig`、`img/`。
工具、脚本、文档都在本仓库，不进配置仓库——避免公开可读的说明暴露出校验方式。

## 密码学约定

签名（Ed25519，私钥在签名端）：

```
"cutmangax.config.v1" || 0x00 || 文件名 || 密文字节
→ 64 字节 → 128 位小写十六进制 + 换行
```

加密（ChaCha20-Poly1305，密钥在客户端 so 里）：

```
key   = HMAC-SHA256(MASTER, "cutmangax.config.v1" || 0x00 || 文件名 || "k")
旧版 nonce = HMAC-SHA256(MASTER, "cutmangax.config.v1" || 0x00 || 文件名 || "n")[0..12]
AAD   = 文件名
新版输出 = CMX2 || randomNonce[12] || ciphertext || tag[16]
```

文件名同时参与签名与加密：改名字既验不过签，也解不开密文。

三个实现必须逐字节一致：

| 位置 | 文件 |
| --- | --- |
| 客户端签名校验 | `lib_mangax/src/main/jni/signature/config_signature_core.c` |
| 客户端解密 | `lib_mangax/src/main/jni/signature/config_cipher.c` |
| 本仓库工具 | `tools/config-signer/config-crypt.mjs` |

注意 C 侧 `"..."` 的 `sizeof` 含结尾 NUL、JS 字符串不含；`DERIVE_CONTEXT_SIZE` 与
`SIGNING_DOMAIN` 必须用 `strlen` 语义，否则两端派生出不同密钥。
