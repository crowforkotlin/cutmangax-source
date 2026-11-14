@file:Suppress("ConstPropertyName", "SpellCheckingInspection", "MemberVisibilityCanBePrivate")

package com.crow.mangax.model

object MangaXStrings {

    /** Argument that asks the discover screen to open its novel side. */
    const val NOVEL_SECTION = "novel_section"

    const val PATH_WORD = "pathword"
    const val NAME = "name"

    /**
     * 详情页是否只读本地缓存、不发网络请求。
     *
     * 下载管理页点进来的详情页用 true：那里的内容都在磁盘上，进入时没必要再请求
     * 详情与章节接口。其它入口不传，保持原有的联网行为。
     */
    const val OFFLINE_ONLY = "offline_only"
    const val IMAGE_URL = "image_url"
    const val ID = "id"
    const val VALUE = "VALUE"
    const val PMXAPI = "PmxApi"
    const val UpdateDialog = "l"
    const val NoticeDialog = "ll"
    const val FactoryImpl = "FactoryImplementation"

    object URL {

        // (Top-Level Domain，TLD). Reported by the dynamic-site endpoint at
        // startup; the two measured-good hosts are also the fallbacks.
        const val CopyManga01 = "api.copy202602.com"
        const val CopyManga02 = "api.mangacopy.com"

        /**
         * 实测 `/api/v3/h5/homeIndex2` 返回 JSON 的主机。
         *
         * 2026-11-07 实测（`code=200`、`results` 非空才算可用）：
         * - 可用：`api.copy202602.com`、`api.copy-manga.com`、`api.copy2000.online`、
         *   `api.mangacopy.com`
         * - 已失效：`api.manga2026.xyz`（根路径与 API 路径都返回 404 HTML）
         *
         * 只保留两个：静态站点选项就是这两个，多出来的域名只会让远程列表与设置页对不上，
         * 而远程列表本来就要与这张白名单求交集。
         *
         * 之前踩过的坑：远程列表给过 `api.2025copy.com`，每个 `/api/v3` 路径都返回 HTML，
         * 反序列化直接抛异常，首页显示错误占位。所以远程列表必须与本白名单求交集，
         * 不能直接采信。
         */
        val CANDIDATE_COPY_HOSTS = listOf(
            CopyManga01,
            CopyManga02
        )

        /**
         * 设置拷贝站点主机。
         *
         * 接受 `https://host` 或裸 `host`：配置里写的是带协议的完整地址，而设置页的
         * 静态选项只有主机名，两者都要能进来，所以统一在这里归一化后存储。
         */
        fun setCopyMangaUrl(url: String) {
            if (!isUsableCopySite(url)) return
            val host = normalizeCopySite(url)
            CopyManga = "https://$host"
            MangaXPreferencesConfig.saveCopyMangaSite(CopyManga)
        }

        /** 去掉协议、路径与结尾斜杠，只留主机名。 */
        fun normalizeCopySite(url: String): String = url.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .trimEnd('/')
            .substringBefore('/')

        /** 只接受实测能返回 JSON 的主机，见 [CANDIDATE_COPY_HOSTS]。 */
        fun isUsableCopySite(url: String): Boolean {
            val host = normalizeCopySite(url)
            return host.isNotEmpty() && CANDIDATE_COPY_HOSTS.any { it.equals(host, ignoreCase = true) }
        }

        const val WUYA_API_ROUTE = "https://api.badwuya.top"
        const val WUYA_API_IMAGE = "image.badwuya.top"

        var CopyManga = "https://$CopyManga01"
        const val MangaFuna = "https://hi77-overseas.mangafuna.xyz/"
        const val Login = "/api/v3/login"
        const val Reg = "/api/v3/register"

        const val ComicInfo = "/api/v3/comic2/{pathword}"
        const val ComicChapter = "/api/v3/comic/{pathword}/group/{group}/chapters"
        // 章节图片有两个接口，按登录态二选一：
        // - chapter2download 返回全部 size 张且 words 与 contents 等长，但必须带有效 token，
        //   游客请求返回 401（实测：不带 authorization / "Token " / "Token null" 三种都是 401）。
        // - chapter2 游客可用，但服务端只下发 5 张试看图（show_app=true、words=[0..4]）。
        // 实测同一章节：chapter2 -> contents=5；chapter2download -> contents=13/words 13 项。
        const val ComicPage = "/api/v3/comic/{pathword}/chapter2download/{uuid}"
        const val ComicPageGuest = "/api/v3/comic/{pathword}/chapter2/{uuid}"
        const val ComicBrowserHistory = "/api/v3/comic2/{$PATH_WORD}/query"
        const val ComicHistory = "/api/v3/member/browse/comics"
        const val ComicAddToBookshelf = "/api/v3/member/collect/comic"
        const val ComicSearch = "/api/v3/search/comic"
        const val ComicTopic = "/api/v3/topic/{$PATH_WORD}/contents"
        const val ComicTopicInfo = "/api/v3/topic/{$PATH_WORD}"
        const val ComicCommentList = "/api/v3/roasts"
        const val ComicTotalComment = "/api/v3/comments"
        const val ComicTotalCommentSubmit = "/api/v3/member/comment"
        const val ComicCommentSubmit = "/api/v3/member/roast"
        const val UploadIcon = "/api/v3/upload/image/1"

        const val NovelInfo = "/api/v3/book/{pathword}"
        const val NovelChapter = "/api/v3/book/{pathword}/volumes"
        const val NovelBrowserHistory = "/api/v3/book/{pathword}/query"
        const val NovelHistory = "/api/v3/member/browse/books"
    const val NovelCatelogue_BASE = "/api/v3/book/{pathword}/volume/"
        const val NovelAddToBookshelf = "/api/v3/member/collect/book"
        const val NovelSearch = "/api/v3/search/books"

        const val HomePage = "/api/v3/h5/homeIndex2"
        const val RefreshRec = "/api/v3/recs"
        const val UserUpdateInfo = "/api/v3/member/update/info"
        const val UserInfo = "/api/v3/member/info"
        const val BookshelfComic = "/api/v3/member/collect/comics?free_type=1"
        const val BookshelfNovel = "/api/v3/member/collect/books?free_type=1"

        const val DiscoverComicTag = "/api/v3/h5/filter/comic/tags"
        const val DiscoverComicHome = "/api/v3/comics?free_type=1"
        const val DiscoverNovelTag = "/api/v3/h5/filter/book/tags"
        const val DiscoverNovelHome = "/api/v3/books?free_type=1"


        fun setHotMangaUrl(url: String) { HotManga = "https://$url" }

        var HotManga = "https://mapi.hotmangasd.com"

        const val HotManga_Reg = "/api/v3/register"
        const val HotManga_Login = "/api/v3/login"
        const val HotManga_AnimePage = "/api/v3/cartoons?free_type=1"

    /** 番剧筛选项（与漫画 / 轻小说的 h5/filter 接口同源，待验证是否存在） */
    const val DiscoverAnimeTag = "/api/v3/h5/filter/cartoon/tags"
        const val HotManga_AnimeInfoPage = "/api/v3/cartoon2/{$PATH_WORD}"
        const val HotManga_AnimeChapterList = "/api/v3/cartoon/{$PATH_WORD}/chapters2"
        const val HotManga_AnimeVideo = "/api/v3/cartoon/{$PATH_WORD}/chapter/{chapter_uuid}?platform=1"
        const val HotManga_Site = "/api/v3/system/network2?platform=1"
        const val HotManga_Search = "api/v3/search/cartoon?platform=1&free_type=1"
    }

    object Repository {

        /**
         * 配置只允许来自这两个仓库。写死而不是可配置，是因为换源等于换信任根：
         * 客户端内嵌的公钥只保证"内容由持私钥者签署"，不保证"来源是对的"。
         */
        const val MIRROR_GITEE = "https://gitee.com/badwuya/ccc/raw/main/"
        const val MIRROR_GITLAB = "https://gitlab.com/crowforkotlin/cut-repo/-/raw/main/"

        /** 依次尝试，前一个失败（网络、404、验签不过）才用下一个。 */
        val MIRRORS = listOf(MIRROR_GITEE, MIRROR_GITLAB)

        /** 动态站点列表。 */
        const val SITE = "site.json"

        /** 公告；界面已读的版本号记在本地。 */
        const val NOTICE = "notice.json"

        /** 最新版本信息。 */
        const val UPDATE = "update.json"

        /** 历史版本列表。 */
        const val CHANGELOG = "changelog.json"

        /** 拷贝站点请求头补丁。 */
        const val HEADER_COPY = "header-copy.json"

        /** 番剧站点请求头补丁。 */
        const val HEADER_HOT = "header-hot.json"

        /** 交流群链接。 */
        const val GROUP = "group.json"

        /**
         * 章节没有页面时用的占位图。
         *
         * 放在配置仓库而不是应用里：换图不必发版，也不需要再引一个 drawable。
         * 它不参与验签（是图片不是配置），也不影响任何判定逻辑。
         */
        const val IMAGE_ERROR = MIRROR_GITEE + "img/comic_error.png"

        /** 签名文件与目标文件同目录，名字加 `.sig` 后缀。 */
        const val SIGNATURE_SUFFIX = ".sig"

        fun fileUrl(mirror: String, file: String) = mirror + file

        fun signatureUrl(mirror: String, file: String) = mirror + file + SIGNATURE_SUFFIX
    }
}
