@file:Suppress("ConstPropertyName", "SpellCheckingInspection", "MemberVisibilityCanBePrivate")

package com.crow.mangax.model

import com.crow.mangax.model.copy.CopySiteResolver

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
    const val NoticeDialog = "ll"
    const val FactoryImpl = "FactoryImplementation"

    object URL {
        private const val PROJECT_PATH = "crowforkotlin/cutmangax-source"
        const val Project = "https://github.com/$PROJECT_PATH"
        const val LATEST_RELEASE = "https://api.github.com/repos/$PROJECT_PATH/releases/latest"
        const val RELEASE_CHECKSUMS = "SHA256SUMS.txt"
        const val LATEST_CHECKSUMS = "$Project/releases/latest/download/$RELEASE_CHECKSUMS"
        const val RELEASE_ASSET_HOST = "release-assets.githubusercontent.com"

        fun releasePage(tag: String) = "$Project/releases/tag/$tag"

        fun releaseAsset(
            tag: String,
            name: String,
        ) = "$Project/releases/download/$tag/$name"

        fun releaseConfig(tag: String) =
            "https://raw.githubusercontent.com/$PROJECT_PATH/refs/tags/$tag/buildSrc/src/main/kotlin/AppConfigs.kt"

        // 列表组：实测 `/api/v3/h5/homeIndex2` 可用的五个主机，内容一致。
        // 第一个也是默认值，远程列表全部失败时回退到它。
        const val CopyManga01 = "api.copy202602.com"
        const val CopyManga02 = "api.mangacopy.com"
        const val CopyManga03 = "api.copy202601.com"
        const val CopyManga04 = "api.copy-manga.com"
        const val CopyManga05 = "api.copy2000.online"

        // 详情组（mapi.*）：Cloudflare 三个 + 腾讯云三个，顺序即回退顺序。
        const val CopyDetail01 = "mapi.elfgjfghkk.club"
        const val CopyDetail02 = "mapi.fgjfghkkcenter.club"
        const val CopyDetail03 = "mapi.fgjfghkk.club"
        const val CopyDetail04 = "mapi.hotmangasg.com"
        const val CopyDetail05 = "mapi.hotmangasd.com"
        const val CopyDetail06 = "mapi.hotmangasf.com"

        /**
         * 列表组的**回退**主机，按尝试顺序排列。
         *
         * 2026-11-17 复测（`code=200` 且 `results.recComics.total` 非空才算可用）：
         * 五者内容一致，列表 `total` 都是 56503，所以任一可用时行为相同。
         * `api.manga2026.xyz` 已失效：`/api/v3/h5/homeIndex2` 与小说路径返回 HTML，
         * 它是 `mapi.*` 那一组的别名，只提供详情。
         *
         * 这不是准入白名单：远程 `site.json` 下发的新主机只要探测通过就会被采用。
         * 之前踩过的坑（远程给过每个 `/api/v3` 路径都返回 HTML 的域名）现在由
         * [com.crow.mangax.model.copy.CopySiteResolver] 的探测兜住，而不是靠静态列表。
         */
        val CANDIDATE_COPY_HOSTS =
            listOf(
                CopyManga01,
                CopyManga02,
                CopyManga03,
                CopyManga04,
                CopyManga05,
            )

        /**
         * 详情、章节表、章节图片的主机（`mapi.*` 组）。
         *
         * 与列表主机分成两组不是可选优化，而是当前服务端的数据裁切：
         * `/api/v3/comic2/{pw}`、`.../group/default/chapters`、`.../chapter/{uuid}` 在
         * `api.copy2026*` 上返回 `code:200` + `results:null`（或 `total:0`），同一路径在
         * `mapi.*` 上才有 `comic`/`groups`/`contents`。反过来 `mapi.*` 不提供
         * `/api/v3/h5/homeIndex2`、小说与所有 `member` 下的路径。
         *
         * 2026-11-17 实测：六个 `mapi.*` 主机全部可用且内容一致，其中
         * `hotmangasg/d/f` 与 `elfgjfghkk` 系列是两批不同机房，任一不可达时可换另一批。
         * 因此这里留全部六个，按"先 Cloudflare 后腾讯云"排列（与番剧侧同序）。
         *
         * 与列表组一样，这是**回退**列表而非准入白名单：远程 `site.json` 的
         * `detail_sites` 里探测通过的新主机同样会被采用。
         */
        val CANDIDATE_COPY_DETAIL_HOSTS =
            listOf(
                CopyDetail01,
                CopyDetail02,
                CopyDetail03,
                CopyDetail04,
                CopyDetail05,
                CopyDetail06,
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
        fun normalizeCopySite(url: String): String =
            url
                .trim()
                .removePrefix("https://")
                .removePrefix("http://")
                .trimEnd('/')
                .substringBefore('/')

        /**
         * 只做语法校验，不再与内置白名单求交。
         *
         * 原来的实现要求主机必须出现在 [CANDIDATE_COPY_HOSTS] 里，等于"远程配置永远改不了
         * 站点"——服务端换域名时只能发新版 APK。现在信任根是 `site.json` 的签名，
         * 采用前由 [com.crow.mangax.model.copy.CopySiteResolver] 探测该主机是否真的按
         * API 协议回 JSON，这比静态列表更能反映当下可用性。
         */
        fun isUsableCopySite(url: String): Boolean = CopySiteResolver.isValidHost(normalizeCopySite(url))

        const val WUYA_API_ROUTE = "https://api.badwuya.top"
        const val WUYA_API_IMAGE = "image.badwuya.top"

        var CopyManga = "https://$CopyManga01"

        /**
         * 详情组当前主机。
         *
         * 与 [CopyManga] 独立：两者不是"同一站点的不同线路"，而是职责不同的两个后端，
         * 用同一个变量会导致改站点时把详情请求打到只提供列表的主机上。
         */
        var CopyMangaDetail = "https://$CopyDetail05"

        /**
         * 设置详情组主机。
         *
         * 接受 `https://host` 或裸 `host`。与列表组同理：语法合法即可采用，
         * 真正的准入判断是 [CopySiteResolver] 的探测（该主机是否按 API 协议回 JSON）。
         */
        fun setCopyDetailUrl(url: String) {
            val host = normalizeCopySite(url)
            if (!CopySiteResolver.isValidHost(host)) return
            CopyMangaDetail = "https://$host"
            MangaXPreferencesConfig.saveCopyDetailSite(CopyMangaDetail)
        }

        /** 详情组主机的可读名字，供日志与诊断使用。 */
        fun copyDetailHost(): String = normalizeCopySite(CopyMangaDetail)

        /**
         * 静态资源基址：相对路径的头像等拼在它后面。
         *
         * 原来的 `hi77-overseas.mangafuna.xyz` 已失效（TLS 直接断开，2026-11 实测）。
         * 当前 `network2` 下发的 `static` 字段是 `s3.mangafunb.fun`，评论里的
         * `user_avatar` 也都指向它（`https://s3.mangafunb.fun/user/cover/...`），
         * 所以相对路径拼这个主机。
         */
        const val MangaFuna = "https://s3.mangafunb.fun/"
        const val Login = "/api/v3/login"
        const val Reg = "/api/v3/register"

        const val ComicInfo = "/api/v3/comic2/{pathword}"
        const val ComicChapter = "/api/v3/comic/{pathword}/group/{group}/chapters"

        /**
         * 章节图片。
         *
         * 只有一个端点：`/chapter/{uuid}`。它不要求 token，游客拿到的是完整的
         * `size` 张（与 `contents` 等长），文件名里的 `h1500x` 由 `webp` 头决定扩展名。
         *
         * 之前用的是 `chapter2download`（需 token，否则 401）与 `chapter2`（游客只有
         * 5 张试读）两条分支。2026-11 实测两者在详情组主机上都已 404，`chapter` 反而
         * 对游客返回全部页面，所以分支取消，不再按登录态二选一。
         */
        const val ComicPage = "/api/v3/comic/{pathword}/chapter/{uuid}"

        /** 登录态同步漫画阅读进度到主站（与官方 3.0.9 阅读请求同路径，仅用于触发服务端记录 browse） */
        const val ComicReadSync = "/api/v3/comic/{pathword}/chapter2/{uuid}"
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

        fun setHotMangaUrl(url: String) {
            HotManga = "https://$url"
        }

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

        fun fileUrl(
            mirror: String,
            file: String,
        ) = mirror + file

        fun signatureUrl(
            mirror: String,
            file: String,
        ) = mirror + file + SIGNATURE_SUFFIX
    }
}
