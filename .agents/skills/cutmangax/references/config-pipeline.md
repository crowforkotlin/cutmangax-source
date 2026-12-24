# 配置签名流水线

远程配置全部来自两个只读仓库，每份文件都带 Ed25519 分离签名。客户端验签通过才解析，
验签失败直接当作"没有配置"，回退到内置默认值。

## 仓库与文件

配置住在**独立仓库** `/home/crowf/develop/github/cut-remote`，随同一次 push 推到两个平台，
因此两份内容天然一致。源码仓库不含任何配置数据，避免历史与身份互相污染。

| 镜像 | raw 前缀 |
| --- | --- |
| Gitee | `https://gitee.com/badwuya/ccc/raw/main/` |
| GitLab | `https://gitlab.com/crowforkotlin/cut-repo/-/raw/main/` |

两个仓库内容必须一致。`MangaXStrings.Repository.MIRRORS` 按此顺序回退。

| 文件 | 数据类 | 用途 |
| --- | --- | --- |
| `site.json` | `SiteList` | 动态站点列表，`level` 越小越优先 |
| `notice.json` | `Notice` | 公告，`version` 与本地已读版本比较 |
| `update.json` | `UpdateInfo` | 最新版本与强制更新阈值 |
| `changelog.json` | `Changelog` | 历史版本 |
| `header-copy.json` | `HeaderPatch` | 拷贝站点请求头补丁 |
| `header-hot.json` | `HeaderPatch` | 番剧站点请求头补丁 |
| `group.json` | `GroupLink` | 关于页交流群（`name` / `qq` / `url`），缺省回退内置字符串 |

模型在 `module_main/src/main/kotlin/com/crow/module_main/model/config/`。

## 密码学：密文 + 签名

仓库里**不放明文**。每份配置三件套：

| 文件 | 内容 | 入库 |
| --- | --- | --- |
| `<name>.json` | CMX2 封装的 ChaCha20-Poly1305 密文（4 字节标识、12 字节随机 nonce、密文、16 字节标签） | ✅ |
| `<name>.json.sig` | 对密文的 Ed25519 签名，128 位十六进制 | ✅ |
| `<name>.json.plain` | 明文，供阅读与 review | ❌ `.gitignore` |

```
签名输入 = "cutmangax.config.v1" || 0x00 || fileId || 0x00 || 完整封装文件
key 输入 = "cutmangax.config.v1" || 0x00 || fileId || "k"
AAD = fileId
```

客户端先验证完整文件的 Ed25519 签名，再解密。签名输入在文件名两端各有一个零字节。派生密钥时文件名与标签直接相连。文件名包含扩展名，使用 UTF-8 编码。

本仓库的 tools/config-signer/config-crypt.mjs 在每次封装时生成 12 字节随机 nonce。旧格式只有密文与标签，客户端为读取旧文件保留原有逻辑。重新封装会改变文件字节，即使明文一致也必须重新签名。

客户端内置对称密钥，加密仅用于混淆。配置里不得存放密码、访问令牌或私钥。签名私钥留在发布端。

### 发布兼容性

先分发能读取两种格式的客户端，再核实外部配置仓库和机器人是否支持 CMX2。旧客户端仍在使用时，应保留旧配置地址或暂缓切换。源码更新不能证明线上工具已切换或密钥已轮换。

| 核对位置 | 对应实现 |
| --- | --- |
| 本仓库签名工具 | tools/config-signer/config-crypt.mjs 中的 signingMessage、seal 和 unseal |
| 客户端 | lib_mangax/src/main/jni/signature 下的 config_signature_core.c 和 config_cipher.c |
| 外部发布端 | 分别核对配置仓库的签名工具和 qq-trigger/src/config-sign.js |

## 密钥

| 项 | 位置 |
| --- | --- |
| 签名私钥 | 仓库外 `../.cutmangax-secrets/wuya-2.seed`（base64url，32 字节） |
| 对称主密钥 | 仓库外 `../.cutmangax-secrets/config-master.key`（64 位十六进制）；该密钥文件不提交，客户端内置对应密钥，CLI 用 `CUTMANG_MASTER_KEY_FILE` / `CUTMANG_MASTER_KEY` 读 |
| 签名公钥 | 编译进 `libSignature.so`，见 `config_signature_core.c` 的 `PUBLIC_KEY` |
| 对称密钥（客户端） | 编译进 `libSignature.so`，见 `config_cipher.c` 的 `MASTER_KEY` |
| CI / 机器人 | Worker secret `CONFIG_SIGN_SEED`（签名私钥）、`CONFIG_MASTER_KEY`（对称主密钥） |

公钥当前值：`UT3NHu-qcX9rnydnREZvy3jOEb5cUSMJr6BrwtG2_4I`（base64url，wuya-2）。

**轮换时两边必须同时改**：先改 native 公钥、发版，再换签名端私钥。反过来会让旧版本应用全部
验签失败并回退默认值。

对称主密钥是另一条线：它只影响"能不能解开密文"，与签名无关。换它必须**同时**做三件事——
改 `config_cipher.c`、改签名端的 `CONFIG_MASTER_KEY`、把 `cut-remote` 里所有 `*.json` 重新 seal。
少做任何一件，客户端都只会看到"解密失败 → 回退内置默认值"，签名却是通过的，很容易误判成网络问题。

wuya-1 已经轮换退役：那把私钥曾以"测试向量"的形式写进 qq-trigger 的 `test/*.mjs`，
等于把签名权留在 git 历史里。测试现在用一次性密钥，不要再把生产密钥当测试常量。

## 操作流程

**用 `scripts/remote.sh`，不要手工签名。** 手工最容易犯两个错：只改 JSON 忘了重签、
或提交时漏掉 `.sig`。两者都让客户端判验签失败并回退默认值，现场表现是"配置没生效"，很难定位。

```bash
cd /home/crowf/develop/github/cut-remote

./scripts/remote.sh status           # 哪些 json 改了但签名过期
./scripts/remote.sh check            # 格式 + 配对 + 验签 + 过期检查，不写文件
./scripts/remote.sh sign             # 重新生成全部 .sig
./scripts/remote.sh commit "chore(remote): ..."
```

`commit` 的顺序是：格式检查 → 重签 → 验签 → 再查一遍 → 提交 → `git push origin main`（两个 pushurl）。
任一步失败即停，不会留下"提交了但没重签"的中间状态。

脚本为什么需要"过期签名"检查：验签只能发现**内容与签名不一致**，发现不了
**内容改了、签名也重算了但没提交**之外的场景；而最常见的事故恰恰是改了 JSON 却没跑
`sign`——此时旧 `.sig` 还在，内容已变，验签会失败，但如果没有这一步，`check` 在
文件还没改完时也会通过，容易误判。

判断依据是 git diff（不是 mtime）：某个 `*.json` 相对索引有差异、而它的 `.sig` 无差异，
即视为过期。`git checkout`/`merge` 之后 mtime 不可信。

## 验签为什么能挡住伪造

- 私钥只在签名端，客户端二进制里没有任何可用于签名的材料；反编译能看到公钥，但公钥只能验证。
- 签名覆盖文件原文而非解析后的对象，所以改一个空格都会失败（见下方验证命令）。
- 验签在 native，改 Kotlin 只能绕过"是否调用验签"，但不能伪造通过——本地篡改的结果是
  `Result.failure`，界面回退默认值，攻击者拿不到他想要的内容。

局限要说清楚：能 hook `ConfigRepository.read` 并返回自造对象的人可以绕过。这个方案防的是
"改仓库/中间人/伪造下发"，不防"已经 root 并动态调试本机进程"。

## 验证命令

```bash
# native 核心（在源码仓库里跑，不需要模拟器）
cd /home/crowf/develop/github/cutmangax-source/lib_mangax/src/main/jni/signature
clang -O2 -I. -o /tmp/core_test \
  <临时 main.c> config_signature_core.c monocypher/monocypher.c monocypher/monocypher-ed25519.c
/tmp/core_test site.json ../cut-remote/site.json "$(cat ../cut-remote/site.json.sig)"

# 交叉编译检查（不需要模拟器）
NDK=$HOME/Android/Sdk/ndk/30.0.16248370
$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android23-clang \
  -c -O2 -fPIC -I. -o /tmp/core.o config_signature_core.c
```

## 站点来源：为什么还要人工维护

服务端确有一个站点接口，两个都实测过：

| 接口 | 返回 |
| --- | --- |
| `/api/v3/system/network2?platform=1` | `static`、`image`、`share`、`api`、`ads`、`host_comic/cartoon/novel`、广告时长等 |
| `/api/v3/system/config/2020/3` | `b_active` 开关与一段下发文案 |

关键结论：**这两个接口给的是"当前后端的运行参数"，不是"还有哪些后端可用"**。
`network2` 的 `share` 只有 `www.copy5000.com` 一个值，`api` 里是 `t66y.com` 这类广告域名，
不是可用的 API 主机。客户端要的恰恰是"哪个 API 主机还能用"，这个信息服务端不下发——
每台后端只会告诉你它自己活着。

所以站点列表只能是外部维护的数据，这正是 `site.json` 存在的理由。分工：

| 来源 | 职责 |
| --- | --- |
| 服务端 `network2` | 运行参数、广告开关、静态资源域名（客户端按需读，不进 `site.json`） |
| `site.json` | 可用 API 主机清单 + 优先级 + 是否需魔法（人工/机器人维护） |
| `CANDIDATE_COPY_HOSTS` | 白名单，远程列表必须与它求交集，防止下发 HTML 主机 |

白名单不是冗余：历史上远程列表给过 `api.2025copy.com`，它对所有 `/api/v3` 路径返回 HTML，
反序列化直接抛异常，首页变成错误占位。现在的做法是"远程列表提供候选，白名单做准入"。

新增主机的流程：手工验证 `https://<host>/api/v3/h5/homeIndex2` 返回 JSON → 加进
`CANDIDATE_COPY_HOSTS` → 加进 `site.json` → 重新签名 → 推两个平台 → 发版（白名单在应用内，
不改应用就认不到新主机）。

## 首次推送前的人工步骤

本机当前没有 gitee / gitlab 的推送凭据（`git credential fill` 两个主机都失败，SSH 公钥也未注册），
所以在 `cut-remote` 里 `git push origin main` 会停在 `could not read Username`。需要一次性准备：

1. Gitee：`https://gitee.com/profile/personal_access_tokens` 建一个只勾 `projects` 的私有令牌。
2. GitLab：`https://gitlab.com/-/user_settings/personal_access_tokens` 建一个 `write_repository` 令牌。
3. 写入凭据存储（`credential.helper=store` 已在全局配置）：

```bash
git credential approve <<'CRED'
protocol=https
host=gitee.com
username=badwuya
password=<gitee_token>
CRED

git credential approve <<'CRED'
protocol=https
host=gitlab.com
username=crowforkotlin
password=<gitlab_token>
CRED
```

4. 验证：

```bash
GIT_TERMINAL_PROMPT=0 git push origin main --dry-run
```

两个平台都 `Everything up-to-date` 或列出待推提交即成功。
