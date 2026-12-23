package com.teamtokito.tokito.ui.components

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.ui.theme.Tokito

/** The menu above the chat's `+` button: attach a file or a photo, or change how the chat behaves. */
@Composable
fun TokitoAddActionMenu(
    visible: Boolean,
    onUploadFileClick: () -> Unit,
    onPhotosClick: () -> Unit,
    onControlsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = Tokito.colors
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(Motion.fade(150)) + slideInVertically { it / 3 } + scaleIn(Motion.snappy(), initialScale = 0.94f),
        exit = fadeOut(Motion.fade(110)) + slideOutVertically { it / 3 } + scaleOut(Motion.snappy(), targetScale = 0.94f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .width(232.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(colors.surface)
                .border(0.75.dp, colors.cardBorder, RoundedCornerShape(22.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            AddActionMenuRow(AppleSymbols.DocText, T.s(R.string.aa_file), T.s(R.string.aa_file_d), onUploadFileClick)
            AddActionMenuRow(AppleSymbols.Photo, T.s(R.string.aa_photos), T.s(R.string.aa_photos_d), onPhotosClick)
            AddActionMenuRow(AppleSymbols.Gear, T.s(R.string.as_controls), T.s(R.string.as_memstyle), onControlsClick)
        }
    }
}

@Composable
private fun AddActionMenuRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val colors = Tokito.colors
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.96f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.size(36.dp).clip(CircleShape).background(colors.accentWash),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(17.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium), color = colors.textHigh)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textMid)
        }
    }
}
