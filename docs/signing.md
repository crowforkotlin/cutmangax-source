# 签名与密钥库

APK 发布签名用 **PKCS#12**（`.p12`），不用 JKS。

## keystore 与 jks 的区别

`jks` 是文件格式，`keystore` 是"密钥库文件"这个通用叫法。二者不是并列关系：

| 说法 | 实际含义 |
| --- | --- |
| keystore | 存私钥 + 证书链的文件。**泛指**，任何格式都能这么叫 |
| JKS | Sun 私有的密钥库格式，`.jks` |
| PKCS#12 | IETF 标准（RFC 7292），`.p12` / `.pfx` |

**规范用 PKCS#12。** 理由：

1. JKS 是 Oracle 私有格式，`keytool` 每次生成都会警告
   "The JKS keystore uses a proprietary format. It is recommended to migrate to PKCS12"。
2. PKCS#12 是 IETF 标准，OpenSSL、Java、Android SDK、各大 CI 全都直接支持。
3. JKS 的密钥保护算法（自制 SHA-1 + 异或）强度弱于 PKCS#12 的 PBES2/AES。
4. Android 官方文档与 `apksigner` 的示例都以 PKCS#12 为主。

代价只有一个：JKS 与 PKCS#12 的 **keystore 密码与 key 密码必须相同**这件事在
PKCS#12 上是强制的（JKS 允许不同）。本项目两者本来就同值，不受影响。

## 当前密钥库

| 项 | 值 |
| --- | --- |
| 路径 | `../.cutmangax-secrets/cutmangax-release.p12`（仓库外，与配置签名密钥同目录） |
| 格式 | PKCS#12 |
| 别名 | `cutmangax` |
| 算法 | RSA 4096，SHA384withRSA，有效期 10000 天 |
| 配置 | 仓库根 `local.properties` 的 `key.path` / `key.store.password` / `key.password` / `key.alias` |

`local.properties` 已在 `.gitignore`，密钥库在仓库外——两者都不能进 git。
证书指纹由 Gradle 在配置阶段从密钥库现算并注入 `BuildConfig.SIGNING_SHA256`，
`AppIntegrity` 用它与安装包实际签名比对，不一致就拒绝运行。

## 在本地核对候选包

构建镜像可以通过 Gradle 项目属性 `-Pcutmangax.signingPropertiesFile=<仓库外的配置文件绝对路径>` 引用已有的签名配置。参数只传文件路径。四个 `key.*` 字段都从该文件读取，`key.path` 的相对路径以配置文件所在目录为准。未指定参数时继续使用项目根目录的 `local.properties`。

在受信任的镜像中使用离线依赖，关闭配置缓存。禁止将密码作为命令行参数传递或写进提交。正式分发前要用 `apksigner verify --verbose --print-certs` 将每个分包的证书 SHA-256 与上一版正式 APK 比对，并检查包名、版本号、ABI 和安装包哈希。APK 签名和远程更新配置签名相互独立。

## 为什么不用 JKS

旧的 `app/build.gradle.kts` 写死了 `KeyStore.getInstance("JKS")` 去读证书指纹。
那会在换成 PKCS#12 时读错格式——JKS 与 PKCS#12 在 JDK 里恰好都能被对方解析，
于是"能跑但指纹算错"这种问题会静默通过，直到安装包被自检拒绝才发现。
现在改用 `KeyStore.getInstance(file, password)`，由 JDK 按文件内容自动识别格式。

## 轮换与备份

**密钥库丢失等于永远无法给已安装用户发更新**（签名不一致，Android 拒绝安装）。
所以：

1. 备份 `.cutmangax-secrets/` 整个目录，至少两处离线副本。
2. 密码单独记在密码管理器里，不要只写在 `local.properties`（那台机器一坏就全没了）。
3. 不要把密钥库提交到任何 git 仓库，也不要放进公开的 CI secret；
   泄露的 keystore 可被用来签发被 `AppIntegrity` 认可的伪造包。

## 重新生成

```bash
cd ../.cutmangax-secrets
keytool -genkeypair -v \
  -keystore cutmangax-release.p12 -storetype PKCS12 \
  -alias cutmangax -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=cutmangax, O=WuYa, C=CN"
```

然后把生成的密码与别名写进 `local.properties` 的四项。

**换密钥等于换应用身份**：已安装用户无法覆盖安装，只能卸载重装；
如果之前发过版，等于把老用户全部丢掉。所以只在新应用、或确认没有存量用户时才换。
