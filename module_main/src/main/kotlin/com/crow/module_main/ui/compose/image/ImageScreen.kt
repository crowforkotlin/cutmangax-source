package com.crow.module_main.ui.compose.image

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.crow.base.application.app
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.module_main.R
import com.crow.mangax.R as mangaR

/**
 * 图片预览页。
 *
 * 底色固定黑色，不取主题色：这是"看图"页，浅色模式下取 surface 会让图片加载前后
 * 各闪一次白底。正文与按钮颜色因此也写死浅色，不跟随主题。
 *
 * @param url 已由宿主完成代理改写与"原图"判断的最终地址，这里不再二次处理
 * @param onImageLoaded 解码完成回调：页面自己不需要位图，但"保存到本地"要写文件，
 *   由宿主把它收好
 */
@Composable
fun ImageScreen(
    url: String,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onImageLoaded: (android.graphics.Bitmap) -> Unit,
) {
    var loading by remember(url) { mutableStateOf(true) }
    var progress by remember(url) { mutableIntStateOf(0) }
    var failed by remember(url) { mutableStateOf(false) }

    // 进度监听按 url 注册在全局工厂里，离开页面必须摘掉，
    // 否则回调会继续往一个已经销毁的 State 里写值。
    DisposableEffect(url) {
        val factory =
            if (url.isNotEmpty()) {
                MangaXProgressFactory.createProgressListener(url) { _, _, percentage, _, _ ->
                    progress = percentage
                }
            } else {
                null
            }
        onDispose { factory?.removeProgressListener()?.remove() }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black),
    ) {
        AsyncImage(
            model =
                ImageRequest
                    .Builder(LocalContext.current)
                    .data(url)
                    // 保存到本地要把解码结果当 Bitmap 取出来，硬件位图取不出来，必须关掉
                    .allowHardware(false)
                    .build(),
            imageLoader = app.imageLoader,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
            onLoading = {
                loading = true
                failed = false
            },
            onSuccess = { state ->
                loading = false
                failed = false
                // 保存到本地要的是 Bitmap；AsyncImage 只给 Image，转一次
                onImageLoaded(state.result.image.toBitmap())
            },
            onError = {
                loading = false
                failed = true
            },
        )

        if (loading) {
            Box(Modifier.align(Alignment.Center)) {
                CircularProgressIndicator(
                    modifier = Modifier.size(36.dp),
                    strokeWidth = 3.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
                // 百分比叠在圆环中心，与旧布局一致：外面再套一层居中的 Box，
                // 两个组件才会共用同一个圆心。
                Text(
                    text = MangaXProgressFactory.formateProgress(progress),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }

        if (failed) {
            Text(
                text = stringResource(mangaR.string.mangax_loading_error),
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        IconButton(
            onClick = onBack,
            colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription =
                    androidx.compose.ui.res
                        .stringResource(com.crow.base.R.string.base_action_back),
            )
        }

        Button(
            onClick = onSave,
            enabled = !isSaving,
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = Color(0xBF4D4D4D),
                    contentColor = Color.White,
                ),
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 60.dp),
        ) {
            // 保存是磁盘写入，秒级以内，但大图仍可能卡一下；
            // 旧实现用下拉刷新头部当进度条，这里用按钮自身表示。
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = Color.White,
                )
            } else {
                Text(
                    text = stringResource(R.string.main_save_local),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
