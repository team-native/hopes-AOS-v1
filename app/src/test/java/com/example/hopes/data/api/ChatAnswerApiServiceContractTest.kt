package com.example.hopes.data.api

import com.example.hopes.di.NetworkModule
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import java.util.concurrent.atomic.AtomicReference

class ChatAnswerApiServiceContractTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true
        }

    @Test
    fun `답변 요청은 기존 경로와 APP 헤더, clientRequestId 본문을 그대로 사용한다`() =
        runBlocking {
            val capturedRequest = AtomicReference<Request>()
            val apiService = createChatAnswerApiService(capturedRequest)

            val response =
                apiService.sendMessage(
                    id = 42L,
                    client = "APP",
                    body = SendMessageRequestDto(content = "질문", clientRequestId = "request-1"),
                )
            val request = capturedRequest.get()

            assertTrue(response.isSuccessful)
            assertEquals("POST", request.method)
            assertEquals("/api/chats/42/messages", request.url.encodedPath)
            assertEquals("APP", request.header("X-Hopes-Client"))
            assertTrue(bodyOf(request).contains("\"clientRequestId\":\"request-1\""))
        }

    @Test
    fun `메시지 전송 경로는 답변 전용 ApiService에만 남고 ChatApiService에는 없다`() {
        val chatApiMethodNames = ChatApiService::class.java.declaredMethods.map { it.name }

        assertFalse(chatApiMethodNames.contains("sendMessage"))
    }

    private fun bodyOf(request: Request): String {
        val buffer = okio.Buffer()
        request.body?.writeTo(buffer)
        return buffer.readUtf8()
    }

    /** 요청을 캡처하는 채팅 답변 클라이언트로 ChatAnswerApiService를 만든다. */
    private fun createChatAnswerApiService(capturedRequest: AtomicReference<Request>): ChatAnswerApiService {
        val captureClient =
            OkHttpClient
                .Builder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    capturedRequest.set(request)

                    Response
                        .Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(CHAT_RESPONSE_JSON.toResponseBody("application/json".toMediaType()))
                        .build()
                }.build()
        val chatAnswerClient = NetworkModule.provideChatAnswerClient(captureClient)

        val retrofit =
            Retrofit
                .Builder()
                .baseUrl("https://example.com/")
                .client(chatAnswerClient)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()

        return retrofit.create(ChatAnswerApiService::class.java)
    }

    private companion object {
        const val CHAT_RESPONSE_JSON =
            """{"id":42,"title":"제목","messages":[],"messagePage":0,"messageSize":20,"hasMoreMessages":false}"""
    }
}
