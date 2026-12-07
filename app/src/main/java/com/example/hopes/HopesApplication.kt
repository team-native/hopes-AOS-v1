package com.example.hopes

import android.app.Application
import com.example.hopes.data.local.CHAT_ATTACHMENT_CACHE_DIRECTORY
import com.example.hopes.data.local.removeExpiredExternalAttachmentFiles
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/** Hilt 객체 그래프를 초기화하는 애플리케이션 진입점이다. */
@HiltAndroidApp
class HopesApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            removeExpiredExternalAttachmentFiles(File(cacheDir, CHAT_ATTACHMENT_CACHE_DIRECTORY))
        }
    }
}
