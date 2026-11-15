package com.crow.mangax.font

import com.crow.mangax.model.MangaXStrings

/**
 * 内置字体清单。
 *
 * 这里只放内置项；用户导入的字体由 [MangaXFontImports] 提供，[all] 把两边拼成设置页看到的清单。
 *
 * 为什么先硬编码而不是一上来就走远程配置：远程 fonts.json 要私钥加配置仓库
 * （scripts/remote.sh 默认取 ../cut-remote 与 ../.cutmangax-secrets/wuya-2.seed），
 * 换一台开发机就发布不了。硬编码这一份保证功能随时能跑；之后要加远程覆盖时，
 * 只需把 [FONTS] 换成"远程值优先、失败回退这里"。
 *
 * 下载 URL：裸路径拼 [MIRRORS]（gitee raw / gitlab raw 两个镜像，逐个回退），
 * http(s):// 开头的完整地址直连。换字体托管只改每个字体 files 里的 path。
 */
object MangaXFontCatalog {

    /** 跟随系统。默认选中项，也是字体文件缺失时的回退值。 */
    const val SYSTEM_ID = "system"

    /** 寒蝉半圆体。 */
    const val HANCHAN_HALF_ROUND_ID = "hanchan-half-round"

    /** 寒蝉全圆体。 */
    const val HANCHAN_FULL_ROUND_ID = "hanchan-full-round"

    /** 霞鹜文楷。 */
    const val LXGW_WENKAI_ID = "lxgw-wenkai"

    /** 跟随系统的实体。私有是因为它只该通过 [FONTS] 或 [findOrSystem] 拿到。 */
    private val SYSTEM = MangaXFont(
        id = SYSTEM_ID,
        name = "跟随系统",
        desc = "使用系统默认字体，不下载任何文件",
    )

    /**
     * 只有裸路径才用到的下载根地址，按顺序回退。
     *
     * 复用配置下发用的 gitee / gitlab 镜像（ttf 放在同一个仓库的 font/ 下时，path 直接写
     * font/xxx/yyy.ttf）；托管在别的仓库或 release 附件时，path 写完整 URL，这一行不参与。
     */
    val MIRRORS: List<String> = MangaXStrings.Repository.MIRRORS

    val FONTS: List<MangaXFont> = listOf(
        SYSTEM,
        MangaXFont(
            id = HANCHAN_HALF_ROUND_ID,
            name = "寒蝉半圆体",
            author = "寒蝉字库",
            desc = "笔画收圆、字面偏窄，正文耐看",
            files = listOf(
                // 托管在 gitee release 附件（llzzppFlash/font）；size 与 sha256 按 2026-11-15 下回来的实体文件核对
                MangaXFontFile(
                    fileName = "ChillRoundM.ttf",
                    path = "https://gitee.com/llzzppFlash/font/releases/download/1/ChillRoundM.ttf",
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
            files = listOf(
                // 托管在 gitee release 附件（llzzppFlash/font）；size 与 sha256 按 2026-11-15 下回来的实体文件核对
                MangaXFontFile(
                    fileName = "ChillRoundF.ttf",
                    path = "https://gitee.com/llzzppFlash/font/releases/download/1/ChillRoundF.ttf",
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
            files = listOf(
                // 托管在 gitee release 附件（llzzppFlash/font）；只有 Medium 一档字重，粗体由系统合成
                MangaXFontFile(
                    fileName = "LXGWWenKaiLite-Medium.ttf",
                    path = "https://gitee.com/llzzppFlash/font/releases/download/1/LXGWWenKaiLite-Medium.ttf",
                    weight = 500,
                    size = 13801408L,
                    sha256 = "9282063131640c9558a102560cf6d6f8ecc4bb441e74f2bcff032ce4786238d0",
                ),
            ),
        ),
    )

    /**
     * 内置清单 + 用户导入，顺序是"跟随系统、内置、导入"。
     *
     * 导入项排在最后：用户自己加的那几款不该把内置项挤到看不见的位置。
     * 每次调用重新拼一份，导入或删除之后不需要谁去通知失效。
     */
    fun all(): List<MangaXFont> = FONTS + MangaXFontImports.fonts()

    fun find(id: String): MangaXFont? = all().firstOrNull { it.id == id }

    /**
     * 找不到 id 时回退到"跟随系统"。
     *
     * 两种情形都会走到这里：偏好里存着已下架的字体 id，或者用户把某一款导入字体删掉了
     * 而偏好里还留着它的 id。回退比让界面无字体可用好。
     */
    fun findOrSystem(id: String): MangaXFont = find(id) ?: SYSTEM
}
