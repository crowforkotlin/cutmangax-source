package com.crow.module_book.reader.mode

/** 阅读模式合法区间：与 ComicCategories 的 0..7 常量保持一致。 */
const val READER_MODE_MIN = 0
const val READER_MODE_MAX = 7

private const val PER_COMIC_MODE_KEY_PREFIX = "book_reader_per_comic_mode_v1"
private const val WORK_SOURCE_UUID = "uuid"
private const val WORK_SOURCE_PATHWORD = "pathword"

fun isValidReaderMode(mode: Int): Boolean = mode in READER_MODE_MIN..READER_MODE_MAX

/**
 * 构造账号+作品的本地存储键。
 *
 * 用长度前缀分隔账号与作品标识，避免含分隔符或拼接后相同的内容发生碰撞；
 * 游客账号为空串，仍以长度 0 参与编码，与真实登录用户隔离；仅作品标识缺失时返回 null，
 * 调用方据此隐藏开关。作品优先使用 comicUuid，为空时回退到 pathword，并标注来源避免同名冲突。
 */
fun perComicReaderModeKey(
    account: String,
    comicUuid: String,
    pathword: String,
): String? {
    val (source, work) =
        when {
            comicUuid.isNotBlank() -> WORK_SOURCE_UUID to comicUuid
            pathword.isNotBlank() -> WORK_SOURCE_PATHWORD to pathword
            else -> return null
        }
    return "$PER_COMIC_MODE_KEY_PREFIX:${account.length}:$account:${source.length}:$source:${work.length}:$work"
}

/** 只接受 0..7 的已存模式，越界或未命中视为没有本书覆盖。 */
fun storedPerComicReaderMode(raw: Int): Int? = raw.takeIf(::isValidReaderMode)

/** 本书覆盖合法时优先使用，否则回退到全局阅读模式。 */
fun resolveReaderMode(
    overrideMode: Int?,
    globalMode: Int,
): Int = overrideMode?.takeIf(::isValidReaderMode) ?: globalMode
