package com.example.arinai.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.arinai.core.ArinWorkspaceManager
import com.example.model.PendingChatAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class VisionAndFileProcessor(
    private val context: Context,
    private val workspace: ArinWorkspaceManager
) {

    suspend fun processImageUri(uri: Uri): PendingChatAttachment = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(uri) ?: "gambar_${System.currentTimeMillis()}.jpg"
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Tidak dapat membuka gambar.")

        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            ?: throw IllegalStateException("Format gambar tidak dikenali.")
        val scaled = scaleBitmapIfNeeded(decoded, maxSide = 1280)
        val jpegStream = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, jpegStream)
        val jpegBytes = jpegStream.toByteArray()

        val savedPath = workspace.saveImageMetadataRecord(
            displayName = displayName,
            width = decoded.width,
            height = decoded.height,
            bytes = jpegBytes
        )
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()

        PendingChatAttachment(
            displayName = displayName,
            mimeType = "image/jpeg",
            isImage = true,
            sizeBytes = jpegBytes.size.toLong(),
            extractedText = "Gambar siap dianalisis Vision System (${jpegBytes.size / 1024} KB).",
            imageBytes = jpegBytes,
            savedRelativePath = savedPath
        )
    }

    suspend fun processDocumentUri(uri: Uri): PendingChatAttachment = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(uri) ?: "dokumen_${System.currentTimeMillis()}"
        val mimeType = context.contentResolver.getType(uri).orEmpty()
        val lowerName = displayName.lowercase()

        if (mimeType.startsWith("image/") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") || lowerName.endsWith(".png") || lowerName.endsWith(".webp")) {
            return@withContext processImageUri(uri)
        }

        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Tidak dapat membaca file.")

        return@withContext when {
            mimeType == "application/pdf" || lowerName.endsWith(".pdf") -> {
                processPdf(uri, displayName, rawBytes)
            }
            lowerName.endsWith(".docx") || mimeType.contains("wordprocessingml") -> {
                val extracted = extractDocxText(rawBytes).ifBlank { "(DOCX kosong atau tidak ada teks yang bisa diekstrak)" }
                val savedPath = workspace.saveDocumentRecord(displayName, mimeType.ifBlank { "application/docx" }, extracted)
                PendingChatAttachment(
                    displayName = displayName,
                    mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    isImage = false,
                    sizeBytes = rawBytes.size.toLong(),
                    extractedText = extracted.take(18_000),
                    savedRelativePath = savedPath
                )
            }
            lowerName.endsWith(".csv") || mimeType.contains("csv") -> {
                val rawText = rawBytes.toString(Charsets.UTF_8).take(18_000)
                val rows = rawText.lines().filter { it.isNotBlank() }
                val summary = "File CSV (${rows.size} baris):\n$rawText"
                val savedPath = workspace.saveDocumentRecord(displayName, "text/csv", summary)
                PendingChatAttachment(
                    displayName = displayName,
                    mimeType = "text/csv",
                    isImage = false,
                    sizeBytes = rawBytes.size.toLong(),
                    extractedText = summary,
                    savedRelativePath = savedPath
                )
            }
            else -> {
                // TXT, JSON, or generic readable document
                val rawText = rawBytes.toString(Charsets.UTF_8).take(18_000)
                val savedPath = workspace.saveDocumentRecord(displayName, mimeType.ifBlank { "text/plain" }, rawText)
                PendingChatAttachment(
                    displayName = displayName,
                    mimeType = mimeType.ifBlank { "text/plain" },
                    isImage = false,
                    sizeBytes = rawBytes.size.toLong(),
                    extractedText = rawText,
                    savedRelativePath = savedPath
                )
            }
        }
    }

    private suspend fun processPdf(uri: Uri, displayName: String, rawBytes: ByteArray): PendingChatAttachment {
        var pageCount = 0
        var previewJpeg: ByteArray? = null
        runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    pageCount = renderer.pageCount
                    if (pageCount > 0) {
                        renderer.openPage(0).use { page ->
                            val w = (page.width * 2).coerceAtMost(1400).coerceAtLeast(600)
                            val h = (page.height * (w.toFloat() / page.width.coerceAtLeast(1))).toInt().coerceAtLeast(400)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val out = ByteArrayOutputStream()
                            bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
                            previewJpeg = out.toByteArray()
                            bmp.recycle()
                        }
                    }
                }
            }
        }
        val desc = "Dokumen PDF \"$displayName\" ($pageCount halaman, ${rawBytes.size / 1024} KB). Halaman pertama siap dibaca dengan Vision OCR."
        val savedPath = workspace.saveDocumentRecord(displayName, "application/pdf", desc)
        return PendingChatAttachment(
            displayName = displayName,
            mimeType = "application/pdf",
            isImage = previewJpeg != null,
            sizeBytes = rawBytes.size.toLong(),
            extractedText = desc,
            imageBytes = previewJpeg,
            savedRelativePath = savedPath
        )
    }

    private fun extractDocxText(rawBytes: ByteArray): String {
        val sb = StringBuilder()
        ZipInputStream(rawBytes.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    val xml = zip.readBytes().toString(Charsets.UTF_8)
                    val clean = xml
                        .replace("</w:p>", "\n")
                        .replace(Regex("<[^>]+>"), "")
                        .replace("&amp;", "&")
                        .replace("&lt;", "<")
                        .replace("&gt;", ">")
                        .replace(Regex("\n{3,}"), "\n\n")
                        .trim()
                    sb.append(clean)
                    break
                }
                entry = zip.nextEntry
            }
        }
        return sb.toString()
    }

    private fun scaleBitmapIfNeeded(src: Bitmap, maxSide: Int): Bitmap {
        val maxDim = maxOf(src.width, src.height)
        if (maxDim <= maxSide) return src
        val ratio = maxSide.toFloat() / maxDim.toFloat()
        return Bitmap.createScaledBitmap(
            src,
            (src.width * ratio).toInt().coerceAtLeast(1),
            (src.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }
}
