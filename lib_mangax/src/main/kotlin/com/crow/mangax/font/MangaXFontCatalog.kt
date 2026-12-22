package com.crow.mangax.font

import com.crow.mangax.model.MangaXPreferencesConfig

/**
 * 字体清单：远程 `fonts.json` 优先，网络或校验失败时用编译进 APK 的兜底清单。
 *
 * 远程清单由 fonts 仓库维护，带 Ed25519 签名；新增字体只需要传 Release 附件、
 * 改清单并重新签名，客户端下一次启动或进设置页就会看到，不必发版。
 *
 * 兜底清单不是「另一份要同步维护的数据」：它只覆盖首次安装且离线的情形。
 * 远程清单一旦成功解析就会一直用缓存，直到下一份合法清单覆盖它。
 *
 * 为什么「跟随系统」不在远程清单里：它是客户端行为（返回 null 让界面走系统字体），
 * 不是可下载资产；放进远程清单等于让远端可以删掉默认回退项。
 */
object MangaXFontCatalog {
    /** 跟随系统。默认选中项，也是字体文件缺失或 id 失效时的回退值。 */
    const val SYSTEM_ID = "system"

    /** 寒蝉半圆体。 */
    const val HANCHAN_HALF_ROUND_ID = "hanchan-half-round"

    /** 寒蝉全圆体。 */
    const val HANCHAN_FULL_ROUND_ID = "hanchan-full-round"

    /** 霞鹜文楷。 */
    const val LXGW_WENKAI_ID = "lxgw-wenkai"

    /** 仓耳今楷。 */
    const val CANGER_JIN_KAI_ID = "canger-jin-kai-01-w04"

    /** 字体清单地址；raw 会 302 到 raw.giteeusercontent.com，由 OkHttp 跟随。 */
    const val MANIFEST_URL = "https://gitee.com/natsuki486/fonts/raw/main/fonts.json"

    /** 清单的 Ed25519 分离签名（128 位十六进制文本）。 */
    const val MANIFEST_SIGNATURE_URL = "https://gitee.com/natsuki486/fonts/raw/main/fonts.json.sig"

    /** 由发布工具生成的 size/sha256 清单；与 fonts.json 分开，避免人手写哈希。 */
    const val LOCK_URL = "https://gitee.com/natsuki486/fonts/raw/main/fonts.lock.json"

    /** 哈希清单的 Ed25519 分离签名。 */
    const val LOCK_SIGNATURE_URL = "https://gitee.com/natsuki486/fonts/raw/main/fonts.lock.json.sig"

    /** 跟随系统的实体。私有是因为它只该通过 [fonts] 或 [findOrSystem] 拿到。 */
    private val SYSTEM =
        MangaXFont(
            id = SYSTEM_ID,
            name = "跟随系统",
            desc = "使用系统默认字体，不下载任何文件",
        )

    /**
     * 内置兜底清单，字段与远程清单一致。
     *
     * 只保证「全新安装、第一次启动时没有网络」也能看到并下载现有字体；
     * 此后以远程清单为准，所以这里不需要跟随后续新增字体更新。
     */
    private val FALLBACK: List<MangaXFont> =
        listOf(
            SYSTEM,
            MangaXFont(
                id = HANCHAN_HALF_ROUND_ID,
                name = "寒蝉半圆体",
                author = "寒蝉字库",
                desc = "笔画收圆、字面偏窄，适合正文",
                files =
                    listOf(
                        MangaXFontFile(
                            fileName = "ChillRoundM.ttf",
                            urls = listOf("https://gitee.com/natsuki486/fonts/releases/download/v1.0.0/ChillRoundM.ttf"),
                            size = 6515060L,
                            sha256 = "a7d2fb200b7336cbf7171c2205b7e4d75fdcf11f936da8a8e645cb061e7f0024",
                        ),
                    ),
            ),
            MangaXFont(
                id = HANCHAN_FULL_ROUND_ID,
                name = "寒蝉全圆体",
                author = "寒蝉字库",
                desc = "笔画与转折全部收圆，圆润度更高",
                files =
                    listOf(
                        MangaXFontFile(
                            fileName = "ChillRoundF.ttf",
                            urls = listOf("https://gitee.com/natsuki486/fonts/releases/download/v1.0.0/ChillRoundF.ttf"),
                            size = 9611828L,
                            sha256 = "ebeb471ae9778a26012a18136f8a9ae99450832cd8bb259265684720d60839f0",
                        ),
                    ),
            ),
            MangaXFont(
                id = LXGW_WENKAI_ID,
                name = "霞鹜文楷",
                author = "LXGW",
                desc = "楷体风格，笔画带书写感",
                files =
                    listOf(
                        // 只有 Medium 一档字重，粗体由系统合成
                        MangaXFontFile(
                            fileName = "LXGWWenKaiLite-Medium.ttf",
                            urls = listOf("https://gitee.com/natsuki486/fonts/releases/download/v1.0.0/LXGWWenKaiLite-Medium.ttf"),
                            weight = 500,
                            size = 13801408L,
                            sha256 = "9282063131640c9558a102560cf6d6f8ecc4bb441e74f2bcff032ce4786238d0",
                        ),
                    ),
            ),
            MangaXFont(
                id = CANGER_JIN_KAI_ID,
                name = "仓耳今楷 01 W04",
                author = "仓耳字库",
                desc = "现代楷体，字面清秀，适合正文",
                files =
                    listOf(
                        // 只有 W04 一档字重（OS/2 usWeightClass = 400），粗体由系统合成
                        MangaXFontFile(
                            fileName = "CangerJinKai01-W04.ttf",
                            urls = listOf("https://gitee.com/natsuki486/fonts/releases/download/v1.0.0/CangerJinKai01-W04.ttf"),
                            size = 18830960L,
                            sha256 = "40f10ed5310d69207b008eb3688fe2a5ae7483584998c637ee3207948aaa7836",
                        ),
                    ),
            ),
        )

    @Volatile private var mFonts: List<MangaXFont> = FALLBACK

    /** 当前生效的清单（含「跟随系统」），顺序就是设置页顺序。 */
    fun fonts(): List<MangaXFont> = mFonts

    /**
     * 从偏好里的缓存恢复清单。启动时调用一次；缓存损坏或过期格式会被丢掉并保留兜底。
     *
     * 不在这里发网络请求：启动阶段的网络失败会拖慢首屏，远程同步由
     * [MangaXFontRepository.syncManifest] 在后台做。
     */
    fun restoreCached() {
        val manifest = MangaXPreferencesConfig.mFontManifest
        val lock = MangaXPreferencesConfig.mFontLock
        if (manifest.isNotBlank() && lock.isNotBlank()) apply(manifest, lock)
    }

    /**
     * 应用一份已验签的清单。返回 false 表示结构不合法，当前清单保持不变。
     *
     * 调用方必须先验签再调用；这里不做密码学校验，只做结构校验。
     */
    @Synchronized
    fun apply(
        manifestRaw: String,
        lockRaw: String,
    ): Boolean {
        val parsed = MangaXFontManifest.parse(manifestRaw, lockRaw) ?: return false
        mFonts = listOf(SYSTEM) + parsed
        return true
    }

    /**
     * 内置/远程清单 + 用户导入，顺序是「跟随系统、清单项、导入项」。
     *
     * 导入项排在最后：用户自己加的那几款不该把清单项挤到看不见的位置。
     * 每次调用重新拼一份，导入或删除之后不需要谁去通知失效。
     */
    fun all(): List<MangaXFont> = fonts() + MangaXFontImports.fonts()

    fun find(id: String): MangaXFont? = all().firstOrNull { it.id == id }

    /**
     * 找不到 id 时回退到「跟随系统」。
     *
     * 三种情形都会走到这里：偏好里存着已下架的字体 id、用户删掉了某款导入字体
     * 而偏好里还留着它的 id、远程清单更新后字体被移除。回退比让界面无字体可用好。
     */
    fun findOrSystem(id: String): MangaXFont = find(id) ?: SYSTEM
}
