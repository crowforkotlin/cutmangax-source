# remote

客户端远程配置。每份 JSON 配一个同名 `.sig`（Ed25519 分离签名），客户端验签通过才使用。

客户端读取地址：

- `https://gitee.com/badwuya/ccc/raw/main/remote/`
- `https://gitlab.com/crowforkotlin/cut-repo/-/raw/main/remote/`

## 文件

| 文件 | 用途 |
| --- | --- |
| `site.json` | 可用 API 主机列表、优先级、是否需要魔法 |
| `notice.json` | 公告 |
| `update.json` | 最新版本与强制更新阈值 |
| `changelog.json` | 历史版本 |
| `header-copy.json` | 拷贝站点请求头补丁 |
| `header-hot.json` | 番剧站点请求头补丁 |
| `group.json` | 交流群链接 |
| `img/comic_error.png` | 章节空页占位图（不参与签名） |

## 改配置

```bash
# 1. 改这里的 JSON
# 2. 重新签名
CUTMANG_SIGN_SEED="$(cat ../.cutmangax-secrets/wuya-1.seed)" \
  node ../tools/config-signer/sign.mjs --dir .
# 3. 校验
node ../tools/config-signer/sign.mjs --dir . --check \
  --pub "$(cat ../.cutmangax-secrets/wuya-1.pub)"
# 4. 回仓库根目录推两个平台
cd .. && git push publish main
```

**只改 JSON 不重新签名，客户端会判验签失败并回退内置默认值。**

## 签名格式

```
"cutmangax.config.v1" || 0x00 || 文件名 || 0x00 || 文件逐字节原文
→ Ed25519 → 64 字节 → 128 位小写十六进制 + 换行，存为 <文件名>.sig
```

文件名参与签名，所以改名等于否定旧签名。
