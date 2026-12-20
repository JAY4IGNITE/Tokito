package com.teamtokito.tokito.ui.settings

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.LoadParams
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.db.entities.PersonalDocument
import com.teamtokito.tokito.documents.DocumentIntake
import com.teamtokito.tokito.documents.ExtractedFields
import com.teamtokito.tokito.documents.IdParser
import com.teamtokito.tokito.security.AppLock
import com.teamtokito.tokito.security.SecureScreen
import com.teamtokito.tokito.security.Vault
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.BarIconButton
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.insetSection
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.theme.Tokito
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * One document, decrypted into memory only for as long as it is on screen. A PDF is rendered
 * through a private temp copy that is deleted straight after. Hidden from screenshots; locked
 * behind the same unlock as Personal details.
 */
@Composable
fun DocumentViewerScreen(documentId: Long, onDeleted: () -> Unit, onBack: (() -> Unit)? = null) {
    SecureScreen()
    val context = LocalContext.current
    val colors = Tokito.colors
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var doc by remember { mutableStateOf<PersonalDocument?>(null) }
    var pdf by remember(documentId) { mutableStateOf<PdfRenderer?>(null) }
    var image by remember(documentId) { mutableStateOf<ImageBitmap?>(null) }
    var pageCount by remember(documentId) { mutableStateOf(0) }
    var fieldError by remember(documentId) { mutableStateOf(false) }
    var retry by remember(documentId) { mutableStateOf(0) }
    var fields by remember { mutableStateOf(ExtractedFields()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var failureReason by remember(documentId) { mutableStateOf<String?>(null) }

    androidx.lifecycle.compose.LifecycleResumeEffect(documentId) {
        if (!AppLock.sensitiveUnlocked()) {
            image = null
            pdf = null
            pageCount = 0
            fields = ExtractedFields()
            (onBack ?: onDeleted).invoke()
        }
        onPauseOrDispose { }
    }

    LaunchedEffect(documentId, retry) {
        failed = false
        failureReason = null
        fieldError = false
        if (!AppLock.sensitiveUnlocked()) {
            (onBack ?: onDeleted).invoke() // bounced back: the list screen asks for the unlock
            return@LaunchedEffect
        }
        val d = AppDatabase.getDatabase(context).personalDocumentDao().getById(documentId) ?: run { (onBack ?: onDeleted).invoke(); return@LaunchedEffect }
        doc = d
        try {
            withContext(Dispatchers.IO) {
                fields = runCatching { DocumentIntake.readFields(context, d) }
                    .onFailure { fieldError = true }.getOrDefault(ExtractedFields())
                val bytes = requireNotNull(Vault.read(context, d.fileName))
                if (d.mimeType == "application/pdf") {
                    val pdfPassword = runCatching { DocumentIntake.readPdfPassword(context, d) }.getOrNull()
                    if (pdfPassword != null && Build.VERSION.SDK_INT < 35) {
                        throw UnsupportedOperationException("Password-protected PDFs require Android 15 or newer.")
                    }
                    val tmp = File.createTempFile("view", ".pdf", context.cacheDir)
                    val reader = try {
                        tmp.writeBytes(bytes)
                        val fd = ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY)
                        try {
                            if (pdfPassword != null && Build.VERSION.SDK_INT >= 35) {
                                PdfRenderer(fd, LoadParams.Builder().setPassword(pdfPassword).build())
                            } else {
                                PdfRenderer(fd)
                            }
                        } catch (e: Exception) {
                            fd.close()
                            throw e
                        }
                    } finally { tmp.delete() }
                    try {
                        require(reader.pageCount > 0)
                        pdf = reader
                        pageCount = reader.pageCount
                        kotlinx.coroutines.awaitCancellation()
                    } finally { synchronized(reader) { reader.close() } }
                } else {
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                    require(options.outWidth > 0 && options.outHeight > 0)
                    options.inJustDecodeBounds = false
                    while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 2048) {
                        options.inSampleSize *= 2
                    }
                    image = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)).asImageBitmap()
                    pageCount = 1
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: UnsupportedOperationException) {
            failed = true
            failureReason = e.message
        } catch (_: Exception) { failed = true }
    }

    val d = doc
    if (d == null) {
        LargeTitleScaffold(title = T.s(R.string.dv_opening), onBack = onBack ?: onDeleted) {
            item { androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth()) }
        }
        return
    }
    LargeTitleScaffold(
        title = d.title,
        subtitle = { LargeTitleSubtitle(T.s(R.string.dv_enc)) },
        onBack = onBack ?: onDeleted,
        actions = { BarIconButton(icon = AppleSymbols.Trash, contentDescription = T.s(R.string.dv_delete), tint = colors.danger, onClick = { confirmDelete = true }) }
    ) {
        if (pageCount == 0 && !failed) item { androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (fieldError) item { Text(T.s(R.string.dv_fields_err), color = colors.danger) }
        items(count = pageCount, key = { "page-$it" }) { i ->
            val reader = pdf
            var attempt by remember { mutableStateOf(0) }
            var pageFailed by remember(attempt) { mutableStateOf(false) }
            val page = androidx.compose.runtime.produceState(image, reader, i, attempt) {
                if (reader != null) {
                    value = withContext(Dispatchers.IO) {
                        runCatching { renderPage(reader, i) }.getOrNull()
                    }
                    pageFailed = value == null
                }
            }.value
            androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().heightIn(min = 320.dp)) {
                Text(T.s(R.string.dv_page, i + 1, pageCount), modifier = Modifier.padding(Space.s), color = colors.textMid)
                if (pageFailed) LinkButton(T.s(R.string.dv_retry_page), { attempt++ })
                else if (page == null) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
                else Image(
                    bitmap = page,
                    contentDescription = T.s(R.string.dv_page_of, i + 1, d.title),
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Space.gutter, vertical = Space.s)
                        .clip(RoundedCornerShape(12))
                )
            }
        }
        if (failed) {
            item(key = "failed") {
                LinkButton(T.s(R.string.ai_retry), { retry++ })
                Text(
                    failureReason ?: T.s(R.string.dv_cant_open),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textMid,
                    modifier = Modifier.padding(Space.gutter)
                )
            }
        }
        val rows = listOf(
            T.s(R.string.dv_f_name) to fields.name, T.s(R.string.dv_f_dob) to fields.dateOfBirth, T.s(R.string.dv_f_gender) to fields.gender,
            T.s(R.string.dv_f_father) to fields.fatherName, T.s(R.string.dv_f_addr) to fields.address,
            T.s(R.string.dv_f_aadhaar) to IdParser.maskAadhaar(fields.aadhaarNumber), T.s(R.string.dv_f_pan) to IdParser.maskPan(fields.panNumber),
            T.s(R.string.dv_f_ration) to fields.rationCardNumber
        ).filter { it.second.isNotBlank() }
        if (rows.isNotEmpty()) {
            insetSection(key = "fields", header = T.s(R.string.dv_read_h)) {
                rows.forEach { (label, value) ->
                    row(label) { InsetRow(title = label, subtitle = value, subtitleLines = 4) }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = colors.surface,
            title = { Text(T.s(R.string.dv_del_q), style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
            text = { Text(T.s(R.string.dv_del_msg), style = MaterialTheme.typography.bodyMedium, color = colors.textMid) },
            confirmButton = {
                LinkButton(text = T.s(R.string.c_delete), color = colors.danger, style = MaterialTheme.typography.titleLarge, onClick = {
                    confirmDelete = false
                    scope.launch {
                        DocumentIntake.delete(context, d)
                        haptics.confirm()
                        onDeleted()
                    }
                })
            },
            dismissButton = { LinkButton(text = T.s(R.string.c_cancel), onClick = { confirmDelete = false }) }
        )
    }
}

private fun renderPage(renderer: PdfRenderer, index: Int): ImageBitmap = synchronized(renderer) {
    renderer.openPage(index).use { page ->
        val scale = 1800f / maxOf(page.width, page.height)
        val bitmap = Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1),
            (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        bitmap.asImageBitmap()
    }
}
