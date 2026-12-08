package com.example.hopes.data.remote

import com.example.hopes.core.network.ApiExecutor
import com.example.hopes.core.network.NetworkResult
import com.example.hopes.data.api.ChatAnswerApiService
import com.example.hopes.data.api.ChatApiService
import com.example.hopes.data.api.SendMessageRequestDto
import com.example.hopes.di.NetworkModule
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicInteger

class ChatRemoteDataSourceTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true
        }

    @Test
    fun `답변 요청은 전용 ApiService로 APP 헤더와 clientRequestId를 보낸다`() =
        runBlocking {
            val capturedRequests = mutableListOf<Request>()
            val dataSource =
                createDataSource { chain ->
                    capturedRequests += chain.request()
                    successResponse(chain.request())
                }

            val result =
                dataSource.sendMessage(
                    42L,
                    SendMessageRequestDto(content = "질문", clientRequestId = "request-1"),
                )

            assertTrue(result is NetworkResult.Success)
            assertEquals("APP", capturedRequests.single().header("X-Hopes-Client"))
            assertEquals("/api/chats/42/messages", capturedRequests.single().url.encodedPath)
            assertTrue(bodyOf(capturedRequests.single()).contains("\"clientRequestId\":\"request-1\""))
        }

    @Test
    fun `읽기 시간 초과는 NetworkError이고 재전송 본문의 clientRequestId는 그대로다`() =
        runBlocking {
            val attempts = AtomicInteger(0)
            val capturedRequests = mutableListOf<Request>()
            val dataSource =
                createDataSource { chain ->
                    capturedRequests += chain.request()
                    if (attempts.incrementAndGet() == 1) {
                        throw SocketTimeoutException("read timed out")
                    }
                    successResponse(chain.request())
                }
            val request = SendMessageRequestDto(content = "질문", clientRequestId = "request-1")

            val firstResult = dataSource.sendMessage(42L, request)
            val retryResult = dataSource.sendMessage(42L, request)

            assertTrue(firstResult is NetworkResult.NetworkError)
            assertTrue(retryResult is NetworkResult.Success)
            assertEquals(2, capturedRequests.size)
            capturedRequests.forEach { captured ->
                assertTrue(bodyOf(captured).contains("\"clientRequestId\":\"request-1\""))
            }
        }

    private fun successResponse(request: Request): Response =
        Response
            .Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(CHAT_RESPONSE_JSON.toResponseBody("application/json".toMediaType()))
            .build()

    private fun bodyOf(request: Request): String {
        val buffer = okio.Buffer()
        request.body?.writeTo(buffer)
        return buffer.readUtf8()
    }

    /** 요청을 캡처하고 응답을 조작하는 인터셉터로 ChatRemoteDataSourceImpl을 만든다. */
    private fun createDataSource(interceptor: (Interceptor.Chain) -> Response): ChatRemoteDataSourceImpl {
        val baseClient =
            OkHttpClient
                .Builder()
                .addInterceptor { chain -> interceptor(chain) }
                .build()
        val chatAnswerClient = NetworkModule.provideChatAnswerClient(baseClient)

        val chatRetrofit = createRetrofit(baseClient)
        val chatAnswerRetrofit = createRetrofit(chatAnswerClient)

        return ChatRemoteDataSourceImpl(
            apiExecutor = ApiExecutor(json),
            chatApiService = chatRetrofit.create(ChatApiService::class.java),
            chatAnswerApiService = chatAnswerRetrofit.create(ChatAnswerApiService::class.java),
        )
    }

    private fun createRetrofit(client: OkHttpClient): Retrofit =
        Retrofit
            .Builder()
            .baseUrl("https://example.com/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()

    private companion object {
        const val CHAT_RESPONSE_JSON =
            """{"id":42,"title":"제목","messages":[],"messagePage":0,"messageSize":20,"hasMoreMessages":false}"""
    }
}
