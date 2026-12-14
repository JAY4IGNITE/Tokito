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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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
    val availableModels = remember { ModelCatalog.models }
    val context = LocalContext.current
    val app = context.applicationContext as? TokitoApp
    val colors = Tokito.colors
    val scope = rememberCoroutineScope()

    val downloadState by ModelDownloadManager.downloadState.collectAsState()
    var activeModelIds by remember {
        mutableStateOf(availableModels.filter { ModelCatalog.isModelActive(context, it.id) }.map { it.id }.toSet())
    }
    var installedIds by remember {
        mutableStateOf(availableModels.filter { ModelCatalog.isInstalled(context, it.id) }.map { it.id }.toSet())
    }
    var modelToDelete by remember { mutableStateOf<ModelItem?>(null) }
    var confirmPurgeAll by remember { mutableStateOf(false) }

    fun refreshInstalled() {
        installedIds = availableModels.filter { ModelCatalog.isInstalled(context, it.id) }.map { it.id }.toSet()
        activeModelIds = availableModels.filter { ModelCatalog.isModelActive(context, it.id) }.map { it.id }.toSet()
    }

    var initializing by remember { mutableStateOf<String?>(null) }
    var busyAction by remember { mutableStateOf<String?>(null) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(downloadState) {
        if (downloadState is DownloadState.Completed) {
            refreshInstalled()
            val completedId = (downloadState as DownloadState.Completed).modelId
            val name = ModelCatalog.getModelById(completedId)?.name ?: "Model"
            statusNotice = "$name downloaded. Tap Activate to load and use it."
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
        val busyLabel = initializing?.let { "Checking $it…" } ?: busyAction
        if (busyLabel != null) item(key = "busy-banner") {
            Column(Modifier.padding(horizontal = Space.gutter, vertical = Space.s)) {
                Text(
                    busyLabel,
                    color = colors.textHigh,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                Spacer(Modifier.height(Space.xs))
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        statusNotice?.let { notice ->
            item(key = "status-notice") {
                Text(
                    notice,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.accentText,
                    modifier = Modifier
                        .padding(horizontal = Space.gutter, vertical = Space.xs)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        }
        loadError?.let { error ->
            item(key = "load-error") {
                Text(
                    error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.danger,
                    modifier = Modifier
                        .padding(horizontal = Space.gutter, vertical = Space.xs)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        }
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
                            onClick = { if (initializing == null && busyAction == null) confirmPurgeAll = true },
                            enabled = initializing == null && busyAction == null,
                            fill = true
                        )
                    }
                }
            }
            Spacer(Modifier.height(Space.s))
        }

        // List of Available Models
        (downloadState as? DownloadState.Error)?.let { failure ->
            item(key = "failure") {
                Text(
                    failure.message,
                    color = colors.danger,
                    modifier = Modifier
                        .padding(16.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        }
        items(
            count = availableModels.size,
            key = { availableModels[it].id }
        ) { index ->
            val model = availableModels[index]
            val isInstalled = installedIds.contains(model.id)
            val isActive = activeModelIds.contains(model.id)
            val isCoRunning = ModelCatalog.isCoRunningEngine(model.id)
            val isLoadedInMemory = isActive && !model.isRuleBased && !isCoRunning && app?.extractionEngine?.isLlmLoaded() == true
            val isDownloadingThis = downloadState is DownloadState.Downloading &&
                (downloadState as DownloadState.Downloading).modelId == model.id
            val actionBlocked = initializing != null || busyAction != null

            ModelCard(
                model = model,
                isInstalled = isInstalled,
                isActive = isActive,
                isCoRunning = isCoRunning,
                isLoadedInMemory = isLoadedInMemory,
                actionEnabled = !actionBlocked,
                downloading = isDownloadingThis,
                downloadState = downloadState as? DownloadState.Downloading,
                onDownload = {
                    loadError = null
                    statusNotice = null
                    val (hasHeadroom, headroomMsg) = ModelDownloadManager.verifyMemoryHeadroom(context, model)
                    if (!hasHeadroom) {
                        statusNotice = "RAM warning: $headroomMsg"
                    }
                    scope.launch {
                        ModelDownloadManager.startDownload(context, model)
                    }
                },
                onCancelDownload = {
                    ModelDownloadManager.cancelDownload()
                },
                onActivate = {
                    if (!actionBlocked) {
                        loadError = null
                        statusNotice = null
                        if (isCoRunning) {
                            ModelCatalog.setCoRunningEnabled(context, model.id, true)
                            refreshInstalled()
                            statusNotice = "${model.name} activated (runs alongside your active LLM)."
                        } else {
                            val (hasHeadroom, headroomMsg) = ModelDownloadManager.verifyMemoryHeadroom(context, model)
                            if (!hasHeadroom) {
                                statusNotice = "RAM warning: $headroomMsg"
                            }
                            scope.launch {
                                val path = if (model.isRuleBased) null else ModelCatalog.getModelFile(context, model.id).absolutePath
                                initializing = model.name
                                val success = try {
                                    app?.extractionEngine?.switchModel(path, model.name) ?: model.isRuleBased
                                } finally { initializing = null }
                                if (success) {
                                    ModelCatalog.setActiveModelId(context, model.id)
                                    refreshInstalled()
                                    statusNotice = "${model.name} activated."
                                } else {
                                    loadError = "Could not load ${model.name}. Check available memory or download it again."
                                }
                            }
                        }
                    }
                },
                onDeactivate = {
                    if (!actionBlocked && isCoRunning) {
                        ModelCatalog.setCoRunningEnabled(context, model.id, false)
                        refreshInstalled()
                        statusNotice = "${model.name} deactivated."
                    }
                },
                onDelete = {
                    if (!actionBlocked) modelToDelete = model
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
                        modelToDelete = null
                        if (initializing != null || busyAction != null) return@LinkButton
                        scope.launch {
                            busyAction = "Removing ${model.name}…"
                            loadError = null
                            try {
                                if (!ModelCatalog.isCoRunningEngine(model.id) &&
                                    (activeModelIds.contains(model.id) || app?.extractionEngine?.activeModelLabel == model.name)
                                ) {
                                    app?.extractionEngine?.switchModel(null, "Rule-based Regex")
                                }
                                ModelDownloadManager.deleteModel(context, model.id)
                                refreshInstalled()
                                statusNotice = "${model.name} deleted and RAM cleared."
                            } finally {
                                busyAction = null
                            }
                        }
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
                        confirmPurgeAll = false
                        if (initializing != null || busyAction != null) return@LinkButton
                        scope.launch {
                            busyAction = "Removing all downloaded models…"
                            loadError = null
                            try {
                                app?.extractionEngine?.switchModel(null, "Rule-based Regex")
                                ModelDownloadManager.deleteAllModels(context)
                                refreshInstalled()
                                statusNotice = "All models deleted and RAM cleared."
                            } finally {
                                busyAction = null
                            }
                        }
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
    isCoRunning: Boolean,
    isLoadedInMemory: Boolean,
    actionEnabled: Boolean,
    downloading: Boolean,
    downloadState: DownloadState.Downloading?,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onActivate: () -> Unit,
    onDeactivate: () -> Unit,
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
                    SpecChip("On device")
                    SpecChip("Non-Autoregressive")
                    SpecChip("Conformal Gating")
                } else {
                    SpecChip("Local rules")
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
                                    isCoRunning -> "Active · Co-running"
                                    model.isRuleBased -> "Selected"
                                    isLoadedInMemory -> "Loaded in memory"
                                    else -> "Selected · loads on demand"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isCoRunning) {
                            SecondaryButton(
                                text = "Disable",
                                onClick = onDeactivate,
                                enabled = actionEnabled
                            )
                        }
                        if (!model.isRuleBased) {
                            DangerButton(
                                text = "Delete",
                                onClick = onDelete,
                                enabled = actionEnabled
                            )
                        }
                    } else if (isInstalled) {
                        if (!model.isRuleBased) {
                            DangerButton(
                                text = "Delete",
                                onClick = onDelete,
                                enabled = actionEnabled,
                                fill = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        SecondaryButton(
                            text = "Activate",
                            onClick = onActivate,
                            enabled = actionEnabled,
                            fill = true,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                        PrimaryButton(
                            text = "Download (${model.formattedSize})",
                            icon = AppleSymbols.CloudDownload,
                            onClick = onDownload,
                            enabled = actionEnabled && downloadState == null,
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
