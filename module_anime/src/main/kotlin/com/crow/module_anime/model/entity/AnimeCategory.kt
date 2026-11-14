package com.crow.module_anime.model.entity

/**
 * 番剧筛选项里的「类别」。
 *
 * 数据来自 `/api/v3/h5/filter/cartoon/tags`（与漫画 / 轻小说的筛选项接口同源），
 * 列表接口按 `theme=<pathWord>` 过滤；名字只用于显示。
 */
data class AnimeCategory(
    val name: String,
    val pathWord: String,
)
