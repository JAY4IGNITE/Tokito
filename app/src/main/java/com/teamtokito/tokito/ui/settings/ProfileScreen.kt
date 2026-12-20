@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.teamtokito.tokito.ui.settings

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import android.app.Activity
import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.db.entities.PersonalDocument
import com.teamtokito.tokito.db.entities.UserProfile
import com.teamtokito.tokito.documents.DocumentDraft
import com.teamtokito.tokito.documents.DocumentIntake
import com.teamtokito.tokito.documents.DocumentKind
import com.teamtokito.tokito.documents.ExtractedFields
import com.teamtokito.tokito.documents.IdParser
import com.teamtokito.tokito.documents.Identity
import com.teamtokito.tokito.documents.IdentityStore
import com.teamtokito.tokito.documents.IntakeResult
import com.teamtokito.tokito.documents.VaultPasswordEntry
import com.teamtokito.tokito.security.AppLock
import com.teamtokito.tokito.security.SecureScreen
import com.teamtokito.tokito.security.findActivity
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.BarIconButton
import com.teamtokito.tokito.ui.components.TokitoTextField
import com.teamtokito.tokito.ui.components.Inset
import com.teamtokito.tokito.ui.components.InsetGroup
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.PrimaryButton
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.SquishSwitch
import com.teamtokito.tokito.ui.components.insetSection
import com.teamtokito.tokito.ui.components.skeletonSection
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.screens.ChoiceCapsule
import com.teamtokito.tokito.ui.theme.Tokito
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

fun DocumentKind.icon(): ImageVector = when (this) {
    DocumentKind.AADHAAR -> AppleSymbols.TouchId
    DocumentKind.PAN -> AppleSymbols.CreditCard
    DocumentKind.RATION -> AppleSymbols.DocText
    DocumentKind.BIRTH -> AppleSymbols.PersonCard
    DocumentKind.BANK_PASSBOOK -> AppleSymbols.BuildingColumns
    DocumentKind.ATM_CARD -> AppleSymbols.CreditCard
    DocumentKind.OTHER -> AppleSymbols.DocText
}

/**
 * Personal details: what Tokito's autofill puts into forms, and the ID documents it came from.
 *
 * Security, WhatsApp-style:
 *  - the screen opens only after the phone's fingerprint / face / PIN, and relocks after a minute;
 *  - it is hidden from screenshots, screen recordings and the recent-apps preview;
 *  - Aadhaar and PAN are shown masked until tapped;
 *  - documents and ID numbers live only in the encrypted vault.
 *
 * "+" adds a document: scan it with the camera (Google's on-device scanner finds the edges,
 * straightens and cleans the page), or pick a photo or a PDF. Tokito reads it on the phone and
 * shows what it found for the user to check before anything is saved.
 */
private fun nextDobValue(previous: String, next: String): String =
    if (next.length < previous.length && previous.endsWith("/") && next == previous.dropLast(1)) {
        next.dropLast(1)
    } else {
        IdParser.formatDob(next)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(onOpenDocument: (Long) -> Unit = {}, onBack: (() -> Unit)? = null) {
    SecureScreen()
    val context = LocalContext.current
    val activity = context.findActivity() as? FragmentActivity
    val scope = rememberCoroutineScope()

    var unlocked by remember { mutableStateOf(AppLock.sensitiveUnlocked()) }
    var noScreenLock by remember { mutableStateOf(false) }
    var prompting by remember { mutableStateOf(false) }
    suspend fun unlock() {
        if (activity == null || prompting) return
        prompting = true
        try {
            when (AppLock.authenticate(activity, T.s(R.string.pf_unlock_t), T.s(R.string.pf_protected))) {
                AppLock.Outcome.Unlocked -> {
                    noScreenLock = false
                    unlocked = true
                }
                AppLock.Outcome.NoScreenLock -> {
                    noScreenLock = true
                }
                AppLock.Outcome.Cancelled -> Unit
            }
        } finally {
            prompting = false
        }
    }
    LaunchedEffect(Unit) { if (!unlocked) unlock() }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        if (!AppLock.isExternalTaskActive()) {
            if (!AppLock.sensitiveUnlocked()) {
                IdentityStore.invalidate()
                if (unlocked) {
                    unlocked = false
                    scope.launch { unlock() }
                }
            } else if (unlocked) {
                scope.launch { IdentityStore.load(context) }
            }
        }
        onPauseOrDispose { }
    }

    if (!unlocked) {
        LockedPlaceholder(noScreenLock, onUnlock = {
            if (AppLock.isAvailable(context)) scope.launch { unlock() }
            else context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
        }, onBack = onBack)
        return
    }
    PersonalDetailsContent(
        onOpenDocument = { docId ->
            if (AppLock.sensitiveUnlocked()) onOpenDocument(docId)
            else {
                IdentityStore.invalidate()
                unlocked = false
                scope.launch { unlock() }
            }
        },
        onSessionExpired = {
            IdentityStore.invalidate()
            unlocked = false
            scope.launch { unlock() }
        },
        onBack = onBack
    )
}

@Composable
private fun LockedPlaceholder(noScreenLock: Boolean, onUnlock: () -> Unit, onBack: (() -> Unit)? = null) {
    val colors = Tokito.colors
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = Space.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
    ) {
        Icon(AppleSymbols.Lock, contentDescription = null, tint = colors.textMid, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(Space.m))
        Text(T.s(R.string.pf_locked), style = MaterialTheme.typography.headlineSmall, color = colors.textHigh, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Space.xs))
        Text(if (noScreenLock) T.s(R.string.pf_set_lock) else T.s(R.string.pf_stay_enc), style = MaterialTheme.typography.bodyMedium, color = colors.textMid, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Space.xl))
        PrimaryButton(text = if (noScreenLock) T.s(R.string.lk_setup) else T.s(R.string.lk_unlock), onClick = onUnlock, fill = false)
        if (onBack != null) {
            Spacer(Modifier.height(Space.s))
            LinkButton(text = T.s(R.string.c_back), color = colors.textMid, onClick = onBack)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PersonalDetailsContent(
    onOpenDocument: (Long) -> Unit,
    onSessionExpired: () -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    fun requireSensitive(action: () -> Unit) {
        if (AppLock.sensitiveUnlocked()) action() else onSessionExpired()
    }
    val context = LocalContext.current
    val colors = Tokito.colors
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val db = remember { AppDatabase.getDatabase(context) }

    // ---- profile fields (plain details used by autofill)
    var saved by remember { mutableStateOf(UserProfile()) }
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var dob by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val p = db.userProfileDao().getUserProfileSync() ?: UserProfile()
        saved = p
        firstName = p.firstName; lastName = p.lastName; email = p.email
        phone = p.phoneNumber; dob = p.dateOfBirth; address = p.address
        IdentityStore.load(context)
    }
    val current = UserProfile(1, firstName.trim(), lastName.trim(), email.trim(), phone.trim(), address.trim(), dob.trim())
    val dirty = current != saved.copy(id = 1)

    // ---- identity + documents
    val identity by IdentityStore.identity.collectAsState()
    val passwords = remember(identity.appPasswordsJson) { identity.getPasswords() }
    val documentsOrNull by db.personalDocumentDao().observeAll().collectAsState(initial = null)
    val documents = documentsOrNull.orEmpty()
    var revealAadhaar by remember { mutableStateOf(false) }
    var revealPan by remember { mutableStateOf(false) }
    var revealAccount by remember { mutableStateOf(false) }
    var revealCard by remember { mutableStateOf(false) }
    var revealAtmPin by remember { mutableStateOf(false) }
    var revealMobilePin by remember { mutableStateOf(false) }
    var addPasswordSheet by remember { mutableStateOf(false) }
    var editingIdentity by remember { mutableStateOf(false) }

    fun pickDobDate() {
        val parts = dob.split("/")
        var y = 2000; var m = 0; var d = 1
        if (parts.size == 3) {
            parts[0].toIntOrNull()?.let { d = it.coerceIn(1, 31) }
            parts[1].toIntOrNull()?.let { m = (it - 1).coerceIn(0, 11) }
            parts[2].toIntOrNull()?.let { y = it }
        }
        DatePickerDialog(context, { _, year, month, dayOfMonth ->
            dob = String.format(Locale.US, "%02d/%02d/%04d", dayOfMonth, month + 1, year)
        }, y, m, d).show()
    }

    // ---- adding a document
    var addSheet by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf<DocumentDraft?>(null) }
    var pdfNeedingPassword by remember { mutableStateOf<Uri?>(null) }
    var statusMessage by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    fun handle(result: IntakeResult, pdfUri: Uri? = null) {
        working = null
        when (result) {
            is IntakeResult.Ready -> {
                statusMessage = null
                haptics.confirm()
                draft = result.draft
            }
            IntakeResult.NeedsPassword -> pdfNeedingPassword = pdfUri
            is IntakeResult.Failed -> {
                haptics.reject()
                statusMessage = result.message to true
            }
        }
    }

    val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        AppLock.endExternalTask()
        if (res.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val pages = GmsDocumentScanningResult.fromActivityResultIntent(res.data)?.pages?.map { it.imageUri }.orEmpty()
        if (pages.isEmpty()) return@rememberLauncherForActivityResult
        working = T.s(R.string.pf_read_doc)
        scope.launch { handle(DocumentIntake.fromImages(context, pages)) }
    }
    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        AppLock.endExternalTask()
        if (uri == null) return@rememberLauncherForActivityResult
        working = T.s(R.string.pf_read_photo)
        scope.launch { handle(DocumentIntake.fromImages(context, listOf(uri))) }
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        AppLock.endExternalTask()
        if (uri == null) return@rememberLauncherForActivityResult
        working = T.s(R.string.pf_read_pdf)
        scope.launch { handle(DocumentIntake.fromPdf(context, uri), uri) }
    }

    fun startScan() {
        val activity = context.findActivity() ?: return
        val options = GmsDocumentScannerOptions.Builder()
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .setGalleryImportAllowed(false)
            .setPageLimit(2)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .build()
        GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
            .addOnSuccessListener {
                AppLock.beginExternalTask()
                scanLauncher.launch(IntentSenderRequest.Builder(it).build())
            }
            .addOnFailureListener {
                statusMessage = T.s(R.string.pf_no_scanner) to true
            }
    }

    LargeTitleScaffold(
        title = T.s(R.string.am_personal),
        subtitle = { LargeTitleSubtitle(T.s(R.string.pf_sub)) },
        onBack = onBack,
        actions = {
            BarIconButton(icon = AppleSymbols.Plus, contentDescription = T.s(R.string.pf_add_doc), onClick = { addSheet = true })
            if (dirty) {
                LinkButton(
                    text = T.s(R.string.c_save),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(end = Space.s),
                    onClick = {
                        scope.launch {
                            db.userProfileDao().insertOrUpdateProfile(current)
                            saved = current
                            statusMessage = T.s(R.string.pf_saved) to false
                            haptics.confirm()
                        }
                    }
                )
            }
        }
    ) {
        statusMessage?.let { (msg, isError) ->
            item(key = "profile-status") {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isError) colors.danger else colors.success,
                    modifier = Modifier
                        .padding(horizontal = Space.gutter, vertical = Space.xs)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        }

        insetSection(
            key = "ids",
            header = T.s(R.string.pf_idnums)
        ) {
            row("aadhaar", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.dv_f_aadhaar),
                    icon = AppleSymbols.TouchId,
                    iconTint = colors.accent,
                    value = identity.aadhaarNumber.ifBlank { T.s(R.string.pf_notadded) }.let { if (revealAadhaar) it else IdParser.maskAadhaar(it) },
                    onClick = if (identity.aadhaarNumber.isNotBlank()) ({ requireSensitive { revealAadhaar = !revealAadhaar } }) else null
                )
            }
            row("pan", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.dv_f_pan),
                    icon = AppleSymbols.CreditCard,
                    iconTint = colors.info,
                    value = identity.panNumber.ifBlank { T.s(R.string.pf_notadded) }.let { if (revealPan) it else IdParser.maskPan(it) },
                    onClick = if (identity.panNumber.isNotBlank()) ({ requireSensitive { revealPan = !revealPan } }) else null
                )
            }
            row("ration", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.dv_f_ration),
                    icon = AppleSymbols.DocText,
                    iconTint = colors.success,
                    value = identity.rationCardNumber.ifBlank { T.s(R.string.pf_notadded) }
                )
            }
            row("edit") {
                InsetRow(title = T.s(R.string.pf_edit_id), chevron = true, onClick = { requireSensitive { editingIdentity = true } })
            }
        }

        insetSection(
            key = "bank",
            header = T.s(R.string.pf_bank_acc)
        ) {
            row("bank_name", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.pf_bank),
                    icon = AppleSymbols.BuildingColumns,
                    iconTint = colors.accent,
                    value = identity.bankName.ifBlank { T.s(R.string.pf_notadded) }
                )
            }
            row("account_num", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.pf_acc_no),
                    icon = AppleSymbols.PersonCard,
                    iconTint = colors.info,
                    value = identity.accountNumber.ifBlank { T.s(R.string.pf_notadded) }.let { if (revealAccount) it else IdParser.maskAccount(it) },
                    onClick = if (identity.accountNumber.isNotBlank()) ({ requireSensitive { revealAccount = !revealAccount } }) else null
                )
            }
            row("ifsc", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.pf_ifsc),
                    icon = AppleSymbols.DocText,
                    iconTint = colors.success,
                    value = identity.ifscCode.ifBlank { T.s(R.string.pf_notadded) }
                )
            }
        }

        insetSection(
            key = "cards",
            header = T.s(R.string.pf_atm)
        ) {
            row("card_num", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.pf_card_no),
                    icon = AppleSymbols.CreditCard,
                    iconTint = colors.accent,
                    value = identity.cardNumber.ifBlank { T.s(R.string.pf_notadded) }.let { if (revealCard) it else IdParser.maskCard(it) },
                    onClick = if (identity.cardNumber.isNotBlank()) ({ requireSensitive { revealCard = !revealCard } }) else null
                )
            }
            row("expiry", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.pf_valid),
                    icon = AppleSymbols.Calendar,
                    iconTint = colors.textMid,
                    value = identity.cardExpiry.ifBlank { T.s(R.string.pf_notadded) }
                )
            }
            row("atm_pin", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.pf_atm_pin),
                    icon = AppleSymbols.Key,
                    iconTint = colors.warning,
                    value = identity.atmPin.ifBlank { T.s(R.string.pf_notadded) }.let { if (revealAtmPin || it.isBlank()) it else "••••" },
                    onClick = if (identity.atmPin.isNotBlank()) ({ requireSensitive { revealAtmPin = !revealAtmPin } }) else null
                )
            }
        }

        insetSection(
            key = "passwords",
            header = T.s(R.string.pf_stored_pw)
        ) {
            row("mobile_pin", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.pf_lock_pin),
                    icon = AppleSymbols.Lock,
                    iconTint = colors.accent,
                    value = identity.mobilePin.ifBlank { T.s(R.string.pf_notadded) }.let { if (revealMobilePin || it.isBlank()) it else "••••" },
                    onClick = if (identity.mobilePin.isNotBlank()) ({ requireSensitive { revealMobilePin = !revealMobilePin } }) else null
                )
            }
            if (passwords.isNotEmpty()) {
                rows(passwords, key = { it.id }, separatorInset = Inset.iconInset) { pwd ->
                    PasswordRow(pwd, onRequireSensitive = { requireSensitive(it) })
                }
            }
            row("add_pwd") {
                InsetRow(
                    title = T.s(R.string.pf_add_pw),
                    icon = AppleSymbols.Plus,
                    iconTint = colors.accent,
                    onClick = { requireSensitive { addPasswordSheet = true } }
                )
            }
        }

        if (documentsOrNull == null) skeletonSection("docs-loading", rows = 2)
        else insetSection(key = "docs", header = T.s(R.string.pf_docs_h)) {
            if (documents.isEmpty()) {
                row("none") {
                    InsetRow(
                        title = T.s(R.string.pf_add_ids),
                        subtitle = T.s(R.string.pf_add_ids_d),
                        icon = AppleSymbols.DocViewfinder,
                        iconTint = colors.accent,
                        onClick = { addSheet = true }
                    )
                }
            } else {
                rows(documents, key = { it.id }, separatorInset = Inset.iconInset) { doc -> DocumentRow(doc, onClick = { onOpenDocument(doc.id) }) }
            }
        }

        insetSection(key = "name", header = T.s(R.string.dv_f_name)) {
            row("first") { FieldRow(T.s(R.string.pf_first), firstName, { firstName = it }, T.s(R.string.dv_name_first), capitalize = true) }
            row("last") { FieldRow(T.s(R.string.pf_last), lastName, { lastName = it }, T.s(R.string.pf_last_name), capitalize = true) }
        }
        insetSection(key = "contact", header = T.s(R.string.pf_contact_h)) {
            row("email") { FieldRow(T.s(R.string.auth_email), email, { email = it }, T.s(R.string.auth_email_ph), KeyboardType.Email) }
            row("phone") { FieldRow(T.s(R.string.pf_phone), phone, { phone = it }, T.s(R.string.pf_phone_ph), KeyboardType.Phone) }
        }
        insetSection(key = "more", header = T.s(R.string.pf_more_h)) {
            row("dob") {
                DateFieldRow(
                    label = T.s(R.string.pf_birthday),
                    value = dob,
                    onValueChange = { dob = nextDobValue(dob, it) },
                    onCalendarClick = { pickDobDate() }
                )
            }
            row("address") { FieldRow(T.s(R.string.dv_f_addr), address, { address = it }, T.s(R.string.pf_addr_ph), singleLine = false, capitalize = true) }
        }
        insetSection(
            key = "autofill"
        ) {
            row("autofill", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.pf_autofill),
                    icon = AppleSymbols.Key,
                    chevron = true,
                    onClick = {
                        com.teamtokito.tokito.automation.PermissionChecker.openSettingsSafely(
                            context,
                            Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE,
                            Uri.parse("package:${context.packageName}")
                        )
                    }
                )
            }
        }
    }

    // ---- sheets and dialogs
    if (addSheet) {
        ModalBottomSheet(onDismissRequest = { addSheet = false }, containerColor = colors.background) {
            InsetGroup(header = T.s(R.string.pf_add_doc), modifier = Modifier.navigationBarsPadding().imePadding().padding(bottom = Space.l)) {
                row("scan", Inset.iconInset) {
                    InsetRow(
                        title = T.s(R.string.pf_scan_cam),
                        subtitle = T.s(R.string.pf_scan_cam_d),
                        icon = AppleSymbols.DocViewfinder,
                        iconTint = colors.accent,
                        onClick = { addSheet = false; startScan() }
                    )
                }
                row("photo", Inset.iconInset) {
                    InsetRow(title = T.s(R.string.pf_choose_photo), icon = AppleSymbols.Photo, iconTint = colors.info, onClick = {
                        addSheet = false
                        AppLock.beginExternalTask()
                        photoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    })
                }
                row("pdf", Inset.iconInset) {
                    InsetRow(title = T.s(R.string.pf_choose_pdf), subtitle = T.s(R.string.pf_eaadhaar), icon = AppleSymbols.DocText, iconTint = colors.danger, onClick = {
                        addSheet = false
                        AppLock.beginExternalTask()
                        pdfLauncher.launch(arrayOf("application/pdf"))
                    })
                }
            }
        }
    }

    working?.let { label ->
        AlertDialog(
            onDismissRequest = {},
            containerColor = colors.surface,
            confirmButton = {},
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.m),
                    modifier = Modifier.padding(vertical = Space.s)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp,
                        color = colors.accent
                    )
                    Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.textHigh)
                }
            }
        )
    }

    pdfNeedingPassword?.let { uri ->
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pdfNeedingPassword = null },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = colors.surface,
            title = { Text(T.s(R.string.pf_pdf_pw), style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
            text = {
                Column {
                    Text(
                        T.s(R.string.pf_pdf_pw_d),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMid
                    )
                    Spacer(Modifier.height(Space.m))
                    TokitoTextField(value = password, onValueChange = { password = it }, placeholder = T.s(R.string.auth_pw), keyboardType = KeyboardType.Password)
                }
            },
            confirmButton = {
                LinkButton(text = T.s(R.string.c_open), enabled = password.isNotBlank(), style = MaterialTheme.typography.titleLarge, onClick = {
                    pdfNeedingPassword = null
                    working = T.s(R.string.pf_read_pdf)
                    scope.launch {
                        val r = DocumentIntake.fromPdf(context, uri, password)
                        handle(if (r == IntakeResult.NeedsPassword) IntakeResult.Failed(T.s(R.string.pf_pw_bad)) else r, uri)
                    }
                })
            },
            dismissButton = { LinkButton(text = T.s(R.string.c_cancel), onClick = { pdfNeedingPassword = null }) }
        )
    }

    draft?.let { d ->
        ReviewSheet(
            draft = d,
            onDismiss = { draft = null },
            onSave = { fields, title, useForAutofill ->
                scope.launch {
                    DocumentIntake.save(context, d, fields, title)
                    if (useForAutofill) applyToProfile(context, fields)
                    haptics.confirm()
                    draft = null
                    statusMessage = T.s(R.string.pf_doc_saved) to false
                }
            }
        )
    }

    if (addPasswordSheet) {
        AddPasswordSheet(
            onDismiss = { addPasswordSheet = false },
            onSave = { newEntry ->
                scope.launch {
                    val updated = identity.withPasswords(identity.getPasswords() + newEntry)
                    IdentityStore.save(context, updated)
                    haptics.confirm()
                    addPasswordSheet = false
                    statusMessage = T.s(R.string.pf_pw_saved) to false
                }
            }
        )
    }

    if (editingIdentity) {
        IdentityEditor(
            initial = identity,
            onDismiss = { editingIdentity = false },
            onSave = { updated ->
                scope.launch {
                    IdentityStore.save(context, updated)
                    haptics.confirm()
                    editingIdentity = false
                }
            }
        )
    }
}

/** Saves what the document says into the identity vault, and fills blank profile fields. */
private suspend fun applyToProfile(context: android.content.Context, f: ExtractedFields) {
    val identity = IdentityStore.load(context)
    IdentityStore.save(context, identity.mergedWith(f))
    val dao = AppDatabase.getDatabase(context).userProfileDao()
    val p = dao.getUserProfileSync() ?: UserProfile()
    val parts = f.name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    dao.insertOrUpdateProfile(
        p.copy(
            id = 1,
            firstName = p.firstName.ifBlank { parts.dropLast(1).joinToString(" ").ifBlank { parts.firstOrNull().orEmpty() } },
            lastName = p.lastName.ifBlank { if (parts.size > 1) parts.last() else "" },
            dateOfBirth = p.dateOfBirth.ifBlank { f.dateOfBirth },
            address = p.address.ifBlank { f.address }
        )
    )
}

@Composable
private fun DocumentRow(doc: PersonalDocument, onClick: () -> Unit) {
    val colors = Tokito.colors
    val kind = runCatching { DocumentKind.valueOf(doc.kind) }.getOrDefault(DocumentKind.OTHER)
    val date = remember(doc.createdAt) { SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(doc.createdAt)) }
    val pages = if (doc.pageCount > 1) " · ${doc.pageCount} pages" else ""
    InsetRow(
        title = doc.title,
        subtitle = "${if (doc.mimeType == "application/pdf") "PDF" else "Scan"}$pages · $date",
        icon = kind.icon(),
        iconTint = colors.accent,
        chevron = true,
        onClick = onClick
    )
}

@Composable
private fun PasswordRow(pwd: VaultPasswordEntry, onRequireSensitive: (() -> Unit) -> Unit) {
    val colors = Tokito.colors
    var showPwd by remember { mutableStateOf(false) }
    InsetRow(
        title = pwd.service.ifBlank { T.s(R.string.pf_account) },
        subtitle = pwd.username.ifBlank { T.s(R.string.pf_user) },
        icon = AppleSymbols.Key,
        iconTint = colors.info,
        value = if (showPwd) pwd.secret else "••••••••",
        onClick = { onRequireSensitive { showPwd = !showPwd } }
    )
}

/** Shows what was read, for the user to correct before anything is saved. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewSheet(
    draft: DocumentDraft,
    onDismiss: () -> Unit,
    onSave: (ExtractedFields, String, Boolean) -> Unit
) {
    val colors = Tokito.colors
    val f = draft.fields
    var kind by remember { mutableStateOf(f.kind) }
    var title by remember { mutableStateOf(f.kind.label) }
    var name by remember { mutableStateOf(f.name) }
    var dob by remember { mutableStateOf(f.dateOfBirth) }
    var gender by remember { mutableStateOf(f.gender) }
    var father by remember { mutableStateOf(f.fatherName) }
    var address by remember { mutableStateOf(f.address) }
    var aadhaar by remember { mutableStateOf(f.aadhaarNumber) }
    var pan by remember { mutableStateOf(f.panNumber) }
    var ration by remember { mutableStateOf(f.rationCardNumber) }
    var bankName by remember { mutableStateOf(f.bankName) }
    var accountNumber by remember { mutableStateOf(f.accountNumber) }
    var ifscCode by remember { mutableStateOf(f.ifscCode) }
    var cardNumber by remember { mutableStateOf(f.cardNumber) }
    var useForAutofill by remember { mutableStateOf(true) }
    val aadhaarOk = aadhaar.isBlank() || IdParser.isValidAadhaar(aadhaar)
    val panOk = pan.isBlank() || pan.trim().uppercase().matches(Regex("[A-Z]{5}[0-9]{4}[A-Z]"))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding().imePadding()
                .padding(bottom = Space.xl)
        ) {
            Text(
                if (f.isEmpty) T.s(R.string.pf_check) else T.s(R.string.pf_read_this),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textHigh,
                modifier = Modifier.padding(horizontal = Space.gutter)
            )
            Text(
                if (f.isEmpty) T.s(R.string.pf_nothing_read)
                else T.s(R.string.pf_read_on),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMid,
                modifier = Modifier.padding(horizontal = Space.gutter, vertical = Space.xs)
            )
            f.notes.forEach { note ->
                Text(
                    note,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.warning,
                    modifier = Modifier.padding(horizontal = Space.gutter, vertical = Space.xs)
                )
            }
            androidx.compose.foundation.layout.FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Space.gutter)
                    .padding(top = Space.s),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.xs),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.xs)
            ) {
                DocumentKind.entries.forEach { k ->
                    ChoiceCapsule(k.label.substringBefore(" "), selected = k == kind) {
                        kind = k
                        if (title == DocumentKind.entries.firstOrNull { it.label == title }?.label || title.isBlank()) title = k.label
                    }
                }
            }
            Column(Modifier.padding(horizontal = Space.gutter), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.s)) {
                Spacer(Modifier.height(Space.s))
                TokitoTextField(title, { title = it }, T.s(R.string.pf_title), label = T.s(R.string.pf_title))
                TokitoTextField(name, { name = it }, T.s(R.string.pf_fullname), label = T.s(R.string.dv_f_name))
                TokitoTextField(dob, { dob = nextDobValue(dob, it) }, "DD/MM/YYYY", label = T.s(R.string.dv_f_dob), keyboardType = KeyboardType.Number)
                if (kind != DocumentKind.PAN && kind != DocumentKind.RATION && kind != DocumentKind.BANK_PASSBOOK && kind != DocumentKind.ATM_CARD || gender.isNotBlank()) TokitoTextField(gender, { gender = it }, T.s(R.string.dv_f_gender), label = T.s(R.string.dv_f_gender))
                if (kind != DocumentKind.BANK_PASSBOOK && kind != DocumentKind.ATM_CARD || father.isNotBlank()) TokitoTextField(father, { father = it }, T.s(R.string.dv_f_father), label = T.s(R.string.dv_f_father))
                if (kind == DocumentKind.AADHAAR || kind == DocumentKind.RATION || address.isNotBlank()) {
                    TokitoTextField(address, { address = it }, T.s(R.string.dv_f_addr), label = T.s(R.string.dv_f_addr), singleLine = false)
                }
                if (kind == DocumentKind.AADHAAR || aadhaar.isNotBlank()) {
                    TokitoTextField(aadhaar, { aadhaar = it }, "0000 0000 0000", label = if (aadhaarOk) T.s(R.string.pf_aadhaar_no) else T.s(R.string.pf_aadhaar_bad), keyboardType = KeyboardType.Number)
                }
                if (kind == DocumentKind.PAN || pan.isNotBlank()) {
                    TokitoTextField(pan, { pan = it.uppercase() }, "ABCDE1234F", label = if (panOk) T.s(R.string.dv_f_pan) else T.s(R.string.pf_pan_bad))
                }
                if (kind == DocumentKind.RATION || ration.isNotBlank()) {
                    TokitoTextField(ration, { ration = it.uppercase() }, T.s(R.string.pf_card_no), label = T.s(R.string.pf_ration_no))
                }
                if (kind == DocumentKind.BANK_PASSBOOK || bankName.isNotBlank()) {
                    TokitoTextField(bankName, { bankName = it }, T.s(R.string.pf_bank_name), label = T.s(R.string.pf_bank_name))
                }
                if (kind == DocumentKind.BANK_PASSBOOK || accountNumber.isNotBlank()) {
                    TokitoTextField(accountNumber, { accountNumber = it }, T.s(R.string.pf_acc_no), label = T.s(R.string.pf_acc_no), keyboardType = KeyboardType.Number)
                }
                if (kind == DocumentKind.BANK_PASSBOOK || ifscCode.isNotBlank()) {
                    TokitoTextField(ifscCode, { ifscCode = it.uppercase() }, "SBIN0001234", label = T.s(R.string.pf_ifsc))
                }
                if (kind == DocumentKind.ATM_CARD || cardNumber.isNotBlank()) {
                    TokitoTextField(cardNumber, { cardNumber = it }, "0000 0000 0000 0000", label = T.s(R.string.pf_card_no), keyboardType = KeyboardType.Number)
                }
            }
            InsetGroup {
                row("use") {
                    InsetRow(
                        title = T.s(R.string.pf_use_autofill),
                        onClick = { useForAutofill = !useForAutofill },
                        trailing = { SquishSwitch(checked = useForAutofill, onCheckedChange = { useForAutofill = it }) }
                    )
                }
            }
            Spacer(Modifier.height(Space.l))
            PrimaryButton(
                text = T.s(R.string.pf_save_sec),
                enabled = aadhaarOk && panOk && title.isNotBlank(),
                modifier = Modifier.padding(horizontal = Space.gutter),
                onClick = {
                    onSave(
                        ExtractedFields(
                            kind = kind,
                            name = name.trim(),
                            dateOfBirth = dob.trim(),
                            gender = gender.trim(),
                            fatherName = father.trim(),
                            address = address.trim(),
                            aadhaarNumber = if (aadhaar.isBlank()) "" else IdParser.formatAadhaar(aadhaar),
                            panNumber = pan.trim().uppercase(),
                            rationCardNumber = ration.trim(),
                            bankName = bankName.trim(),
                            accountNumber = accountNumber.trim(),
                            ifscCode = ifscCode.trim().uppercase(),
                            cardNumber = cardNumber.trim()
                        ),
                        title.trim(),
                        useForAutofill
                    )
                }
            )
        }
    }
}

/** Edit the identity details directly (for fixing a misread, or typing them in). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IdentityEditor(initial: Identity, onDismiss: () -> Unit, onSave: (Identity) -> Unit) {
    val colors = Tokito.colors
    var i by remember { mutableStateOf(initial) }
    val aadhaarOk = i.aadhaarNumber.isBlank() || IdParser.isValidAadhaar(i.aadhaarNumber)
    val panOk = i.panNumber.isBlank() || i.panNumber.matches(Regex("[A-Z]{5}[0-9]{4}[A-Z]"))
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.background
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding()
                .padding(horizontal = Space.gutter).padding(bottom = Space.xl),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.s)
        ) {
            Text(T.s(R.string.pf_vault), style = MaterialTheme.typography.headlineMedium, color = colors.textHigh)
            Text(T.s(R.string.pf_personal_ids), style = MaterialTheme.typography.titleMedium, color = colors.accent)
            TokitoTextField(i.fullName, { i = i.copy(fullName = it) }, T.s(R.string.pf_as_printed), label = T.s(R.string.pf_name_on_id))
            TokitoTextField(i.dateOfBirth, { i = i.copy(dateOfBirth = nextDobValue(i.dateOfBirth, it)) }, "DD/MM/YYYY", label = T.s(R.string.dv_f_dob), keyboardType = KeyboardType.Number)
            TokitoTextField(i.gender, { i = i.copy(gender = it) }, T.s(R.string.dv_f_gender), label = T.s(R.string.dv_f_gender))
            TokitoTextField(i.fatherName, { i = i.copy(fatherName = it) }, T.s(R.string.dv_f_father), label = T.s(R.string.dv_f_father))
            TokitoTextField(i.address, { i = i.copy(address = it) }, T.s(R.string.dv_f_addr), label = T.s(R.string.dv_f_addr), singleLine = false)
            TokitoTextField(i.aadhaarNumber, { i = i.copy(aadhaarNumber = it) }, "0000 0000 0000", label = if (aadhaarOk) T.s(R.string.pf_aadhaar_no) else T.s(R.string.pf_aadhaar_bad), keyboardType = KeyboardType.Number)
            TokitoTextField(i.panNumber, { i = i.copy(panNumber = it.uppercase()) }, "ABCDE1234F", label = if (panOk) T.s(R.string.dv_f_pan) else T.s(R.string.pf_pan_bad2))
            TokitoTextField(i.rationCardNumber, { i = i.copy(rationCardNumber = it.uppercase()) }, T.s(R.string.pf_card_no), label = T.s(R.string.pf_ration_no))

            Spacer(Modifier.height(Space.s))
            Text(T.s(R.string.pf_bank_cards), style = MaterialTheme.typography.titleMedium, color = colors.accent)
            TokitoTextField(i.bankName, { i = i.copy(bankName = it) }, T.s(R.string.pf_bank_name), label = T.s(R.string.pf_bank_name2))
            TokitoTextField(i.accountNumber, { i = i.copy(accountNumber = it) }, T.s(R.string.pf_acc_no), label = T.s(R.string.pf_bank_acc_no), keyboardType = KeyboardType.Number)
            TokitoTextField(i.ifscCode, { i = i.copy(ifscCode = it.uppercase()) }, T.s(R.string.pf_ifsc), label = T.s(R.string.pf_ifsc2))
            TokitoTextField(i.cardNumber, { i = i.copy(cardNumber = it) }, T.s(R.string.pf_card_no), label = T.s(R.string.pf_debit_no), keyboardType = KeyboardType.Number)
            TokitoTextField(i.cardExpiry, { i = i.copy(cardExpiry = it) }, "MM/YY", label = T.s(R.string.pf_expiry))
            TokitoTextField(i.atmPin, { i = i.copy(atmPin = it) }, T.s(R.string.pf_atm_pin), label = T.s(R.string.pf_atm_pin), keyboardType = KeyboardType.NumberPassword)

            Spacer(Modifier.height(Space.s))
            Text(T.s(R.string.pf_device_lock), style = MaterialTheme.typography.titleMedium, color = colors.accent)
            TokitoTextField(i.mobilePin, { i = i.copy(mobilePin = it) }, T.s(R.string.pf_lock_pin), label = T.s(R.string.pf_lock_pin2), keyboardType = KeyboardType.NumberPassword)

            Spacer(Modifier.height(Space.m))
            PrimaryButton(text = T.s(R.string.pf_save_vault), enabled = aadhaarOk && panOk, onClick = {
                onSave(i.copy(aadhaarNumber = if (i.aadhaarNumber.isBlank()) "" else IdParser.formatAadhaar(i.aadhaarNumber)))
            })
        }
    }
}

/** Add an account password to the hardware vault. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddPasswordSheet(
    onDismiss: () -> Unit,
    onSave: (VaultPasswordEntry) -> Unit
) {
    val colors = Tokito.colors
    var service by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding().imePadding()
                .padding(horizontal = Space.gutter)
                .padding(bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.s)
        ) {
            Text(T.s(R.string.pf_add_pw_t), style = MaterialTheme.typography.headlineMedium, color = colors.textHigh)
            Text(
                T.s(R.string.pf_keystore),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMid
            )
            Spacer(Modifier.height(Space.xs))
            TokitoTextField(service, { service = it }, T.s(R.string.pf_svc_ph), label = T.s(R.string.pf_service))
            TokitoTextField(username, { username = it }, T.s(R.string.pf_user_ph), label = T.s(R.string.pf_user_label))
            TokitoTextField(password, { password = it }, T.s(R.string.auth_pw), label = T.s(R.string.auth_pw), keyboardType = KeyboardType.Password)
            TokitoTextField(note, { note = it }, T.s(R.string.pf_note_ph), label = T.s(R.string.pf_note), singleLine = false)
            Spacer(Modifier.height(Space.s))
            PrimaryButton(
                text = T.s(R.string.pf_save_pw),
                enabled = service.isNotBlank() && password.isNotBlank(),
                onClick = {
                    onSave(VaultPasswordEntry(service = service.trim(), username = username.trim(), secret = password, note = note.trim()))
                }
            )
        }
    }
}

/** A labelled field inside a group row: label left, editable value filling the rest. */
@Composable
private fun FieldRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    capitalize: Boolean = false
) {
    val colors = Tokito.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Inset.rowMinHeight)
            .padding(horizontal = Inset.textInset, vertical = Space.m),
        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.textHigh, modifier = Modifier.width(96.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            maxLines = if (singleLine) 1 else 4,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textHigh),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = if (singleLine) ImeAction.Next else ImeAction.Default,
                capitalization = if (capitalize) KeyboardCapitalization.Words else KeyboardCapitalization.None
            ),
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = colors.textLow)
                    inner()
                }
            }
        )
    }
}

/** Birthday field with auto-slashing and calendar picker button. */
@Composable
private fun DateFieldRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    onCalendarClick: () -> Unit
) {
    val colors = Tokito.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Inset.rowMinHeight)
            .padding(start = Inset.textInset, end = Space.s, top = Space.xs, bottom = Space.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.textHigh, modifier = Modifier.width(96.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            maxLines = 1,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textHigh),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text("DD/MM/YYYY", style = MaterialTheme.typography.bodyLarge, color = colors.textLow)
                    inner()
                }
            }
        )
        BarIconButton(
            icon = AppleSymbols.Calendar,
            contentDescription = T.s(R.string.pf_pick_date),
            tint = colors.accent,
            onClick = onCalendarClick
        )
    }
}
