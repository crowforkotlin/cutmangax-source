package com.crow.module_main.model.config

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

private val EXTERNAL_GROUP_SCHEME_REGEX =
    Regex("^(https?|mqqapi|mqqopensdkapi)://\\S+$", RegexOption.IGNORE_CASE)

/**
 * `group.json` 的结构。
 *
 * 交流群号与邀请链接会随群满或换群变化，由远程配置下发即可免发版更新；
 * 所有字段都给默认值，保证旧版仅含 `url` / `name` 的配置与缺省字段都能正常反序列化。
 *
 * @property url 交流群跳转链接；配合非空 [qq] 下发且协议合法时点击优先跳转，缺省时退回复制群号。
 * @property name 交流群标题；为空时使用本地字符串资源默认值。
 * @property qq QQ 群号或展示文案；非空时才接管交流群行，纯数字自动拼成 `Group : <群号>`，复制时保留纯群号。
 */
@Serializable
data class GroupLink(
    @SerialName("url") val url: String = "",
    @SerialName("name") val name: String? = null,
    @SerialName("qq") val qq: String? = null,
)

/**
 * 关于页交流群入口的最终展示与交互参数。
 *
 * 把远程配置与本地默认值的合并抽成纯数据计算，避免界面层混入协议白名单与群号格式化分支。
 */
data class ResolvedAboutGroup(
    val groupTitle: String,
    val groupValue: String,
    val groupUrl: String?,
    val groupCopyText: String,
)

/**
 * 合并远程 [GroupLink] 与本地资源默认值。
 *
 * 线上存量 `group.json` 可能仍是未含 `qq` 字段的旧版频道配置，因此仅在远程显式下发非空 `qq` 时才整组替换交流群行；
 * 远程换群但未填新 `url` 时不再回退旧默认链接，避免界面展示新群号却跳转到旧群地址。
 */
fun resolveAboutGroup(
    remote: GroupLink?,
    defaultGroupTitle: String,
    defaultGroupValue: String,
    defaultGroupUrl: String? = null,
): ResolvedAboutGroup {
    val remoteName = remote?.name?.trim()?.takeIf { it.isNotEmpty() }
    val remoteQq = remote?.qq?.trim()?.takeIf { it.isNotEmpty() }
    val remoteUrl = remote?.url?.trim()?.takeIf { it.isExternalGroupLink() }
    val fallbackUrl = defaultGroupUrl?.trim()?.takeIf { it.isExternalGroupLink() }

    if (remoteQq == null) {
        return ResolvedAboutGroup(
            groupTitle = defaultGroupTitle,
            groupValue = defaultGroupValue,
            groupUrl = fallbackUrl,
            groupCopyText = extractGroupCopyText(defaultGroupValue),
        )
    }

    return ResolvedAboutGroup(
        groupTitle = remoteName ?: defaultGroupTitle,
        groupValue = if (remoteQq.all(Char::isDigit)) "Group : $remoteQq" else remoteQq,
        groupUrl = remoteUrl,
        groupCopyText = extractGroupCopyText(remoteQq),
    )
}

private fun extractGroupCopyText(value: String): String =
    value.removePrefix("Group :").trim().ifEmpty { value }

private fun String.isExternalGroupLink(): Boolean =
    EXTERNAL_GROUP_SCHEME_REGEX.matches(this)
