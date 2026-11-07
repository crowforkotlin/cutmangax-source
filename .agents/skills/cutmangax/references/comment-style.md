# 注释规范

本仓库注释用中文，写「为什么」，不写「是什么」。风格参考 `wasmline` 仓库：
文件或类型级说明放在声明前；方法级注释写契约与约束；行内注释只解释非显然的决定。

## 语言

- 中文注释使用中文标点，句中出现的标识符、路径、命令保持原样。
- 专有名词、API 名、JSON 字段名、错误信息原文不翻译。
- 不写英文段落注释，除非引用的是原文日志或上游英文注释。

## 写什么

| 该写 | 不该写 |
| --- | --- |
| 这段代码为什么必须存在，替代方案为什么不行 | `// 设置名称` 这类复述 |
| 外部约束：服务端行为、Android 限制、ABI 要求 | 「修复了 bug」「迁移完成」这类历史 |
| 会失效的前提：某字段来自远端、某版本后变化 | 对第三方库行为的猜测 |
| 关键常量取值的来源与影响范围 | 逐步解释每行代码 |

## 格式

### 文件或类型说明

```kotlin
/**
 * 把服务端省略或置空的成员补成默认值，使 210 错误信封仍可解析。
 *
 * `MangaXResultResp.mResults` 是非空泛型，服务端在错误响应里不带 `results`，
 * kotlinx.serialization 会抛 MissingFieldException，导致错误文案本身也读不到。
 */
```

- 第一行是一句结论，句号结尾。
- 需要展开时空一行再写段落，不要用列表堆砌。
- 不写 `@author`、`@since`、`@date`、机器名、原始路径。仓库里旧文件残留这类头注释，
  修改该文件时一并删掉，不要新增。

### 方法与属性

```kotlin
/** 时间戳必须每请求新鲜，因此三个鉴权头不能放进静态头表。 */
fun authHeaders(timestampSeconds: Long = System.currentTimeMillis() / 1000L): Map<String, String>
```

单行能说清就单行。参数多或行为有前提时用 `@param` / `@return`，
只写调用方需要知道的约束。

### 行内注释

```kotlin
// 服务端对 user-agent 做大小写敏感的子串黑名单，改成 Kotlin/... 会让全站返回 code=error。
"user-agent" to CopyMangaSigner.SAFARI_UA,
```

- 放在被解释的那一行上方，不放行尾。
- 一句话，不超过一行；超过就说明该抽成 KDoc。

## 原生代码

`lib_mangax/src/main/jni/` 下的自有源码沿用 C++ 注释，同样中文、同样写原因：

```cpp
// 按配置文件路径缓存 SimpleConverter。
// OpenCC 1.4.x 加载一次 s2t 配置与词典约 45 ms，而单次转换只有微秒级：
// 每次 JNI 调用都新建 converter 会让加载成本落在每一次调用上。
```

`OpenCC/` 目录是外部源码（`.gitignore` 排除），**不要翻译或改写其注释**。

## 存量问题

2026-11 的重建提交给约 60 个文件加了大段英文说明，例如
`lib_mangax/.../network/okhttp/JsonTreeCoercer.kt`、`LenientJsonAdapter.kt`、
`tools/download/ComicDownloadStore.kt`，以及散布在各模块 `resp` 数据类里的英文段落。
这些注释内容有效但与规范冲突。修改这些文件时，把涉及的注释改写为中文并压缩到必要信息，
不要整文件重写，也不要为统一语言而单独发起一次全仓改写。

## 删除

`README.cutmangax.md` 已删除。原文件引用的 `reverse-tooling/`、`copymanga_rea/`
不在仓库内，注释里不要再引用它们。
