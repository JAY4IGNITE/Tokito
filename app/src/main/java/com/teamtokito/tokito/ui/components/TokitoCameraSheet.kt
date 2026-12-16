package com.teamtokito.tokito.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.camera.core.CameraSelector
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.automation.ChatAttachment
import com.teamtokito.tokito.documents.extractAttachmentFromBitmap
import com.teamtokito.tokito.ui.theme.Tokito
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Rounded bottom-sheet camera viewfinder inspired by compact sheet capture:
 * leaves the dimmed app screen visible above, features a top drag handle pill,
 * and anchors `<`, central white shutter with outer ring, and `⋮` menu at the bottom.
 */
@Composable
fun TokitoCameraSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onPhotoConfirmed: (bitmap: Bitmap, attachment: ChatAttachment?) -> Unit,
    onOpenUploadFromSheet: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val colors = Tokito.colors
    val scope = rememberCoroutineScope()

    var capturedBitmap by remember(visible) { mutableStateOf<Bitmap?>(null) }
    var isProcessingCapture by remember(visible) { mutableStateOf(false) }
    var lensFacing by remember(visible) { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var showOverflowMenu by remember(visible) { mutableStateOf(false) }
    var shutterFlashAlpha by remember { mutableFloatStateOf(0f) }
    var frameProvider by remember { mutableStateOf<(() -> Bitmap?)?>(null) }

    fun clearCapturedBitmap() {
        val stale = capturedBitmap
        capturedBitmap = null
        stale?.let { runCatching { if (!it.isRecycled) it.recycle() } }
    }

    DisposableEffect(visible) {
        onDispose {
            clearCapturedBitmap()
        }
    }

    val appear by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = Motion.standard(),
        label = "cameraSheetAppear"
    )
    if (!visible && appear <= 0.001f) return

    BackHandler(enabled = visible) {
        when {
            showOverflowMenu -> showOverflowMenu = false
            capturedBitmap != null -> clearCapturedBitmap()
            else -> onDismiss()
        }
    }

    val drag = remember { Animatable(0f) }
    var sheetHeightPx by remember { mutableFloatStateOf(1f) }
    var pastDismiss by remember { mutableStateOf(false) }
    LaunchedEffect(visible) { if (visible) drag.snapTo(0f) }

    val dragState = rememberDraggableState { delta ->
        val next = (drag.value + delta).coerceAtLeast(0f)
        scope.launch { drag.snapTo(next) }
        val past = next > sheetHeightPx * 0.24f
        if (past != pastDismiss) {
            pastDismiss = past
            haptics.threshold()
        }
    }

    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    Box(modifier = Modifier.fillMaxSize()) {
        // Dimmed backdrop over upper app screen (tapping outside closes sheet)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = appear }
                .background(Color(0x90000000))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (showOverflowMenu) {
                        showOverflowMenu = false
                    } else {
                        clearCapturedBitmap()
                        onDismiss()
                    }
                }
        )

        // Rounded bottom-sheet camera (~66% height)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.66f)
                .onSizeChanged { sheetHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                .offset {
                    val appearShift = (1f - appear) * sheetHeightPx * 0.35f
                    IntOffset(0, (drag.value + appearShift).roundToInt())
                }
                .graphicsLayer { alpha = appear }
                .clip(sheetShape)
                .background(Color.Black)
                .border(0.8.dp, Color(0x28F7EFE6), sheetShape)
                .draggable(
                    orientation = Orientation.Vertical,
                    state = dragState,
                    onDragStopped = { velocity ->
                        pastDismiss = false
                        val projected = drag.value + projectMomentum(velocity)
                        if (projected > sheetHeightPx * 0.24f || velocity > 900f) {
                            clearCapturedBitmap()
                            onDismiss()
                        } else {
                            scope.launch { drag.animateTo(0f, Motion.momentum(), initialVelocity = velocity) }
                        }
                    }
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (showOverflowMenu) showOverflowMenu = false
                }
        ) {
            val preview = capturedBitmap
            if (preview != null && !preview.isRecycled) {
                Image(
                    bitmap = preview.asImageBitmap(),
                    contentDescription = "Captured camera photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LiveCameraPreview(
                    modifier = Modifier.fillMaxSize(),
                    lensFacing = lensFacing,
                    onFrameProviderReady = { provider -> frameProvider = provider }
                )
            }

            // Soft top & bottom gradient scrims so handle and bottom controls remain legible
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0x52000000),
                            0.14f to Color.Transparent,
                            0.70f to Color.Transparent,
                            1f to Color(0xC8000000)
                        )
                    )
            )

            // Subtle shutter flash pulse on capture
            if (shutterFlashAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = shutterFlashAlpha))
                )
            }

            // Top center drag handle pill
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                    .padding(top = 12.dp)
                    .width(42.dp)
                    .height(4.5.dp)
                    .clip(CircleShape)
                    .background(Color(0x9EFFFFFF))
            )

            // Subtle Front badge only when switched to selfie camera
            AnimatedVisibility(
                visible = lensFacing == CameraSelector.LENS_FACING_FRONT && preview == null,
                enter = fadeIn(Motion.fade(150)),
                exit = fadeOut(Motion.fade(120)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End))
                    .padding(top = 14.dp, end = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0x7A0B1217))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Front",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xF0F7EFE6)
                    )
                }
            }

            // Overflow popover anchored above the right `⋮` button
            AnimatedVisibility(
                visible = showOverflowMenu && preview == null,
                enter = fadeIn(Motion.fade(140)) + slideInVertically { it / 4 } + scaleIn(Motion.snappy(), initialScale = 0.92f),
                exit = fadeOut(Motion.fade(110)) + slideOutVertically { it / 4 } + scaleOut(Motion.snappy(), targetScale = 0.92f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                    .padding(end = 22.dp, bottom = 92.dp)
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xF20B1217))
                        .border(0.75.dp, Color(0x2AF7EFE6), RoundedCornerShape(18.dp))
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    CameraOverflowMenuItem(
                        icon = AppleSymbols.ArrowCounterClockwise,
                        label = if (lensFacing == CameraSelector.LENS_FACING_BACK) "Switch to front" else "Switch to rear",
                        onClick = {
                            haptics.tick()
                            showOverflowMenu = false
                            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                CameraSelector.LENS_FACING_FRONT
                            } else {
                                CameraSelector.LENS_FACING_BACK
                            }
                        }
                    )
                    if (onOpenUploadFromSheet != null) {
                        CameraOverflowMenuItem(
                            icon = AppleSymbols.DocText,
                            label = "Upload file",
                            onClick = {
                                haptics.tick()
                                showOverflowMenu = false
                                clearCapturedBitmap()
                                onDismiss()
                                onOpenUploadFromSheet()
                            }
                        )
                    }
                }
            }

            // Bottom 3-control bar: [ < ]    [ (O) ]    [ ⋮ ]
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                    .padding(horizontal = 28.dp, vertical = 22.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left circular Back / Retake button
                val backInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .pressScale(backInteraction, 0.9f)
                        .clip(CircleShape)
                        .background(Color(0x8816191D))
                        .border(0.65.dp, Color(0x28FFFFFF), CircleShape)
                        .clickable(
                            interactionSource = backInteraction,
                            indication = null,
                            enabled = !isProcessingCapture,
                            role = Role.Button
                        ) {
                            haptics.tick()
                            if (preview != null) {
                                clearCapturedBitmap()
                            } else {
                                onDismiss()
                            }
                        }
                        .semantics { contentDescription = if (preview != null) "Retake photo" else "Close camera" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppleSymbols.ChevronLeft,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }

                // Center: Large white shutter (live) OR "Use photo" CTA (preview)
                if (preview == null) {
                    val shutterInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .pressScale(shutterInteraction, 0.92f)
                            .clip(CircleShape)
                            .border(3.5.dp, Color(0x8FFFFFFF), CircleShape)
                            .clickable(
                                interactionSource = shutterInteraction,
                                indication = null,
                                role = Role.Button
                            ) {
                                showOverflowMenu = false
                                val snap = frameProvider?.invoke()
                                if (snap != null) {
                                    haptics.confirm()
                                    scope.launch {
                                        shutterFlashAlpha = 0.45f
                                        delay(90)
                                        shutterFlashAlpha = 0f
                                    }
                                    capturedBitmap = snap
                                } else {
                                    haptics.reject()
                                }
                            }
                            .semantics { contentDescription = "Capture photo" },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                } else {
                    val confirmInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .height(52.dp)
                            .pressScale(confirmInteraction, 0.94f)
                            .clip(CircleShape)
                            .background(colors.accent)
                            .clickable(
                                interactionSource = confirmInteraction,
                                indication = null,
                                enabled = !isProcessingCapture,
                                role = Role.Button
                            ) {
                                if (isProcessingCapture) return@clickable
                                haptics.confirm()
                                isProcessingCapture = true
                                val confirmedBitmap = preview
                                capturedBitmap = null
                                scope.launch {
                                    val attachment = runCatching {
                                        extractAttachmentFromBitmap(context, confirmedBitmap, "Camera photo")
                                    }.getOrNull()
                                    isProcessingCapture = false
                                    onPhotoConfirmed(confirmedBitmap, attachment)
                                }
                            }
                            .padding(horizontal = 22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = AppleSymbols.Checkmark,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isProcessingCapture) "Reading…" else "Use photo",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }
                }

                // Right circular `⋮` menu button (or balanced spacer in preview mode)
                if (preview == null) {
                    val moreInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .pressScale(moreInteraction, 0.9f)
                            .clip(CircleShape)
                            .background(Color(0x8816191D))
                            .border(0.65.dp, Color(0x28FFFFFF), CircleShape)
                            .clickable(
                                interactionSource = moreInteraction,
                                indication = null,
                                role = Role.Button
                            ) {
                                haptics.tick()
                                showOverflowMenu = !showOverflowMenu
                            }
                            .semantics { contentDescription = "Camera options" },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppleSymbols.Ellipsis,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier
                                .size(21.dp)
                                .graphicsLayer { rotationZ = 90f }
                        )
                    }
                } else {
                    Spacer(Modifier.size(52.dp))
                }
            }
        }
    }
}

@Composable
private fun CameraOverflowMenuItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .pressScale(interaction, 0.96f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color(0xFFF7EFE6),
            modifier = Modifier.size(17.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFF7EFE6)
        )
    }
}

/**
 * Anchored `+` action menu shared by both the Voice dock bar and Ask composer bar.
 * Opens directly above the left-hand `+` button with Camera, Upload file, and Photos.
 */
@Composable
fun TokitoAddActionMenu(
    visible: Boolean,
    onCameraClick: () -> Unit,
    onUploadFileClick: () -> Unit,
    onPhotosClick: () -> Unit,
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
                .background(Color(0xFA0B1217))
                .border(0.75.dp, Color(0x2CF7EFE6), RoundedCornerShape(22.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            AddActionMenuRow(
                icon = AppleSymbols.Camera,
                title = "Camera",
                subtitle = "Snap & ask Tokito",
                iconBg = colors.accent.copy(alpha = 0.22f),
                iconTint = colors.accent,
                onClick = onCameraClick
            )
            AddActionMenuRow(
                icon = AppleSymbols.DocText,
                title = "Upload file",
                subtitle = "PDF, text & documents",
                iconBg = Color(0xFF15252C),
                iconTint = Color(0xFFF7EFE6),
                onClick = onUploadFileClick
            )
            AddActionMenuRow(
                icon = AppleSymbols.Photo,
                title = "Photos",
                subtitle = "Choose from gallery",
                iconBg = Color(0xFF15252C),
                iconTint = Color(0xFFF7EFE6),
                onClick = onPhotosClick
            )
        }
    }
}

@Composable
private fun AddActionMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconBg: Color,
    iconTint: Color,
    onClick: () -> Unit
) {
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
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(17.dp)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                color = Color(0xFFF7EFE6)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0x9EF7EFE6)
            )
        }
    }
}
