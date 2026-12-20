package com.teamtokito.tokito.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.teamtokito.tokito.R
import com.teamtokito.tokito.ml.PhishModel
import com.teamtokito.tokito.security.Permission
import com.teamtokito.tokito.security.Rbac
import com.teamtokito.tokito.security.ThreatReview
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.insetSection
import com.teamtokito.tokito.ui.theme.Tokito
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** The scam models' measured results and speed on this phone, and the false-positive review with trusted senders. */
@Composable
fun ProtectionScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = Tokito.colors
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var speed by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var running by remember { mutableStateOf(false) }
    val model = remember { PhishModel.get(context) }
    val flags = remember(tick) { ThreatReview.flags(context) }
    val trusted = remember(tick) { ThreatReview.trusted(context) }
    val canTrust = Rbac.can(context, Permission.ManageBlocklist)
    fun pct(x: Double) = "%.1f%%".format(x * 100)
    fun assetKb(path: String, fallback: Double): Double =
        runCatching { context.assets.openFd(path).use { it.declaredLength / 1024.0 } }.getOrDefault(fallback)

    LargeTitleScaffold(
        title = context.getString(R.string.pr_title),
        subtitle = { LargeTitleSubtitle(context.getString(R.string.pr_sub)) },
        onBack = onBack
    ) {
        if (model != null) {
            val trainedDate = model.metrics.optString("trained")
            for ((key, label) in listOf("url" to R.string.pr_url, "message" to R.string.pr_msg)) {
                val m = model.metrics.getJSONObject(key)
                val bySource = m.optJSONObject("accuracy_by_source")
                val sizeKb = assetKb(
                    if (key == "url") "models/phish/url.tflite" else "models/phish/msg.tflite",
                    m.getDouble("model_kb")
                )
                val footer = if (key == "url") {
                    buildString {
                        append(context.getString(R.string.pr_data_url))
                        if (trainedDate.isNotBlank()) append(" · ").append(context.getString(R.string.pr_trained, trainedDate))
                    }
                } else {
                    buildString {
                        append(context.getString(R.string.pr_data_msg))
                        if (bySource != null && bySource.has("uci") && bySource.has("indian")) {
                            append("\n")
                            append(context.getString(R.string.pr_source_breakdown, pct(bySource.getDouble("uci")), pct(bySource.getDouble("indian"))))
                            append(" ").append(context.getString(R.string.pr_model_caveat))
                        }
                        if (trainedDate.isNotBlank()) append(" · ").append(context.getString(R.string.pr_trained, trainedDate))
                    }
                }
                insetSection("m-$key", header = context.getString(label), footer = footer) {
                    row("acc") { InsetRow(title = context.getString(R.string.pr_accuracy), subtitle = context.getString(R.string.pr_heldout, m.getInt("test_size")), value = pct(m.getDouble("accuracy")), icon = AppleSymbols.CheckCircle, iconTint = colors.success) }
                    row("prec") { InsetRow(title = context.getString(R.string.pr_precision), value = pct(m.getDouble("precision"))) }
                    row("rec") { InsetRow(title = context.getString(R.string.pr_recall), value = pct(m.getDouble("recall"))) }
                    row("fpr") { InsetRow(title = context.getString(R.string.pr_fpr), value = pct(m.getDouble("false_positive_rate"))) }
                    row("size") { InsetRow(title = context.getString(R.string.pr_size), value = "%.0f KB".format(sizeKb)) }
                }
            }
            insetSection("speed", header = context.getString(R.string.pr_speed_h), footer = context.getString(R.string.pr_speed_f)) {
                speed?.let { (u, mm) ->
                    row("us") { InsetRow(title = context.getString(R.string.pr_url), value = "%.3f ms".format(u), icon = AppleSymbols.Bolt) }
                    row("ms") { InsetRow(title = context.getString(R.string.pr_msg), value = "%.3f ms".format(mm), icon = AppleSymbols.Bolt) }
                }
                row("run") {
                    InsetRow(
                        title = context.getString(if (running) R.string.pr_running else R.string.pr_run), icon = AppleSymbols.ArrowCounterClockwise, enabled = !running,
                        onClick = { running = true; scope.launch { speed = withContext(Dispatchers.Default) { model.benchmark() }; running = false } }
                    )
                }
            }
        } else {
            insetSection("nomodel") { row("x") { InsetRow(title = context.getString(R.string.pr_no_model)) } }
        }

        insetSection("review", header = context.getString(R.string.pr_review_h), footer = context.getString(R.string.pr_review_f)) {
            if (flags.isEmpty()) row("none") { InsetRow(title = context.getString(R.string.ds_history_none)) }
            flags.take(30).forEachIndexed { i, f ->
                row("f$i-${f.ts}") {
                    InsetRow(
                        title = f.sender,
                        subtitle = "${context.getString(if (f.kind == "link") R.string.pr_kind_link else R.string.pr_kind_msg)} · ${f.score}% · ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(f.ts))}",
                        icon = AppleSymbols.ShieldAlert, iconTint = colors.warning,
                        trailing = {
                            if (canTrust) LinkButton(text = context.getString(R.string.pr_trust), onClick = { ThreatReview.trust(context, f.senderKey); tick++ })
                        }
                    )
                }
            }
        }
        insetSection("trusted", header = context.getString(R.string.pr_trusted_h)) {
            if (trusted.isEmpty()) row("none") { InsetRow(title = context.getString(R.string.ds_history_none)) }
            trusted.forEach { key ->
                row("t-$key") {
                    InsetRow(
                        title = key.substringAfter('|').ifBlank { key.substringBefore('|') },
                        subtitle = key.substringBefore('|'),
                        icon = AppleSymbols.CheckCircle, iconTint = colors.success,
                        trailing = { if (canTrust) LinkButton(text = context.getString(R.string.pr_untrust), onClick = { ThreatReview.untrust(context, key); tick++ }) }
                    )
                }
            }
        }
    }
}
