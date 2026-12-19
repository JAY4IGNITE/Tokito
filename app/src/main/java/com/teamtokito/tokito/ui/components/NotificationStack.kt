package com.teamtokito.tokito.ui.components

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.teamtokito.tokito.ui.theme.Tokito

/**
 * Single notification item displayed in [NotificationStack].
 */
data class NotificationStackItem(
    val id: Any,
    val title: String,
    val subtitle: String,
    val timestamp: String = "",
    val badge: String? = null,
    val accentColor: Color? = null,
    val icon: ImageVector = AppleSymbols.Bell
)

/**
 * Native Jetpack Compose equivalent of Kokonut UI's `notification-stack`:
 * an iOS-style collapsible notification deck that fans out with spring physics on tap.
 */
@Composable
fun NotificationStack(
    items: List<NotificationStackItem>,
    modifier: Modifier = Modifier,
    title: String = T.s(R.string.pm_notif_h),
    initiallyExpanded: Boolean = false,
    onItemClick: ((NotificationStackItem) -> Unit)? = null
) {
    if (items.isEmpty()) return

    val colors = Tokito.colors
    val haptics = rememberHaptics()
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = Space.s),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.xs)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textHigh
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.accent.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${items.size}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accent
                    )
                }
            }

            if (items.size > 1) {
                LinkButton(
                    text = if (expanded) T.s(R.string.lr_less) else T.s(R.string.ns_expand),
                    onClick = {
                        haptics.tick()
                        expanded = !expanded
                    }
                )
            }
        }

        AnimatedContent(
            targetState = expanded,
            transitionSpec = {
                fadeIn(spring(stiffness = Spring.StiffnessMedium)) togetherWith
                    fadeOut(spring(stiffness = Spring.StiffnessMedium))
            },
            label = "notificationStackMode"
        ) { isExpanded ->
            if (!isExpanded) {
                val previewCount = items.size.coerceAtMost(3)
                val deckBottomPadding = ((previewCount - 1) * 10).dp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = deckBottomPadding)
                ) {
                    for (layer in (previewCount - 1) downTo 0) {
                        val item = items[layer]
                        val scale = 1f - (layer * 0.045f)
                        val yOffset = (layer * 10).dp
                        val alpha = 1f - (layer * 0.22f)
                        NotificationStackCard(
                            item = item,
                            modifier = Modifier
                                .zIndex((previewCount - layer).toFloat())
                                .offset(y = yOffset)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    this.alpha = alpha
                                    transformOrigin = TransformOrigin(0.5f, 1f)
                                },
                            onClick = {
                                if (items.size > 1) {
                                    haptics.tick()
                                    expanded = true
                                } else {
                                    onItemClick?.invoke(item)
                                }
                            }
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    items.forEach { item ->
                        NotificationStackCard(
                            item = item,
                            onClick = { onItemClick?.invoke(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationStackCard(
    item: NotificationStackItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    val tint = item.accentColor ?: colors.accent
    val shape = RoundedCornerShape(Space.cardRadius)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val cardBg by animateColorAsState(
        targetValue = if (pressed) colors.fill else colors.cardTranslucent,
        animationSpec = Motion.snappy(),
        label = "stackCardBg"
    )
    val borderBrush = Brush.verticalGradient(
        0f to colors.specular.copy(alpha = if (colors.isDark) 0.22f else 0.85f),
        0.45f to colors.cardBorder,
        1f to colors.cardBorder
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.97f)
            .clip(shape)
            .background(cardBg)
            .border(0.75.dp, borderBrush, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button
            ) {
                haptics.tick()
                onClick()
            }
            .padding(Space.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(Modifier.width(Space.m))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textHigh,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (item.timestamp.isNotBlank()) {
                    Spacer(Modifier.width(Space.s))
                    Text(
                        text = item.timestamp,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textLow
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMid,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (!item.badge.isNullOrBlank()) {
            Spacer(Modifier.width(Space.s))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = item.badge,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tint
                )
            }
        }
    }
}
