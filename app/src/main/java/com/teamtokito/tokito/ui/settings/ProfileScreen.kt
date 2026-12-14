package com.teamtokito.tokito.ui.settings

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
import com.teamtokito.tokito.ui.components.AvatarPicker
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
            when (AppLock.authenticate(activity, "Unlock personal details", "Your ID documents are protected")) {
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
        Text("Personal details are locked", style = MaterialTheme.typography.headlineSmall, color = colors.textHigh, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Space.xs))
        Text(if (noScreenLock) "Set a device screen lock, then return here to unlock your documents." else "Your ID documents stay encrypted until you unlock.", style = MaterialTheme.typography.bodyMedium, color = colors.textMid, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Space.xl))
        PrimaryButton(text = if (noScreenLock) "Set up screen lock" else "Unlock", onClick = onUnlock, fill = false)
        if (onBack != null) {
            Spacer(Modifier.height(Space.s))
            LinkButton(text = "Back", color = colors.textMid, onClick = onBack)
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
        working = "Reading the document"
        scope.launch { handle(DocumentIntake.fromImages(context, pages)) }
    }
    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        AppLock.endExternalTask()
        if (uri == null) return@rememberLauncherForActivityResult
        working = "Reading the photo"
        scope.launch { handle(DocumentIntake.fromImages(context, listOf(uri))) }
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        AppLock.endExternalTask()
        if (uri == null) return@rememberLauncherForActivityResult
        working = "Reading the PDF"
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
                statusMessage = "The scanner isn't available on this phone. Choose a photo instead." to true
            }
    }

    LargeTitleScaffold(
        title = "Personal details",
        subtitle = { LargeTitleSubtitle("Encrypted on this phone. Used to fill forms for you.") },
        onBack = onBack,
        actions = {
            BarIconButton(icon = AppleSymbols.Plus, contentDescription = "Add a document", onClick = { addSheet = true })
            if (dirty) {
                LinkButton(
                    text = "Save",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(end = Space.s),
                    onClick = {
                        scope.launch {
                            db.userProfileDao().insertOrUpdateProfile(current)
                            saved = current
                            statusMessage = "Details saved." to false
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

        item(key = "profile-avatar-picker") {
            val prefs = remember { context.getSharedPreferences("tokito_prefs", 0) }
            var selectedAvatarId by remember {
                mutableStateOf(prefs.getString("profile_avatar_id", "tokito") ?: "tokito")
            }
            AvatarPicker(
                selectedId = selectedAvatarId,
                onSelect = { option ->
                    selectedAvatarId = option.id
                    prefs.edit().putString("profile_avatar_id", option.id).apply()
                },
                modifier = Modifier
                    .padding(horizontal = Space.gutter)
                    .padding(top = Space.xs, bottom = Space.s)
            )
        }


        insetSection(
            key = "ids",
            header = "ID numbers"
        ) {
            row("aadhaar", Inset.iconInset) {
                InsetRow(
                    title = "Aadhaar",
                    icon = AppleSymbols.TouchId,
                    iconTint = colors.accent,
                    value = identity.aadhaarNumber.ifBlank { "Not added" }.let { if (revealAadhaar) it else IdParser.maskAadhaar(it) },
                    onClick = if (identity.aadhaarNumber.isNotBlank()) ({ requireSensitive { revealAadhaar = !revealAadhaar } }) else null
                )
            }
            row("pan", Inset.iconInset) {
                InsetRow(
                    title = "PAN",
                    icon = AppleSymbols.CreditCard,
                    iconTint = colors.info,
                    value = identity.panNumber.ifBlank { "Not added" }.let { if (revealPan) it else IdParser.maskPan(it) },
                    onClick = if (identity.panNumber.isNotBlank()) ({ requireSensitive { revealPan = !revealPan } }) else null
                )
            }
            row("ration", Inset.iconInset) {
                InsetRow(
                    title = "Ration card",
                    icon = AppleSymbols.DocText,
                    iconTint = colors.success,
                    value = identity.rationCardNumber.ifBlank { "Not added" }
                )
            }
            row("edit") {
                InsetRow(title = "Edit ID details", chevron = true, onClick = { requireSensitive { editingIdentity = true } })
            }
        }

        insetSection(
            key = "bank",
            header = "Bank account"
        ) {
            row("bank_name", Inset.iconInset) {
                InsetRow(
                    title = "Bank",
                    icon = AppleSymbols.BuildingColumns,
                    iconTint = colors.accent,
                    value = identity.bankName.ifBlank { "Not added" }
                )
            }
            row("account_num", Inset.iconInset) {
                InsetRow(
                    title = "Account number",
                    icon = AppleSymbols.PersonCard,
                    iconTint = colors.info,
                    value = identity.accountNumber.ifBlank { "Not added" }.let { if (revealAccount) it else IdParser.maskAccount(it) },
                    onClick = if (identity.accountNumber.isNotBlank()) ({ requireSensitive { revealAccount = !revealAccount } }) else null
                )
            }
            row("ifsc", Inset.iconInset) {
                InsetRow(
                    title = "IFSC code",
                    icon = AppleSymbols.DocText,
                    iconTint = colors.success,
                    value = identity.ifscCode.ifBlank { "Not added" }
                )
            }
        }

        insetSection(
            key = "cards",
            header = "ATM & Cards"
        ) {
            row("card_num", Inset.iconInset) {
                InsetRow(
                    title = "Card number",
                    icon = AppleSymbols.CreditCard,
                    iconTint = colors.accent,
                    value = identity.cardNumber.ifBlank { "Not added" }.let { if (revealCard) it else IdParser.maskCard(it) },
                    onClick = if (identity.cardNumber.isNotBlank()) ({ requireSensitive { revealCard = !revealCard } }) else null
                )
            }
            row("expiry", Inset.iconInset) {
                InsetRow(
                    title = "Valid thru",
                    icon = AppleSymbols.Calendar,
                    iconTint = colors.textMid,
                    value = identity.cardExpiry.ifBlank { "Not added" }
                )
            }
            row("atm_pin", Inset.iconInset) {
                InsetRow(
                    title = "ATM PIN",
                    icon = AppleSymbols.Key,
                    iconTint = colors.warning,
                    value = identity.atmPin.ifBlank { "Not added" }.let { if (revealAtmPin || it.isBlank()) it else "••••" },
                    onClick = if (identity.atmPin.isNotBlank()) ({ requireSensitive { revealAtmPin = !revealAtmPin } }) else null
                )
            }
        }

        insetSection(
            key = "passwords",
            header = "Stored passwords & PINs"
        ) {
            row("mobile_pin", Inset.iconInset) {
                InsetRow(
                    title = "Mobile lock PIN",
                    icon = AppleSymbols.Lock,
                    iconTint = colors.accent,
                    value = identity.mobilePin.ifBlank { "Not added" }.let { if (revealMobilePin || it.isBlank()) it else "••••" },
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
                    title = "Add account password",
                    icon = AppleSymbols.Plus,
                    iconTint = colors.accent,
                    onClick = { requireSensitive { addPasswordSheet = true } }
                )
            }
        }

        if (documentsOrNull == null) skeletonSection("docs-loading", rows = 2)
        else insetSection(key = "docs", header = "Documents") {
            if (documents.isEmpty()) {
                row("none") {
                    InsetRow(
                        title = "Add your Aadhaar, PAN or ration card",
                        subtitle = "Scan it with the camera, or choose a photo or PDF",
                        icon = AppleSymbols.DocViewfinder,
                        iconTint = colors.accent,
                        onClick = { addSheet = true }
                    )
                }
            } else {
                rows(documents, key = { it.id }, separatorInset = Inset.iconInset) { doc -> DocumentRow(doc, onClick = { onOpenDocument(doc.id) }) }
            }
        }

        insetSection(key = "name", header = "Name") {
            row("first") { FieldRow("First", firstName, { firstName = it }, "First name", capitalize = true) }
            row("last") { FieldRow("Last", lastName, { lastName = it }, "Last name", capitalize = true) }
        }
        insetSection(key = "contact", header = "Contact") {
            row("email") { FieldRow("Email", email, { email = it }, "you@example.com", KeyboardType.Email) }
            row("phone") { FieldRow("Phone", phone, { phone = it }, "Number", KeyboardType.Phone) }
        }
        insetSection(key = "more", header = "More") {
            row("dob") {
                DateFieldRow(
                    label = "Birthday",
                    value = dob,
                    onValueChange = { dob = nextDobValue(dob, it) },
                    onCalendarClick = { pickDobDate() }
                )
            }
            row("address") { FieldRow("Address", address, { address = it }, "Street, city, postcode", singleLine = false, capitalize = true) }
        }
        insetSection(
            key = "autofill"
        ) {
            row("autofill", Inset.iconInset) {
                InsetRow(
                    title = "Use Tokito for autofill",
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
            InsetGroup(header = "Add a document", modifier = Modifier.navigationBarsPadding().imePadding().padding(bottom = Space.l)) {
                row("scan", Inset.iconInset) {
                    InsetRow(
                        title = "Scan with camera",
                        subtitle = "Finds the edges and straightens the card",
                        icon = AppleSymbols.DocViewfinder,
                        iconTint = colors.accent,
                        onClick = { addSheet = false; startScan() }
                    )
                }
                row("photo", Inset.iconInset) {
                    InsetRow(title = "Choose a photo", icon = AppleSymbols.Photo, iconTint = colors.info, onClick = {
                        addSheet = false
                        AppLock.beginExternalTask()
                        photoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    })
                }
                row("pdf", Inset.iconInset) {
                    InsetRow(title = "Choose a PDF", subtitle = "e-Aadhaar works too", icon = AppleSymbols.DocText, iconTint = colors.danger, onClick = {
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
            title = { Text("This PDF has a password", style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
            text = {
                Column {
                    Text(
                        "For e-Aadhaar it is the first 4 letters of your name in capitals, then your birth year, e.g. RAVI1998.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMid
                    )
                    Spacer(Modifier.height(Space.m))
                    TokitoTextField(value = password, onValueChange = { password = it }, placeholder = "Password", keyboardType = KeyboardType.Password)
                }
            },
            confirmButton = {
                LinkButton(text = "Open", enabled = password.isNotBlank(), style = MaterialTheme.typography.titleLarge, onClick = {
                    pdfNeedingPassword = null
                    working = "Reading the PDF"
                    scope.launch {
                        val r = DocumentIntake.fromPdf(context, uri, password)
                        handle(if (r == IntakeResult.NeedsPassword) IntakeResult.Failed("That password didn't open the PDF.") else r, uri)
                    }
                })
            },
            dismissButton = { LinkButton(text = "Cancel", onClick = { pdfNeedingPassword = null }) }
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
                    statusMessage = "Document saved and encrypted." to false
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
                    statusMessage = "Password saved to hardware vault." to false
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
        title = pwd.service.ifBlank { "Account" },
        subtitle = pwd.username.ifBlank { "User" },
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
                if (f.isEmpty) "Check the details" else "Tokito read this",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textHigh,
                modifier = Modifier.padding(horizontal = Space.gutter)
            )
            Text(
                if (f.isEmpty) "Nothing could be read automatically. Type the details, or save the document as it is."
                else "Read on this phone. Correct anything that's wrong before saving.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMid,
                modifier = Modifier.padding(horizontal = Space.gutter, vertical = Space.xs)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = Space.gutter)
                    .padding(top = Space.s),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.xs)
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
                TokitoTextField(title, { title = it }, "Title", label = "Title")
                TokitoTextField(name, { name = it }, "Full name", label = "Name")
                TokitoTextField(dob, { dob = nextDobValue(dob, it) }, "DD/MM/YYYY", label = "Date of birth", keyboardType = KeyboardType.Number)
                if (kind != DocumentKind.PAN && kind != DocumentKind.RATION && kind != DocumentKind.BANK_PASSBOOK && kind != DocumentKind.ATM_CARD || gender.isNotBlank()) TokitoTextField(gender, { gender = it }, "Gender", label = "Gender")
                if (kind != DocumentKind.BANK_PASSBOOK && kind != DocumentKind.ATM_CARD || father.isNotBlank()) TokitoTextField(father, { father = it }, "Father's name", label = "Father's name")
                if (kind == DocumentKind.AADHAAR || kind == DocumentKind.RATION || address.isNotBlank()) {
                    TokitoTextField(address, { address = it }, "Address", label = "Address", singleLine = false)
                }
                if (kind == DocumentKind.AADHAAR || aadhaar.isNotBlank()) {
                    TokitoTextField(aadhaar, { aadhaar = it }, "0000 0000 0000", label = if (aadhaarOk) "Aadhaar number" else "Aadhaar number: this doesn't look right", keyboardType = KeyboardType.Number)
                }
                if (kind == DocumentKind.PAN || pan.isNotBlank()) {
                    TokitoTextField(pan, { pan = it.uppercase() }, "ABCDE1234F", label = if (panOk) "PAN" else "PAN: should be 5 letters, 4 digits, 1 letter")
                }
                if (kind == DocumentKind.RATION || ration.isNotBlank()) {
                    TokitoTextField(ration, { ration = it.uppercase() }, "Card number", label = "Ration card number")
                }
                if (kind == DocumentKind.BANK_PASSBOOK || bankName.isNotBlank()) {
                    TokitoTextField(bankName, { bankName = it }, "Bank name", label = "Bank name")
                }
                if (kind == DocumentKind.BANK_PASSBOOK || accountNumber.isNotBlank()) {
                    TokitoTextField(accountNumber, { accountNumber = it }, "Account number", label = "Account number", keyboardType = KeyboardType.Number)
                }
                if (kind == DocumentKind.BANK_PASSBOOK || ifscCode.isNotBlank()) {
                    TokitoTextField(ifscCode, { ifscCode = it.uppercase() }, "SBIN0001234", label = "IFSC code")
                }
                if (kind == DocumentKind.ATM_CARD || cardNumber.isNotBlank()) {
                    TokitoTextField(cardNumber, { cardNumber = it }, "0000 0000 0000 0000", label = "Card number", keyboardType = KeyboardType.Number)
                }
            }
            InsetGroup {
                row("use") {
                    InsetRow(
                        title = "Use for autofill",
                        onClick = { useForAutofill = !useForAutofill },
                        trailing = { SquishSwitch(checked = useForAutofill, onCheckedChange = { useForAutofill = it }) }
                    )
                }
            }
            Spacer(Modifier.height(Space.l))
            PrimaryButton(
                text = "Save securely",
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
            Text("Vault Details", style = MaterialTheme.typography.headlineMedium, color = colors.textHigh)
            Text("Personal IDs", style = MaterialTheme.typography.titleMedium, color = colors.accent)
            TokitoTextField(i.fullName, { i = i.copy(fullName = it) }, "As printed on your ID", label = "Name on ID")
            TokitoTextField(i.dateOfBirth, { i = i.copy(dateOfBirth = nextDobValue(i.dateOfBirth, it)) }, "DD/MM/YYYY", label = "Date of birth", keyboardType = KeyboardType.Number)
            TokitoTextField(i.gender, { i = i.copy(gender = it) }, "Gender", label = "Gender")
            TokitoTextField(i.fatherName, { i = i.copy(fatherName = it) }, "Father's name", label = "Father's name")
            TokitoTextField(i.address, { i = i.copy(address = it) }, "Address", label = "Address", singleLine = false)
            TokitoTextField(i.aadhaarNumber, { i = i.copy(aadhaarNumber = it) }, "0000 0000 0000", label = if (aadhaarOk) "Aadhaar number" else "Aadhaar number: this doesn't look right", keyboardType = KeyboardType.Number)
            TokitoTextField(i.panNumber, { i = i.copy(panNumber = it.uppercase()) }, "ABCDE1234F", label = if (panOk) "PAN" else "PAN: 5 letters, 4 digits, 1 letter")
            TokitoTextField(i.rationCardNumber, { i = i.copy(rationCardNumber = it.uppercase()) }, "Card number", label = "Ration card number")

            Spacer(Modifier.height(Space.s))
            Text("Bank & Cards", style = MaterialTheme.typography.titleMedium, color = colors.accent)
            TokitoTextField(i.bankName, { i = i.copy(bankName = it) }, "Bank name", label = "Bank Name")
            TokitoTextField(i.accountNumber, { i = i.copy(accountNumber = it) }, "Account number", label = "Bank Account No.", keyboardType = KeyboardType.Number)
            TokitoTextField(i.ifscCode, { i = i.copy(ifscCode = it.uppercase()) }, "IFSC code", label = "IFSC Code")
            TokitoTextField(i.cardNumber, { i = i.copy(cardNumber = it) }, "Card number", label = "ATM / Debit Card No.", keyboardType = KeyboardType.Number)
            TokitoTextField(i.cardExpiry, { i = i.copy(cardExpiry = it) }, "MM/YY", label = "Card Expiry (MM/YY)")
            TokitoTextField(i.atmPin, { i = i.copy(atmPin = it) }, "ATM PIN", label = "ATM PIN", keyboardType = KeyboardType.NumberPassword)

            Spacer(Modifier.height(Space.s))
            Text("Device Lock", style = MaterialTheme.typography.titleMedium, color = colors.accent)
            TokitoTextField(i.mobilePin, { i = i.copy(mobilePin = it) }, "Mobile lock PIN", label = "Mobile Lock PIN", keyboardType = KeyboardType.NumberPassword)

            Spacer(Modifier.height(Space.m))
            PrimaryButton(text = "Save to Vault", enabled = aadhaarOk && panOk, onClick = {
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
            Text("Add Password", style = MaterialTheme.typography.headlineMedium, color = colors.textHigh)
            Text(
                "Stored in Android Keystore with AES-256-GCM. Sealed with your biometric key.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMid
            )
            Spacer(Modifier.height(Space.xs))
            TokitoTextField(service, { service = it }, "e.g. Google, GitHub, Amazon", label = "Service / App")
            TokitoTextField(username, { username = it }, "Username or email", label = "Username / Email")
            TokitoTextField(password, { password = it }, "Password", label = "Password", keyboardType = KeyboardType.Password)
            TokitoTextField(note, { note = it }, "Optional note or recovery PIN", label = "Note", singleLine = false)
            Spacer(Modifier.height(Space.s))
            PrimaryButton(
                text = "Save Password",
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
            contentDescription = "Pick date from calendar",
            tint = colors.accent,
            onClick = onCalendarClick
        )
    }
}
