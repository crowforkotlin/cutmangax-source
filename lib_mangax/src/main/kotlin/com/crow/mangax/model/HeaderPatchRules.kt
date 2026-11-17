package com.crow.mangax.model

/**
 * 头补丁的应用规则。
 *
 * 抽成纯函数是为了能脱离 Android/MMKV 做单元测试：这份规则决定"远程配置能不能
 * 撤销上一次下发的头"，写错的表现是某个键永远留在头表里（比如某次把 `version`
 * 改成被服务端拉黑的值，之后每次下发都无效），只在真机上很难复现。
 *
 * 语义是**替换而非累加**：以调用方给的默认表（`base`）为起点，套用本次补丁。
 * 因此"上一次下发新增的键、这一次没再下发"就等于撤销，不需要运维再发一份 remove。
 */
object HeaderPatchRules {

    /**
     * 不允许远程删除或改写的头。
     *
     * `authorization` 由登录态决定，`PmxApi` 是拦截器的分流标记——
     * 远程改动会让请求带上别人的账号，或打到错的主机。
     */
    private val RESERVED = listOf("authorization", MangaXStrings.PMXAPI)

    private fun isReserved(key: String) = RESERVED.any { it.equals(key, ignoreCase = true) }

    /**
     * 把 [remove] / [append] 套用到 [base] 的副本上。
     *
     * @param base 默认头表，调用方负责提供（通常是本地默认值，不含上一份补丁）
     * @param remove 要删掉的键，大小写不敏感
     * @param append 要设置或覆盖的键值
     * @return 新的头表；[base] 不被修改
     */
    fun apply(
        base: Map<String, String>,
        remove: Collection<String>,
        append: Map<String, String>,
    ): Map<String, String> {
        val result = LinkedHashMap(base)
        for (key in remove) {
            if (isReserved(key)) continue
            result.keys.removeAll { it.equals(key, ignoreCase = true) }
        }
        for ((key, value) in append) {
            if (isReserved(key)) continue
            result[key] = value
        }
        return result
    }
}
