package com.crow.mangax.ui.compose

import androidx.annotation.DimenRes
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import com.crow.mangax.model.MangaXPreferencesConfig

private val LocalBaseTextDensity = staticCompositionLocalOf<Density?> { null }
private val LocalWindowTextBoost = staticCompositionLocalOf { 1f }

/** 仅调整界面文字，阅读器的排版由各自设置控制。 */
@Composable
fun ProvideWindowTextScale(content: @Composable () -> Unit) {
    val base = LocalDensity.current
    val preference = MangaXPreferencesConfig.mFontScaleInterface
    BoxWithConstraints(modifier = Modifier.fillMaxSize(), propagateMinConstraints = true) {
        val boost = windowTextBoost(maxWidth.value, base.fontScale)
        val density = remember(base, boost, preference) { Density(base.density, textDensityScale(base.fontScale, boost, preference)) }
        CompositionLocalProvider(
            LocalBaseTextDensity provides base,
            LocalWindowTextBoost provides boost,
            LocalDensity provides density,
            content = content,
        )
    }
}

/** 详情使用独立字号，始终从系统密度计算，避免叠加界面字号。 */
@Composable
fun ProvideDetailTextScale(content: @Composable () -> Unit) {
    val current = LocalDensity.current
    val base = LocalBaseTextDensity.current ?: current
    val boost = LocalWindowTextBoost.current
    val preference = MangaXPreferencesConfig.mFontScaleDetail
    val density = remember(base, boost, preference) { Density(base.density, textDensityScale(base.fontScale, boost, preference)) }
    CompositionLocalProvider(
        LocalBaseTextDensity provides base,
        LocalDensity provides density,
        content = content,
    )
}

/** 资源像素按系统密度换回 sp，交给当前界面密度统一缩放。 */
@Composable
fun resourceTextSize(
    @DimenRes id: Int,
): TextUnit {
    val pixels = LocalResources.current.getDimension(id)
    val base = LocalBaseTextDensity.current ?: LocalDensity.current
    return with(base) { pixels.toSp() }
}
