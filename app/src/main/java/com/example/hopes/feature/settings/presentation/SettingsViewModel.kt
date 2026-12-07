package com.example.hopes.feature.settings.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hopes.domain.result.AppResult
import com.example.hopes.domain.usecase.DeleteAccountUseCase
import com.example.hopes.domain.usecase.DeleteAllChatsUseCase
import com.example.hopes.domain.usecase.LogoutUseCase
import com.example.hopes.domain.usecase.UpdateThemeUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import java.util.Locale

/** 설정 화면에서 한 번만 소비할 탐색 효과를 정의한다. */
sealed interface SettingsEffect {
    data object LoggedOut : SettingsEffect

    data object AccountDeleted : SettingsEffect

}

/** 설정 화면의 로그아웃 요청과 화면 전환 효과를 관리한다. */
@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val logoutUseCase: LogoutUseCase,
        private val deleteAccountUseCase: DeleteAccountUseCase,
        private val updateThemeUseCase: UpdateThemeUseCase,
        private val deleteAllChatsUseCase: DeleteAllChatsUseCase,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(SettingsUiState())
        val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

        private val _effect = MutableSharedFlow<SettingsEffect>()
        val effect: SharedFlow<SettingsEffect> = _effect.asSharedFlow()

        /** 서버 테마 저장에 성공한 경우에만 앱 전체 테마를 전환한다. */
        fun updateTheme(isDarkModeEnabled: Boolean) {
            if (_uiState.value.isUpdatingTheme) return
            _uiState.update { it.copy(isUpdatingTheme = true, isThemeUpdateFailed = false) }

            viewModelScope.launch {
                val requestedTheme = if (isDarkModeEnabled) DARK_THEME else LIGHT_THEME
                when (val themeResult = updateThemeUseCase(requestedTheme)) {
                    is AppResult.Success -> {
                        val savedTheme = themeResult.value.uppercase(Locale.ROOT)
                        if (savedTheme == DARK_THEME || savedTheme == LIGHT_THEME) {
                            _uiState.update {
                                it.copy(isUpdatingTheme = false, confirmedThemeIsDark = savedTheme == DARK_THEME)
                            }
                        } else {
                            _uiState.update { it.copy(isUpdatingTheme = false, isThemeUpdateFailed = true) }
                        }
                    }

                    else -> {
                        _uiState.update { it.copy(isUpdatingTheme = false, isThemeUpdateFailed = true) }
                    }
                }
            }
        }

        /** 사용자가 확인한 뒤 서버에 전체 대화 삭제를 요청한다. */
        fun deleteAllChats() {
            if (_uiState.value.isDeletingAllChats) return

            viewModelScope.launch {
                _uiState.update { it.copy(isDeletingAllChats = true, isDeleteAllChatsFailed = false) }
                when (deleteAllChatsUseCase()) {
                    is AppResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isDeletingAllChats = false,
                                allChatsDeletionVersion = it.allChatsDeletionVersion + 1L,
                            )
                        }
                    }

                    else -> {
                        _uiState.update { it.copy(isDeletingAllChats = false, isDeleteAllChatsFailed = true) }
                    }
                }
            }
        }

        fun consumeConfirmedTheme() {
            _uiState.update(SettingsUiState::acknowledgeThemeConfirmation)
        }

        fun acknowledgeAllChatsDeletion(version: Long) {
            _uiState.update { it.acknowledgeAllChatsDeletion(version) }
        }

        /** 로그아웃 확인 다이얼로그에서 호출되어 세션 종료 후 인증 화면 전환 효과를 전달한다. */
        fun logout() {
            viewModelScope.launch {
                logoutUseCase()
                _effect.emit(SettingsEffect.LoggedOut)
            }
        }

        /** 현재 비밀번호로 회원탈퇴를 요청하고 성공 시 세션 종료 효과를 전달한다. */
        fun deleteAccount(password: String) {
            if (password.isBlank() || _uiState.value.isDeletingAccount) return

            viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        isDeletingAccount = true,
                        accountDeletionError = null,
                    )
                }

                when (val result = deleteAccountUseCase(password)) {
                    is AppResult.Success -> {
                        _uiState.update { it.copy(isDeletingAccount = false) }
                        _effect.emit(SettingsEffect.AccountDeleted)
                    }

                    is AppResult.HttpError -> {
                        _uiState.update {
                            it.copy(
                                isDeletingAccount = false,
                                accountDeletionError =
                                    AccountDeletionError.Http(
                                        statusCode = result.statusCode,
                                        serverMessage = result.message,
                                    ),
                            )
                        }
                    }

                    AppResult.NetworkError -> {
                        _uiState.update {
                            it.copy(
                                isDeletingAccount = false,
                                accountDeletionError = AccountDeletionError.Network,
                            )
                        }
                    }

                    AppResult.SerializationError -> {
                        _uiState.update {
                            it.copy(
                                isDeletingAccount = false,
                                accountDeletionError = AccountDeletionError.Serialization,
                            )
                        }
                    }
                }
            }
        }

        /** 회원탈퇴 BottomSheet를 다시 열 때 이전 실패 문구를 제거한다. */
        fun clearAccountDeletionError() {
            _uiState.update { it.copy(accountDeletionError = null) }
        }
    }

private const val DARK_THEME = "DARK"
private const val LIGHT_THEME = "LIGHT"
