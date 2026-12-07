package com.example.hopes.feature.settings.presentation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ReplayableSettingsStateTest {
    @Test
    fun `테마 저장 결과는 재구독 때까지 남고 확인 후 소비된다`() = runBlocking {
        val state = MutableStateFlow(SettingsUiState(confirmedThemeIsDark = true))

        assertEquals(true, state.first().confirmedThemeIsDark)
        assertEquals(true, state.first().confirmedThemeIsDark)
        state.value = state.value.acknowledgeThemeConfirmation()
        assertEquals(null, state.first().confirmedThemeIsDark)
    }

    @Test
    fun `전체 대화 삭제 성공 버전은 일치하는 ack 전까지 유지된다`() = runBlocking {
        val state = MutableStateFlow(SettingsUiState(allChatsDeletionVersion = 4L))

        assertEquals(4L, state.first().allChatsDeletionVersion)
        assertEquals(4L, state.first().allChatsDeletionVersion)
        state.value = state.value.acknowledgeAllChatsDeletion(3L)
        assertEquals(4L, state.first().allChatsDeletionVersion)
        state.value = state.value.acknowledgeAllChatsDeletion(4L)
        assertEquals(0L, state.first().allChatsDeletionVersion)
    }
}
