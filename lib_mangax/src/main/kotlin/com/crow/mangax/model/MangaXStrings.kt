@file:Suppress("ConstPropertyName", "SpellCheckingInspection", "MemberVisibilityCanBePrivate")

package com.crow.mangax.model

object MangaXStrings {

    /** Argument that asks the discover screen to open its novel side. */
    const val NOVEL_SECTION = "novel_section"

    const val PATH_WORD = "pathword"
    const val NAME = "name"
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
        const val CopyManga02 = "api.manga2026.xyz"

        /**
         * Hosts confirmed to answer /api/v3 with JSON.
         *
         * On 2026-11-04 the remote site list returned api.2025copy.com, which
         * answers every /api/v3 path with an HTML page, so Moshi failed with
         * "Use JsonReader.setLenient(true) to accept malformed JSON at path $"
         * and the home page showed its error placeholder. Only hosts listed here
         * are accepted from that remote list.
         */
        val CANDIDATE_COPY_HOSTS = listOf(CopyManga01, CopyManga02)

        fun setCopyMangaUrl(url: String) {
            if (!isUsableCopySite(url)) return
            CopyManga = "https://$url"
            MangaXPreferencesConfig.saveCopyMangaSite(CopyManga)
        }

        /** Accept-or-keep guard for the dynamic site override. */
        fun isUsableCopySite(host: String): Boolean {
            val clean = host.trim()
                .removePrefix("https://")
                .removePrefix("http://")
                .trimEnd('/')
                .substringBefore('/')
            return clean.isNotEmpty() && CANDIDATE_COPY_HOSTS.any { it.equals(clean, ignoreCase = true) }
        }

        const val WUYA_API_ROUTE = "https://api.badwuya.top"
        const val WUYA_API_IMAGE = "image.badwuya.top"

        var CopyManga = "https://$CopyManga01"
        const val MangaFuna = "https://hi77-overseas.mangafuna.xyz/"
        const val Login = "/api/v3/login"
        const val Reg = "/api/v3/register"

        const val ComicInfo = "/api/v3/comic2/{pathword}"
        const val ComicChapter = "/api/v3/comic/{pathword}/group/{group}/chapters"
        const val ComicPage = "/api/v3/comic/{pathword}/chapter2/{uuid}"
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
        const val NovelCatelogue = "/api/v3/book/{pathword}/volume/1847"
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
        const val HotManga_AnimeInfoPage = "/api/v3/cartoon2/{$PATH_WORD}"
        const val HotManga_AnimeChapterList = "/api/v3/cartoon/{$PATH_WORD}/chapters2"
        const val HotManga_AnimeVideo = "/api/v3/cartoon/{$PATH_WORD}/chapter/{chapter_uuid}?platform=1"
        const val HotManga_Site = "/api/v3/system/network2?platform=1"
        const val HotManga_Search = "api/v3/search/cartoon?platform=1&free_type=1"
    }

    object Repository {
        const val HOST_B = "https://gitlab.com/"
        const val HOST_A = "https://gitee.com/"

        const val IMAGE_ERROR = "${HOST_A}crowforkotlin/pastemangax/-/raw/main/Image/comic_error.png"
        const val GROUP = "${HOST_A}crowforkotlin/pastemangax/-/raw/main/group"
        const val UpdateHistory = "${HOST_A}crowforkotlin/pastemangax/-/raw/main/updateHistory.json"

        const val SITE_A = "${HOST_A}badwuya/as-the-black-wings-slowly-fell/raw/main/site"
        const val KEY_A = "${HOST_A}badwuya/as-the-black-wings-slowly-fell/raw/main/key"
        const val NOTICE_A = "${HOST_A}badwuya/as-the-black-wings-slowly-fell/raw/main/notice"
        const val UPDATE_INFO_A = "${HOST_A}badwuya/as-the-black-wings-slowly-fell/raw/main/updateInfo"
        const val COPY_H_A = "${HOST_A}badwuya/as-the-black-wings-slowly-fell/raw/main/h1"
        const val HOT_H_A = "${HOST_A}badwuya/as-the-black-wings-slowly-fell/raw/main/h2"

        const val SITE_B = "${HOST_B}crowforkotlin/pastemangax/-/raw/main/site"
        const val KEY_B = "${HOST_B}crowforkotlin/pastemangax/-/raw/main/key"
        const val NOTICE_B = "${HOST_B}crowforkotlin/pastemangax/-/raw/main/notice"
        const val UPDATE_INFO_B = "${HOST_B}crowforkotlin/pastemangax/-/raw/main/updateInfo"
        const val COPY_H_B = "${HOST_B}crowforkotlin/pastemangax/-/raw/main/h1"
        const val HOT_H_B = "${HOST_B}crowforkotlin/pastemangax/-/raw/main/h2"
    }
}