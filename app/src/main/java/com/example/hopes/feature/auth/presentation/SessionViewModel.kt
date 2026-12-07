package com.example.hopes.feature.auth.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hopes.core.session.SessionManager
import com.example.hopes.core.session.SessionState
import com.example.hopes.domain.result.AppResult
import com.example.hopes.domain.usecase.GetSettingsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 앱 진입 시 저장된 세션을 복원하고 인증 게이트에 상태를 제공한다. */
@HiltViewModel
class SessionViewModel
    @Inject
    constructor(
        private val sessionManager: SessionManager,
        private val getSettingsUseCase: GetSettingsUseCase,
    ) : ViewModel() {
        val sessionState: StateFlow<SessionState> = sessionManager.state
        private val _isDarkThemeEnabled = MutableStateFlow(false)
        val isDarkThemeEnabled = _isDarkThemeEnabled.asStateFlow()
        private var themeRevision = 0L

        init {
            viewModelScope.launch {
                sessionManager.restoreSession()
                sessionManager.state.collectLatest { state ->
                    when (state) {
                        SessionState.Authenticated -> {
                            val requestedRevision = themeRevision
                            try {
                                val result = getSettingsUseCase()
                                if (result is AppResult.Success && themeRevision == requestedRevision) {
                                    parseServerTheme(result.value.theme)?.let { _isDarkThemeEnabled.value = it }
                                }
                            } catch (exception: CancellationException) {
                                throw exception
                            } catch (_: Exception) {
                                // 설정 API 실패는 현재 앱 테마를 바꾸지 않는다.
                            }
                        }

                        SessionState.Unauthenticated -> {
                            themeRevision += 1L
                            _isDarkThemeEnabled.value = false
                        }
                        SessionState.Loading, SessionState.Expired -> Unit
                    }
                }
            }
        }

        /** 서버가 정의한 테마 값만 앱 테마로 반영한다. */
        fun applyTheme(isDark: Boolean) {
            themeRevision += 1L
            _isDarkThemeEnabled.value = isDark
        }

        /** 로그인 만료 안내 다이얼로그에서 확인을 눌렀을 때 인증 화면으로 넘긴다. */
        fun acknowledgeExpiredSession() {
            sessionManager.acknowledgeExpiredSession()
        }
    }

internal fun parseServerTheme(theme: String): Boolean? =
    when (theme.trim().uppercase(java.util.Locale.ROOT)) {
        "DARK" -> true
        "LIGHT" -> false
        else -> null
    }
