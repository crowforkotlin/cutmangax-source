# 维护实务

本文记录构建、校验、提交、发版与界面并发做法；协作边界见 [AGENTS.md](../AGENTS.md)，技术约束见 [SKILL.md](../.agents/skills/cutmangax/SKILL.md)。

## 版本与构建

- 从 `buildSrc/src/main/kotlin/AppConfigs.kt` 和构建脚本读取版本与工具链，不固化版本；核对 JDK、SDK、NDK 和子模块。
- `scripts/build-user-apk.ps1` 使用支持 UTF-8 无 BOM 的 `pwsh` 执行；`<输出目录>` 为占位，`-Abi` 取 `arm64-v8a`，产物命名为 `cutmangax-<versionName>-user-<abi>-<yyyyMMddHHmmss>.apk`：

```powershell
pwsh -File scripts/build-user-apk.ps1 -OutDir "<输出目录>" -Abi arm64-v8a
```

- Windows PowerShell 5.1 需在同目录生成临时 UTF-8 BOM 副本后执行脚本，执行后清理副本。
- 脚本以 `/MIR` 同步并清理镜像中的多余文件，无需手动同步；镜像目录 `w/build-user-src` 只供构建，禁止存放原稿；同步后使用离线 Gradle 缓存，勿在主仓直接运行 Gradle。
- 测试不升版本；发布时更新 `AppConfigs.kt`，递增 `versionCode`，仅由 `main` 手动触发 `.github/workflows/build.yml`。
- 核验产物包名、版本、ABI、签名和哈希。

## 提交与校验

- 提交信息格式：`<type>(<scope>): 中文摘要`。
- 暂存时逐项明确文件；检查 `git diff --check`、`git diff --numstat` 和 `git ls-files --eol`。
- 禁止 CRLF；不要用 `WriteAllLines`、`Set-Content`、`Out-File` 写文件，保持 UTF-8 无 BOM、LF。
- 提交或推送前，镜像中的 `ktlintCheck` 必须通过；在镜像 Windows 中执行 `.\gradlew.bat ktlintCheck --offline`。失败时用同版本 `ktlint --format` 只改相关排版并复查。
- 按影响范围执行编译与测试；纯文档改动检查链接与脱敏。
- 源码仓只推 `origin main`。推送前先执行 `git fetch origin main`；若远端有新提交，执行 `git rebase origin/main` 并保留用户修改，遇冲突停止，禁止强推。
- 完成后报告改动文件、测试结果与剩余风险。

## 界面与线程

- 同类界面复用同类组件；主题同时适配浅色、深色与动态色，使用主题前景色和背景色。
- 布局适配窄屏、宽屏、大字号与无障碍。
- `AppRoot` 保留页内状态；事件只分发给可见标签。
- Compose 滚动动画使用带帧时钟的组合协程作用域；`pointerInput` 闭包状态纳入 `key` 或通过 `rememberUpdatedState` 读取；`TextMeasurer` 不跨线程共享。
