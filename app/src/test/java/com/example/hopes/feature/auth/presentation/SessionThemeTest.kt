package com.example.hopes.feature.auth.presentation

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionThemeTest {
    @Test
    fun `서버 테마는 확인된 값만 앱 상태로 변환한다`() {
        assertEquals(true, parseServerTheme("DARK"))
        assertEquals(false, parseServerTheme("light"))
        assertEquals(null, parseServerTheme("unknown"))
        assertEquals(null, parseServerTheme(""))
    }
}
