package com.owlcoders.tokito.ui.screens

import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import com.owlcoders.tokito.TokitoApp
import com.owlcoders.tokito.models.DownloadState
import com.owlcoders.tokito.models.ModelCatalog
import com.owlcoders.tokito.models.ModelDownloadManager
import com.owlcoders.tokito.models.ModelItem
import com.owlcoders.tokito.ui.components.DangerButton
import com.owlcoders.tokito.ui.components.Inset
import com.owlcoders.tokito.ui.components.LargeTitleScaffold
import com.owlcoders.tokito.ui.components.LargeTitleSubtitle
import com.owlcoders.tokito.ui.components.LinkButton
import com.owlcoders.tokito.ui.components.PrimaryButton
import com.owlcoders.tokito.ui.components.SecondaryButton
import com.owlcoders.tokito.ui.components.Space
import com.owlcoders.tokito.ui.theme.Tokito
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

    fun refreshInstalled() {
        installedIds = ModelCatalog.models.filter { ModelCatalog.isInstalled(context, it.id) }.map { it.id }.toSet()
        activeModelId = ModelCatalog.getActiveModelId(context)
    }

    LaunchedEffect(downloadState) {
        if (downloadState is DownloadState.Completed) {
            val completedId = (downloadState as DownloadState.Completed).modelId
            refreshInstalled()
            val model = ModelCatalog.getModelById(completedId)
            val path = ModelCatalog.getModelFile(context, completedId).absolutePath
            val success = app?.extractionEngine?.switchModel(path, model?.name) ?: false
            if (success) {
                ModelCatalog.setActiveModelId(context, completedId)
                activeModelId = completedId
                Toast.makeText(context, "${model?.name ?: "Model"} downloaded and activated!", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "${model?.name ?: "Model"} downloaded! Tap 'Activate' to switch.", Toast.LENGTH_LONG).show()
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
                    .background(colors.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Space.m),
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
                            Icons.Rounded.Storage,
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
            val isActive = activeModelId == model.id
            val isDownloadingThis = downloadState is DownloadState.Downloading &&
                (downloadState as DownloadState.Downloading).modelId == model.id

            ModelCard(
                model = model,
                isInstalled = isInstalled,
                isActive = isActive,
                downloading = isDownloadingThis,
                downloadState = downloadState as? DownloadState.Downloading,
                onDownload = {
                    scope.launch {
                        ModelDownloadManager.startDownload(context, model)
                    }
                },
                onCancelDownload = {
                    ModelDownloadManager.cancelDownload()
                },
                onActivate = {
                    scope.launch {
                        val path = if (model.isRuleBased) null else ModelCatalog.getModelFile(context, model.id).absolutePath
                        val success = app?.extractionEngine?.switchModel(path, model.name) ?: model.isRuleBased
                        if (success) {
                            ModelCatalog.setActiveModelId(context, model.id)
                            activeModelId = model.id
                            Toast.makeText(context, "${model.name} activated", Toast.LENGTH_SHORT).show()
                        } else {
                            ModelCatalog.setActiveModelId(context, ModelCatalog.ID_RULE_BASED)
                            activeModelId = ModelCatalog.ID_RULE_BASED
                            Toast.makeText(context, "Could not load ${model.name}. Running in Rule-Based mode.", Toast.LENGTH_LONG).show()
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
            title = { Text("Delete ${model.name}?") },
            text = { Text("This will remove the downloaded model file from your device and free up ${model.formattedSize} of storage.") },
            confirmButton = {
                LinkButton(
                    text = "Delete",
                    onClick = {
                        val deleted = ModelDownloadManager.deleteModel(context, model.id)
                        if (deleted) {
                            refreshInstalled()
                            scope.launch {
                                val currentActivePath = ModelCatalog.getActiveModelPath(context)
                                app?.extractionEngine?.switchModel(currentActivePath, "Rule-based Regex")
                            }
                            Toast.makeText(context, "${model.name} deleted", Toast.LENGTH_SHORT).show()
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
            .background(colors.surface)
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
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.accentFill)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            "ACTIVE",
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
                            "RECOMMENDED",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent
                        )
                    }
                }
            }

            Spacer(Modifier.height(Space.xs))

            // Specs badges
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!model.isRuleBased) {
                    SpecChip("${model.params} params")
                    SpecChip(model.quant)
                    SpecChip(model.formattedSize)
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
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isActive) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Running Locally",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accent
                        )
                    } else if (isInstalled) {
                        if (!model.isRuleBased) {
                            IconButton(onClick = onDelete) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Delete model",
                                    tint = colors.danger
                                )
                            }
                            Spacer(Modifier.width(Space.xs))
                        }
                        SecondaryButton(
                            text = "Activate",
                            onClick = onActivate
                        )
                    } else {
                        PrimaryButton(
                            text = "Download (${model.formattedSize})",
                            icon = Icons.Rounded.CloudDownload,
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
