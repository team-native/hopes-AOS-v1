package com.example.hopes.navigation

import androidx.navigation3.runtime.NavKey
import org.junit.Assert.assertEquals
import org.junit.Test

class HopesNavigationResetTest {
    @Test
    fun `전체 대화 삭제 뒤 채팅과 기록 back stack은 각 탭 첫 화면만 남긴다`() {
        val chatRoot = HopesDestination.Chat()
        val historyRoot = HopesDestination.History
        val chatBackStack = mutableListOf<NavKey>(chatRoot, HopesDestination.ChatDetail(chatId = 12L))
        val historyBackStack = mutableListOf<NavKey>(historyRoot, HopesDestination.ChatDetail(chatId = 13L))

        resetMainBackStack(chatBackStack, chatRoot)
        resetMainBackStack(historyBackStack, historyRoot)

        assertEquals(listOf(chatRoot), chatBackStack)
        assertEquals(listOf(historyRoot), historyBackStack)
    }
}
