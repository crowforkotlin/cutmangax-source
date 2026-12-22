package com.crow.module_mine.ui.compose

import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.crow.mangax.tools.extensions.loadIcon
import com.crow.module_mine.R
import com.davemorrissey.labs.subscaleview.ImageSource
import com.davemorrissey.labs.subscaleview.OnImageEventListener
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import com.crow.base.R as baseR

/**
 * 头像查看页（只含宿主 UI）。
 *
 * 图片沿用 [SubsamplingScaleImageView] 而不是 Compose 的图片组件：旧页面支持双指缩放
 * 与双击放大，头像图分辨率不高，放大看细节是这个页面唯一有用的交互。
 * 裁剪与上传仍然走原来的 PictureSelector + uCrop，页面只负责发出"修改头像"事件。
 *
 * 底色固定黑色、文字固定浅色，与旧布局一致：这是全屏看图页，不跟随主题。
 *
 * @param icon 账号头像路径，null 表示未登录或还没加载到
 * @param canEdit 未登录时不显示"修改头像"按钮
 */
@Composable
fun IconScreen(
    icon: String?,
    canEdit: Boolean,
    onEdit: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black),
    ) {
        // key(icon)：头像变化时整体重建，避免在 update 里反复入队加载。
        key(icon) {
            AndroidView(
                factory = { context ->
                    SubsamplingScaleImageView(context).apply {
                        setOnImageEventListener(
                            object : OnImageEventListener {
                                override fun onImageLoadError(e: Throwable) {}

                                override fun onImageLoaded() {}

                                override fun onPreviewLoadError(e: Throwable) {}

                                override fun onPreviewReleased() {}

                                override fun onTileLoadError(e: Throwable) {}

                                override fun onReady() {
                                    minimumScaleType = SubsamplingScaleImageView.SCALE_TYPE_CUSTOM
                                    val scale =
                                        2f *
                                            maxOf(
                                                width / sWidth.toFloat(),
                                                height / sHeight.toFloat(),
                                            )
                                    maxScale = scale
                                    doubleTapZoomScale = scale
                                    resetScaleAndCenter()
                                }
                            },
                        )
                        loadIcon(icon, context.resources.getDimension(baseR.dimen.base_dp24)) { drawable ->
                            // loadIcon 统一做了圆形裁剪与尺寸缩放，拿到的必然是位图
                            (drawable as? BitmapDrawable)?.bitmap?.let { setImage(ImageSource.Bitmap(it)) }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (canEdit) {
            Button(
                onClick = onEdit,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = Color(0x39FFFFFF),
                        contentColor = Color(0x80FFFFFF),
                    ),
                shape = RoundedCornerShape(7.5.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 10.dp),
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 60.dp),
            ) {
                Text(
                    text = stringResource(R.string.mine_change_icon),
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Text(
            text = stringResource(R.string.mine_blank_black_tips),
            color = Color.White,
            fontSize = 7.sp,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp),
        )
    }
}
