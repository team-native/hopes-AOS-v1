package com.example.hopes.data.remote

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class AttachmentContentLimiterTest {
    @Test
    fun `첫 요청 취소 시 permit이 해제되어 다음 첨부 요청이 진행된다`() = runBlocking {
        val limiter = AttachmentContentLimiter()
        val firstEntered = CompletableDeferred<Unit>()
        val secondEntered = CompletableDeferred<Unit>()
        val first = async {
            limiter.withPermit {
                firstEntered.complete(Unit)
                CompletableDeferred<Unit>().await()
            }
        }
        firstEntered.await()
        val second = async {
            limiter.withPermit {
                secondEntered.complete(Unit)
                "second"
            }
        }

        first.cancelAndJoin()

        assertEquals("second", second.await())
        assertEquals(true, secondEntered.isCompleted)
    }

    @Test
    fun `예외가 발생해도 permit을 반환한다`() = runBlocking {
        val limiter = AttachmentContentLimiter()

        runCatching { limiter.withPermit { error("request failed") } }

        assertEquals("ok", limiter.withPermit { "ok" })
    }
}
