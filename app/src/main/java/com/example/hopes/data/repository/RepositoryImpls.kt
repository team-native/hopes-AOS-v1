package com.example.hopes.data.repository

import com.example.hopes.core.session.SessionManager
import com.example.hopes.data.api.CreateChatRequestDto
import com.example.hopes.data.api.InquiryRequestDto
import com.example.hopes.data.api.DeleteAccountRequestDto
import com.example.hopes.data.api.EmailCodeRequestDto
import com.example.hopes.data.api.EmailRequestDto
import com.example.hopes.data.api.LoginRequestDto
import com.example.hopes.data.api.SendMessageRequestDto
import com.example.hopes.data.api.SettingUpdateRequestDto
import com.example.hopes.data.api.ThemeRequestDto
import com.example.hopes.data.mapper.toAppResult
import com.example.hopes.data.mapper.toDomain
import com.example.hopes.data.mapper.toDto
import com.example.hopes.data.remote.AuthRemoteDataSource
import com.example.hopes.data.remote.AttachmentRemoteDataSource
import com.example.hopes.data.remote.ChatRemoteDataSource
import com.example.hopes.data.remote.SettingsRemoteDataSource
import com.example.hopes.domain.model.AuthToken
import com.example.hopes.domain.model.Chat
import com.example.hopes.domain.model.ChatPage
import com.example.hopes.domain.model.PasswordResetRequest
import com.example.hopes.domain.model.ProfileUpdateRequest
import com.example.hopes.domain.model.SignUpRequest
import com.example.hopes.domain.model.UserProfile
import com.example.hopes.domain.model.UserSettings
import com.example.hopes.domain.repository.AttachmentRepository
import com.example.hopes.domain.repository.AuthRepository
import com.example.hopes.domain.repository.ChatRepository
import com.example.hopes.domain.repository.SettingsRepository
import com.example.hopes.domain.result.AppResult
import com.example.hopes.domain.model.UploadedAttachment
import javax.inject.Inject
import java.io.File

/** 인증 만료 응답을 앱 전체 세션 종료로 연결한다. */
private suspend fun <T> AppResult<T>.expireSessionOnUnauthorized(sessionManager: SessionManager): AppResult<T> {
    if (this is AppResult.HttpError && statusCode == UNAUTHORIZED_STATUS_CODE) {
        sessionManager.expireSessionByServer()
    }

    return this
}

/** 인증 원격 데이터와 access token 세션을 조합한다. */
class AuthRepositoryImpl
    @Inject
    constructor(
        private val authRemoteDataSource: AuthRemoteDataSource,
        private val sessionManager: SessionManager,
    ) : AuthRepository {
        override suspend fun login(
            username: String,
            password: String,
        ): AppResult<AuthToken> {
            val result =
                authRemoteDataSource.login(LoginRequestDto(username, password)).toAppResult { tokenDto ->
                    tokenDto.toDomain()
                }

            if (result is AppResult.Success) {
                sessionManager.saveSession(
                    accessToken = result.value.accessToken,
                    tokenType = result.value.tokenType,
                )
            }

            return result
        }

        override suspend fun signUp(request: SignUpRequest): AppResult<AuthToken> {
            val result =
                authRemoteDataSource.signUp(request.toDto()).toAppResult { tokenDto ->
                    tokenDto.toDomain()
                }

            if (result is AppResult.Success) {
                sessionManager.saveSession(
                    accessToken = result.value.accessToken,
                    tokenType = result.value.tokenType,
                )
            }

            return result
        }

        override suspend fun sendSignupCode(email: String): AppResult<Unit> =
            authRemoteDataSource.sendSignupCode(EmailRequestDto(email)).toAppResult {
                Unit
            }

        override suspend fun confirmSignupCode(
            email: String,
            code: String,
        ): AppResult<Unit> =
            authRemoteDataSource.confirmSignupCode(EmailCodeRequestDto(email, code)).toAppResult {
                Unit
            }

        override suspend fun requestPasswordReset(email: String): AppResult<String> =
            authRemoteDataSource.requestPasswordReset(EmailRequestDto(email)).toAppResult {
                it.message
            }

        override suspend fun resetPassword(request: PasswordResetRequest): AppResult<Unit> =
            authRemoteDataSource.resetPassword(request.toDto()).toAppResult {
                Unit
            }
    }

/** 채팅 원격 데이터를 도메인 저장소 계약으로 제공한다. */
class ChatRepositoryImpl
    @Inject
    constructor(
        private val chatRemoteDataSource: ChatRemoteDataSource,
        private val sessionManager: SessionManager,
    ) : ChatRepository {
        override suspend fun getChats(
            keyword: String?,
            page: Int,
            size: Int,
        ): AppResult<ChatPage> =
            chatRemoteDataSource
                .getMain(keyword, page, size)
                .toAppResult { responseDto ->
                    responseDto.toDomain()
                }.expireSessionOnUnauthorized(sessionManager)

        override suspend fun getChat(
            id: Long,
            page: Int,
            size: Int,
        ): AppResult<Chat> =
            chatRemoteDataSource
                .getChat(id, page, size)
                .toAppResult { responseDto ->
                    responseDto.toDomain()
                }.expireSessionOnUnauthorized(sessionManager)

        override suspend fun createChat(title: String?): AppResult<Chat> =
            chatRemoteDataSource
                .createChat(CreateChatRequestDto(title))
                .toAppResult { responseDto ->
                    responseDto.toDomain()
                }.expireSessionOnUnauthorized(sessionManager)

        override suspend fun sendMessage(
            id: Long,
            content: String,
            attachmentIds: List<Long>,
            departmentId: Long?,
            specialtyId: Long?,
            clientRequestId: String,
        ): AppResult<Chat> =
            chatRemoteDataSource
                .sendMessage(
                    id,
                    SendMessageRequestDto(
                        content = content,
                        attachmentIds = attachmentIds,
                        departmentId = departmentId,
                        specialtyId = specialtyId,
                        clientRequestId = clientRequestId,
                        elevatorOnly = false,
                    ),
                )
                .toAppResult { responseDto ->
                    responseDto.toDomain()
                }.expireSessionOnUnauthorized(sessionManager)

        override suspend fun deleteChat(id: Long): AppResult<Unit> =
            chatRemoteDataSource
                .deleteChat(id)
                .toAppResult { Unit }
                .expireSessionOnUnauthorized(sessionManager)
    }

/** 설정 원격 데이터와 세션 종료 정책을 조합한다. */
class SettingsRepositoryImpl
    @Inject
    constructor(
        private val settingsRemoteDataSource: SettingsRemoteDataSource,
        private val sessionManager: SessionManager,
    ) : SettingsRepository {
        override suspend fun logout(): AppResult<Unit> {
            val result = settingsRemoteDataSource.logout().toAppResult { Unit }
            sessionManager.expireSession()
            return result
        }

        /** 현재 비밀번호를 서버에 전달해 회원탈퇴 API 결과를 Domain 결과로 제공한다. */
        override suspend fun deleteAccount(password: String): AppResult<Unit> {
            val result =
                settingsRemoteDataSource
                    .deleteAccount(DeleteAccountRequestDto(password))
                    .toAppResult { Unit }

            if (result is AppResult.Success) {
                sessionManager.expireSession()
            }

            return result
        }

        override suspend fun updateTheme(theme: String): AppResult<String> =
            settingsRemoteDataSource
                .updateTheme(ThemeRequestDto(theme))
                .toAppResult { responseDto ->
                    responseDto.theme
                }.expireSessionOnUnauthorized(sessionManager)

        override suspend fun deleteAllChats(): AppResult<Unit> =
            settingsRemoteDataSource
                .updateSettings(SettingUpdateRequestDto(deleteAllChats = true))
                .toAppResult { Unit }
                .expireSessionOnUnauthorized(sessionManager)

        override suspend fun getProfile(): AppResult<UserProfile> =
            settingsRemoteDataSource
                .getProfile()
                .toAppResult { responseDto ->
                    responseDto.toDomain()
                }.expireSessionOnUnauthorized(sessionManager)

        override suspend fun updateProfile(request: ProfileUpdateRequest): AppResult<UserProfile> =
            settingsRemoteDataSource
                .updateProfile(request.toDto())
                .toAppResult { responseDto ->
                    responseDto.toDomain()
                }.expireSessionOnUnauthorized(sessionManager)

        override suspend fun getSettings(): AppResult<UserSettings> =
            settingsRemoteDataSource
                .getSettings()
                .toAppResult { responseDto ->
                    responseDto.toDomain()
                }.expireSessionOnUnauthorized(sessionManager)

        override suspend fun updateCustomPrompt(customPrompt: String?): AppResult<UserSettings> =
            settingsRemoteDataSource
                .updateSettings(SettingUpdateRequestDto(customPrompt = customPrompt))
                .toAppResult { responseDto ->
                    responseDto.toDomain()
                }.expireSessionOnUnauthorized(sessionManager)

        override suspend fun submitInquiry(
            email: String,
            content: String,
        ): AppResult<Unit> =
            settingsRemoteDataSource
                .submitInquiry(InquiryRequestDto(content = content, replyEmail = email))
                .toAppResult { Unit }
                .expireSessionOnUnauthorized(sessionManager)
    }

private const val UNAUTHORIZED_STATUS_CODE = 401

class AttachmentRepositoryImpl
    @Inject
    constructor(
        private val attachmentRemoteDataSource: AttachmentRemoteDataSource,
        private val sessionManager: SessionManager,
    ) : AttachmentRepository {
        override suspend fun getContent(attachmentId: Long, destination: File): AppResult<Unit> =
            attachmentRemoteDataSource
                .getContent(attachmentId, destination)
                .toAppResult { Unit }
                .expireSessionOnUnauthorized(sessionManager)

        override suspend fun delete(attachmentId: Long): AppResult<Unit> =
            attachmentRemoteDataSource.delete(attachmentId).toAppResult { Unit }.expireSessionOnUnauthorized(sessionManager)

        override suspend fun upload(
            uri: String,
            fileName: String,
            mimeType: String,
            clientRequestId: String,
            onProgress: (Float) -> Unit,
        ): AppResult<UploadedAttachment> =
            attachmentRemoteDataSource
                .upload(uri, fileName, mimeType, clientRequestId, onProgress)
                .toAppResult { responseDto -> responseDto.toDomain() }
                .expireSessionOnUnauthorized(sessionManager)
    }
