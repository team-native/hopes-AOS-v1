package com.example.hopes.feature.chat.detail.view

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.ActivityNotFoundException
import androidx.core.content.FileProvider
import com.example.hopes.data.local.CHAT_ATTACHMENT_CACHE_DIRECTORY
import com.example.hopes.data.local.EXTERNAL_ATTACHMENT_PREFIX
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.util.Locale

internal fun normalizedAttachmentMimeType(mimeType: String): String? {
    val normalized = mimeType.substringBefore(';').trim().lowercase(Locale.ROOT)
    if (!normalized.matches(ATTACHMENT_MIME_PATTERN)) return null
    return normalized.takeIf { it == PDF_MIME_TYPE || it in SUPPORTED_IMAGE_MIME_TYPES }
}

internal fun safeAttachmentDisplayName(fileName: String): String {
    val safeName =
        fileName
            .replace(ATTACHMENT_PATH_OR_CONTROL_CHARACTERS, "_")
            .trim()
            .trim('.')
            .take(MAX_ATTACHMENT_DISPLAY_NAME_LENGTH)

    return safeName
}

internal fun Context.createAttachmentCacheFile(mimeType: String): File {
    val cacheDirectory = File(cacheDir, CHAT_ATTACHMENT_CACHE_DIRECTORY)
    if (!cacheDirectory.exists() && !cacheDirectory.mkdirs()) {
        throw IOException("첨부 파일 캐시 폴더를 만들 수 없습니다.")
    }
    return File.createTempFile(EXTERNAL_ATTACHMENT_PREFIX, attachmentFileExtension(mimeType), cacheDirectory)
}

/** Tracks files handed to external viewers and keeps the queue waiting until the app resumes. */
internal class ExternalAttachmentViewerSession {
    private val pendingFiles = linkedSetOf<File>()
    private var returnSignal: CompletableDeferred<Unit>? = null

    suspend fun launchAndAwaitReturn(file: File, launch: () -> Unit) {
        currentCoroutineContext().ensureActive()
        val signal = CompletableDeferred<Unit>()
        pendingFiles += file
        returnSignal = signal
        try {
            launch()
            signal.await()
        } catch (exception: CancellationException) {
            clear(signal)
            throw exception
        } catch (exception: Exception) {
            clear(signal)
            throw exception
        }
    }

    fun onResume() {
        clearAll()
    }

    fun dispose() {
        clearAll()
    }

    private fun clear(signal: CompletableDeferred<Unit>) {
        pendingFiles.forEach(File::delete)
        pendingFiles.clear()
        if (returnSignal === signal) {
            returnSignal = null
            signal.complete(Unit)
        }
    }

    private fun clearAll() {
        pendingFiles.forEach(File::delete)
        pendingFiles.clear()
        returnSignal?.complete(Unit)
        returnSignal = null
    }
}

internal suspend fun processAttachmentOpenRequest(
    createCachedFile: () -> File,
    downloadToFile: suspend (File) -> Boolean,
    launchExternalViewer: suspend (File) -> Unit,
    acknowledge: () -> Unit,
    onDownloadFailure: () -> Unit,
    onOpenFailure: () -> Unit,
) {
    var cachedFile: File? = null
    var launched = false
    try {
        cachedFile =
            try {
                createCachedFile()
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                onOpenFailure()
                acknowledge()
                return
            }

        val downloaded =
            try {
                downloadToFile(cachedFile)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                false
            }
        if (!downloaded) {
            onDownloadFailure()
            acknowledge()
            return
        }

        try {
            launchExternalViewer(cachedFile)
            launched = true
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: ActivityNotFoundException) {
            onOpenFailure()
        } catch (_: Exception) {
            onOpenFailure()
        }
        acknowledge()
    } finally {
        if (!launched) cachedFile?.delete()
    }
}

internal fun Context.createAttachmentViewIntent(
    attachmentFile: File,
    mimeType: String,
    fileName: String,
): Intent {
    val attachmentUri = FileProvider.getUriForFile(this, "$packageName.fileprovider", attachmentFile)
    val attachmentDisplayName =
        safeAttachmentDisplayName(fileName).ifBlank { getString(com.teamnative.hopes.R.string.chat_attachment_default_name) }
    val viewIntent =
        Intent(Intent.ACTION_VIEW)
            .apply {
                setDataAndType(attachmentUri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newUri(contentResolver, attachmentDisplayName, attachmentUri)
            }

    return Intent.createChooser(
        viewIntent,
        getString(com.teamnative.hopes.R.string.chat_attach_open_chooser),
    ).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

private fun attachmentFileExtension(mimeType: String): String =
    when {
        mimeType == PDF_MIME_TYPE -> PDF_FILE_EXTENSION
        mimeType == "image/jpeg" -> JPEG_FILE_EXTENSION
        mimeType == "image/png" -> PNG_FILE_EXTENSION
        mimeType == "image/gif" -> GIF_FILE_EXTENSION
        mimeType == "image/webp" -> WEBP_FILE_EXTENSION
        mimeType == "image/bmp" -> BMP_FILE_EXTENSION
        mimeType.startsWith(IMAGE_MIME_PREFIX) -> GENERIC_IMAGE_FILE_EXTENSION
        else -> BINARY_FILE_EXTENSION
    }

private const val MAX_ATTACHMENT_DISPLAY_NAME_LENGTH = 100
private const val PDF_MIME_TYPE = "application/pdf"
private const val IMAGE_MIME_PREFIX = "image/"
private const val PDF_FILE_EXTENSION = ".pdf"
private const val JPEG_FILE_EXTENSION = ".jpg"
private const val PNG_FILE_EXTENSION = ".png"
private const val GIF_FILE_EXTENSION = ".gif"
private const val WEBP_FILE_EXTENSION = ".webp"
private const val BMP_FILE_EXTENSION = ".bmp"
private const val GENERIC_IMAGE_FILE_EXTENSION = ".img"
private const val BINARY_FILE_EXTENSION = ".bin"
private val ATTACHMENT_MIME_PATTERN = Regex("[a-z0-9!#$&^_.+-]+/[a-z0-9!#$&^_.+-]+")
private val ATTACHMENT_PATH_OR_CONTROL_CHARACTERS = Regex("[/\\\\\\p{Cntrl}]")
private val SUPPORTED_IMAGE_MIME_TYPES = setOf("image/jpeg", "image/png", "image/gif", "image/webp", "image/bmp", "image/heic", "image/heif", "image/avif")
