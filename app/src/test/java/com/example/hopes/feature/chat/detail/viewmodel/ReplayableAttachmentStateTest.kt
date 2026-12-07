package com.example.hopes.feature.chat.detail.viewmodel

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ReplayableAttachmentStateTest {
    @Test
    fun `첨부 열기 요청은 큐에 순서대로 남고 ack 후 다음 요청이 전달된다`() = runBlocking {
        val first = AttachmentOpenRequest(7L, 42L, "first.pdf", "application/pdf")
        val second = AttachmentOpenRequest(8L, 43L, "second.pdf", "application/pdf")
        val state = MutableStateFlow(ChatDetailUiState().enqueueAttachmentOpen(first).enqueueAttachmentOpen(second))

        assertEquals(first, state.first().attachmentOpenQueue.first())
        assertEquals(first, state.first().attachmentOpenQueue.first())
        state.value = state.value.acknowledgeAttachmentOpen(7L)
        assertEquals(second, state.first().attachmentOpenQueue.first())
        state.value = state.value.acknowledgeAttachmentOpen(8L)
        assertEquals(emptyList<AttachmentOpenRequest>(), state.first().attachmentOpenQueue)
    }
}
