---
name: cutmangax
description: 适用于安卓客户端维护，覆盖 Kotlin、Compose、Koin、序列化与原生构建的技术路由和实现约束。
---

# CutmangaX 技能

本技能定义技术路由与实现约束；协作边界见 [AGENTS.md](../../../AGENTS.md)，构建与交付见 [maintenance.md](../../../docs/maintenance.md)。

## 按场景查阅

| 场景 | 参考 |
| --- | --- |
| 模块划分、调用方迁移与删除死代码 | [project-layout.md](references/project-layout.md) |
| 网络接口、响应解析与配置实体转换 | [api-contract.md](references/api-contract.md) |
| 原生转换、子模块升级、ABI 与分包 | [native-build.md](references/native-build.md) |
| 中文技术注释与理由说明 | [comment-style.md](references/comment-style.md) |
| 配置仓、验签解密、封装与跨端协议 | [config-pipeline.md](references/config-pipeline.md) |
| 消息触发与入口排查 | [qq-trigger.md](references/qq-trigger.md) |
| 构建、校验、提交与发版 | [maintenance.md](../../../docs/maintenance.md) |
| 签名与发布配置 | [signing.md](../../../docs/signing.md) |
| 大屏、大字号与读屏适配 | [large-screen.md](../../../docs/large-screen.md) |
| 远程配置接入与变更 | [remote-config.md](../../../docs/remote-config.md) |
| 待办与当前范围 | [todo.md](../../../docs/todo.md) |

## 代码与模块

- 模块边界以源码为准；迁移调用方时同步改完所有调用点并删除死代码。
- 网络请求统一走 `NetworkModule.kt` 的唯一拦截器。
- 路径集中定义在 `MangaXStrings.URL`。
- 响应解析用 `LenientConverterFactory`，配置转实体用 `toTypeEntity`，`sanitiseJsonNulls` 只做 JSON null 清洗；三者职责不同，不要互相替代。

## 原生与构建

- 原生转换依赖固定子模块，不要打补丁；升级时同步子模块、CMake 清单和数据。
- `libChineseConverter.so`、`libSignature.so` 由 `lib_mangax` 构建；分包配置见 `app/build.gradle.kts`，保持 16KB 页对齐。
- AGP 9 内置 Kotlin。

## 配置与签名

- 源码仓与配置仓分离；未获授权不操作配置仓。
- 任何私钥、签名材料、`local.properties`、配置明文和 `.toolchain/` 禁止入库；私钥不得进入应用。
- 配置读取严格先验签再解密；验签失败时禁用配置，不得绕过。
- 配置变更后重新封装签名，并保持跨端协议一致。
