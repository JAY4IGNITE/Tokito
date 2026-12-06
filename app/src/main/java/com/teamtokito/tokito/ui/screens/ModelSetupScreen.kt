package com.teamtokito.tokito.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Mic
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.models.DownloadState
import com.teamtokito.tokito.models.ModelCatalog
import com.teamtokito.tokito.models.ModelDownloadManager
import com.teamtokito.tokito.ui.components.Inset
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.PrimaryButton
import com.teamtokito.tokito.ui.components.SecondaryButton
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.insetSection
import com.teamtokito.tokito.ui.theme.Tokito

/**
 * Post-installation on-device AI setup screen.
 * Guides the user to 1-tap download the ultra-compact Air-Gapped Sentry Bundle:
 *  - Whistle STT (16.9 MB): Private speech-to-text & scam call screening.
 *  - Mirage VLM (~22 MB): On-device ID document segmentation & fake warrant detection.
 *
 * Runs 100% locally in device memory with zero cloud telemetry.
 */
@Composable
fun ModelSetupScreen(
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val colors = Tokito.colors

    val downloadState by ModelDownloadManager.downloadState.collectAsState()

    var whistleInstalled by remember {
        mutableStateOf(ModelCatalog.isInstalled(context, ModelCatalog.ID_WHISTLE_STT))
    }
    var mirageInstalled by remember {
        mutableStateOf(ModelCatalog.isInstalled(context, ModelCatalog.ID_MIRAGE_VLM))
    }

    fun refreshInstalled() {
        whistleInstalled = ModelCatalog.isInstalled(context, ModelCatalog.ID_WHISTLE_STT)
        mirageInstalled = ModelCatalog.isInstalled(context, ModelCatalog.ID_MIRAGE_VLM)
    }

    LaunchedEffect(downloadState) {
        refreshInstalled()
        if (downloadState is DownloadState.Completed) {
            refreshInstalled()
        }
    }

    val isDownloading = downloadState is DownloadState.Downloading
    val isBundleInstalled = whistleInstalled && mirageInstalled

    LargeTitleScaffold(
        title = "Air-Gapped Sentry",
        subtitle = {
            LargeTitleSubtitle("Arm Tokito with on-device intelligence. Both models run entirely in your phone's memory — zero cloud, zero eavesdropping.")
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.glassFallback.copy(alpha = 0.94f))
            ) {
                HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = Space.gutter)
                        .padding(top = Space.m, bottom = Space.s),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (isBundleInstalled) {
                        PrimaryButton(
                            text = "Continue to Dashboard",
                            onClick = onFinished
                        )
                    } else if (isDownloading) {
                        SecondaryButton(
                            text = "Cancel Download",
                            fill = true,
                            onClick = { ModelDownloadManager.cancelDownload() }
                        )
                    } else {
                        PrimaryButton(
                            text = "Download & Arm Sentry (~39 MB)",
                            onClick = {
                                ModelDownloadManager.downloadBundle(
                                    context = context,
                                    onAllCompleted = {
                                        refreshInstalled()
                                        onFinished()
                                    }
                                )
                            }
                        )
                        Spacer(modifier = Modifier.height(Space.xs))
                        LinkButton(
                            text = "Skip for Now (Use Rule-Based)",
                            onClick = onFinished
                        )
                    }
                }
            }
        }
    ) {
        insetSection(
            key = "models_list",
            header = "Zero-Cloud Sentry Bundle (~39 MB)",
            footer = "Unlike cloud AI that uploads your voice and IDs to external servers, Cactus Whistle and Mirage run 100% locally with zero internet dependency."
        ) {
            row("whistle", Inset.iconInset) {
                ModelSetupRow(
                    title = "Whistle Voice Screener (16.9 MB)",
                    description = "Transcribes voice locally & flags extortion/vishing keywords in real-time",
                    icon = Icons.Rounded.Mic,
                    isInstalled = whistleInstalled,
                    isDownloading = isDownloading && (downloadState as? DownloadState.Downloading)?.modelId == ModelCatalog.ID_WHISTLE_STT
                )
            }
            row("mirage", Inset.iconInset) {
                ModelSetupRow(
                    title = "Mirage Document Scanner (~22 MB)",
                    description = "Single-pass ID card parsing, Aadhaar/PAN segmentation & fake warrant detection",
                    icon = Icons.Rounded.DocumentScanner,
                    isInstalled = mirageInstalled,
                    isDownloading = isDownloading && (downloadState as? DownloadState.Downloading)?.modelId == ModelCatalog.ID_MIRAGE_VLM
                )
            }
        }

        // Live download progress card
        if (downloadState is DownloadState.Downloading) {
            val d = downloadState as DownloadState.Downloading
            item(key = "download_progress") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Space.gutter, vertical = Space.s)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface)
                        .padding(Space.m)
                ) {
                    val activeName = if (d.modelId == ModelCatalog.ID_WHISTLE_STT) "Whistle STT" else "Mirage VLM"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Downloading $activeName...",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textHigh
                        )
                        Text(
                            text = "${(d.progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accent
                        )
                    }

                    Spacer(modifier = Modifier.height(Space.s))

                    LinearProgressIndicator(
                        progress = { d.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = colors.accent,
                        trackColor = colors.separator
                    )

                    Spacer(modifier = Modifier.height(Space.xs))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val mbDownloaded = d.bytesRead / 1_000_000.0
                        val mbTotal = d.totalBytes / 1_000_000.0
                        Text(
                            text = "%.1f / %.1f MB".format(mbDownloaded, mbTotal),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textLow
                        )
                        val speedMb = d.speedBytesPerSec / 1_000_000.0
                        if (speedMb > 0) {
                            Text(
                                text = "%.1f MB/s".format(speedMb),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.accent
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelSetupRow(
    title: String,
    description: String,
    icon: ImageVector,
    isInstalled: Boolean,
    isDownloading: Boolean
) {
    val colors = Tokito.colors
    InsetRow(
        title = title,
        subtitle = description,
        icon = icon,
        trailing = {
            Box(
                modifier = Modifier.defaultMinSize(minWidth = 48.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                if (isInstalled) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Installed",
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                } else if (isDownloading) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDownload,
                        contentDescription = "Downloading",
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(
                        text = "Ready",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accent
                    )
                }
            }
        }
    )
}
