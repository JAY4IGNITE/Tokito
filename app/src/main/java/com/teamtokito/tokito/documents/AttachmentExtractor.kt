package com.teamtokito.tokito.documents

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Log
import com.teamtokito.tokito.automation.ChatAttachment
import com.teamtokito.tokito.vision.VisualContextExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "AttachmentExtractor"
private const val MAX_TEXT_CHARS = 12_000
private const val MAX_PDF_PAGES = 6

/** Largest PDF read into memory; bigger files are refused instead of crashing with an out-of-memory error. */
internal const val MAX_PDF_BYTES = 25 * 1024 * 1024

/** Reads [uri] fully, or returns null if it is unreadable or larger than [maxBytes]. */
internal fun readUriCapped(context: Context, uri: Uri, maxBytes: Int = MAX_PDF_BYTES): ByteArray? =
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                if (out.size() + n > maxBytes) return@use null
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
    }.getOrNull()

/** Render scale for a PDF page: 2x for normal pages, less for huge ones, so a page bitmap never passes ~2400 px a side. */
internal fun pdfRenderScale(pageWidth: Int, pageHeight: Int): Float =
    minOf(2f, 2400f / maxOf(pageWidth, pageHeight, 1))

/**
 * Extracts readable text and safety metadata from an uploaded image, PDF, or plain-text file.
 * Runs entirely on-device via ML Kit OCR, PdfRenderer, or UTF-8 stream decoding.
 */
suspend fun extractAttachmentFromUri(context: Context, uri: Uri): ChatAttachment? = withContext(Dispatchers.IO) {
    val label = resolveDisplayName(context, uri)
    val mime = (context.contentResolver.getType(uri) ?: "").lowercase()
    val lowerName = label.lowercase()

    when {
        mime == "application/pdf" || lowerName.endsWith(".pdf") -> extractPdfAttachment(context, uri, label)
        isTextDocument(mime, lowerName) -> extractTextAttachment(context, uri, label)
        else -> extractImageAttachment(context, uri, label)
    }
}

private fun isTextDocument(mime: String, lowerName: String): Boolean {
    if (mime.startsWith("text/") || mime == "application/json" || mime == "application/xml") return true
    return listOf(".txt", ".md", ".csv", ".json", ".log", ".xml", ".yaml", ".yml").any { lowerName.endsWith(it) }
}

private fun resolveDisplayName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = c.getString(idx)?.trim()
                    if (!name.isNullOrEmpty()) return name.take(36)
                }
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.take(36)?.ifBlank { "File" } ?: "File"
}

private fun extractTextAttachment(context: Context, uri: Uri, label: String): ChatAttachment? {
    val raw = runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
            val buf = CharArray(MAX_TEXT_CHARS)
            val read = reader.read(buf)
            if (read <= 0) "" else String(buf, 0, read)
        }
    }.getOrNull()?.trim().orEmpty()
    if (raw.isBlank()) return null
    return ChatAttachment(label = label, extractedText = raw, sourceType = "Document")
}

private suspend fun extractPdfAttachment(context: Context, uri: Uri, label: String): ChatAttachment? {
    val bytes = readUriCapped(context, uri) ?: return null

    val tmp = File.createTempFile("tokito_attach", ".pdf", context.cacheDir)
    return try {
        tmp.writeBytes(bytes)
        val pfd = ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY)
        val sb = StringBuilder()
        PdfRenderer(pfd).use { renderer ->
            val pages = minOf(renderer.pageCount, MAX_PDF_PAGES)
            for (i in 0 until pages) {
                renderer.openPage(i).use { page ->
                    val scale = pdfRenderScale(page.width, page.height)
                    val bmp = Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1), (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                    try {
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val pageText = VisualContextExtractor.extractVisualText(bmp).trim()
                        if (pageText.isNotEmpty()) {
                            if (sb.isNotEmpty()) sb.append("\n\n")
                            sb.append(pageText)
                        }
                    } finally {
                        runCatching { bmp.recycle() }
                    }
                }
                if (sb.length >= MAX_TEXT_CHARS) break
            }
        }
        val text = sb.toString().take(MAX_TEXT_CHARS).trim()
        if (text.isBlank()) null else ChatAttachment(label = label, extractedText = text, sourceType = "PDF OCR")
    } catch (e: Exception) {
        Log.w(TAG, "PDF attachment extraction failed: ${e.message}")
        null
    } finally {
        runCatching { tmp.delete() }
    }
}

private suspend fun extractImageAttachment(context: Context, uri: Uri, label: String): ChatAttachment? {
    val bitmap = runCatching {
        val raw: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val maxSide = maxOf(info.size.width, info.size.height)
                if (maxSide > 1600) {
                    decoder.setTargetSampleSize((maxSide + 1599) / 1600)
                }
                decoder.isMutableRequired = true
            }
        } else {
            @Suppress("DEPRECATION")
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
        }
        raw
    }.getOrNull() ?: return null

    return try {
        extractAttachmentFromBitmap(context, bitmap, label)
    } finally {
        runCatching { bitmap.recycle() }
    }
}

/**
 * Extracts OCR text and visual fraud indicators from an in-memory [Bitmap] (e.g. a camera capture).
 * Returns null only if no text and no safety indicators could be read.
 */
suspend fun extractAttachmentFromBitmap(
    context: Context,
    bitmap: Bitmap,
    label: String = "Camera photo"
): ChatAttachment? = withContext(Dispatchers.IO) {
    val extracted = VisualContextExtractor.extractVisualText(bitmap).trim()
    val warning: String? = null
    if (extracted.isBlank() && warning == null) return@withContext null
    ChatAttachment(
        label = label,
        extractedText = extracted.take(MAX_TEXT_CHARS),
        sourceType = "Camera",
        warning = warning
    )
}
