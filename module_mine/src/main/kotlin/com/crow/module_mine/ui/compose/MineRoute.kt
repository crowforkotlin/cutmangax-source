@file:Suppress("FunctionName")

package com.crow.module_mine.ui.compose

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.view.Gravity
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.setPadding
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.target
import com.crow.base.application.app
import com.crow.base.tools.extensions.DataStoreAgent
import com.crow.base.tools.extensions.asyncEncode
import com.crow.base.tools.extensions.newMaterialDialog
import com.crow.base.tools.extensions.toJson
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.compose.successFeedback
import com.crow.base.ui.dialog.BaseLoadingFragment
import com.crow.base.ui.viewmodel.BaseViewModelStore
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.database.entity.forSession
import com.crow.mangax.font.MangaXFontProvider
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.extensions.processTokenError
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_mine.R
import com.crow.module_mine.model.MineIntent
import com.crow.module_mine.ui.tools.CoilEngine
import com.crow.module_mine.ui.viewmodel.MineViewModel
import com.luck.picture.lib.basic.PictureSelector
import com.luck.picture.lib.config.SelectMimeType
import com.luck.picture.lib.config.SelectModeConfig
import com.luck.picture.lib.entity.LocalMedia
import com.luck.picture.lib.interfaces.OnResultCallbackListener
import com.yalantis.ucrop.UCrop
import com.yalantis.ucrop.UCropImageEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import java.io.File
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 我的页的路由标识。
 *
 * 常量放在对象里而不是文件顶层：登录 / 注册 / 我的三个 Route 同处
 * `com.crow.module_mine.ui.compose` 包，各需要一个 `BASE`，而 Kotlin 不允许
 * 同一包里出现多个同名顶层 `const val`。外部接线写法：[MineRouteSpec.BASE]。
 *
 * 页面没有参数，所以只需要 BASE，不需要带 `{占位}` 段的 PATTERN。
 */
object MineRouteSpec {
    const val BASE = "mine"
}

/**
 * 我的页（个人信息 + 头像查看 / 修改）的 Compose Route。
 *
 * 对应旧的 MineUpdateInfoFragment 与 MineIconFragment 两个宿主：
 * 账号信息的拉取 / 退出登录在 Route 顶层，头像子页用 rememberSaveable 状态切换，
 * 系统返回键用 [BackHandler] 退回资料页，不再注册独立的图标页目的地（旧的 `IconFragment`）。
 *
 * 旧 MineFragment 只是一个「返回顶栏 + 空 RecyclerView」的容器，导航图里没有任何入口
 * 指向它（抽屉里的「个人信息」直接进 MineUpdateInfoFragment），所以容器不再保留，
 * 顶栏由 [AccountScreen] 自带。
 *
 * 全局账户一定取 [BaseViewModelStore] 上那一份：AppRoot 与 MainActivity 用的都是它，
 * 换成默认 store 会拿到另一个实例，头像与登录态不会跟着变。
 *
 * 不套 MangaXTheme：外壳 MainActivity 已把整个 AppRoot 包在 MangaXTheme 里。
 *
 * @param onBack 退出本页（回到上一条返回栈；退出登录后也走这里）
 */
@Composable
fun MineRoute(onBack: () -> Unit) {
    val context = LocalContext.current
    // Token 过期弹窗是 View 扩展，Compose 侧没有 View，用宿主 View 的 context / resources
    val hostView = LocalView.current
    val activity = context as? FragmentActivity
    val scope = rememberCoroutineScope()
    val vm: MineViewModel = koinViewModel()
    val globalVm: MangaXViewModel = koinViewModel(viewModelStoreOwner = BaseViewModelStore)

    // 账号信息页状态；初值就是「刷新中」：首帧不该先闪一下空字段再出现转圈
    var state by remember { mutableStateOf(AccountUiState(isRefreshing = true)) }

    // 头像子页开关。用 rememberSaveable：转屏 / 重建后仍停在头像页，
    // 存 Boolean 而不是枚举，重建时不会因为枚举改名而崩
    var showAvatarPage by rememberSaveable { mutableStateOf(false) }

    // 头像上传的加载浮层直接复用 BaseLoadingFragment：它自带「加载中禁止返回」与
    // 磨砂遮罩，Compose 侧重画一份只会和旧视觉不一致。Route 没有 childFragmentManager，
    // 所以借用 Activity 的容器承载；头像页本身是全屏页面，遮住整屏与旧表现一致。
    val fragmentManager = remember(activity) { activity?.supportFragmentManager }

    fun dismissLoading() {
        val manager = fragmentManager ?: return
        runCatching { BaseLoadingFragment.dismiss(manager) }
    }

    fun showLoading() {
        val manager = fragmentManager ?: return
        // 容器用 Activity 的根 FrameLayout（旧实现用的是布局根 View 的 id）
        runCatching { BaseLoadingFragment.show(manager, android.R.id.content) }
    }

    // 本地账户：登录、改头像后由全局 VM 推送，页面跟着更新（对应旧的 collectLatest）
    val account by globalVm.mAccount.collectAsStateWithLifecycle()

    /** 拉取账号信息。刷新失败时的身份过期弹窗与旧实现一致：两个按钮都通向退出登录 */
    fun requestAccount() {
        state = state.copy(isRefreshing = true)
        vm.input(MineIntent.GetAccountUpdateInfo())
    }

    /** 退出登录：清 DataStore + 内存账户，然后返回上一页 */
    fun exitAccount() {
        scope.launch {
            globalVm.clearAccountCacheData()
            successFeedback(context.getString(R.string.mine_exit_success))
            onBack()
        }
    }

    /**
     * 把数据库里的最新账号同步到内存状态与 DataStore。
     *
     * 全局 StateFlow 决定界面头像 / 昵称，DataStore 决定下次启动读到的值，两处都要更新，
     * 否则页内与重启后表现不一致（数据层在请求成功时已经写过数据库）。
     */
    fun syncAccountToMemory() {
        scope.launch {
            val latest =
                withContext(Dispatchers.IO) {
                    MangaXPreferencesConfig.mCopyName.takeIf { it.isNotEmpty() }?.let {
                        appMangaXDatabase.mMineDao.findAccount(it)?.forSession()
                    }
                } ?: return@launch
            globalVm.updateAccount(latest)
            withContext(Dispatchers.IO) {
                DataStoreAgent.DATA_USER.asyncEncode(toJson(latest))
            }
        }
    }

    /**
     * 修改头像：先弹确认框说明用途，同意后打开相册（单选、支持裁剪），
     * 裁完上传、再用返回的地址更新资料。
     *
     * 裁剪与上传的参数、回调顺序与旧 MineIconFragment 逐行一致，只把入口从
     * View 的点击监听换成 Compose 的按钮回调；选图器由 Activity 启动，
     * 裁剪仍用回调里给出的 Fragment（它才是选图器的宿主）。
     */
    fun pickAndUploadAvatar() {
        val host = context as? FragmentActivity ?: return
        context.newMaterialDialog { dialog ->
            val textView =
                TextView(dialog.context).also { view ->
                    view.text = context.getString(R.string.mine_upload_icon_tips)
                    view.textSize = 18f
                    view.setPadding(context.resources.getDimensionPixelSize(baseR.dimen.base_dp20))
                    view.typeface = MangaXFontProvider.viewTypeface(context, bold = true)
                    view.gravity = Gravity.CENTER or Gravity.CENTER_VERTICAL
                }
            dialog.setView(textView)
            dialog.setTitle(context.getString(R.string.mine_upload_icon_tips_title))
            dialog.setPositiveButton(R.string.mine_upload_icon_tips_agreen) { dialogs, _ ->
                dialogs.dismiss()
                PictureSelector
                    .create(host)
                    .openGallery(SelectMimeType.ofImage())
                    .setSelectionMode(SelectModeConfig.SINGLE)
                    .setImageEngine(CoilEngine.INSTANCE)
                    .setCropEngine { fragment, srcUri, destinationUri, dataSource, requestCode ->
                        val uCrop = UCrop.of(srcUri, destinationUri, dataSource)
                        uCrop.setImageEngine(
                            object : UCropImageEngine {
                                override fun loadImage(
                                    context: Context?,
                                    url: Uri?,
                                    maxWidth: Int,
                                    maxHeight: Int,
                                    call: UCropImageEngine.OnCallbackListener<Bitmap>?,
                                ) {}

                                override fun loadImage(
                                    context: Context,
                                    url: String,
                                    imageView: ImageView,
                                ) {
                                    app.imageLoader.enqueue(
                                        ImageRequest
                                            .Builder(context)
                                            .data(getImageUrlByProxy(url))
                                            .target(imageView)
                                            .build(),
                                    )
                                }
                            },
                        )
                        uCrop.withOptions(UCrop.Options().also { it.isDarkStatusBarBlack(true) })
                        uCrop.start(fragment.requireActivity(), fragment, requestCode)
                    }.forResult(
                        object : OnResultCallbackListener<LocalMedia?> {
                            override fun onResult(result: ArrayList<LocalMedia?>?) {
                                val cutImgFile = File(result?.get(0)?.cutPath ?: return)
                                scope.launch {
                                    // 先等选图 / 裁剪页面退出，再盖浮层，否则浮层会被盖在页面切换动画下面
                                    delay(200L)
                                    showLoading()
                                    delay(200L)
                                    vm.input(MineIntent.UploadIcon(cutImgFile))
                                }
                            }

                            override fun onCancel() {
                                scope.launch {
                                    delay(200L)
                                    // 用户取消裁剪：状态栏维持本页的浅色图标，别被裁图页改回去
                                    val window = host.window
                                    WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = false
                                }
                            }
                        },
                    )
            }
        }
    }

    // 本地账户推送：登录 / 改头像后刷新页面字段
    LaunchedEffect(account) {
        state =
            state.copy(
                icon = account?.mIcon,
                username = account?.mUsername.orEmpty(),
                nickname = account?.mNickname.orEmpty(),
                gender = account?.mGender.orEmpty(),
                createdDate = account?.mCreateDate?.let { vm.getDate(it) }.orEmpty(),
            )
    }

    // 意图输出分发（对应旧两个 Fragment 的 initObserver）
    LaunchedEffect(vm) {
        vm.output { intent ->
            when (intent) {
                is MineIntent.GetAccountUpdateInfo ->
                    intent.mViewState
                        .doOnLoading { state = state.copy(isRefreshing = true) }
                        .doOnError { code, msg ->
                            state = state.copy(isRefreshing = false)
                            hostView.processTokenError(
                                code = code,
                                msg = msg,
                                onCancel = { exitAccount() },
                                onConfirm = { exitAccount() },
                            )
                        }.doOnSuccess {
                            state = state.copy(isRefreshing = false)
                            val info = intent.resp?.mInfo
                            if (info == null) {
                                toast(context.getString(mangaR.string.mangax_unknow_error))
                            } else {
                                state =
                                    state.copy(
                                        username = info.mUsername.orEmpty(),
                                        nickname = info.mNickname,
                                        gender = info.mGender?.mDisplay.orEmpty(),
                                    )
                                syncAccountToMemory()
                            }
                        }

                is MineIntent.UploadIcon ->
                    intent.mViewState
                        .doOnError { _, _ ->
                            intent.withState {
                                dismissLoading()
                                toast(context.getString(R.string.mine_upload_icon_failure))
                            }
                        }.doOnSuccess {
                            intent.withState {
                                val url = intent.url
                                if (url.isNullOrEmpty()) {
                                    dismissLoading()
                                    toast(context.getString(R.string.mine_upload_icon_failure))
                                } else {
                                    // 上传只拿到图片地址，资料里的头像字段要再发一次更新请求
                                    vm.input(MineIntent.UpdateInfo(avatar = url))
                                }
                            }
                        }

                is MineIntent.UpdateInfo ->
                    intent.mViewState
                        .doOnError { _, _ ->
                            intent.withState {
                                dismissLoading()
                                toast(context.getString(R.string.mine_update_icon_failure))
                            }
                        }.doOnSuccess {
                            intent.withState {
                                dismissLoading()
                                toast(intent.message ?: return@withState)
                            }
                        }

                else -> Unit
            }
        }
    }

    // 首次进入与重建后都拉一次账号信息（对应旧的 onViewCreated → requestAccount）
    LaunchedEffect(Unit) { requestAccount() }

    // 头像子页没有独立导航目的地：返回键在这里退一层，并顺手补一次资料刷新 ——
    // 头像可能刚改过，旧实现在回到资料页时会重新拉接口
    BackHandler(enabled = showAvatarPage) {
        showAvatarPage = false
        dismissLoading()
        requestAccount()
    }

    // 头像子页挂在整个 Route 外面：上传中直接退出本页时浮层不能留在屏幕上。
    // runCatching：Activity 正在销毁时 FragmentManager 已不可用，这里只做尽力清理。
    DisposableEffect(fragmentManager) {
        onDispose { dismissLoading() }
    }

    if (showAvatarPage) {
        AvatarPage(icon = account?.mIcon, canEdit = account != null, onEdit = { pickAndUploadAvatar() })
    } else {
        AccountScreen(
            state = state,
            onBack = onBack,
            onRefresh = { requestAccount() },
            onAvatarClick = { showAvatarPage = true },
            onExit = { exitAccount() },
        )
    }
}

/**
 * 头像查看子页。
 *
 * 渲染在 [IconScreen]，「修改头像」上抛给 Route —— 选图 / 裁剪 / 上传的链路需要
 * ViewModel 与 FragmentManager，留在 Route 里，子页只负责铺满黑底与状态栏明暗。
 */
@Composable
private fun AvatarPage(
    icon: String?,
    canEdit: Boolean,
    onEdit: () -> Unit,
) {
    val window = (LocalContext.current as? Activity)?.window
    val insetsController =
        remember(window) {
            window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        }

    // 全屏看图页底色是黑的，状态栏图标必须转浅色；离开时恢复系统判定，
    // 避免把深色泄漏回上一个页面（旧实现 onDestroyView 同款处理）
    DisposableEffect(insetsController) {
        insetsController?.isAppearanceLightStatusBars = false
        onDispose { insetsController?.isAppearanceLightStatusBars = !MangaXThemeExt.isDarkMode() }
    }

    IconScreen(icon = icon, canEdit = canEdit, onEdit = onEdit)
}
