package com.teamtokito.tokito.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.ui.theme.metricNumber
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * Single ring metric displayed in [AppleActivityCard].
 */
data class ActivityRingMetric(
    @androidx.annotation.StringRes val labelRes: Int,
    val current: Int,
    val target: Int,
    val unit: String = "",
    val color: Color,
    val trackColor: Color = color.copy(alpha = 0.18f)
) {
    val progress: Float
        get() = if (target <= 0) 0f else (current.toFloat() / target.toFloat()).coerceIn(0f, 1.5f)
}

/**
 * Native Jetpack Compose equivalent of Kokonut UI's `apple-activity-card`:
 * concentric Apple Watch-style animated activity rings paired with live metric readouts.
 */
@Composable
fun AppleActivityCard(
    metrics: List<ActivityRingMetric>,
    modifier: Modifier = Modifier,
    title: String = "Activity",
    subtitle: String? = null,
    ringSize: Dp = 116.dp,
    onClick: (() -> Unit)? = null
) {
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    var appeared by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }

    val animatedProgress = metrics.mapIndexed { index, metric ->
        val progress by animateFloatAsState(
            targetValue = if (appeared) metric.progress else 0f,
            animationSpec = spring(
                dampingRatio = 0.86f,
                stiffness = 280f
            ),
            label = "activityRing_$index"
        )
        progress
    }

    val shape = RoundedCornerShape(Space.cardRadius)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val cardBg by animateColorAsState(
        targetValue = if (pressed && onClick != null) colors.fill else colors.cardTranslucent,
        animationSpec = Motion.snappy(),
        label = "activityCardBg"
    )
    val borderBrush = Brush.verticalGradient(
        0f to colors.specular.copy(alpha = if (colors.isDark) 0.22f else 0.85f),
        0.45f to colors.cardBorder,
        1f to colors.cardBorder
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.pressScale(interaction, 0.97f) else Modifier)
            .clip(shape)
            .background(cardBg)
            .border(0.75.dp, borderBrush, shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button
                    ) {
                        haptics.tick()
                        onClick()
                    }
                } else {
                    Modifier
                }
            )
            .padding(Space.m)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textHigh
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMid
                )
            }
        }

        Spacer(Modifier.height(Space.m))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Canvas(modifier = Modifier.size(ringSize)) {
                val count = metrics.size.coerceAtMost(4)
                if (count == 0) return@Canvas
                val strokePx = (size.minDimension / (count * 3.1f)).coerceIn(8.dp.toPx(), 14.dp.toPx())
                val gapPx = 4.dp.toPx()

                for (i in 0 until count) {
                    val metric = metrics[i]
                    val sweep = (animatedProgress[i].coerceIn(0f, 1f)) * 360f
                    val inset = (strokePx / 2f) + i * (strokePx + gapPx)
                    val arcSize = Size(
                        width = (size.width - inset * 2f).coerceAtLeast(1f),
                        height = (size.height - inset * 2f).coerceAtLeast(1f)
                    )
                    val topLeft = Offset(inset, inset)

                    drawArc(
                        color = metric.trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )

                    if (sweep > 0.5f) {
                        drawArc(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    metric.color.copy(alpha = 0.85f),
                                    metric.color,
                                    metric.color
                                ),
                                center = center
                            ),
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }
                }
            }

            Spacer(Modifier.width(Space.m))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Space.m)
            ) {
                metrics.forEach { metric ->
                    val pct = (metric.progress * 100).toInt().coerceAtMost(999)
                    val unitSuffix = if (metric.unit.isNotBlank()) " ${metric.unit}" else ""
                    val readout = if (metric.target > 0) {
                        "${metric.current}/${metric.target}$unitSuffix"
                    } else {
                        "${metric.current}$unitSuffix"
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(metric.color)
                            )
                            Spacer(Modifier.width(Space.s))
                            Text(
                                text = com.teamtokito.tokito.ui.T.s(metric.labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMid,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(Space.s))
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelSmall.metricNumber(),
                                fontWeight = FontWeight.SemiBold,
                                color = metric.color
                            )
                        }
                        Text(
                            text = readout,
                            style = MaterialTheme.typography.titleSmall.metricNumber(),
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textHigh,
                            modifier = Modifier.padding(start = 8.dp + Space.s)
                        )
                    }
                }
            }
        }
    }
}
