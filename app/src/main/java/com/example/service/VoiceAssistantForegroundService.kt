package com.example.service

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.device.DeviceActionHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.sqrt

private const val TAG = "VoiceAssistantFGS"
private const val CHANNEL_ID = "selam_voice_quick_listen"
private const val NOTIFICATION_ID = 4102

object ServiceStatusHolder {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _lastShakeWakeMillis = MutableStateFlow(0L)
    val lastShakeWakeMillis: StateFlow<Long> = _lastShakeWakeMillis.asStateFlow()

    internal fun setRunning(running: Boolean) {
        _isRunning.value = running
    }

    internal fun recordShakeWake() {
        _lastShakeWakeMillis.value = System.currentTimeMillis()
    }
}

class VoiceAssistantForegroundService : Service(), SensorEventListener {

    companion object {
        const val ACTION_START_OR_UPDATE = "com.example.action.START_OR_UPDATE"
        const val ACTION_STOP_SERVICE = "com.example.action.STOP_SERVICE"
        const val ACTION_TOGGLE_TORCH = "com.example.action.TOGGLE_TORCH"
        const val ACTION_CLOSE_ALL_APPS = "com.example.action.CLOSE_ALL_APPS"
        const val EXTRA_SHAKE_ENABLED = "extra_shake_enabled"
        const val EXTRA_SHAKE_SENSITIVITY = "extra_shake_sensitivity"
        const val EXTRA_QUICK_LISTEN = "extra_quick_listen"

        fun startOrUpdate(
            context: Context,
            shakeEnabled: Boolean,
            sensitivity: Float
        ): Result<Unit> {
            BackgroundWatchdogReceiver.schedule(context)
            val intent = Intent(context, VoiceAssistantForegroundService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_SHAKE_ENABLED, shakeEnabled)
                putExtra(EXTRA_SHAKE_SENSITIVITY, sensitivity)
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            BackgroundWatchdogReceiver.cancel(context)
            val intent = Intent(context, VoiceAssistantForegroundService::class.java).apply {
                action = ACTION_STOP_SERVICE
            }
            runCatching {
                context.stopService(intent)
            }
        }
    }

    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var deviceHelper: DeviceActionHelper? = null
    private var shakeEnabled: Boolean = true
    private var shakeSensitivity: Float = 0.55f
    private var explicitlyStopped: Boolean = false

    private var lastPeakTimeMs: Long = 0L
    private var peakCount: Int = 0
    private var lastTriggerTimeMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        deviceHelper = DeviceActionHelper(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_SERVICE) {
            explicitlyStopped = true
            unregisterShakeListener()
            ServiceStatusHolder.setRunning(false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        explicitlyStopped = false

        when (intent?.action) {
            ACTION_TOGGLE_TORCH -> {
                deviceHelper?.toggleFlashlight()
            }
            ACTION_CLOSE_ALL_APPS -> {
                deviceHelper?.closeAllApps(socialMediaOnly = false)
            }
        }

        if (intent != null) {
            if (intent.hasExtra(EXTRA_SHAKE_ENABLED)) {
                shakeEnabled = intent.getBooleanExtra(EXTRA_SHAKE_ENABLED, true)
            }
            if (intent.hasExtra(EXTRA_SHAKE_SENSITIVITY)) {
                shakeSensitivity = intent.getFloatExtra(EXTRA_SHAKE_SENSITIVITY, 0.55f)
            }
        }

        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            ServiceStatusHolder.setRunning(true)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to enter foreground", e)
            ServiceStatusHolder.setRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }

        if (shakeEnabled) {
            registerShakeListener()
        } else {
            unregisterShakeListener()
        }

        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!explicitlyStopped) {
            runCatching {
                val restartIntent = Intent(applicationContext, VoiceAssistantForegroundService::class.java).apply {
                    action = ACTION_START_OR_UPDATE
                    putExtra(EXTRA_SHAKE_ENABLED, shakeEnabled)
                    putExtra(EXTRA_SHAKE_SENSITIVITY, shakeSensitivity)
                }
                val flags = PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
                val restartPending = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    PendingIntent.getForegroundService(applicationContext, 4109, restartIntent, flags)
                } else {
                    PendingIntent.getService(applicationContext, 4109, restartIntent, flags)
                }
                val alarmManager = getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                alarmManager?.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + 500L,
                    restartPending
                )
            }.onFailure {
                Log.w(TAG, "Unable to schedule service keep-alive on task removal", it)
            }
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        unregisterShakeListener()
        deviceHelper?.release()
        deviceHelper = null
        ServiceStatusHolder.setRunning(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onSensorChanged(event: SensorEvent?) {
        if (!shakeEnabled || event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return

        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val gForce = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH

        // Map sensitivity (0.1..1.0) -> gForce threshold (3.2g down to 1.85g)
        val thresholdG = 3.35f - (shakeSensitivity.coerceIn(0.1f, 1.0f) * 1.5f)
        val now = System.currentTimeMillis()

        if (gForce > thresholdG) {
            if (now - lastTriggerTimeMs < 3000L) return

            if (now - lastPeakTimeMs > 650L) {
                peakCount = 0
            }
            lastPeakTimeMs = now
            peakCount += 1

            if (peakCount >= 2) {
                peakCount = 0
                lastTriggerTimeMs = now
                ServiceStatusHolder.recordShakeWake()
                launchQuickListenActivity()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun registerShakeListener() {
        val accel = accelerometer ?: return
        sensorManager?.unregisterListener(this)
        sensorManager?.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI)
    }

    private fun unregisterShakeListener() {
        sensorManager?.unregisterListener(this)
    }

    private fun launchQuickListenActivity() {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            putExtra(EXTRA_QUICK_LISTEN, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching {
            startActivity(launchIntent)
        }.onFailure {
            Log.e(TAG, "Failed to launch MainActivity on shake", it)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val listenIntent = Intent(this, MainActivity::class.java).apply {
            putExtra(EXTRA_QUICK_LISTEN, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val listenPendingIntent = PendingIntent.getActivity(
            this,
            101,
            listenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val torchIntent = Intent(this, VoiceAssistantForegroundService::class.java).apply {
            action = ACTION_TOGGLE_TORCH
        }
        val torchPendingIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(
                this,
                103,
                torchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getService(
                this,
                103,
                torchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val closeAppsIntent = Intent(this, VoiceAssistantForegroundService::class.java).apply {
            action = ACTION_CLOSE_ALL_APPS
        }
        val closeAppsPendingIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(
                this,
                104,
                closeAppsIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getService(
                this,
                104,
                closeAppsIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val bodyText = if (shakeEnabled) {
            getString(R.string.notification_body_shake_on)
        } else {
            getString(R.string.notification_body_shake_off)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(bodyText)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(listenPendingIntent)
            .addAction(
                android.R.drawable.ic_btn_speak_now,
                getString(R.string.notification_action_listen),
                listenPendingIntent
            )
            .addAction(
                android.R.drawable.ic_menu_compass,
                getString(R.string.notification_action_torch),
                torchPendingIntent
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.notification_action_close_apps),
                closeAppsPendingIntent
            )
            .build()
    }
}
