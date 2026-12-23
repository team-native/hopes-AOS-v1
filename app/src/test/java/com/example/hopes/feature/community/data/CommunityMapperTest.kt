package com.example.hopes.feature.community.data

import com.example.hopes.feature.community.model.CommunityTimeLabel
import com.example.hopes.feature.community.model.communityTimeLabelOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class CommunityMapperTest {
    private val seoul = ZoneId.of("Asia/Seoul")

    @Test
    fun `같은 순간의 UTC와 한국 시간은 같은 상대 시간이다`() {
        val now = LocalDateTime.of(2026, 12, 23, 0, 30)
        val utc = "2026-12-22T14:30:00Z".toCommunityLocalDateTime(seoul)!!
        val offset = "2026-12-22T23:30:00+09:00".toCommunityLocalDateTime(seoul)!!
        assertEquals(offset, utc)
        assertEquals(CommunityTimeLabel.Yesterday, communityTimeLabelOf(utc, now))
    }

    @Test
    fun `오프셋 없는 시각은 로컬 시각으로 유지한다`() {
        assertEquals(
            LocalDateTime.of(2026, 12, 22, 23, 30),
            "2026-12-22T23:30:00".toCommunityLocalDateTime(seoul),
        )
    }

    @Test
    fun `잘못된 시각은 파싱되지 않는다`() {
        assertNull("invalid".toCommunityLocalDateTime(seoul))
    }
}
