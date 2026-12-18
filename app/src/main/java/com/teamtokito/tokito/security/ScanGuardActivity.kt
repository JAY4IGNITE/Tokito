package com.teamtokito.tokito.security

import com.teamtokito.tokito.R

import androidx.compose.ui.res.stringResource

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Size
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.Messages
import com.teamtokito.tokito.ui.components.BarIconButton
import com.teamtokito.tokito.ui.components.Inset
import com.teamtokito.tokito.ui.components.InsetGroup
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.PrimaryButton
import com.teamtokito.tokito.ui.components.SecondaryButton
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.SquishSwitch
import com.teamtokito.tokito.ui.components.TokitoTextField
import com.teamtokito.tokito.ui.components.TranslucentCard
import com.teamtokito.tokito.ui.components.copyToClipboard
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.ui.theme.TokitoTheme
import com.teamtokito.tokito.ui.theme.rememberTokitoThemeController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * ScanGuard Scanner: scans QR codes from camera or gallery (plus web link inspection),
 * flags and blocks malicious URLs/QRs without opening them, and verifies UPI QRs to launch
 * installed or user-default payment apps directly.
 */
class ScanGuardActivity : ComponentActivity() {

    companion object {
        fun open(context: Context) {
            context.startActivity(
                Intent(context, ScanGuardActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // After setContent has run (this is posted), so the overlay is added on top of the screen.
        window.decorView.post { com.teamtokito.tokito.ui.components.installMessageHost(this) }
        setContent {
            val themeController = rememberTokitoThemeController(this)
            TokitoTheme(config = themeController.config) {
                ScanGuardScreen(onClose = { finish() })
            }
        }
    }
}

private sealed interface ScanOutcome {
    data object Scanning : ScanOutcome
    data class CheckingLink(val url: String) : ScanOutcome
    data class WebResult(val verdict: LinkChecker.Verdict) : ScanOutcome
    data class VerifiedUpi(val payment: UpiPayment) : ScanOutcome
    data class BlockedUpi(val reason: String, val raw: String) : ScanOutcome
    data class PlainText(val text: String) : ScanOutcome
}

@Composable
private fun ScanGuardScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var torchEnabled by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<ScanOutcome>(ScanOutcome.Scanning) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var showManualDialog by remember { mutableStateOf(false) }
    var manualInput by remember { mutableStateOf("") }
    var rememberDefaultUpi by remember { mutableStateOf(UpiRouter.preferredUpiPackage(context) != null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            statusBanner = context.getString(R.string.sg_cam_needed_banner)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun handlePayload(raw: String) {
        if (outcome !is ScanOutcome.Scanning) return
        statusBanner = null
        when (val classified = QrCodeDecoder.classifyPayload(raw)) {
            is ScanClassification.ValidUpi -> {
                // Always show who is being paid first: a swapped QR sticker looks exactly like a valid one.
                haptics.confirm()
                outcome = ScanOutcome.VerifiedUpi(classified.payment)
            }
            is ScanClassification.InvalidUpi -> {
                haptics.reject()
                outcome = ScanOutcome.BlockedUpi(classified.reason, raw)
            }
            is ScanClassification.WebOrDeepLink -> {
                outcome = ScanOutcome.CheckingLink(classified.url)
                scope.launch {
                    val verdict = LinkChecker.check(context, classified.url)
                    when (verdict.level) {
                        LinkScanner.RiskLevel.SAFE -> haptics.confirm()
                        LinkScanner.RiskLevel.CAUTION -> haptics.threshold()
                        LinkScanner.RiskLevel.DANGER -> haptics.reject()
                    }
                    outcome = ScanOutcome.WebResult(verdict)
                }
            }
            is ScanClassification.PlainText -> {
                haptics.tick()
                outcome = ScanOutcome.PlainText(classified.text)
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val decoded = withContext(Dispatchers.IO) { decodeUriQr(context, uri) }
            if (decoded != null) {
                outcome = ScanOutcome.Scanning
                handlePayload(decoded)
            } else {
                haptics.reject()
                statusBanner = context.getString(R.string.sg_no_qr)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .safeDrawingPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Space.gutter, vertical = Space.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BarIconButton(
                    icon = AppleSymbols.ChevronLeft,
                    contentDescription = stringResource(R.string.sg_close_cd),
                    tint = colors.textHigh,
                    onClick = onClose
                )
                Column {
                    Text("ScanGuard", style = MaterialTheme.typography.titleLarge, color = colors.textHigh)
                    Text(stringResource(R.string.sg_title_sub), style = MaterialTheme.typography.bodySmall, color = colors.textMid)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (hasCameraPermission && outcome is ScanOutcome.Scanning) {
                    BarIconButton(
                        icon = AppleSymbols.Bolt,
                        contentDescription = if (torchEnabled) stringResource(R.string.sg_torch_off) else stringResource(R.string.sg_torch_on),
                        tint = if (torchEnabled) colors.accent else colors.textHigh,
                        onClick = { torchEnabled = !torchEnabled }
                    )
                }
                BarIconButton(
                    icon = AppleSymbols.Photo,
                    contentDescription = stringResource(R.string.sg_gallery_cd),
                    tint = colors.textHigh,
                    onClick = {
                        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                )
                BarIconButton(
                    icon = AppleSymbols.Globe,
                    contentDescription = stringResource(R.string.sg_manual_cd),
                    tint = colors.textHigh,
                    onClick = {
                        manualInput = ""
                        showManualDialog = true
                    }
                )
            }
        }

        statusBanner?.let { banner ->
            Text(
                text = banner,
                style = MaterialTheme.typography.bodySmall,
                color = colors.danger,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Space.gutter, vertical = Space.xs)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (val current = outcome) {
                ScanOutcome.Scanning -> {
                    if (hasCameraPermission) {
                        QrCameraViewport(
                            torchEnabled = torchEnabled,
                            onQrDetected = { raw -> handlePayload(raw) }
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(Space.xxl),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(AppleSymbols.QrCode, contentDescription = null, tint = colors.accent, modifier = Modifier.size(56.dp))
                            Spacer(Modifier.height(Space.m))
                            Text(stringResource(R.string.sg_cam_needed), style = MaterialTheme.typography.titleMedium, color = colors.textHigh, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(Space.s))
                            PrimaryButton(
                                text = stringResource(R.string.sg_allow_cam),
                                onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) }
                            )
                            Spacer(Modifier.height(Space.s))
                            SecondaryButton(
                                text = stringResource(R.string.sg_paste_or_gallery),
                                onClick = { showManualDialog = true }
                            )
                        }
                    }
                }
                is ScanOutcome.CheckingLink -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(Space.xxl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(color = colors.accent)
                        Spacer(Modifier.height(Space.m))
                        Text(stringResource(R.string.sg_inspecting), style = MaterialTheme.typography.titleMedium, color = colors.textHigh)
                        Spacer(Modifier.height(Space.xs))
                        Text(current.url, style = MaterialTheme.typography.bodySmall, color = colors.textMid, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                is ScanOutcome.WebResult -> {
                    ScanWebVerdictCard(
                        verdict = current.verdict,
                        onOpenSafe = {
                            AppLock.beginExternalTask()
                            if (BrowserRouter.open(context, current.verdict.url) == null) {
                                com.teamtokito.tokito.ui.components.Messages.show(context.getString(R.string.sg_no_browser))
                            } else {
                                onClose()
                            }
                        },
                        onScanAgain = { outcome = ScanOutcome.Scanning },
                        onClose = onClose
                    )
                }
                is ScanOutcome.VerifiedUpi -> {
                    ScanUpiSheetCard(
                        payment = current.payment,
                        rememberDefault = rememberDefaultUpi,
                        onRememberDefaultChange = { rememberDefaultUpi = it },
                        onSelectApp = { app ->
                            if (rememberDefaultUpi) {
                                UpiRouter.setPreferredUpiPackage(context, app.packageName)
                            }
                            AppLock.beginExternalTask()
                            val ok = UpiRouter.launch(context, current.payment.rawUri, app.packageName)
                            if (ok) {
                                haptics.confirm()
                                onClose()
                            } else {
                                haptics.reject()
                                statusBanner = context.getString(R.string.sg_could_not_open, app.label)
                            }
                        },
                        onSystemChooser = {
                            AppLock.beginExternalTask()
                            if (UpiRouter.launch(context, current.payment.rawUri, null)) {
                                onClose()
                            } else {
                                statusBanner = context.getString(R.string.sg_no_upi)
                            }
                        },
                        onScanAgain = { outcome = ScanOutcome.Scanning }
                    )
                }
                is ScanOutcome.BlockedUpi -> {
                    BlockedWarningCard(
                        headline = stringResource(R.string.sg_blocked_upi),
                        subtitle = current.reason,
                        rawPayload = current.raw,
                        onScanAgain = { outcome = ScanOutcome.Scanning },
                        onClose = onClose
                    )
                }
                is ScanOutcome.PlainText -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(Space.gutter),
                        verticalArrangement = Arrangement.spacedBy(Space.m)
                    ) {
                        TranslucentCard {
                            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                                Text(stringResource(R.string.sg_scanned_text), style = MaterialTheme.typography.titleMedium, color = colors.textHigh)
                                Text(current.text, style = MaterialTheme.typography.bodyMedium, color = colors.textMid)
                            }
                        }
                        PrimaryButton(
                            text = stringResource(R.string.sg_copy_text),
                            onClick = {
                                copyToClipboard(context, current.text)
                                haptics.confirm()
                                statusBanner = null
                                if (android.os.Build.VERSION.SDK_INT < 33) Messages.show(context.getString(R.string.sg_copied))
                            }
                        )
                        SecondaryButton(text = stringResource(R.string.sg_scan_another), onClick = { outcome = ScanOutcome.Scanning })
                    }
                }
            }
        }
    }

    if (showManualDialog) {
        AlertDialog(
            onDismissRequest = { showManualDialog = false },
            containerColor = colors.surface,
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(stringResource(R.string.sg_inspect_title), style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
            text = {
                TokitoTextField(
                    value = manualInput,
                    onValueChange = { manualInput = it },
                    placeholder = "https://... or upi://pay?...",
                    label = stringResource(R.string.sg_link_label)
                )
            },
            confirmButton = {
                LinkButton(
                    text = stringResource(R.string.sg_scan),
                    enabled = manualInput.isNotBlank(),
                    onClick = {
                        val payload = manualInput.trim()
                        showManualDialog = false
                        outcome = ScanOutcome.Scanning
                        handlePayload(payload)
                    }
                )
            },
            dismissButton = {
                LinkButton(text = stringResource(R.string.lg_cancel), onClick = { showManualDialog = false })
            }
        )
    }
}

@Composable
private fun QrCameraViewport(
    torchEnabled: Boolean,
    onQrDetected: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = Tokito.colors
    var camera by remember { mutableStateOf<Camera?>(null) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val detectedGuard = remember { AtomicBoolean(false) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
            analysisExecutor.shutdown()
        }
    }

    LaunchedEffect(camera, torchEnabled) {
        runCatching { camera?.cameraControl?.enableTorch(torchEnabled) }
    }

    LaunchedEffect(previewView, lifecycleOwner) {
        val pv = previewView ?: return@LaunchedEffect
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val provider = runCatching { providerFuture.get() }.getOrNull() ?: return@addListener
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = pv.surfaceProvider
            }
            @Suppress("DEPRECATION")
            val analysis = ImageAnalysis.Builder()
                .setTargetResolution(Size(960, 720))
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(analysisExecutor) { image ->
                if (detectedGuard.get()) {
                    image.close()
                    return@setAnalyzer
                }
                val decoded = decodeImageProxyQr(image)
                image.close()
                if (!decoded.isNullOrBlank() && detectedGuard.compareAndSet(false, true)) {
                    ContextCompat.getMainExecutor(context).execute {
                        onQrDetected(decoded)
                    }
                }
            }
            runCatching {
                provider.unbindAll()
                val boundCamera = provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
                camera = boundCamera
                boundCamera.cameraControl.enableTorch(torchEnabled)
                // Lock continuous center autofocus so QR modules stay crisp immediately.
                val factory = SurfaceOrientedMeteringPointFactory(1f, 1f)
                val centerPoint = factory.createPoint(0.5f, 0.5f)
                val focusAction = FocusMeteringAction.Builder(
                    centerPoint,
                    FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                )
                    .setAutoCancelDuration(3, TimeUnit.SECONDS)
                    .build()
                boundCamera.cameraControl.startFocusAndMetering(focusAction)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PreviewView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                }.also { previewView = it }
            }
        )

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(240.dp)
                .border(2.dp, colors.accent, RoundedCornerShape(24.dp))
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = Space.xxl, start = Space.l, end = Space.l)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xCC0B1217))
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(
                text = stringResource(R.string.sg_hint),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ScanWebVerdictCard(
    verdict: LinkChecker.Verdict,
    onOpenSafe: () -> Unit,
    onScanAgain: () -> Unit,
    onClose: () -> Unit
) {
    val colors = Tokito.colors
    val blocked = verdict.level == LinkScanner.RiskLevel.DANGER
    val caution = verdict.level == LinkScanner.RiskLevel.CAUTION
    val tint = when (verdict.level) {
        LinkScanner.RiskLevel.SAFE -> colors.success
        LinkScanner.RiskLevel.CAUTION -> colors.warning
        LinkScanner.RiskLevel.DANGER -> colors.danger
    }
    val headline = when (verdict.level) {
        LinkScanner.RiskLevel.SAFE -> stringResource(R.string.sg_no_warning)
        LinkScanner.RiskLevel.CAUTION -> stringResource(R.string.sg_caution_head)
        LinkScanner.RiskLevel.DANGER -> stringResource(R.string.sg_blocked_head)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = Space.xl)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.xxl, vertical = Space.l),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(80.dp).clip(CircleShape).background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (blocked || caution) AppleSymbols.ShieldAlert else AppleSymbols.ShieldCheck,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(42.dp)
                )
            }
            Spacer(Modifier.height(Space.m))
            Text(
                text = headline,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textHigh,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
            )
            Spacer(Modifier.height(Space.xs))
            Text(
                text = if (blocked) stringResource(R.string.sg_do_not_open) else verdict.host.ifBlank { verdict.url },
                style = MaterialTheme.typography.bodyMedium,
                color = if (blocked) colors.danger else colors.textMid,
                textAlign = TextAlign.Center
            )
        }

        InsetGroup(header = if (blocked || caution) stringResource(R.string.sg_why_flagged) else stringResource(R.string.sg_safety_check)) {
            verdict.reasons.forEachIndexed { idx, r ->
                row("reason-$idx", Inset.iconInset) {
                    InsetRow(
                        title = r.substringBefore(": ", r),
                        subtitle = r.substringAfter(": ", "").takeIf { it.isNotBlank() },
                        titleLines = Int.MAX_VALUE,
                        subtitleLines = Int.MAX_VALUE,
                        icon = if (blocked) AppleSymbols.ShieldAlert else AppleSymbols.InfoCircle,
                        iconTint = tint
                    )
                }
            }
            row("url") {
                Text(
                    verdict.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMid,
                    modifier = Modifier.padding(horizontal = Inset.textInset, vertical = Space.m)
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.gutter, vertical = Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.s)
        ) {
            when {
                blocked -> {
                    PrimaryButton(text = stringResource(R.string.sg_dont_open_close), onClick = onClose)
                    SecondaryButton(text = stringResource(R.string.sg_scan_another_qr), onClick = onScanAgain)
                }
                caution -> {
                    PrimaryButton(text = stringResource(R.string.sg_stay_safe), onClick = onScanAgain)
                    LinkButton(text = stringResource(R.string.sg_open_browser_anyway), color = colors.warning, onClick = onOpenSafe)
                }
                else -> {
                    PrimaryButton(text = stringResource(R.string.sg_open_link), onClick = onOpenSafe)
                    SecondaryButton(text = stringResource(R.string.sg_scan_another_qr), onClick = onScanAgain)
                }
            }
        }
    }
}

@Composable
private fun ScanUpiSheetCard(
    payment: UpiPayment,
    rememberDefault: Boolean,
    onRememberDefaultChange: (Boolean) -> Unit,
    onSelectApp: (UpiApp) -> Unit,
    onSystemChooser: () -> Unit,
    onScanAgain: () -> Unit
) {
    val context = LocalContext.current
    val colors = Tokito.colors
    // The app the user chose last time comes first, but the payee above is always shown before anything opens.
    val upiApps = remember {
        val preferred = UpiRouter.preferredUpiPackage(context)
        UpiRouter.installedUpiApps(context).sortedBy { it.packageName != preferred }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = Space.xl)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.xxl, vertical = Space.l),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(76.dp).clip(CircleShape).background(colors.success.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(AppleSymbols.ShieldCheck, contentDescription = null, tint = colors.success, modifier = Modifier.size(40.dp))
            }
            Spacer(Modifier.height(Space.m))
            Text(stringResource(R.string.sg_check_payee), style = MaterialTheme.typography.headlineSmall, color = colors.textHigh)
            Spacer(Modifier.height(4.dp))
            Text(payment.payeeName, style = MaterialTheme.typography.titleMedium, color = colors.accentText, fontWeight = FontWeight.SemiBold)
            Text(payment.vpa, style = MaterialTheme.typography.bodyMedium, color = colors.textMid)
            if (payment.amount != null) {
                Spacer(Modifier.height(Space.xs))
                Text("₹${payment.amount} ${payment.currency}", style = MaterialTheme.typography.headlineMedium, color = colors.textHigh)
            }
        }

        InsetGroup(header = stringResource(R.string.sg_open_pay_app)) {
            row("default-toggle", Inset.iconInset) {
                InsetRow(
                    title = stringResource(R.string.sg_always_use),
                    subtitle = stringResource(R.string.sg_always_use_sub),
                    icon = AppleSymbols.Bolt,
                    iconTint = colors.accent,
                    trailing = {
                        SquishSwitch(checked = rememberDefault, onCheckedChange = onRememberDefaultChange)
                    }
                )
            }
            if (upiApps.isEmpty()) {
                row("chooser") {
                    InsetRow(
                        title = stringResource(R.string.sg_open_upi),
                        subtitle = stringResource(R.string.sg_open_upi_sub),
                        icon = AppleSymbols.OpenExternal,
                        iconTint = colors.accent,
                        chevron = true,
                        onClick = onSystemChooser
                    )
                }
            } else {
                upiApps.forEach { app ->
                    row("upi-${app.packageName}", Inset.iconInset) {
                        val iconBmp = remember(app.packageName) {
                            app.icon?.let { runCatching { it.toBitmap(96, 96).asImageBitmap() }.getOrNull() }
                        }
                        InsetRow(
                            title = app.label,
                            subtitle = stringResource(R.string.sg_pay_via, app.label),
                            leading = if (iconBmp != null) {
                                {
                                    Image(
                                        bitmap = iconBmp,
                                        contentDescription = null,
                                        modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp))
                                    )
                                }
                            } else null,
                            icon = if (iconBmp == null) AppleSymbols.OpenExternal else null,
                            iconTint = colors.accent,
                            chevron = true,
                            onClick = { onSelectApp(app) }
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = Space.gutter, vertical = Space.m)) {
            SecondaryButton(text = stringResource(R.string.sg_scan_another_qr), onClick = onScanAgain)
        }
    }
}

@Composable
private fun BlockedWarningCard(
    headline: String,
    subtitle: String,
    rawPayload: String,
    onScanAgain: () -> Unit,
    onClose: () -> Unit
) {
    val colors = Tokito.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(Space.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(84.dp).clip(CircleShape).background(colors.danger.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(AppleSymbols.ShieldAlert, contentDescription = null, tint = colors.danger, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(Space.m))
        Text(
            headline,
            style = MaterialTheme.typography.headlineSmall,
            color = colors.textHigh,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
        )
        Spacer(Modifier.height(Space.s))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.danger, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Space.m))
        Text(rawPayload.take(220), style = MaterialTheme.typography.bodySmall, color = colors.textMid, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Space.xl))
        PrimaryButton(text = stringResource(R.string.lg_close_safely), onClick = onClose)
        Spacer(Modifier.height(Space.s))
        SecondaryButton(text = stringResource(R.string.sg_scan_another), onClick = onScanAgain)
    }
}

private val yBufferHolder = ThreadLocal<ByteArray>()
private val rowBufferHolder = ThreadLocal<ByteArray>()

private fun decodeImageProxyQr(image: ImageProxy): String? {
    val plane = image.planes.firstOrNull() ?: return null
    val width = image.width
    val height = image.height
    val rowStride = plane.rowStride
    val pixelStride = plane.pixelStride
    val buffer = plane.buffer
    buffer.rewind()

    val needed = width * height
    var yBytes = yBufferHolder.get()
    if (yBytes == null || yBytes.size < needed) {
        yBytes = ByteArray(needed)
        yBufferHolder.set(yBytes)
    }

    if (pixelStride == 1 && rowStride == width) {
        buffer.get(yBytes, 0, needed)
    } else {
        var row = rowBufferHolder.get()
        if (row == null || row.size < rowStride) {
            row = ByteArray(rowStride)
            rowBufferHolder.set(row)
        }
        for (r in 0 until height) {
            val remaining = buffer.remaining()
            if (remaining <= 0) break
            val toRead = minOf(rowStride, remaining)
            buffer.get(row, 0, toRead)
            if (pixelStride == 1) {
                System.arraycopy(row, 0, yBytes, r * width, minOf(width, toRead))
            } else {
                val dstOffset = r * width
                for (c in 0 until width) {
                    yBytes[dstOffset + c] = row[c * pixelStride]
                }
            }
        }
    }
    return QrCodeDecoder.decodeYuv(yBytes, width, height)
}

private fun decodeUriQr(context: Context, uri: Uri): String? {
    val bmp: Bitmap = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val maxSide = maxOf(info.size.width, info.size.height)
                if (maxSide > 1600) decoder.setTargetSampleSize((maxSide + 1599) / 1600)
                decoder.isMutableRequired = true
            }
        } else {
            @Suppress("DEPRECATION")
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        }
    }.getOrNull() ?: return null
    return try {
        QrCodeDecoder.decodeBitmap(bmp)
    } finally {
        runCatching { bmp.recycle() }
    }
}
