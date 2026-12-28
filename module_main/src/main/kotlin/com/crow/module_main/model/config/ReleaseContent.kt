package com.crow.module_main.model.config

/**
 * 提取可展示的更新日志正文。
 *
 * null、空串与纯空白统一视为无正文并返回 null，供版本历史页与设置页共用，
 * 避免两处判定不一致；有正文时保留原始文本（含首尾空白与换行），不修改数据格式。
 */
fun releaseContentOrNull(content: String?): String? = content?.takeIf { it.isNotBlank() }
