package com.crow.module_main.model.config

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/**
 * `update.json` 与 `changelog.json` 共用的版本条目。
 *
 * @property versionCode 与 APK 的 versionCode 对齐，是判断"有没有新版本"的唯一依据。
 * @property urls 下载渠道；`online` 为 true 表示可以直接在应用内下载。
 */
@Serializable
data class Release(
    @SerialName("version_code") val versionCode: Int = 0,
    @SerialName("version_name") val versionName: String = "",
    @SerialName("time") val time: String? = null,
    @SerialName("title") val title: String = "",
    @SerialName("content") val content: String? = null,
    @SerialName("urls") val urls: List<DownloadUrl> = emptyList(),
    /** 仅用于列表展开状态，不参与序列化。 */
    @Transient var expanded: Boolean = false,
)

/** 一个下载渠道。 */
@Serializable
data class DownloadUrl(
    @SerialName("name") val name: String = "",
    @SerialName("url") val url: String = "",
    /** true 表示指向 APK 直链，可在应用内下载；false 表示跳转浏览器。 */
    @SerialName("online") val online: Boolean = false,
    /** 可选，来自签名配置，按安装包分别校验。旧配置仍需验证包名、版本和签名。 */
    @SerialName("sha256") val sha256: String? = null,
)

/**
 * `update.json` 的结构。
 *
 * @property force 是否强制更新。
 * @property forceVersionCode 低于该版本必须更新，高于它的旧版本只提示。
 */
@Serializable
data class UpdateInfo(
    @SerialName("force") val force: Boolean = false,
    @SerialName("force_version_code") val forceVersionCode: Int = 0,
    @SerialName("latest") val latest: Release = Release(),
)

/** `changelog.json` 的结构，顺序即展示顺序。 */
@Serializable
data class Changelog(
    @SerialName("releases") val releases: List<Release> = emptyList(),
)
