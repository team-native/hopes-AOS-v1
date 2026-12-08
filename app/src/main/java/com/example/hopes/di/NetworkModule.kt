package com.example.hopes.di

import android.util.Log
import com.example.hopes.core.network.AuthorizationInterceptor
import com.example.hopes.data.api.AuthApiService
import com.example.hopes.data.api.AttachmentApiService
import com.example.hopes.data.api.ChatAnswerApiService
import com.example.hopes.data.api.ChatApiService
import com.example.hopes.data.api.SettingsApiService
import com.example.hopes.data.api.CommunityApiService
import com.example.hopes.data.api.ChatAssistApiService
import com.example.hopes.data.api.CampusApiService
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.teamnative.hopes.BuildConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    /** 알 수 없는 서버 필드를 허용하는 공통 JSON 직렬화기를 제공한다. */
    @Provides
    @Singleton
    fun provideJson(): Json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true
        }

    /** 빌드 환경에 따라 HTTP 본문 로그를 제한한다. */
    @Provides
    @Singleton
    fun provideLoggingInterceptor(): HttpLoggingInterceptor =
        HttpLoggingInterceptor { message ->
            Log.d("HopesNetwork", message.replace(Regex("\\?[^ ]+"), "?[redacted]"))
        }.apply {
            level =
                if (BuildConfig.ENABLE_LOG) {
                    HttpLoggingInterceptor.Level.BASIC
                } else {
                    HttpLoggingInterceptor.Level.NONE
                }
        }

    /** 인증이 필요 없는 API 전용 HTTP 클라이언트를 제공한다. */
    @Provides
    @Singleton
    @Named("public")
    fun providePublicClient(loggingInterceptor: HttpLoggingInterceptor): OkHttpClient =
        createBaseClient(loggingInterceptor).build()

    /** access token을 추가하는 인증 API 전용 HTTP 클라이언트를 제공한다. */
    @Provides
    @Singleton
    @Named("authenticated")
    fun provideAuthenticatedClient(
        loggingInterceptor: HttpLoggingInterceptor,
        authorizationInterceptor: AuthorizationInterceptor,
    ): OkHttpClient =
        createBaseClient(loggingInterceptor)
            .addInterceptor(authorizationInterceptor)
            .build()

    /** 인증이 없는 Retrofit 인스턴스를 제공한다. */
    @Provides
    @Singleton
    @Named("public")
    fun providePublicRetrofit(
        json: Json,
        @Named("public") publicClient: OkHttpClient,
    ): Retrofit = createRetrofit(json, publicClient)

    /** 인증 Retrofit 인스턴스를 제공한다. */
    @Provides
    @Singleton
    @Named("authenticated")
    fun provideAuthenticatedRetrofit(
        json: Json,
        @Named("authenticated") authenticatedClient: OkHttpClient,
    ): Retrofit = createRetrofit(json, authenticatedClient)

    /**
     * 채팅 답변 생성 요청 전용 인증 HTTP 클라이언트를 제공한다.
     * 인증 클라이언트의 인터셉터를 공유하고 읽기 timeout만 답변 대기 시간으로 늘린다.
     */
    @Provides
    @Singleton
    @Named("chatAnswer")
    fun provideChatAnswerClient(
        @Named("authenticated") authenticatedClient: OkHttpClient,
    ): OkHttpClient =
        authenticatedClient
            .newBuilder()
            .readTimeout(BuildConfig.CHAT_ANSWER_READ_TIMEOUT_SECONDS.toLong(), TimeUnit.SECONDS)
            .build()

    /** 채팅 답변 생성 요청 전용 Retrofit 인스턴스를 제공한다. */
    @Provides
    @Singleton
    @Named("chatAnswer")
    fun provideChatAnswerRetrofit(
        json: Json,
        @Named("chatAnswer") chatAnswerClient: OkHttpClient,
    ): Retrofit = createRetrofit(json, chatAnswerClient)

    @Provides
    fun provideAuthApi(
        @Named("public") retrofit: Retrofit,
    ): AuthApiService = retrofit.create(AuthApiService::class.java)

    @Provides
    fun provideChatApi(
        @Named("authenticated") retrofit: Retrofit,
    ): ChatApiService = retrofit.create(ChatApiService::class.java)

    @Provides
    fun provideChatAnswerApi(
        @Named("chatAnswer") retrofit: Retrofit,
    ): ChatAnswerApiService = retrofit.create(ChatAnswerApiService::class.java)

    @Provides
    fun provideAttachmentApi(
        @Named("authenticated") retrofit: Retrofit,
    ): AttachmentApiService = retrofit.create(AttachmentApiService::class.java)

    @Provides
    @Singleton
    fun provideCampusApi(@Named("authenticated") retrofit: Retrofit): CampusApiService = retrofit.create(CampusApiService::class.java)

    @Provides
    fun provideCommunityApi(@Named("authenticated") retrofit: Retrofit): CommunityApiService = retrofit.create(CommunityApiService::class.java)

    @Provides
    fun provideChatAssistApi(@Named("authenticated") retrofit: Retrofit): ChatAssistApiService = retrofit.create(ChatAssistApiService::class.java)

    @Provides
    fun provideSettingsApi(
        @Named("authenticated") retrofit: Retrofit,
    ): SettingsApiService = retrofit.create(SettingsApiService::class.java)

    private fun createBaseClient(loggingInterceptor: HttpLoggingInterceptor): OkHttpClient.Builder =
        OkHttpClient
            .Builder()
            .connectTimeout(BuildConfig.CONNECT_TIMEOUT_SECONDS.toLong(), TimeUnit.SECONDS)
            .readTimeout(BuildConfig.READ_TIMEOUT_SECONDS.toLong(), TimeUnit.SECONDS)
            .writeTimeout(BuildConfig.WRITE_TIMEOUT_SECONDS.toLong(), TimeUnit.SECONDS)
            .addInterceptor(loggingInterceptor)

    private fun createRetrofit(
        json: Json,
        client: OkHttpClient,
    ): Retrofit =
        Retrofit
            .Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
}
