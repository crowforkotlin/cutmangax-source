<div align="center">
  <a href="https://github.com/CrowForKotlin/CopyManga_Crow">
    <img src="docs/images/logo - 1024px_1.2.5.png" alt="Logo" width="108" height="108">
  </a>

<h3 align="center">⭐⭐⭐PasteMangaX⭐⭐⭐</h3>
</div>

<p>
<img alt="Download" src="https://img.shields.io/github/downloads/crowforkotlin/PasteMangaX/total.svg"/>
<img alt="ViewCount" src="https://views.whatilearened.today/views/github/crowforkotlin/PasteMangaX.svg"/>
</p>

[![Join Telegram](https://img.shields.io/badge/-telegram-red?color=white&logo=telegram&logoColor=blue)](https://t.me/+kFkVVuDOFsFiMzQ1)

- ### **编译**
  - **`OpenCC 是 git submodule，固定 tag ver.1.1.9；克隆后执行 git submodule update --init --recursive`**
  - **`不要切到 master 或 ver.1.4.x：src 清单与 deps 目录名（darts-clone-0.32 / marisa-0.2.6）都对不上 lib_mangax/CMakeLists.txt`**
  - **`opencc_config.h 已由 lib_mangax/src/main/jni/chinese_convert/opencc_config.h 提供，无需修改 OpenCC 源码`**
  - **`需要 JDK 17+、Android SDK Platform 36、build-tools 36.0.0、NDK 30.0.16248370；版本常量见 buildSrc/src/main/kotlin/AppConfigs.kt`**
  - **`local.properties 至少需要 sdk.dir；要打 release 或复用发布签名，再加 key.path、key.store.password、key.password、key.alias 四项`**


- ### **关于项目**
  - **数据来源于拷贝漫画，作者不对其中呈现的任何内容负责。声明：该项目仅用于学习、禁止商用！**
  - **设计ICON、二次创新ICON、框架 --> crowforkotlin**
  - **[Dev分支可预览最新的开发进度](https://github.com/crowforkotlin/PasteMangaX/tree/dev)**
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