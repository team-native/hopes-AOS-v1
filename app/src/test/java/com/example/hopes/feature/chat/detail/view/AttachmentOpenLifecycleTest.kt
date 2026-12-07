package com.example.hopes.feature.chat.detail.view

import com.example.hopes.feature.chat.detail.viewmodel.AttachmentOpenRequest
import com.example.hopes.feature.chat.detail.viewmodel.ChatDetailUiState
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttachmentOpenLifecycleTest {
    @Test
    fun `파일 생성 후 intent 전에 취소하면 파일을 지우고 ack하지 않으며 재시도 뒤 다음 항목이 전달된다`(): Unit = runBlocking {
        val cacheDirectory = Files.createTempDirectory("attachment-open-test").toFile()
        val first = AttachmentOpenRequest(1L, 10L, "one.pdf", "application/pdf")
        val second = AttachmentOpenRequest(2L, 20L, "two.pdf", "application/pdf")
        val state = MutableStateFlow(ChatDetailUiState().enqueueAttachmentOpen(first).enqueueAttachmentOpen(second))
        val fileCreated = CompletableDeferred<File>()
        var didLaunch = false
        var didAcknowledge = false

        val canceledAttempt = async {
            processAttachmentOpenRequest(
                createCachedFile = { File.createTempFile("external-open-", ".pdf", cacheDirectory).also(fileCreated::complete) },
                downloadToFile = { awaitCancellation() },
                launchExternalViewer = { didLaunch = true },
                acknowledge = { didAcknowledge = true },
                onDownloadFailure = {},
                onOpenFailure = {},
            )
        }
        val firstFile = fileCreated.await()
        canceledAttempt.cancelAndJoin()

        assertFalse(firstFile.exists())
        assertFalse(didLaunch)
        assertFalse(didAcknowledge)
        assertEquals(first, state.first().attachmentOpenQueue.first())

        processAttachmentOpenRequest(
            createCachedFile = { File.createTempFile("external-open-", ".pdf", cacheDirectory) },
            downloadToFile = { it.writeText("first"); true },
            launchExternalViewer = { didLaunch = true },
            acknowledge = { state.value = state.value.acknowledgeAttachmentOpen(first.requestId) },
            onDownloadFailure = {},
            onOpenFailure = {},
        )
        assertEquals(second, state.first().attachmentOpenQueue.first())
        cacheDirectory.deleteRecursively()
    }

    @Test
    fun `연속된 서로 다른 첨부 요청은 외부 intent launch 후 각각 ack된다`(): Unit = runBlocking {
        val cacheDirectory = Files.createTempDirectory("attachment-open-queue-test").toFile()
        val first = AttachmentOpenRequest(11L, 101L, "one.pdf", "application/pdf")
        val second = AttachmentOpenRequest(12L, 102L, "two.pdf", "application/pdf")
        val state = MutableStateFlow(ChatDetailUiState().enqueueAttachmentOpen(first).enqueueAttachmentOpen(second))
        val launchedIds = mutableListOf<Long>()
        val acknowledgedIds = mutableListOf<Long>()

        while (state.value.attachmentOpenQueue.isNotEmpty()) {
            val request = state.value.attachmentOpenQueue.first()
            processAttachmentOpenRequest(
                createCachedFile = { File.createTempFile("external-open-", ".pdf", cacheDirectory) },
                downloadToFile = { it.writeText(request.attachmentId.toString()); true },
                launchExternalViewer = { file ->
                    assertTrue(file.length() > 0L)
                    launchedIds += request.attachmentId
                },
                acknowledge = {
                    assertEquals(request.attachmentId, launchedIds.last())
                    acknowledgedIds += request.attachmentId
                    state.value = state.value.acknowledgeAttachmentOpen(request.requestId)
                },
                onDownloadFailure = { error("unexpected download failure") },
                onOpenFailure = { error("unexpected open failure") },
            )
        }

        assertEquals(listOf(101L, 102L), launchedIds)
        assertEquals(launchedIds, acknowledgedIds)
        cacheDirectory.deleteRecursively()
    }

    @Test
    fun `다운로드 예외와 외부 앱 오류는 파일을 정리하고 요청 실패를 표시한다`(): Unit = runBlocking {
        val cacheDirectory = Files.createTempDirectory("attachment-open-failure-test").toFile()
        val createdFiles = mutableListOf<File>()
        var downloadFailed = false
        var openFailed = false
        var acknowledged = 0

        processAttachmentOpenRequest(
            createCachedFile = { File.createTempFile("external-open-", ".pdf", cacheDirectory).also(createdFiles::add) },
            downloadToFile = { throw IOException("download failed") },
            launchExternalViewer = { error("download failure must not launch") },
            acknowledge = { acknowledged += 1 },
            onDownloadFailure = { downloadFailed = true },
            onOpenFailure = { openFailed = true },
        )

        assertTrue(downloadFailed)
        assertFalse(openFailed)
        assertEquals(1, acknowledged)
        assertFalse(createdFiles.single().exists())

        processAttachmentOpenRequest(
            createCachedFile = { File.createTempFile("external-open-", ".pdf", cacheDirectory).also(createdFiles::add) },
            downloadToFile = { it.writeText("content"); true },
            launchExternalViewer = { throw android.content.ActivityNotFoundException() },
            acknowledge = { acknowledged += 1 },
            onDownloadFailure = { error("unexpected download failure") },
            onOpenFailure = { openFailed = true },
        )

        assertTrue(openFailed)
        assertEquals(2, acknowledged)
        assertFalse(createdFiles.last().exists())
        cacheDirectory.deleteRecursively()
    }

    @Test
    fun `외부 앱 복귀 전 다음 첨부 intent를 열지 않고 복귀 시 파일과 큐를 정리한다`(): Unit = runBlocking {
        val cacheDirectory = Files.createTempDirectory("attachment-viewer-return-test").toFile()
        val session = ExternalAttachmentViewerSession()
        val firstLaunched = CompletableDeferred<Unit>()
        val secondLaunched = CompletableDeferred<Unit>()
        val files = mutableMapOf<Int, File>()
        val launchedIds = mutableListOf<Int>()
        val acknowledgedIds = mutableListOf<Int>()

        val worker = async {
            for (requestId in 1..2) {
                processAttachmentOpenRequest(
                    createCachedFile = {
                        File.createTempFile("external-open-", ".pdf", cacheDirectory).also { files[requestId] = it }
                    },
                    downloadToFile = { it.writeText(requestId.toString()); true },
                    launchExternalViewer = { file ->
                        session.launchAndAwaitReturn(file) {
                            launchedIds += requestId
                            if (requestId == 1) firstLaunched.complete(Unit) else secondLaunched.complete(Unit)
                        }
                    },
                    acknowledge = { acknowledgedIds += requestId },
                    onDownloadFailure = { error("unexpected download failure") },
                    onOpenFailure = { error("unexpected viewer failure") },
                )
            }
        }

        firstLaunched.await()
        assertEquals(listOf(1), launchedIds)
        assertEquals(emptyList<Int>(), acknowledgedIds)
        assertTrue(requireNotNull(files[1]).exists())

        session.onResume()
        secondLaunched.await()
        assertEquals(listOf(1), acknowledgedIds)
        assertFalse(requireNotNull(files[1]).exists())
        assertTrue(requireNotNull(files[2]).exists())

        session.onResume()
        worker.await()

        assertEquals(listOf(1, 2), launchedIds)
        assertEquals(listOf(1, 2), acknowledgedIds)
        assertFalse(requireNotNull(files[2]).exists())
        cacheDirectory.deleteRecursively()
    }

    @Test
    fun `route dispose 중 viewer 파일을 지우고 대기 작업을 끝낸다`(): Unit = runBlocking {
        val cacheDirectory = Files.createTempDirectory("attachment-viewer-dispose-test").toFile()
        val session = ExternalAttachmentViewerSession()
        val launched = CompletableDeferred<File>()
        val file = File.createTempFile("external-open-", ".pdf", cacheDirectory)
        val waiter = async {
            session.launchAndAwaitReturn(file) { launched.complete(file) }
        }

        launched.await()
        assertTrue(file.exists())
        session.dispose()
        waiter.await()

        assertFalse(file.exists())
        cacheDirectory.deleteRecursively()
    }
}
