package com.example.hopes.domain.usecase

import com.example.hopes.domain.model.UserSettings
import com.example.hopes.domain.repository.SettingsRepository
import com.example.hopes.domain.result.AppResult
import javax.inject.Inject

class GetSettingsUseCase
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
    ) {
        suspend operator fun invoke(): AppResult<UserSettings> = settingsRepository.getSettings()
    }

class UpdateThemeUseCase
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
    ) {
        suspend operator fun invoke(theme: String): AppResult<String> = settingsRepository.updateTheme(theme)
    }

class DeleteAllChatsUseCase
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
    ) {
        /** 사용자가 확인한 뒤 모든 채팅 기록 삭제를 요청한다. */
        suspend operator fun invoke(): AppResult<Unit> = settingsRepository.deleteAllChats()
    }

class LogoutUseCase
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
    ) {
        suspend operator fun invoke(): AppResult<Unit> = settingsRepository.logout()
    }

class DeleteAccountUseCase
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
    ) {
        /** 현재 비밀번호를 검증받아 회원탈퇴 API를 실행한다. */
        suspend operator fun invoke(password: String): AppResult<Unit> = settingsRepository.deleteAccount(password)
    }
