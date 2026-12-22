package com.crow.module_main.model.intent

import com.crow.base.ui.viewmodel.mvi.BaseMviIntent
import com.crow.module_main.model.config.Changelog
import com.crow.module_main.model.config.GroupLink
import com.crow.module_main.model.config.HeaderPatch
import com.crow.module_main.model.config.Notice
import com.crow.module_main.model.config.SiteList
import com.crow.module_main.model.config.UpdateInfo

open class AppIntent : BaseMviIntent() {
    /** 历史版本列表，来自 `changelog.json`。 */
    data class GetChangelog(
        val resp: Changelog? = null,
    ) : AppIntent()

    /** 最新版本信息，来自 `update.json`。 */
    data class GetUpdate(
        val resp: UpdateInfo? = null,
    ) : AppIntent()

    /** 交流群链接，来自 `group.json`。 */
    data class GetGroup(
        val resp: GroupLink? = null,
    ) : AppIntent()

    /** 动态站点列表，来自 `site.json`。 */
    data class GetSite(
        val resp: SiteList? = null,
    ) : AppIntent()

    /** 公告，来自 `notice.json`。 */
    data class GetNotice(
        val resp: Notice? = null,
    ) : AppIntent()

    /** 拷贝站点请求头补丁，来自 `header-copy.json`。 */
    data class GetHeaderCopy(
        val resp: HeaderPatch? = null,
    ) : AppIntent()

    /** 番剧站点请求头补丁，来自 `header-hot.json`。 */
    data class GetHeaderHot(
        val resp: HeaderPatch? = null,
    ) : AppIntent()
}
