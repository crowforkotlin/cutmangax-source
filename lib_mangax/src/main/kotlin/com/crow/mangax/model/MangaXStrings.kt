@file:Suppress("ConstPropertyName", "SpellCheckingInspection", "MemberVisibilityCanBePrivate")

package com.crow.mangax.model

object MangaXStrings {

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

        fun setCopyMangaUrl(url: String) {
            CopyManga = "https://$url"
            MangaXPreferencesConfig.saveCopyMangaSite(CopyManga)
        }

        const val WUYA_API_ROUTE = "https://api.badwuya.top"
        const val WUYA_API_IMAGE = "image.badwuya.top"

        // (Top-Level Domain，TLD)
        const val CopyManga01 = "api.copy2000.online"
        const val CopyManga02 = "www.mangacopy.com"

        var CopyManga = "https://$CopyManga01"
        const val MangaFuna = "https://hi77-overseas.mangafuna.xyz/"
        const val Login = "/api/v3/login"
        const val Reg = "/api/v3/register"

        const val ComicInfo = "/api/v3/comic2/{pathword}?platform=3"
        const val ComicChapter = "/api/v3/comic/{pathword}/group/{group}/chapters?platform=3"
        const val ComicPage = "/api/v3/comic/{pathword}/chapter2/{uuid}?platform=3"
        const val ComicBrowserHistory = "/api/v3/comic2/{$PATH_WORD}/query?platform=3"
        const val ComicHistory = "/api/v3/member/browse/comics?platform=3"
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
        const val NovelHistory = "/api/v3/member/browse/books?platform=3"
        const val NovelCatelogue = "/api/v3/book/{pathword}/volume/1847"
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