# cut config 签名工具

配置仓库（[gitee/badwuya/ccc](https://gitee.com/badwuya/ccc)、[gitlab/crowforkotlin/cut-repo](https://gitlab.com/crowforkotlin/cut-repo)）
里的每份 JSON 都配一个同名 `.sig` 文件，客户端用 native 内嵌公钥验签后才解析。

## 文件命名

| 文件 | 用途 |
| --- | --- |
| `site.json` | 动态站点列表 |
| `notice.json` | 公告 |
| `update.json` | 最新版本信息 |
| `changelog.json` | 历史版本列表 |
| `header-copy.json` | 拷贝站点请求头补丁 |
| `header-hot.json` | 番剧站点请求头补丁 |
| `group.json` | 交流群链接 |

规则：小写短横线；`.sig` 与目标文件同目录同名加后缀。改名等于换 `fileId`，旧签名直接失效——这是有意的，防止一份签名被挪用到别的文件。

## 签名域

```
"cutmangax.config.v1" || 0x00 || fileId || 0x00 || 文件逐字节原文
```

native 侧见 `lib_mangax/src/main/jni/signature/ConfigSignature.c` 的 `build_message`。
两端任何一处改动都必须同步，否则全部配置验签失败。

## 使用

```bash
npm --prefix tools/config-signer install
# 本地：私钥从 ../.cutmangax-secrets/wuya-1.seed 读出
CUTMANG_SIGN_SEED="$(cat ../.cutmangax-secrets/wuya-1.seed)" \
  node tools/config-signer/sign.mjs --dir ../ccc

# 只校验（不写文件）
node tools/config-signer/sign.mjs --dir ../ccc --check \
  --pub "$(cat ../.cutmangax-secrets/wuya-1.pub)"
```

CI 里把 seed 存成仓库 secret，变量名统一用 `CUTMANG_SIGN_SEED`。
