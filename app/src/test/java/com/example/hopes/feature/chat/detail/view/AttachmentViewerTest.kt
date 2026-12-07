package com.example.hopes.feature.chat.detail.view

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AttachmentViewerTest {
    @Test
    fun `외부 뷰어 MIME은 허용된 PDF와 이미지 형식만 반환한다`() {
        assertEquals("application/pdf", normalizedAttachmentMimeType("application/pdf"))
        assertEquals("image/png", normalizedAttachmentMimeType("image/png; charset=binary"))
        assertNull(normalizedAttachmentMimeType("image/svg+xml"))
        assertNull(normalizedAttachmentMimeType("text/html"))
        assertNull(normalizedAttachmentMimeType("../application/pdf"))
    }

    @Test
    fun `첨부 이름은 경로 구분자와 제어 문자를 제거하고 길이를 제한한다`() {
        val safeName = safeAttachmentDisplayName("../private\\report\n.pdf")

        assertFalse(safeName.contains('/'))
        assertFalse(safeName.contains('\\'))
        assertTrue(safeName.none { character -> character.isISOControl() })
        assertTrue(safeAttachmentDisplayName("a".repeat(120)).length <= 100)
    }
}
