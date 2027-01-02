@file:Suppress("FunctionName")

package com.crow.module_mine.ui.compose

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.view.Gravity
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.foundation.ScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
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
import com.crow.base.ui.viewmodel.BaseViewModelStore
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.database.entity.MangaXMineAccountEntity
import com.crow.mangax.database.entity.forSession
import com.crow.mangax.font.MangaXFontProvider
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.extensions.processTokenError
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_mine.R
import com.crow.module_mine.model.MineIntent
import com.crow.module_mine.ui.tools.CoilEngine
import com.crow.module_mine.ui.viewmodel.MineViewModel
import com.crow.module_mine.ui.viewmodel.accountCreatedDate
import com.luck.picture.lib.basic.PictureSelector
import com.luck.picture.lib.config.SelectMimeType
import com.luck.picture.lib.config.SelectModeConfig
import com.luck.picture.lib.entity.LocalMedia
import com.luck.picture.lib.interfaces.OnResultCallbackListener
import com.yalantis.ucrop.UCrop
import com.yalantis.ucrop.UCropImageEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import java.io.File
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

@Composable
fun MineRoute(
    onLogin: () -> Unit,
    scrollState: ScrollState,
) {
    // 与应用外壳共用账号流，退出时只替换内容，保留当前设置选项。
    val globalVm: MangaXViewModel = koinViewModel(viewModelStoreOwner = BaseViewModelStore)
    val account by globalVm.mAccount.collectAsStateWithLifecycle()
    val current = account
    if (current == null) {
        GuestAccountScreen(onLogin)
        return
    }
    val revision = remember(current.mUsername) { MangaXPreferencesConfig.copyNameRevision() }
    key(revision) {
        SignedInProfile(current, revision, globalVm, scrollState)
    }
}

@Composable
private fun SignedInProfile(
    account: MangaXMineAccountEntity,
    revision: String,
    globalVm: MangaXViewModel,
    scrollState: ScrollState,
) {
    val context = LocalContext.current
    val hostView = LocalView.current
    val scope = rememberCoroutineScope()
    // 重新登录后使用独立的事件通道，避免接收上一会话尚未消费的头像上传结果。
    val vm: MineViewModel = koinViewModel(key = "settings-profile-$revision")
    var refreshing by remember { mutableStateOf(false) }
    var uploading by remember { mutableStateOf(false) }
    var exiting by remember { mutableStateOf(false) }
    var showAvatar by rememberSaveable { mutableStateOf(false) }
    var confirmExit by rememberSaveable { mutableStateOf(false) }
    var syncJob by remember { mutableStateOf<Job?>(null) }

    fun isCurrent() = !exiting && revision == MangaXPreferencesConfig.copyNameRevision()

    fun requestAccount() {
        if (!isCurrent() || refreshing) return
        refreshing = true
        vm.input(MineIntent.GetAccountUpdateInfo())
    }

    fun exitAccount() {
        if (!isCurrent()) return
        confirmExit = false
        exiting = true
        scope.launch {
            // 先结束可能写入本地的刷新任务，退出时即使切换设置项也要完成清理。
            withContext(NonCancellable) {
                syncJob?.cancelAndJoin()
                if (revision != MangaXPreferencesConfig.copyNameRevision()) return@withContext
                globalVm.clearAccountCacheData()
                successFeedback(context.getString(R.string.mine_exit_success))
            }
        }
    }

    fun syncAccountToMemory() {
        syncJob?.cancel()
        syncJob =
            scope.launch {
                val latest =
                    withContext(Dispatchers.IO) {
                        appMangaXDatabase.mMineDao.findAccount(account.mUsername)?.forSession()
                    } ?: return@launch
                if (!isCurrent() || latest.mToken != account.mToken) return@launch
                globalVm.updateAccount(latest)
                withContext(Dispatchers.IO) {
                    DataStoreAgent.DATA_USER.asyncEncode(toJson(latest))
                }
            }
    }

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
                                val file =
                                    result
                                        ?.firstOrNull()
                                        ?.cutPath
                                        ?.takeIf { it.isNotBlank() }
                                        ?.let(::File) ?: return
                                scope.launch {
                                    if (!isCurrent()) return@launch
                                    uploading = true
                                    vm.input(MineIntent.UploadIcon(file))
                                }
                            }

                            override fun onCancel() = Unit
                        },
                    )
            }
        }
    }

    LaunchedEffect(vm) {
        vm.output { intent ->
            if (!isCurrent()) return@output
            when (intent) {
                is MineIntent.GetAccountUpdateInfo ->
                    intent.mViewState
                        .doOnLoading { refreshing = true }
                        .doOnError { code, msg ->
                            refreshing = false
                            hostView.processTokenError(
                                code = code,
                                msg = msg,
                                onCancel = { exitAccount() },
                                onConfirm = { exitAccount() },
                            )
                        }.doOnSuccess {
                            refreshing = false
                            if (intent.resp?.mInfo == null) {
                                toast(context.getString(mangaR.string.mangax_unknow_error))
                            } else {
                                syncAccountToMemory()
                            }
                        }

                is MineIntent.UploadIcon ->
                    intent.mViewState
                        .doOnError { _, _ ->
                            uploading = false
                            toast(context.getString(R.string.mine_upload_icon_failure))
                        }.doOnSuccess {
                            val url = intent.url
                            if (url.isNullOrBlank()) {
                                uploading = false
                                toast(context.getString(R.string.mine_upload_icon_failure))
                            } else {
                                vm.input(MineIntent.UpdateInfo(avatar = url))
                            }
                        }

                is MineIntent.UpdateInfo ->
                    intent.mViewState
                        .doOnError { _, _ ->
                            uploading = false
                            toast(context.getString(R.string.mine_update_icon_failure))
                        }.doOnSuccess {
                            uploading = false
                            intent.message?.takeIf { it.isNotBlank() }?.let { toast(it) }
                            requestAccount()
                        }

                else -> Unit
            }
        }
    }
    LaunchedEffect(vm) { requestAccount() }

    AccountScreen(
        state =
            AccountUiState(
                icon = account.mIcon.displayValue(),
                username = account.mUsername.displayValue() ?: stringResource(R.string.mine_account),
                nickname = account.mNickname.displayValue(),
                gender = account.mGender.displayValue(),
                createdDate = remember(account.mCreateDate) { accountCreatedDate(account.mCreateDate) },
                isRefreshing = refreshing,
            ),
        scrollState = scrollState,
        onRefresh = ::requestAccount,
        onAvatarClick = { showAvatar = true },
        onExit = { confirmExit = true },
    )
    if (showAvatar) {
        IconScreen(
            icon = account.mIcon.displayValue(),
            uploading = uploading,
            onEdit = ::pickAndUploadAvatar,
            onClose = { showAvatar = false },
        )
    }
    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text(stringResource(R.string.mine_exit_confirm)) },
            confirmButton = { TextButton(onClick = ::exitAccount) { Text(stringResource(R.string.mine_exit)) } },
            dismissButton = {
                TextButton(onClick = { confirmExit = false }) { Text(stringResource(baseR.string.base_action_cancel)) }
            },
        )
    }
}

private fun String?.displayValue() = this?.trim()?.takeUnless { it.isEmpty() || it.equals("null", ignoreCase = true) }
