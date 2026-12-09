package com.example.hopes.di

import com.example.hopes.core.network.AuthorizationInterceptor
import com.example.hopes.data.api.ChatAnswerApiService
import com.example.hopes.data.api.SendMessageRequestDto
import kotlinx.coroutines.runBlocking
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
import java.util.concurrent.atomic.AtomicReference

class NetworkModuleTest {
    private val loggingInterceptor = NetworkModule.provideLoggingInterceptor()

    @Test
    fun `공개 클라이언트는 연결 읽기 쓰기 timeout을 모두 20초로 유지한다`() {
        val publicClient = NetworkModule.providePublicClient(loggingInterceptor)

        assertEquals(20_000, publicClient.connectTimeoutMillis)
        assertEquals(20_000, publicClient.readTimeoutMillis)
        assertEquals(20_000, publicClient.writeTimeoutMillis)
    }

    @Test
    fun `공개 클라이언트에는 Authorization 인터셉터가 붙지 않는다`() {
        val publicClient = NetworkModule.providePublicClient(loggingInterceptor)

        assertTrue(publicClient.interceptors.none { it is AuthorizationInterceptor })
    }

    @Test
    fun `채팅 답변 클라이언트는 읽기 timeout만 90초이고 나머지는 20초다`() {
        val baseClient = NetworkModule.providePublicClient(loggingInterceptor)

        val chatAnswerClient = NetworkModule.provideChatAnswerClient(baseClient)

        assertEquals(20_000, chatAnswerClient.connectTimeoutMillis)
        assertEquals(90_000, chatAnswerClient.readTimeoutMillis)
        assertEquals(20_000, chatAnswerClient.writeTimeoutMillis)
    }

    @Test
    fun `채팅 답변 클라이언트는 원본 클라이언트의 인터셉터를 그대로 공유한다`() {
        val sharedInterceptor = Interceptor { chain -> chain.proceed(chain.request()) }
        val authenticatedLikeClient =
            OkHttpClient
                .Builder()
                .addInterceptor(sharedInterceptor)
                .build()

        val chatAnswerClient = NetworkModule.provideChatAnswerClient(authenticatedLikeClient)

        assertEquals(authenticatedLikeClient.interceptors, chatAnswerClient.interceptors)
    }

    @Test
    fun `채팅 답변 Retrofit은 답변 클라이언트를 쓰고 기본 Retrofit은 20초를 유지한다`() {
        val json = NetworkModule.provideJson()
        val baseClient = NetworkModule.providePublicClient(loggingInterceptor)
        val chatAnswerClient = NetworkModule.provideChatAnswerClient(baseClient)

        val chatAnswerRetrofit = NetworkModule.provideChatAnswerRetrofit(json, chatAnswerClient)
        val defaultRetrofit = NetworkModule.providePublicRetrofit(json, baseClient)

        val chatAnswerCallClient = chatAnswerRetrofit.callFactory() as OkHttpClient
        val defaultCallClient = defaultRetrofit.callFactory() as OkHttpClient
        assertEquals(90_000, chatAnswerCallClient.readTimeoutMillis)
        assertEquals(20_000, defaultCallClient.readTimeoutMillis)
    }

    @Test
    fun `채팅 답변 ApiService는 답변 Retrofit의 인터셉터 체인으로 요청을 보낸다`() =
        runBlocking {
            val capturedRequest = AtomicReference<Request>()
            val captureClient =
                OkHttpClient
                    .Builder()
                    .addInterceptor { chain ->
                        capturedRequest.set(chain.request())
                        Response
                            .Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(CHAT_RESPONSE_JSON.toResponseBody("application/json".toMediaType()))
                            .build()
                    }.build()
            val json = NetworkModule.provideJson()
            val chatAnswerClient = NetworkModule.provideChatAnswerClient(captureClient)
            val chatAnswerRetrofit = NetworkModule.provideChatAnswerRetrofit(json, chatAnswerClient)
            val chatAnswerApi: ChatAnswerApiService = NetworkModule.provideChatAnswerApi(chatAnswerRetrofit)

            chatAnswerApi.sendMessage(42L, "APP", SendMessageRequestDto(content = "질문", clientRequestId = "request-1"))

            assertEquals("/api/chats/42/messages", capturedRequest.get().url.encodedPath)
            assertEquals("APP", capturedRequest.get().header("X-Hopes-Client"))
        }

    private companion object {
        const val CHAT_RESPONSE_JSON =
            """{"id":42,"title":"제목","messages":[],"messagePage":0,"messageSize":20,"hasMoreMessages":false}"""
    }
}
