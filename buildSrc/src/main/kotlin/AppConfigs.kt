@file:Suppress("ConstPropertyName", "MemberVisibilityCanBePrivate")

/*************************
 * @Machine: RedmiBook Pro 15
 * @RelativePath: Configuration.kt
 * @Path: D:\Barry\B_study\Android\Android_Project\JetpackApp\buildSrc\src\main\kotlin\Configuration.kt
 * @Author: CrowForKotlin
 * @Time: 2022/5/6 9:18 周五 上午
 * @Description: 项目配置 应用配置
 * @formatter:on
 *************************/
object AppConfigs {

    // 命名空间
    val namespace get() = application_id

    const val module_home_namespace = "com.crow.module_home"
    const val module_lolicon_namespace = "com.crow.module_lolicon"
    const val module_main_namespace = "com.crow.module_main"
    const val module_discovery_namespace = "com.crow.module_discover"
    const val module_bookshelf_namespace = "com.crow.module_bookshelf"
    const val module_book_namespace = "com.crow.module_book"
    const val module_mine_namespace = "com.crow.module_mine"
    const val module_anime_namespace = "com.crow.module_anime"

    // Base库的命名空间
    const val base_namespace = "com.crow.base"

    // Lib PasteMangaX 命名空间
    const val lib_mangax = "com.crow.mangax"

    // App 资源前缀
    const val app_resource_prefix = "app"

    // Base库资源前缀
    const val base_resource_prefix = "base"

    // mangax资源前缀
    const val mangax_resource_prefix = "mangax"

    // module home 资源前缀
    const val home_resource_prefix = "home"

    // module_main资源前缀
    const val main_resource_prefix = "main"

    // module_discovery资源前缀
    const val discovery_resource_prefix = "discover"

    // module_bookshelf资源前缀
    const val bookshelf_resource_prefix = "bookshelf"

    // novel 资源前缀
    const val book_resource_prefix = "book"

    // module_mine资源前缀
    const val mine_resource_prefix = "mine"

    // Anime资源前缀
    const val anime_resource_prefix = "anime"

    // 应用ID
    const val application_id = "com.crow.cutmangax"

    // 编译SDK版本 Android 16 (API 36)，AGP 9.3 要求编译SDK不低于 36
    const val compile_sdk_version = 36

    // 构建工具版本，AGP 9.3 的最低 build-tools 为 36.0.0
    const val build_tools_version = "36.0.0"

    // 最小支持版本 Android 6
    const val min_sdk_version = 23

    // 目标支持版本 Android 13 T（保持既有运行时行为，不随编译SDK升级）
    const val target_sdk_version = 33

    val version_code get() = version_code_release
    val version_name get() = version_name_release

    const val version_code_dev = 1
    const val version_name_dev = "1.0.0"
    // 版本号重新起算：旧的 2.x 属于已废弃的 as-the-black-wings-slowly-fell 配置源。
    // 从 1 开始、每次发版 +1，不做跳号——跳号只会让"第几个版本"这件事失去意义。
    // 注意 versionCode 必须严格大于设备上已安装的值才能覆盖安装，
    // 装过旧 2.x（code 217/218）的设备需要先卸载；dev 与 release 的 applicationId 不同
    // （`.dev.debug` 后缀），两者各自从 1 起算互不影响。
    const val version_code_release = 1
    const val version_name_release = "1.0.0"

    // ndk Version；r30 对 64 位 ABI 默认按 16 KB 页链接
    const val ndk_version = "30.0.16248370"

    // Android 提供的默认测试工具
    const val test_instrumentation_runner = "androidx.test.runner.AndroidJUnitRunner"

    // 一个默认的 ProGuard 规则文件，该文件包含了 Android 平台的优化规则
    const val proguard_android_optimize_txt = "proguard-android-optimize.txt"

    // 自定义的 ProGuard 规则文件
    const val proguard_rules_pro = "proguard-rules.pro"

    // 指定名为version 的维度 （一个抽象的概念）表示应用程序的不同版本
    const val flavor_dimension = "version"

    // 正式线上版本
    const val flavor_online = "online"

    // 开发版本
    const val flavor_dev = "dev"
}