package com.crow.module_main.ui.compose

import androidx.annotation.DimenRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_main.R
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 关于页的显示内容。
 *
 * [paragraphs] 是解码后的静态文案（邮箱、反馈说明、免责声明），交流群字段由宿主合并远程配置与本地默认值后传入。
 */
data class AboutUiState(
    val versionName: String = "",
    val paragraphs: List<String> = emptyList(),
    val groupTitle: String = "",
    val groupValue: String = "",
)

/**
 * 关于页。
 *
 * 两处动画都收敛成 Compose 的无限动画：
 * - 背景插画上下浮动（旧实现用 ObjectAnimator + BounceInterpolator 无限反向播放）；
 * - App 图标匀速旋转一圈（旧实现 10s 一圈）。
 *
 * 简化说明：Compose 没有内置的 bounce 曲线，这里用 FastOutSlowInEasing 只保留
 * "上下缓慢浮动"的观感；另外旧实现在点击图标 5 次后会往 ConstraintLayout 里动态
 * 插入开发者模式开关，用 TransitionManager 做淡入，但那条路径的点击监听在迁移前
 * 就已经被注释掉了（开关永远不会出现），这里不再保留这段死代码。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    state: AboutUiState,
    onBack: () -> Unit,
    onClickGroup: () -> Unit,
    onLongClickGroup: () -> Unit = onClickGroup,
) {
    val infinite = rememberInfiniteTransition(label = "about")
    val bounce by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 100f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
        label = "about_bounce",
    )
    val rotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 359f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 10_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
        label = "about_rotation",
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.main_about),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription =
                                androidx.compose.ui.res
                                    .stringResource(com.crow.base.R.string.base_action_back),
                        )
                    }
                },
                colors = MangaXThemeDefaults.topAppBarColors(),
            )
        },
    ) { padding ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding),
        ) {
            // 背景插画贴在底部、半透明，只当装饰，不参与无障碍朗读
            Image(
                painter = painterResource(R.drawable.main_nina2_394x907),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(483.dp)
                        .alpha(0.6f)
                        .graphicsLayer { translationY = bounce },
            )

            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        // 底部留出版本号的高度，滚动到底时正文不会被它盖住
                        .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(
                    painter = painterResource(mangaR.drawable.base_icon_app),
                    contentDescription = null,
                    modifier =
                        Modifier
                            .size(108.dp)
                            .clip(CircleShape)
                            .alpha(0.75f)
                            .graphicsLayer { rotationZ = rotation },
                )
                Spacer(Modifier.height(20.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = MangaXThemeDefaults.backgroundCardColors(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    Column(Modifier.padding(10.dp)) {
                        state.paragraphs.forEachIndexed { index, paragraph ->
                            if (index > 0) Spacer(Modifier.height(10.dp))
                            Text(
                                text = paragraph,
                                fontSize = screenMatchedSp(baseR.dimen.base_sp13),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = MangaXThemeDefaults.backgroundCardColors(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    AboutLinkRow(
                        title = state.groupTitle.ifEmpty { stringResource(R.string.main_about_crow_cmmunication) },
                        value = state.groupValue.ifEmpty { stringResource(R.string.main_about_group) },
                        onClick = onClickGroup,
                        onLongClick = onLongClickGroup,
                    )
                }
            }

            Text(
                text = stringResource(R.string.main_about_app_version, state.versionName),
                fontSize = screenMatchedSp(baseR.dimen.base_sp12),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp),
            )
        }
    }
}

/**
 * 可点的一行：标题 + 值 + 箭头。
 *
 * 点击触发默认动作（复制群号或打开群链接），长按始终复制文本，避免配置跳转链接后无法单独拷走群号。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AboutLinkRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(horizontal = 10.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = screenMatchedSp(baseR.dimen.base_sp13),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = value,
                fontSize = screenMatchedSp(baseR.dimen.base_sp12_5),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * 把 XML 侧 screenMatch 生成的 sp 尺寸换算回 Compose 的 sp。
 *
 * 直接写 dp 会在不同屏幕密度下与旧页面字号不一致，而字号是 screenMatch 按屏幕
 * 宽高生成的，只能反算。
 */
@Composable
private fun screenMatchedSp(
    @DimenRes id: Int,
): TextUnit {
    val px = LocalContext.current.resources.getDimension(id)
    val density = LocalDensity.current
    return with(density) { px.toSp() }
}
