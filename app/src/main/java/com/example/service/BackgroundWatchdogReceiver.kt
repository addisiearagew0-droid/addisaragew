package com.example.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import com.example.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val TAG = "BgWatchdogReceiver"
private const val WATCHDOG_REQUEST_CODE = 4215
private const val WATCHDOG_INTERVAL_MS = 15L * 60L * 1000L

class BackgroundWatchdogReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_KEEP_ALIVE = "com.example.action.BACKGROUND_KEEP_ALIVE"

        fun schedule(context: Context) {
            val appContext = context.applicationContext
            val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pending = createPendingIntent(appContext)
            runCatching {
                alarmManager.setInexactRepeating(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + WATCHDOG_INTERVAL_MS,
                    WATCHDOG_INTERVAL_MS,
                    pending
                )
            }.onFailure { err ->
                Log.w(TAG, "Unable to schedule background watchdog", err)
            }
        }

        fun cancel(context: Context) {
            val appContext = context.applicationContext
            val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            runCatching {
                alarmManager.cancel(createPendingIntent(appContext))
            }
        }

        private fun createPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, BackgroundWatchdogReceiver::class.java).apply {
                action = ACTION_KEEP_ALIVE
            }
            return PendingIntent.getBroadcast(
                context,
                WATCHDOG_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_KEEP_ALIVE) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = SettingsRepository(appContext).settingsFlow.first()
                if (settings.backgroundServiceEnabled && !ServiceStatusHolder.isRunning.value) {
                    VoiceAssistantForegroundService.startOrUpdate(
                        context = appContext,
                        shakeEnabled = settings.shakeToWakeEnabled,
                        sensitivity = settings.shakeSensitivity
                    ).onFailure { err ->
                        Log.w(TAG, "Watchdog service restart deferred by OS", err)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Watchdog check failed", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
