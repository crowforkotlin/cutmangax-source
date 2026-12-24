<div align="center">
  <a href="https://github.com/crowforkotlin/cutmangax-source">
    <img src="docs/images/logo - 1024px_1.2.5.png" alt="Logo" width="108" height="108">
  </a>

<h3 align="center">⭐⭐⭐CutmangaX⭐⭐⭐</h3>
</div>

<p>
<img alt="Download" src="https://img.shields.io/github/downloads/crowforkotlin/cutmangax-source/total.svg"/>
<img alt="ViewCount" src="https://views.whatilearened.today/views/github/crowforkotlin/cutmangax-source.svg"/>
</p>

- ### **编译**
  - **`OpenCC 是 git submodule，固定 tag ver.1.4.2；克隆后执行 git submodule update --init --recursive`**
  - **`换版本必须同时改三处：.gitmodules、lib_mangax/CMakeLists.txt 的源清单与 deps 路径、lib_mangax/src/main/assets/opencc_data（config 结构是单向的，1.4.x 的 config 不能被 1.1.x 解析）`**
  - **`OpenCC 1.4.x 需要 C++17；deps 为 marisa-0.3.1 与 darts-clone-0.32h（darts.h 在 include/ 下）`**
  - **`需要 JDK 21（Lint 需要）、CMake 3.22.1、Android SDK Platform 37.0、build-tools 36.0.0、NDK 30.0.16248370；版本常量见 buildSrc/src/main/kotlin/AppConfigs.kt`**
  - **`local.properties 至少需要 sdk.dir；要打 release，再加 key.path、key.store.password、key.password、key.alias 四项`**


- ### **关于项目**
  - **数据来源于拷贝漫画，作者不对其中呈现的任何内容负责。源代码许可见 [LICENSE](LICENSE)。第三方内容的权利归原权利人所有。**
  - **设计ICON、二次创新ICON、框架 --> crowforkotlin**
  - **[GitHub 仓库可查看最新的开发进度](https://github.com/crowforkotlin/cutmangax-source)**
- ### **问题或方案参考及开源贡献**
  - **✅[Mihonapp - Author : mihon](https://github.com/mihonapp/mihon)**
  - **✅[Kotatsu - Author : KotatsuApp](https://github.com/KotatsuApp/Kotatsu)**
<br></br>
- ### **阅读器（支持屏幕旋转、缩放）**
<table>
	<tr>
		<td align="center"><img src="docs/images/1.3.2_light_comic.jpg"></td>
		<td align="center"><img src="docs/images/1.3.2_dark_comic.jpg"></td>
		<td align="center"><img src="docs/images/1.3.2_dark_standard.jpg"></td>
		<td align="center"><img src="docs/images/1.3.2_light_stript.jpg"></td>
	</tr>
    <tr>
		<td align="center">默认状态</td>
		<td align="center">选项</td>
        <td align="center">默认经典</td>
        <td align="center">无限条漫</td>
	</tr>
</table>

#### 浅色模式
<table>
	<tr>
		<td align="center"><img src="docs/images/1.3.2_light_home.jpg"></td>
		<td align="center"><img src="docs/images/1.3.2_light_discover.jpg"></td>
		<td align="center"><img src="docs/images/1.3.2_light_bookshelf.jpg"></td>
		<td align="center"><img src="docs/images/1.3.2_light_anime.jpg"></td>
	</tr>
    <tr>
		<td align="center">主页</td>
		<td align="center">漫画</td>
        <td align="center">书架</td>
        <td align="center">番剧</td>
	</tr>
</table>
<table>
	<tr>
		<td align="center"><img src="docs/images/1.3.2_light_history.jpg"></td>
		<td align="center"><img src="docs/images/1.3.2_light_topic.jpg"></td>
		<td align="center"><img src="docs/images/1.3.2_light_search.jpg"></td>
		<td align="center"><img src="docs/images/1.3.2_light_comic_info.jpg"></td>
	</tr>
    <tr>
		<td align="center">历史记录</td>
		<td align="center">专题</td>
        <td align="center">搜索</td>
        <td align="center">漫画信息</td>
	</tr>
</table>

#### 深色模式
<table>
	<tr>
		<td align="center"><img src="docs/images/1.3.2_dark_home.jpg"></td>
		<td align="center"><img src="docs/images/1.3.2_dark_discover.jpg"></td>
		<td align="center"><img src="docs/images/1.3.2_dark_bookshelf.jpg"></td>
		<td align="center"><img src="docs/images/1.3.2_dark_anime.jpg"></td>
	</tr>
    <tr>
		<td align="center">主页</td>
		<td align="center">漫画</td>
        <td align="center">书架</td>
        <td align="center">番剧</td>
	</tr>
</table>
<table>
	<tr>
		<td align="center"><img src="docs/images/1.3.2_dark_history.jpg"></td>
		<td align="center"><img src="docs/images/1.3.2_dark_topic.jpg"></td>
		<td align="center"><img src="docs/images/1.3.2_dark_search.jpg"></td>
		<td align="center"><img src="docs/images/1.3.2_dark_comic_info.jpg"></td>
	</tr>
    <tr>
		<td align="center">历史记录</td>
		<td align="center">专题</td>
        <td align="center">搜索</td>
        <td align="center">漫画信息</td>
	</tr>
</table>

## 本地验证

先执行 `git submodule update --init --recursive`，确保 OpenCC 已就绪。使用 JDK 21 运行
`./gradlew :app:assembleDebug testDebugUnitTest :app:lintDebug`（Windows 使用 `gradlew.bat`）。
默认跳过真实接口测试。如需访问远端接口，在本地设置环境变量 `LIVE_API=1` 后重跑测试。
独立调试包使用 `.phase1` 后缀与 debug 签名，不需要发布密钥。旧版升级后凭据会迁移到设备密钥保护的存储，降级可能需要重新登录。
配置工具的原生互操作测试需要 C 编译器，在 Linux 或 macOS 的 `tools/config-signer` 下运行 `npm ci && node --test`，使用临时测试密钥。

GitHub Actions 默认仅构建调试包。签名发布需要在 main 手动勾选 release，
并在 release 环境配置 `RELEASE_KEYSTORE_BASE64`（签名文件）和 `RELEASE_PROPERTIES_BASE64`
（只包含 `key.store.password`、`key.password`、`key.alias` 的 Java properties 文件），均使用 Base64 编码。
请限制 release 环境的访问权限。工作流将 APK 和 mapping 分开归档。

### 开发检查

使用 JDK 21，在仓库根目录运行。Windows 可将 `./gradlew` 换成 `gradlew.bat`。

- `./gradlew :app:assembleDebug testDebugUnitTest :app:lintDebug` 构建独立测试版并检查所有模块。
- `./gradlew ktlintCheck` 运行 Kotlin 风格检查，不改写文件。CI 会检查各模块 src 目录的 Kotlin 源文件，Compose 函数保留大写开头的命名惯例。
- `python -m unittest discover -s scripts -p 'test_*.py'` 检查 SQLite 迁移数据和中英文界面文案的参数。
- 已连接的测试设备上可用 `./gradlew :lib_mangax:connectedDebugAndroidTest` 运行 Room 迁移测试。测试数据库独立于应用，使用已导出的 v6 表和重建的 v4 章节表。
- `tools/config-signer` 下运行 `npm ci --ignore-scripts` 和 `node --test` 检查配置兼容性。原生用例需要 C 编译器。

[变更记录](CHANGELOG.md) · [待办](docs/todo.md)
