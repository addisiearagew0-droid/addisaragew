package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val TAG = "BootCompletedReceiver"

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = SettingsRepository(appContext).settingsFlow.first()
                if (settings.backgroundServiceEnabled) {
                    VoiceAssistantForegroundService.startOrUpdate(
                        context = appContext,
                        shakeEnabled = settings.shakeToWakeEnabled,
                        sensitivity = settings.shakeSensitivity
                    ).onFailure { err ->
                        Log.w(TAG, "Deferred background service start after boot", err)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling boot completed broadcast", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
