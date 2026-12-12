package com.teamtokito.tokito.ui.screens

import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.TokitoApp
import com.teamtokito.tokito.models.DownloadState
import com.teamtokito.tokito.models.ModelCatalog
import com.teamtokito.tokito.models.ModelDownloadManager
import com.teamtokito.tokito.models.ModelItem
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.DangerButton
import com.teamtokito.tokito.ui.components.Inset
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.PrimaryButton
import com.teamtokito.tokito.ui.components.SecondaryButton
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.theme.Tokito
import kotlinx.coroutines.launch

@Composable
fun ModelManagerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as? TokitoApp
    val colors = Tokito.colors
    val scope = rememberCoroutineScope()

    val downloadState by ModelDownloadManager.downloadState.collectAsState()
    var activeModelId by remember { mutableStateOf(ModelCatalog.getActiveModelId(context)) }
    var installedIds by remember {
        mutableStateOf(ModelCatalog.models.filter { ModelCatalog.isInstalled(context, it.id) }.map { it.id }.toSet())
    }
    var modelToDelete by remember { mutableStateOf<ModelItem?>(null) }
    var confirmPurgeAll by remember { mutableStateOf(false) }

    fun refreshInstalled() {
        installedIds = ModelCatalog.models.filter { ModelCatalog.isInstalled(context, it.id) }.map { it.id }.toSet()
        activeModelId = ModelCatalog.getActiveModelId(context)
    }

    LaunchedEffect(downloadState) {
        if (downloadState is DownloadState.Completed) {
            val completedId = (downloadState as DownloadState.Completed).modelId
            refreshInstalled()
            val model = ModelCatalog.getModelById(completedId)
            if (model != null && ModelCatalog.isLlmModel(model)) {
                val path = ModelCatalog.getModelFile(context, completedId).absolutePath
                val success = app?.extractionEngine?.switchModel(path, model.name) ?: false
                if (success) {
                    ModelCatalog.setActiveModelId(context, completedId)
                    activeModelId = completedId
                    Toast.makeText(context, "${model.name} downloaded and activated for Chat!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "${model.name} downloaded! Tap 'Activate' to switch.", Toast.LENGTH_LONG).show()
                }
            } else {
                val role = when (completedId) {
                    ModelCatalog.ID_MIRAGE_VLM -> "Camera & Document Vision"
                    ModelCatalog.ID_WHISTLE_STT -> "Voice & Speech Recognition"
                    else -> "On-Device Engine"
                }
                Toast.makeText(context, "${model?.name ?: "Model"} ready for $role!", Toast.LENGTH_SHORT).show()
            }
        } else if (downloadState is DownloadState.Error) {
            val err = (downloadState as DownloadState.Error).message
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
        }
    }

    val usableSpace = Formatter.formatFileSize(context, context.filesDir.usableSpace)
    val modelsUsedBytes = ModelCatalog.getModelDir(context).listFiles()?.sumOf { it.length() } ?: 0L
    val modelsSpace = Formatter.formatFileSize(context, modelsUsedBytes)

    LargeTitleScaffold(
        title = "AI Models",
        subtitle = {
            LargeTitleSubtitle("Select or download offline language models to run on your device.")
        },
        onBack = onBack,
        actions = {
            LinkButton(text = "Done", onClick = onBack)
        }
    ) {
        // Storage Status Overview
        item(key = "storage-overview") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Space.gutter, vertical = Space.xs)
                    .clip(RoundedCornerShape(Inset.corner))
                    .background(colors.cardTranslucent)
                    .border(0.5.dp, colors.cardBorder, RoundedCornerShape(Inset.corner))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Space.m)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.fill),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                AppleSymbols.Storage,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(Space.m))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Device Free Space: $usableSpace",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textHigh
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "Tokito Models Storage: $modelsSpace",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMid
                            )
                        }
                    }

                    if (modelsUsedBytes > 0L) {
                        Spacer(Modifier.height(Space.s))
                        DangerButton(
                            text = "Purge All Models & Clear RAM ($modelsSpace)",
                            onClick = { confirmPurgeAll = true },
                            fill = true
                        )
                    }
                }
            }
            Spacer(Modifier.height(Space.s))
        }

        // List of Available Models
        items(
            count = ModelCatalog.models.size,
            key = { ModelCatalog.models[it].id }
        ) { index ->
            val model = ModelCatalog.models[index]
            val isInstalled = installedIds.contains(model.id)
            val isSpecializedActive = isInstalled && (model.id == ModelCatalog.ID_MIRAGE_VLM || model.id == ModelCatalog.ID_WHISTLE_STT)
            val isActive = activeModelId == model.id || isSpecializedActive
            val isDownloadingThis = downloadState is DownloadState.Downloading &&
                (downloadState as DownloadState.Downloading).modelId == model.id

            ModelCard(
                model = model,
                isInstalled = isInstalled,
                isActive = isActive,
                downloading = isDownloadingThis,
                downloadState = downloadState as? DownloadState.Downloading,
                onDownload = {
                    val (hasHeadroom, headroomMsg) = ModelDownloadManager.verifyMemoryHeadroom(context, model)
                    if (!hasHeadroom) {
                        Toast.makeText(context, "RAM Warning: $headroomMsg", Toast.LENGTH_LONG).show()
                    }
                    scope.launch {
                        ModelDownloadManager.startDownload(context, model)
                    }
                },
                onCancelDownload = {
                    ModelDownloadManager.cancelDownload()
                },
                onActivate = {
                    if (model.id == ModelCatalog.ID_MIRAGE_VLM || model.id == ModelCatalog.ID_WHISTLE_STT) {
                        val role = if (model.id == ModelCatalog.ID_MIRAGE_VLM) "Camera & Document Vision" else "Voice Recognition"
                        Toast.makeText(context, "${model.name} is active for $role", Toast.LENGTH_SHORT).show()
                    } else {
                        val (hasHeadroom, headroomMsg) = ModelDownloadManager.verifyMemoryHeadroom(context, model)
                        if (!hasHeadroom) {
                            Toast.makeText(context, "RAM Warning: $headroomMsg", Toast.LENGTH_LONG).show()
                        }
                        scope.launch {
                            val path = if (model.isRuleBased) null else ModelCatalog.getModelFile(context, model.id).absolutePath
                            val success = app?.extractionEngine?.switchModel(path, model.name) ?: model.isRuleBased
                            if (success) {
                                ModelCatalog.setActiveModelId(context, model.id)
                                activeModelId = model.id
                                Toast.makeText(context, "${model.name} activated", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Could not load ${model.name}.", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                },
                onDelete = {
                    modelToDelete = model
                }
            )
            Spacer(Modifier.height(Space.s))
        }
    }

    // Confirmation dialog for model deletion
    modelToDelete?.let { model ->
        AlertDialog(
            onDismissRequest = { modelToDelete = null },
            title = { Text("Delete ${model.name} & Clear RAM?") },
            text = { Text("This will unload the model from memory, free up device RAM, and remove ${model.formattedSize} of storage.") },
            confirmButton = {
                LinkButton(
                    text = "Delete & Clear RAM",
                    color = colors.danger,
                    onClick = {
                        scope.launch {
                            app?.extractionEngine?.switchModel(null, "Rule-based Regex")
                            System.gc()
                            ModelDownloadManager.deleteModel(context, model.id)
                            refreshInstalled()
                            Toast.makeText(context, "${model.name} deleted and RAM cleared!", Toast.LENGTH_SHORT).show()
                        }
                        modelToDelete = null
                    }
                )
            },
            dismissButton = {
                LinkButton(text = "Cancel", onClick = { modelToDelete = null })
            }
        )
    }

    if (confirmPurgeAll) {
        AlertDialog(
            onDismissRequest = { confirmPurgeAll = false },
            title = { Text("Delete All Models & Clear RAM?") },
            text = { Text("This will unload any active model, completely release device RAM, and delete all offline model weights ($modelsSpace). Tokito will run in zero-overhead Rule-Based mode.") },
            confirmButton = {
                LinkButton(
                    text = "Purge All & Clear RAM",
                    color = colors.danger,
                    onClick = {
                        scope.launch {
                            app?.extractionEngine?.switchModel(null, "Rule-based Regex")
                            System.gc()
                            ModelDownloadManager.deleteAllModels(context)
                            refreshInstalled()
                            Toast.makeText(context, "All models deleted and RAM cleared!", Toast.LENGTH_SHORT).show()
                        }
                        confirmPurgeAll = false
                    }
                )
            },
            dismissButton = {
                LinkButton(text = "Cancel", onClick = { confirmPurgeAll = false })
            }
        )
    }
}

@Composable
private fun ModelCard(
    model: ModelItem,
    isInstalled: Boolean,
    isActive: Boolean,
    downloading: Boolean,
    downloadState: DownloadState.Downloading?,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onActivate: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = Tokito.colors

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.gutter)
            .clip(RoundedCornerShape(Inset.corner))
            .background(colors.cardTranslucent)
            .border(0.5.dp, if (isActive) colors.accent.copy(alpha = 0.45f) else colors.cardBorder, RoundedCornerShape(Inset.corner))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Space.m)
        ) {
            // Header: Name + Recommendation Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        model.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textHigh
                    )
                    Text(
                        model.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMid
                    )
                }

                if (isActive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.accentFill)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = AppleSymbols.CheckCircle,
                            contentDescription = null,
                            tint = colors.onAccent,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            "Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onAccent
                        )
                    }
                } else if (model.isRecommended) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.accent.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            "Recommended",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent
                        )
                    }
                }
            }

            Spacer(Modifier.height(Space.xs))

            // Specs badges & Category
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SpecChip(model.category.displayName)
                if (!model.isRuleBased) {
                    SpecChip("${model.params} params")
                    SpecChip(model.quant)
                    SpecChip(model.formattedSize)
                } else if (model.id == ModelCatalog.ID_LAYA) {
                    SpecChip("< 5ms Latency")
                    SpecChip("Non-Autoregressive")
                    SpecChip("Conformal Gating")
                } else {
                    SpecChip("0 MB RAM")
                    SpecChip("Zero Battery")
                }
            }

            Spacer(Modifier.height(Space.s))

            // Description
            Text(
                model.description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMid
            )

            Spacer(Modifier.height(Space.m))

            // Progress bar if downloading
            if (downloading && downloadState != null) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    LinearProgressIndicator(
                        progress = { downloadState.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = colors.accent,
                        trackColor = colors.fill
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val mbRead = downloadState.bytesRead / 1_000_000
                        val mbTotal = downloadState.totalBytes / 1_000_000
                        val speedKb = downloadState.speedBytesPerSec / 1024
                        Text(
                            "${(downloadState.progress * 100).toInt()}% ($mbRead MB / $mbTotal MB)",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMid
                        )
                        Text(
                            "$speedKb KB/s",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMid
                        )
                    }
                    Spacer(Modifier.height(Space.s))
                    DangerButton(
                        text = "Cancel Download",
                        onClick = onCancelDownload,
                        fill = true
                    )
                }
            } else {
                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isActive) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                AppleSymbols.CheckCircle,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when {
                                    model.id == ModelCatalog.ID_MIRAGE_VLM -> "Active (Camera & Docs)"
                                    model.id == ModelCatalog.ID_WHISTLE_STT -> "Active (Voice STT)"
                                    model.id == ModelCatalog.ID_LAYA -> "Active (Instant <5ms)"
                                    model.isRuleBased -> "Active (0 MB RAM)"
                                    else -> "Active in RAM"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!model.isRuleBased) {
                            DangerButton(
                                text = "Delete",
                                onClick = onDelete
                            )
                        }
                    } else if (isInstalled) {
                        if (!model.isRuleBased) {
                            DangerButton(
                                text = "Delete",
                                onClick = onDelete,
                                fill = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        SecondaryButton(
                            text = "Activate",
                            onClick = onActivate,
                            fill = true,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                        PrimaryButton(
                            text = "Download (${model.formattedSize})",
                            icon = AppleSymbols.CloudDownload,
                            onClick = onDownload,
                            fill = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecChip(label: String) {
    val colors = Tokito.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(colors.fill)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textMid
        )
    }
}
