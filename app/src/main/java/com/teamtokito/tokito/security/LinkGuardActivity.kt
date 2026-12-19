package com.teamtokito.tokito.security

import com.teamtokito.tokito.R

import androidx.compose.ui.res.stringResource

import android.content.Context
import android.content.Intent
import android.os.Bundle
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.Inset
import com.teamtokito.tokito.ui.components.InsetGroup
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.Motion
import com.teamtokito.tokito.ui.components.PrimaryButton
import com.teamtokito.tokito.ui.components.SecondaryButton
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.ui.theme.TokitoTheme
import com.teamtokito.tokito.ui.theme.rememberTokitoThemeController
import kotlinx.coroutines.delay

/**
 * LinkGuard: the screen every tapped link passes through when Tokito is the phone's link opener
 * (see [BrowserRouter]), and the target of Tokito's own "suspicious link" alerts.
 *
 *  1. Checking: the link is checked on the phone, offline.
 *  2. Safe: says so, says how it was checked, and hands the link to the user's browser a moment
 *     later (or at once with "Open now").
 *  3. Caution / Danger: explains every reason in plain words. "Go back" is the primary action;
 *     opening anyway stays possible, because the user is always in charge.
 */
class LinkGuardActivity : ComponentActivity() {

    companion object {
        const val EXTRA_URL = "com.teamtokito.tokito.EXTRA_SCAN_URL"
        const val EXTRA_BLOCK_UNSAFE = "com.teamtokito.tokito.EXTRA_BLOCK_UNSAFE"

        /** Launch LinkGuard for a URL from anywhere inside the app. */
        fun open(context: Context, url: String) {
            openScanResult(context, url, blockUnsafe = false)
        }

        /** Launch LinkGuard for ScanGuard results; when [blockUnsafe] is true, DANGER URLs cannot be opened. */
        fun openScanResult(context: Context, url: String, blockUnsafe: Boolean = true) {
            context.startActivity(
                Intent(context, LinkGuardActivity::class.java)
                    .putExtra(EXTRA_URL, url)
                    .putExtra(EXTRA_BLOCK_UNSAFE, blockUnsafe)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.teamtokito.tokito.ui.AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // After setContent has run (this is posted), so the overlay is added on top of the screen.
        window.decorView.post { com.teamtokito.tokito.ui.components.installMessageHost(this) }

        val url = intent.getStringExtra(EXTRA_URL)
            ?: intent.dataString
            ?: run { finish(); return }
        // Exported, so any app can call it: only web links are ever handed on, never intent:, file:, content: etc.
        if (!LinkScanner.isHttpUrl(url)) { finish(); return }
        val blockUnsafe = intent.getBooleanExtra(EXTRA_BLOCK_UNSAFE, false)

        setContent {
            val themeController = rememberTokitoThemeController(this)
            TokitoTheme(config = themeController.config) {
                LinkGuardScreen(
                    url = url,
                    blockUnsafe = blockUnsafe,
                    browserLabel = BrowserRouter.preferredBrowser(this)?.label,
                    onOpen = { forward(url) },
                    onGoBack = { finish() }
                )
            }
        }
    }

    // "Open now" can be tapped while the automatic hand-off is pending: open the link once.
    private var forwarded = false

    private fun forward(url: String) {
        if (forwarded || isFinishing) return
        forwarded = true
        if (BrowserRouter.open(this, url) == null) {
            com.teamtokito.tokito.ui.components.Messages.show(getString(R.string.lg_no_app))
        }
        finish()
    }
}

/** How long a safe verdict stays on screen before the browser opens: long enough to read. */
private const val SAFE_HOLD_MS = 1400L

@Composable
private fun LinkGuardScreen(
    url: String,
    blockUnsafe: Boolean,
    browserLabel: String?,
    onOpen: () -> Unit,
    onGoBack: () -> Unit
) {
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    var verdict by remember { mutableStateOf<LinkChecker.Verdict?>(null) }
    val context = LocalContext.current

    LaunchedEffect(url) {
        val v = LinkChecker.check(context, url)
        verdict = v
        when (v.level) {
            LinkScanner.RiskLevel.SAFE -> {
                haptics.confirm()
                delay(SAFE_HOLD_MS)
                onOpen()
            }
            LinkScanner.RiskLevel.CAUTION -> haptics.threshold()
            LinkScanner.RiskLevel.DANGER -> haptics.reject()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .safeDrawingPadding()
    ) {
        AnimatedContent(
            targetState = verdict,
            transitionSpec = { fadeIn(Motion.fade(200)) togetherWith fadeOut(Motion.fade(120)) },
            label = "linkVerdict"
        ) { v ->
            if (v == null) Checking(url) else Result(v, blockUnsafe, browserLabel, onOpen, onGoBack)
        }
    }
}

@Composable
private fun Checking(url: String) {
    val colors = Tokito.colors
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = Space.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(32.dp),
            strokeWidth = 3.dp,
            color = colors.accent
        )
        Spacer(Modifier.height(Space.m))
        Text(
            stringResource(R.string.lg_checking),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textMid
        )
        Spacer(Modifier.height(Space.l))
        Text(
            hostOf(url),
            style = MaterialTheme.typography.titleLarge,
            color = colors.textHigh,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun Result(
    v: LinkChecker.Verdict,
    blockUnsafe: Boolean,
    browserLabel: String?,
    onOpen: () -> Unit,
    onGoBack: () -> Unit
) {
    val colors = Tokito.colors
    val blocked = blockUnsafe && v.level == LinkScanner.RiskLevel.DANGER
    val (icon: ImageVector, tint: Color, headline: String) = when (v.level) {
        LinkScanner.RiskLevel.SAFE -> Triple(AppleSymbols.ShieldCheck, colors.success, stringResource(R.string.lg_safe))
        LinkScanner.RiskLevel.CAUTION -> Triple(AppleSymbols.ShieldAlert, colors.warning, stringResource(R.string.lg_caution))
        LinkScanner.RiskLevel.DANGER -> Triple(
            AppleSymbols.ShieldAlert,
            colors.danger,
            if (blocked) stringResource(R.string.lg_blocked) else stringResource(R.string.lg_unsafe)
        )
    }
    val safe = v.level == LinkScanner.RiskLevel.SAFE

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = Space.xxxl, bottom = Space.xl)
        ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.xxl),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(88.dp).clip(CircleShape).background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(48.dp))
            }
            Spacer(Modifier.height(Space.l))
            Text(
                headline,
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textHigh,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
            )
            Spacer(Modifier.height(Space.xs))
            Text(
                v.host.ifBlank { v.url },
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textMid,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        // What was checked, and what each check found.
        InsetGroup(
            header = if (safe) stringResource(R.string.lg_how_checked) else stringResource(R.string.lg_why_stopped),
            footer = stringResource(R.string.lg_footer_local)
        ) {
            if (safe) {
                row("local", Inset.iconInset) {
                    InsetRow(
                        title = stringResource(R.string.lg_no_warning),
                        subtitle = stringResource(R.string.lg_no_warning_sub),
                        icon = AppleSymbols.CheckCircle,
                        iconTint = colors.success
                    )
                }
            } else {
                v.reasons.forEachIndexed { i, reason ->
                    // "Claim: what it means" reads as a bold line and an explanation under it.
                    val claim = reason.substringBefore(": ", reason).trimEnd('.')
                    val detail = reason.substringAfter(": ", "").takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() }
                    row("reason-$i", Inset.iconInset) {
                        InsetRow(
                            title = claim,
                            subtitle = detail,
                            titleLines = Int.MAX_VALUE,
                            subtitleLines = Int.MAX_VALUE,
                            icon = if (i == 0 && v.level == LinkScanner.RiskLevel.DANGER) AppleSymbols.ShieldAlert else AppleSymbols.Warning,
                            iconTint = if (v.level == LinkScanner.RiskLevel.DANGER) colors.danger else colors.warning
                        )
                    }
                }
            }
        }

        InsetGroup(header = stringResource(R.string.lg_full_link)) {
            row("url") {
                Text(
                    v.url,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMid,
                    modifier = Modifier.padding(horizontal = Inset.textInset, vertical = Space.m)
                )
            }
        }

        Spacer(Modifier.height(Space.xxl))
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.gutter),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (safe) {
                PrimaryButton(text = if (browserLabel != null) stringResource(R.string.lg_open_now_in, browserLabel) else stringResource(R.string.lg_open_now), onClick = onOpen)
                Spacer(Modifier.height(Space.xs))
                Text(
                    stringResource(R.string.lg_opening_auto),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMid
                )
                LinkButton(text = stringResource(R.string.lg_cancel), onClick = onGoBack)
            } else {
                PrimaryButton(text = if (blocked) stringResource(R.string.lg_close_safely) else stringResource(R.string.lg_go_back), onClick = onGoBack)
                ThreatActions(v)
                if (!blocked) {
                    Spacer(Modifier.height(Space.s))
                    if (v.level == LinkScanner.RiskLevel.DANGER) {
                        LinkButton(text = stringResource(R.string.lg_open_anyway_risk), color = colors.danger, onClick = onOpen)
                    } else {
                        SecondaryButton(text = stringResource(R.string.lg_open_anyway), onClick = onOpen)
                    }
                } else {
                    Spacer(Modifier.height(Space.xs))
                    Text(
                        stringResource(R.string.lg_scanguard_blocked),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.danger,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
    }
}

private fun hostOf(url: String): String =
    runCatching { android.net.Uri.parse(url).host }.getOrNull()?.let(LinkScanner::normalizeHost) ?: url

/** Block this site on the phone and the paired laptop, and read the warning aloud in the app's language. */
@Composable
private fun ThreatActions(v: LinkChecker.Verdict) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val haptics = rememberHaptics()
    var blockedNow by remember { mutableStateOf(com.teamtokito.tokito.sync.ThreatSync.isBlocked(context, v.host)) }
    var speaking by remember { mutableStateOf(false) }
    val speaker = remember { com.teamtokito.tokito.voice.AlertSpeaker(context) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { speaker.release() } }
    Spacer(Modifier.height(Space.xs))
    if (!blockedNow && com.teamtokito.tokito.security.Rbac.can(context, com.teamtokito.tokito.security.Permission.ManageBlocklist)) {
        SecondaryButton(text = stringResource(R.string.lg_block_site), onClick = {
            haptics.confirm()
            scope.launch { com.teamtokito.tokito.sync.ThreatSync.block(context, v.host); blockedNow = true }
        })
    } else if (blockedNow) {
        Text(stringResource(R.string.lg_site_blocked), style = MaterialTheme.typography.bodyMedium, color = Tokito.colors.success)
    }
    LinkButton(text = stringResource(if (speaking) R.string.lg_stop else R.string.lg_listen), onClick = {
        if (speaking) { speaker.stop(); speaking = false } else {
            speaking = true
            scope.launch { speaker.speak(context.getString(R.string.lg_spoken, v.reasons.firstOrNull() ?: context.getString(R.string.lg_unsafe))); speaking = false }
        }
    })
}
