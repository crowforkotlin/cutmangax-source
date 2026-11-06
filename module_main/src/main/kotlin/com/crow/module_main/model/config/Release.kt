package com.crow.module_main.model.config

import com.squareup.moshi.Json

/**
 * `update.json` 与 `changelog.json` 共用的版本条目。
 *
 * @property versionCode 与 APK 的 versionCode 对齐，是判断"有没有新版本"的唯一依据。
 * @property urls 下载渠道；`online` 为 true 表示可以直接在应用内下载。
 */
data class Release(
    @Json(name = "version_code") val versionCode: Int = 0,
    @Json(name = "version_name") val versionName: String = "",
    @Json(name = "time") val time: String? = null,
    @Json(name = "title") val title: String = "",
    @Json(name = "content") val content: String? = null,
    @Json(name = "urls") val urls: List<DownloadUrl> = emptyList(),
    /** 仅用于列表展开状态，不参与序列化。 */
    @Json(ignore = true) var expanded: Boolean = false
)

/** 一个下载渠道。 */
data class DownloadUrl(
    @Json(name = "name") val name: String = "",
    @Json(name = "url") val url: String = "",
    /** true 表示指向 APK 直链，可在应用内下载；false 表示跳转浏览器。 */
    @Json(name = "online") val online: Boolean = false
)

/**
 * `update.json` 的结构。
 *
 * @property force 是否强制更新。
 * @property forceVersionCode 低于该版本必须更新，高于它的旧版本只提示。
 */
data class UpdateInfo(
    @Json(name = "force") val force: Boolean = false,
    @Json(name = "force_version_code") val forceVersionCode: Int = 0,
    @Json(name = "latest") val latest: Release = Release()
)

/** `changelog.json` 的结构，顺序即展示顺序。 */
data class Changelog(
    @Json(name = "releases") val releases: List<Release> = emptyList()
)
