package com.crow.module_mine.ui.compose

import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.crow.mangax.tools.extensions.loadIcon
import com.crow.module_mine.R
import com.davemorrissey.labs.subscaleview.ImageSource
import com.davemorrissey.labs.subscaleview.OnImageEventListener
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import com.crow.base.R as baseR

/** 大图放在独立窗口，避免改变设置双栏共用的系统栏颜色。 */
@Composable
internal fun IconScreen(
    icon: String?,
    uploading: Boolean,
    onEdit: () -> Unit,
    onClose: () -> Unit,
) {
    Dialog(
        onDismissRequest = { if (!uploading) onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier =
                Modifier
                    .safeDrawingPadding()
                    .padding(16.dp)
                    .widthIn(max = 600.dp)
                    .heightIn(max = 720.dp)
                    .fillMaxSize(),
            shape = MaterialTheme.shapes.extraLarge,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black)) {
                    AvatarPreview(icon)
                    FilledTonalIconButton(
                        onClick = onClose,
                        enabled = !uploading,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(baseR.string.base_action_close))
                    }
                }
                Box(Modifier.padding(16.dp)) {
                    if (uploading) {
                        CircularProgressIndicator()
                    } else {
                        Button(onClick = onEdit) {
                            Text(stringResource(R.string.mine_change_icon))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AvatarPreview(icon: String?) {
    key(icon) {
        AndroidView(
            factory = { context ->
                SubsamplingScaleImageView(context).apply {
                    addOnImageEventListener(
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
                    loadIcon(icon, 320f) { drawable ->
                        (drawable as? BitmapDrawable)?.bitmap?.let { setImage(ImageSource.Bitmap(it)) }
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
