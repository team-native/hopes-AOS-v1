package com.example.hopes.data.local

import java.io.File

const val CHAT_ATTACHMENT_CACHE_DIRECTORY = "chat_attachments"
const val EXTERNAL_ATTACHMENT_PREFIX = "external-open-"
private const val EXTERNAL_ATTACHMENT_CACHE_TTL_MILLIS = 24L * 60L * 60L * 1000L

/** 앱 시작 시 임시 첨부 캐시에서 보존 시간이 지난 외부 뷰어 파일만 제거한다. */
internal fun removeExpiredExternalAttachmentFiles(cacheDirectory: File) {
    val expiredBefore = System.currentTimeMillis() - EXTERNAL_ATTACHMENT_CACHE_TTL_MILLIS
    cacheDirectory
        .listFiles()
        .orEmpty()
        .filter { file -> file.name.startsWith(EXTERNAL_ATTACHMENT_PREFIX) && file.lastModified() < expiredBefore }
        .forEach(File::delete)
}
