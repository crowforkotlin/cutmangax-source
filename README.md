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

[![Join Telegram](https://img.shields.io/badge/-telegram-red?color=white&logo=telegram&logoColor=blue)](https://t.me/+kFkVVuDOFsFiMzQ1)

- ### **编译**
  - **`OpenCC 是 git submodule，固定 tag ver.1.4.2；克隆后执行 git submodule update --init --recursive`**
  - **`换版本必须同时改三处：.gitmodules、lib_mangax/CMakeLists.txt 的源清单与 deps 路径、lib_mangax/src/main/assets/opencc_data（config 结构是单向的，1.4.x 的 config 不能被 1.1.x 解析）`**
  - **`OpenCC 1.4.x 需要 C++17；deps 为 marisa-0.3.1 与 darts-clone-0.32h（darts.h 在 include/ 下）`**
  - **`需要 JDK 17+、Android SDK Platform 36、build-tools 36.0.0、NDK 30.0.16248370；版本常量见 buildSrc/src/main/kotlin/AppConfigs.kt`**
  - **`local.properties 至少需要 sdk.dir；要打 release 或复用发布签名，再加 key.path、key.store.password、key.password、key.alias 四项`**


- ### **关于项目**
  - **数据来源于拷贝漫画，作者不对其中呈现的任何内容负责。声明：该项目仅用于学习、禁止商用！**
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
