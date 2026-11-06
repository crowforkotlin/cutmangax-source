# qq-trigger 机器人

`/home/crowf/develop/github/qq-trigger` 是 Cloudflare Worker，接 QQ 官方机器人回调，
用来在群里用指令更新两个配置仓库。与本站的关系是**它是签名端**，不是配置源。

## 现状

| 项 | 值 |
| --- | --- |
| 入口 | `src/index.js`，`POST /` 接 QQ 回调，`GET /status` 诊断 |
| 域名 | `bot.wuya.click`（`wrangler.toml` 的 `custom_domain`） |
| 鉴权 | QQ 平台用 Bot Secret 派生 Ed25519 校验请求签名（`src/signature.js`） |
| 去重 | KV `dedupeTtlSeconds`，默认 600 秒 |
| 依赖 | `@noble/ed25519` ^2.3.0 |
| 指令 | `/deploy <action>`，`action ∈ {enable, disable, refresh}` |

注意两套 Ed25519 不要混淆：

| 用途 | 密钥 | 谁持私钥 |
| --- | --- | --- |
| 校验 QQ 平台回调 | Bot Secret 循环填充到 32 字节作为 seed | 平台侧签，机器人验 |
| 签名配置仓库 | `wuya-1.seed` | 只有自己 |

前者是"平台发给我的消息不能被伪造"，后者是"我发布的配置不能被伪造"，方向相反。

## 待实现：改配置

`src/handlers.js` 目前只回执 `消息已收到，尚未接入仓库推送`。接上后应该是：

```
/deploy refresh          重新签名全部文件并推两个平台
/deploy enable           把 update.json 的 force 改成 true 后签名并推
/deploy disable          把 update.json 的 force 改成 false 后签名并推
```

落点建议：

| 步骤 | 位置 |
| --- | --- |
| 生成/更新 JSON | 新文件 `src/config-files.js` |
| 签名 | 新文件 `src/config-sign.js`，`CONFIG_SIGN_SEED` 从 `env` 读 |
| 推送 | 调 Gitee / GitLab 的 REST API，token 走 Worker secret |

签名实现要与 native 和 CLI 逐字节一致：

```js
const DOMAIN = 'cutmangax.config.v1';

function signingMessage(fileId, payload) {
  const domain = new TextEncoder().encode(DOMAIN);
  const id = new TextEncoder().encode(fileId);
  // domain 不含结尾 NUL（JS 的字符串没有隐式 NUL），所以要显式补一个分隔符；
  // C 侧的 DOMAIN 常量自带 NUL，长度已含分隔符，两边看起来"差一个字节"是正常的。
  const message = new Uint8Array(domain.length + 1 + id.length + 1 + payload.length);
  ...
}
```

> 上面对比的是最容易出错的地方：C 的 `sizeof("abc")` 是 4，JS 的 `"abc".length` 是 3。
> 移植时若照抄 C 的 `+1`，消息会比 native 多一个 0x00，签名全部失效。

## 安全边界

- 群里任何人都能 @ 机器人，所以 `ALLOWED_ACTIONS` 是白名单，且**不要**加"自由文本改 URL"这类动作。
  允许任意 URL 等于允许把用户导到钓鱼站。
- `enable` 会触发强制更新弹窗，误触影响全量用户；建议加二次确认或限定 QQ 用户白名单。
- 推送凭据用 Gitee/GitLab 的最小权限 token（只给目标仓库写权限），不要用账号密码。

## 本地调试

```bash
cd /home/crowf/develop/github/qq-trigger
npm test                     # 跑 test/smoke.mjs
npx wrangler dev             # 本地起 Worker
npx wrangler tail            # 看线上日志
```

`.dev.vars` 存本地 secret（已在 `.gitignore`），线上用 `wrangler secret put`。
