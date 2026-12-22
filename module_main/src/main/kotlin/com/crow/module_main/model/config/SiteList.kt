package com.crow.module_main.model.config

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * `site.json` 的结构。
 *
 * 字段名与仓库里的实际 JSON 一一对应，不再使用旧格式那种带尾空格的键
 * （`"webList  "` / `"name  "`），那是对着服务端抓包硬匹配的产物。
 * 现在仓库内容由本项目自己维护，键名统一小写下划线。
 *
 * @property sites 列表组（首页、分类、搜索、小说、账号）主机
 * @property detailSites 详情组（详情、章节表、章节图片）主机
 */
@Serializable
data class SiteList(
    @SerialName("sites") val sites: List<Site> = emptyList(),
    @SerialName("detail_sites") val detailSites: List<Site> = emptyList(),
)

/**
 * 一个可用站点。
 *
 * @property url 站点根地址，明文；旧格式里是 base64，已经没有必要——
 *   签名覆盖整个文件，明文不会带来额外风险，却省掉一次解码与一处校验。
 * @property level 越小越优先；客户端按此排序后取第一个可用项。
 * @property magic 是否需要魔法网络。
 */
@Serializable
data class Site(
    @SerialName("name") val name: String = "",
    @SerialName("url") val url: String = "",
    @SerialName("desc") val desc: String? = null,
    @SerialName("level") val level: Int = 0,
    @SerialName("magic") val magic: Boolean = false,
    @SerialName("updated") val updated: String? = null,
)
