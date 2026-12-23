package com.teamtokito.tokito.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.ui.components.backdrop.backdrops.LayerBackdrop
import com.teamtokito.tokito.ui.components.backdrop.backdrops.layerBackdrop
import com.teamtokito.tokito.ui.components.backdrop.drawBackdrop
import com.teamtokito.tokito.ui.components.backdrop.effects.blur
import com.teamtokito.tokito.ui.components.backdrop.effects.colorControls
import com.teamtokito.tokito.ui.components.backdrop.effects.lens
import com.teamtokito.tokito.ui.components.backdrop.highlight.Highlight
import com.teamtokito.tokito.ui.components.backdrop.shadow.Shadow
import com.teamtokito.tokito.ui.theme.GlassComponent
import com.teamtokito.tokito.ui.theme.GlassEffectConfig
import com.teamtokito.tokito.ui.theme.LocalThemeConfig
import com.teamtokito.tokito.ui.theme.Tokito
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/*
 * Tokito Liquid Glass Engine:
 * Combines Echo-Music's RenderEffect + AGSL lens refraction / chromatic dispersion / vibrancy
 * pipeline (API 31+) with Haze fallback and opaque accessibility fallback.
 */

internal const val LENS_MAX_DP = 48f
internal const val PLAYER_BLUR_MULTIPLIER = 3.2f
internal const val MIN_GLASS_RESOLUTION_SCALE = 0.33f
internal const val FULL_QUALITY_BLUR_DP = 8f

fun glassResolutionScale(blurRadiusDp: Float): Float {
    val t = (blurRadiusDp / FULL_QUALITY_BLUR_DP).coerceIn(0f, 1f)
    return 1f - t * (1f - MIN_GLASS_RESOLUTION_SCALE)
}

fun isGlassSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= Build.VERSION_CODES.S

fun glassSaturation(vibrancy: Float): Float = 1f + 0.5f * vibrancy.coerceIn(0f, 2f)

enum class GlassDepth(val blur: Dp) {
    Regular(16.dp),
    Thick(28.dp)
}

enum class GlassEdge { Outline, Bottom }

@Stable
class GlassEnvironment(
    val state: HazeState,
    val backdrop: LayerBackdrop
) {
    var suspended by mutableStateOf(false)
}

val LocalGlass = staticCompositionLocalOf<GlassEnvironment?> { null }

/**
 * Marks scrolling/content layers that floating Liquid Glass controls and headers sample from.
 */
fun Modifier.glassBackdrop(): Modifier = composed {
    val env = LocalGlass.current
    if (env != null && !rememberReducedTransparency() && LocalThemeConfig.current.glass.globalEnabled) {
        val base = this.layerBackdrop(env.backdrop)
        if (isGlassSupported()) base else base.hazeSource(env.state)
    } else {
        this
    }
}

fun concentricRadius(outer: Dp, inset: Dp): Dp = (outer - inset).coerceAtLeast(0.dp)

/**
 * Echo-Music-inspired Liquid Glass modifier using RenderEffect + AGSL lens refraction & specular rim.
 * Falls back cleanly when API < 31, reduced transparency is enabled, or [LocalGlass] is absent.
 */
@Composable
fun Modifier.liquidGlass(
    config: GlassEffectConfig = LocalThemeConfig.current.glass,
    shape: CornerBasedShape = RoundedCornerShape(24.dp),
    applyEdgeEffects: Boolean = true,
    blurRadiusDp: Float = config.blurRadius,
    progress: Float = 1f,
    overlay: Boolean = false
): Modifier {
    val env = LocalGlass.current ?: return this
    val colors = Tokito.colors
    val reduced = rememberReducedTransparency()
    val p = progress.coerceIn(0f, 1f)
    if (p <= 0f) return this

    val canUseBackdrop = isGlassSupported() && !reduced && config.globalEnabled && (overlay || !env.suspended)
    if (!canUseBackdrop) {
        return this
            .clip(shape)
            .background(colors.glassFallback.copy(alpha = (0.94f * p).coerceIn(0f, 1f)), shape)
            .border(BorderStroke(0.5.dp, colors.cardBorder.copy(alpha = p)), shape)
    }

    val density = LocalDensity.current
    val effectiveBlur = (blurRadiusDp * p).coerceAtLeast(0f)
    val resolutionScale = glassResolutionScale(effectiveBlur.coerceAtLeast(1f))
    val blurPx = with(density) { effectiveBlur.dp.toPx() } * resolutionScale
    val saturation = 1f + (glassSaturation(config.vibrancy) - 1f) * p
    val lensHeightPx = with(density) { (config.lensHeight * LENS_MAX_DP * p).dp.toPx() } * resolutionScale
    val lensAmountPx = with(density) { (config.lensAmount * LENS_MAX_DP * p).dp.toPx() } * resolutionScale

    val surfaceTintColor = if (!colors.isDark) Color(0xFFFFFCF8) else Color(0xFF120D0A)

    return this.drawBackdrop(
        backdrop = env.backdrop,
        shape = { shape },
        effects = {
            if (saturation != 1f) {
                colorControls(saturation = saturation)
            }
            if (blurPx > 0f) {
                blur(blurPx)
            }
            if (
                applyEdgeEffects &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                (lensHeightPx > 0f || lensAmountPx > 0f)
            ) {
                lens(
                    refractionHeight = lensHeightPx,
                    refractionAmount = lensAmountPx,
                    depthEffect = config.depthEffect,
                    chromaticAberration = config.chromaticAberration
                )
            }
        },
        highlight = if (applyEdgeEffects) ({
            Highlight.Default.copy(alpha = 0.75f * p)
        }) else null,
        shadow = if (applyEdgeEffects) ({
            Shadow.Default
        }) else null,
        onDrawSurface = {
            val opacity = (config.surfaceOpacity * p).coerceIn(0f, 0.95f)
            if (opacity > 0f) {
                drawRect(
                    color = surfaceTintColor.copy(alpha = opacity),
                    size = size
                )
            }
        },
        backdropScale = resolutionScale
    )
}

/**
 * Adaptive GlassSurface used by bars, overlays, and floating controls.
 * Uses Liquid Glass (AGSL refraction + vibrancy + blur) when enabled on API 31+,
 * Haze blur when Liquid Glass is toggled off on supported devices, and opaque elevated surface
 * when reduced transparency or older Android is active.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(0.dp),
    depth: GlassDepth = GlassDepth.Regular,
    edge: GlassEdge = GlassEdge.Outline,
    progress: Float = 1f,
    progressProvider: (() -> Float)? = null,
    overlay: Boolean = false,
    elevation: Dp = 0.dp,
    component: GlassComponent = if (overlay) GlassComponent.OVERLAY else GlassComponent.HEADER,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val colors = Tokito.colors
    val themeConfig = LocalThemeConfig.current
    val glassConfig = themeConfig.glass
    val env = LocalGlass.current
    val reduced = rememberReducedTransparency()
    val p = progress.coerceIn(0f, 1f)

    val useLiquidGlass = env != null &&
        isGlassSupported() &&
        !reduced &&
        glassConfig.isEnabledFor(component) &&
        (overlay || !env.suspended) &&
        shape is CornerBasedShape

    val useHaze = glassConfig.isEnabledFor(component) && !useLiquidGlass && env != null && !reduced && (overlay || !env.suspended)
    val fallbackElevation = if (elevation > 0.dp) elevation else if (edge == GlassEdge.Bottom) 0.dp else 6.dp
    val shadowElevation = when {
        useLiquidGlass && edge == GlassEdge.Outline -> 0.dp // LiquidGlass renders its own physical shadow
        useHaze -> elevation * p
        else -> fallbackElevation * p
    }

    val backgroundLayer = Modifier
        .then(
            when {
                progressProvider != null -> Modifier.graphicsLayer { alpha = progressProvider().coerceIn(0f, 1f) }
                p < 1f && useLiquidGlass -> Modifier.graphicsLayer { alpha = p }
                else -> Modifier
            }
        )
        .then(
            if (shadowElevation > 0.dp) Modifier.shadow(
                elevation = shadowElevation,
                shape = shape,
                clip = false,
                ambientColor = colors.shadow,
                spotColor = colors.shadow
            ) else Modifier
        )
        .then(
            when {
                useLiquidGlass -> {
                    val isHeader = component == GlassComponent.HEADER
                    val blur = when {
                        overlay -> glassConfig.blurRadius * PLAYER_BLUR_MULTIPLIER
                        isHeader -> maxOf(glassConfig.blurRadius * 2.2f, 28f)
                        else -> glassConfig.blurRadius.coerceAtLeast(depth.blur.value * 0.65f)
                    }
                    Modifier
                        .liquidGlass(
                            config = glassConfig,
                            shape = shape,
                            applyEdgeEffects = edge == GlassEdge.Outline && !overlay,
                            blurRadiusDp = blur,
                            progress = 1f,
                            overlay = overlay
                        )
                        .then(
                            if (isHeader) {
                                Modifier.background(
                                    Brush.verticalGradient(
                                        0f to colors.background.copy(alpha = 0.88f),
                                        0.65f to colors.background.copy(alpha = 0.74f),
                                        1f to colors.background.copy(alpha = 0.60f)
                                    ),
                                    shape
                                )
                            } else Modifier
                        )
                        .then(
                            if (edge == GlassEdge.Bottom) {
                                Modifier.specularEdge(shape, edge, 1f, colors.specular, colors.separator, colors.isDark)
                            } else Modifier
                        )
                }
                useHaze -> {
                    Modifier
                        .clip(shape)
                        .hazeEffect(
                            state = env.state,
                            style = HazeStyle(
                                backgroundColor = colors.background,
                                tints = listOf(HazeTint(colors.glassTint)),
                                blurRadius = depth.blur,
                                noiseFactor = 0.05f
                            )
                        ) {
                            alpha = p
                            blurRadius = depth.blur * p
                        }
                        .specularEdge(shape, edge, p, colors.specular, colors.separator, colors.isDark)
                }
                else -> {
                    Modifier
                        .clip(shape)
                        .background((if (edge == GlassEdge.Bottom) colors.background else colors.surface).copy(alpha = p), shape)
                        .specularEdge(shape, edge, p, colors.specular, colors.separator, colors.isDark)
                }
            }
        )

    // Keep background glass layer separate from foreground content so p=0 hides only the glass
    // material and never hides top-bar actions or back buttons, while content drives sizing.
    Box(modifier = modifier) {
        if (p > 0.001f) {
            Box(modifier = Modifier.matchParentSize().then(backgroundLayer))
        }
        content()
    }
}

private fun Modifier.specularEdge(
    shape: Shape,
    edge: GlassEdge,
    progress: Float,
    specular: Color,
    separator: Color,
    dark: Boolean
): Modifier {
    if (progress <= 0f) return this
    val top = specular.copy(alpha = (if (dark) 0.34f else 0.9f) * progress)
    val low = (if (dark) specular.copy(alpha = 0.06f) else separator.copy(alpha = 0.5f)).let { it.copy(alpha = it.alpha * progress) }
    return when (edge) {
        GlassEdge.Outline -> border(
            width = 0.5.dp,
            brush = Brush.verticalGradient(0f to top, 0.45f to low, 1f to low),
            shape = shape
        )
        GlassEdge.Bottom -> drawWithContent {
            drawContent()
            val y = size.height - 0.5.dp.toPx() / 2f
            val rule = if (dark) listOf(low, top, low) else List(3) { separator.copy(alpha = progress) }
            drawLine(
                brush = Brush.horizontalGradient(rule),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 0.5.dp.toPx()
            )
        }
    }
}
