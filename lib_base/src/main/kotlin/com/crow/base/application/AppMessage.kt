package com.crow.base.application

import androidx.annotation.StringRes
import com.crow.base.R

/** 后台任务和非 Compose 界面共用的提示。每次显示时读取当前语言，不缓存已翻译的文本。 */
enum class AppMessage(
    @StringRes private val resource: Int,
) {
    PAGE_CHANGE(R.string.base_msg_page_change),
    PAGE_MISSING(R.string.base_msg_page_missing),
    PAGE_COUNT(R.string.base_msg_page_count),
    PAGE_LIMIT(R.string.base_msg_page_limit),
    PAGE_EMPTY(R.string.base_msg_page_empty),
    PAGE(R.string.base_msg_page),
    ANIME_SEARCH(R.string.base_msg_anime_search),
    ANIME_BROWSE(R.string.base_msg_anime_browse),
    COMIC_SHELF(R.string.base_msg_comic_shelf),
    NOVEL_SHELF(R.string.base_msg_novel_shelf),
    TOPICS(R.string.base_msg_topics),
    COMIC_LIST(R.string.base_msg_comic_list),
    COMIC_CATEGORIES(R.string.base_msg_comic_categories),
    NOVEL_CATEGORIES(R.string.base_msg_novel_categories),
    NOVEL_LIST(R.string.base_msg_novel_list),
    COMIC_SEARCH(R.string.base_msg_comic_search),
    NOVEL_SEARCH(R.string.base_msg_novel_search),
    HISTORY(R.string.base_msg_history),
    CHAPTER_COMMENTS(R.string.base_msg_chapter_comments),
    BOOK_COMMENTS(R.string.base_msg_book_comments),
    DNS(R.string.base_msg_dns),
    RATE_LIMIT(R.string.base_msg_rate_limit),
    WORK_GONE(R.string.base_msg_work_gone),
    OFFICIAL(R.string.base_msg_official),
    LIMITED(R.string.base_msg_limited),
    INCOMPLETE(R.string.base_msg_incomplete),
    REJECTED(R.string.base_msg_rejected),
    UNAVAILABLE(R.string.base_msg_unavailable),
    NO_IMAGES(R.string.base_msg_no_images),
    DOWNLOAD_DIR(R.string.base_msg_download_dir),
    MANIFEST(R.string.base_msg_manifest),
    EMPTY_RESPONSE(R.string.base_msg_empty_response),
    EMPTY_IMAGE(R.string.base_msg_empty_image),
    WRITE(R.string.base_msg_write),
    PARSE(R.string.base_msg_parse),
    BACKUP_INVALID(R.string.base_ui_invalid),
    BACKUP_FORMAT(R.string.base_msg_backup_format),
    BACKUP_VERSION(R.string.base_msg_backup_version),
    DAV_REQUIRED(R.string.base_msg_dav_required),
    DAV_URL(R.string.base_msg_dav_url),
    DAV_NAME(R.string.base_msg_dav_name),
    DAV_CONNECTED(R.string.base_msg_dav_connected),
    DAV_SAVED(R.string.base_msg_dav_saved),
    DAV_MISSING(R.string.base_msg_dav_missing),
    DAV_EMPTY(R.string.base_msg_dav_empty),
    DAV_AUTH(R.string.base_msg_dav_auth),
    DAV_FOLDER(R.string.base_msg_dav_folder),
    DAV_PARENT(R.string.base_msg_dav_parent),
    DAV_FAILED(R.string.base_msg_dav_failed),
    FONT_DIR(R.string.base_msg_font_dir),
    FONT_READ(R.string.base_msg_font_read),
    FONT_EMPTY(R.string.base_msg_font_empty),
    FONT_TYPE(R.string.base_msg_font_type),
    FONT_PARSE(R.string.base_msg_font_parse),
    FONT_IMPORT(R.string.base_msg_font_import),
    FONT_URL(R.string.base_msg_font_url),
    FONT_HTTPS(R.string.base_msg_font_https),
    FONT_MIRRORS(R.string.base_msg_font_mirrors),
    FONT_SIZE(R.string.base_msg_font_size),
    FONT_HASH(R.string.base_msg_font_hash),
    FONT_WRITE(R.string.base_msg_font_write),
    FONT_LIMIT(R.string.base_msg_font_limit),
    FONT_HTTP(R.string.base_msg_font_http),
    CONFIG_MIRRORS(R.string.base_msg_config_mirrors),
    CONFIG_SIGN(R.string.base_msg_config_sign),
    CONFIG_OPEN(R.string.base_msg_config_open),
    CONFIG_CACHE(R.string.base_msg_config_cache),
    CONFIG_ETAG(R.string.base_msg_config_etag),
    CONFIG_LIMIT(R.string.base_msg_config_limit),
    CONFIG_LENGTH(R.string.base_msg_config_length),
    CONFIG_HEX(R.string.base_msg_config_hex),
    TIMEOUT(R.string.base_msg_timeout),
    CONNECTION(R.string.base_msg_connection),
    TLS(R.string.base_msg_tls),
    DECODE(R.string.base_msg_decode),
    DOWNLOAD_FAILED(R.string.base_msg_download_failed),
    LOAD_FAILED(R.string.base_msg_load_failed),
    ;

    operator fun invoke(vararg args: Any): String {
        // 应用初始化前没有可用的资源，只返回诊断标识，不触发未初始化的全局 app。
        if (!BaseApp.initialized) return listOf(name, *args).joinToString(" ")
        return BaseApp.context.getString(resource, *args)
    }
}

/** 网络异常原文可能包含地址，界面只展示可采取的操作。 */
fun Throwable.networkHint(): String? =
    when (this) {
        is java.net.SocketTimeoutException -> AppMessage.TIMEOUT()
        is java.net.UnknownHostException -> AppMessage.DNS()
        is javax.net.ssl.SSLException -> AppMessage.TLS()
        is java.net.SocketException -> AppMessage.CONNECTION()
        else -> null
    }
