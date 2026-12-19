package com.teamtokito.tokito.ui.components

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.ui.theme.TokitoColors

/**
 * Selectable avatar option for [AvatarPicker].
 */
data class AvatarOption(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val accentColor: Color,
    val subtitle: String = ""
)

object AvatarPickerDefaults {
    fun options(colors: TokitoColors): List<AvatarOption> = listOf(
        AvatarOption(
            id = "tokito",
            label = "Tokito",
            icon = AppleSymbols.Sparkles,
            accentColor = colors.accent,
            subtitle = "On-device assistant"
        ),
        AvatarOption(
            id = "guardian",
            label = "Guardian",
            icon = AppleSymbols.ShieldCheck,
            accentColor = colors.success,
            subtitle = "Security & ScanGuard"
        ),
        AvatarOption(
            id = "scholar",
            label = "Scholar",
            icon = AppleSymbols.DocText,
            accentColor = colors.info,
            subtitle = "Notes & documents"
        ),
        AvatarOption(
            id = "focus",
            label = "Focus",
            icon = AppleSymbols.Bolt,
            accentColor = colors.warning,
            subtitle = "Fast automations"
        ),
        AvatarOption(
            id = "voice",
            label = "Voice",
            icon = AppleSymbols.Mic,
            accentColor = colors.danger,
            subtitle = "Hands-free capture"
        )
    )
}

/**
 * Native Jetpack Compose equivalent of Kokonut UI's `avatar-picker`:
 * animated preview avatar with spring-pop selection chips.
 */
@Composable
fun AvatarPicker(
    selectedId: String,
    onSelect: (AvatarOption) -> Unit,
    modifier: Modifier = Modifier,
    title: String = T.s(R.string.av_choose),
    options: List<AvatarOption> = AvatarPickerDefaults.options(Tokito.colors)
) {
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    val selected = options.firstOrNull { it.id == selectedId } ?: options.first()

    val popScale = remember { Animatable(1f) }
    LaunchedEffect(selected.id) {
        popScale.snapTo(0.86f)
        popScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.5f,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    val shape = RoundedCornerShape(Space.cardRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardTranslucent)
            .border(0.5.dp, colors.cardBorder, shape)
            .padding(Space.m),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textHigh
        )

        Spacer(Modifier.height(Space.m))

        // Large animated preview avatar
        Box(
            modifier = Modifier
                .size(92.dp)
                .graphicsLayer {
                    scaleX = popScale.value
                    scaleY = popScale.value
                }
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            selected.accentColor.copy(alpha = 0.26f),
                            selected.accentColor.copy(alpha = 0.08f)
                        )
                    )
                )
                .border(2.dp, selected.accentColor.copy(alpha = 0.7f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = selected,
                transitionSpec = {
                    (fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                        scaleIn(initialScale = 0.8f, animationSpec = spring(dampingRatio = 0.6f)))
                        .togetherWith(fadeOut() + scaleOut(targetScale = 0.8f))
                },
                label = "avatarPreview"
            ) { current ->
                Icon(
                    imageVector = current.icon,
                    contentDescription = current.label,
                    tint = current.accentColor,
                    modifier = Modifier.size(40.dp)
                )
            }
        }

        Spacer(Modifier.height(Space.s))

        Text(
            text = selected.label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.textHigh
        )
        if (selected.subtitle.isNotBlank()) {
            Text(
                text = selected.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMid
            )
        }

        Spacer(Modifier.height(Space.m))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEach { option ->
                val isSelected = option.id == selected.id
                val chipScale by animateFloatAsState(
                    targetValue = if (isSelected) 1.12f else 1f,
                    animationSpec = spring(dampingRatio = 0.58f, stiffness = 420f),
                    label = "avatarChipScale_${option.id}"
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .graphicsLayer {
                            scaleX = chipScale
                            scaleY = chipScale
                        }
                        .clip(CircleShape)
                        .background(
                            if (isSelected) option.accentColor.copy(alpha = 0.18f)
                            else colors.fill
                        )
                        .border(
                            width = if (isSelected) 2.dp else 0.5.dp,
                            color = if (isSelected) option.accentColor else colors.cardBorder,
                            shape = CircleShape
                        )
                        .semantics {
                            this.selected = isSelected
                            contentDescription = option.label
                        }
                        .clickable(role = Role.RadioButton) {
                            if (!isSelected) {
                                haptics.tick()
                                onSelect(option)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = option.icon,
                        contentDescription = null,
                        tint = if (isSelected) option.accentColor else colors.textMid,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
