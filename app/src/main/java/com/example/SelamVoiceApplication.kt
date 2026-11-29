package com.example

import android.app.Application
import android.util.Log
import com.example.data.SettingsRepository
import com.example.service.BackgroundWatchdogReceiver
import com.example.service.VoiceAssistantForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val TAG = "SelamVoiceApp"

class SelamVoiceApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        ensureAlwaysOnBackgroundProcess()
    }

    fun ensureAlwaysOnBackgroundProcess() {
        appScope.launch {
            runCatching {
                val settings = SettingsRepository(this@SelamVoiceApplication).settingsFlow.first()
                if (settings.backgroundServiceEnabled) {
                    BackgroundWatchdogReceiver.schedule(this@SelamVoiceApplication)
                    VoiceAssistantForegroundService.startOrUpdate(
                        context = this@SelamVoiceApplication,
                        shakeEnabled = settings.shakeToWakeEnabled,
                        sensitivity = settings.shakeSensitivity
                    ).onFailure { err ->
                        Log.w(TAG, "Background service start deferred in Application.onCreate", err)
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Failed to verify background settings on startup", err)
            }
        }
    }
}
