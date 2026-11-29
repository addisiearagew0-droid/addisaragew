package com.example.device

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telephony.SmsManager
import android.util.Log
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.model.DeviceContact
import com.example.model.DeviceStatusSnapshot
import com.example.model.InstalledAppInfo
import com.example.model.SmsMessageItem
import com.example.model.SocialAppEntry
import com.example.util.AmharicTransliterator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "DeviceActionHelper"

class DeviceActionHelper(private val context: Context) {

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val _torchEnabled = MutableStateFlow(false)
    val torchEnabled: StateFlow<Boolean> = _torchEnabled.asStateFlow()

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            _torchEnabled.value = enabled
        }
    }

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                cameraManager?.registerTorchCallback(torchCallback, null)
            }
        }
    }

    fun release() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                cameraManager?.unregisterTorchCallback(torchCallback)
            }
        }
    }

    fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun toggleFlashlight(requestedAction: String? = null): Result<Boolean> {
        val manager = cameraManager
            ?: return Result.failure(IllegalStateException("Camera service unavailable"))

        val cameraId = runCatching {
            manager.cameraIdList.firstOrNull { id ->
                val chars = manager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull() ?: return Result.failure(IllegalStateException("No device flashlight found"))

        val targetState = when (requestedAction?.uppercase(Locale.US)) {
            "ON" -> true
            "OFF" -> false
            else -> !_torchEnabled.value
        }

        return runCatching {
            manager.setTorchMode(cameraId, targetState)
            _torchEnabled.value = targetState
            targetState
        }
    }

    fun findContacts(query: String): List<DeviceContact> {
        if (!hasPermission(Manifest.permission.READ_CONTACTS)) return emptyList()
        val contacts = loadAllContacts()
        if (query.isBlank()) return contacts.take(15)

        val digitsOnly = query.filter { it.isDigit() || it == '+' }
        if (digitsOnly.length >= 4) {
            val digitMatches = contacts.filter {
                it.phoneNumber.filter { ch -> ch.isDigit() || ch == '+' }.contains(digitsOnly)
            }
            if (digitMatches.isNotEmpty()) return digitMatches
        }

        return contacts
            .map { it to AmharicTransliterator.fuzzyScore(query, it.name) }
            .filter { it.second >= 45 }
            .sortedByDescending { it.second }
            .map { it.first }
            .distinctBy { it.phoneNumber }
            .take(5)
    }

    fun loadAllContacts(): List<DeviceContact> {
        if (!hasPermission(Manifest.permission.READ_CONTACTS)) return emptyList()
        val result = mutableListOf<DeviceContact>()
        val seenNumbers = HashSet<String>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIdx) ?: continue
                    val name = cursor.getString(nameIdx)?.trim().orEmpty()
                    val number = cursor.getString(numIdx)?.trim().orEmpty()
                    if (name.isNotEmpty() && number.isNotEmpty() && seenNumbers.add(number)) {
                        result.add(DeviceContact(id = id, name = name, phoneNumber = number))
                    }
                }
            }
        }.onFailure { Log.e(TAG, "Error querying contacts", it) }
        return result
    }

    @SuppressLint("MissingPermission")
    fun placePhoneCall(phoneNumber: String): Result<Boolean> {
        val cleanNumber = phoneNumber.trim()
        if (cleanNumber.isEmpty()) {
            return Result.failure(IllegalArgumentException("Phone number is empty"))
        }
        return runCatching {
            val useDirectCall = hasPermission(Manifest.permission.CALL_PHONE)
            val action = if (useDirectCall) Intent.ACTION_CALL else Intent.ACTION_DIAL
            val intent = Intent(action, Uri.parse("tel:${Uri.encode(cleanNumber)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            useDirectCall
        }
    }

    fun sendSms(phoneNumber: String, message: String): Result<Unit> {
        if (!hasPermission(Manifest.permission.SEND_SMS)) {
            return Result.failure(SecurityException("SEND_SMS permission is required"))
        }
        if (phoneNumber.isBlank() || message.isBlank()) {
            return Result.failure(IllegalArgumentException("Phone number and message cannot be blank"))
        }
        return runCatching {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            } ?: throw IllegalStateException("SmsManager unavailable")

            val parts = smsManager.divideMessage(message)
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(phoneNumber, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(phoneNumber, null, message, null, null)
            }
        }
    }

    fun readLatestSms(limit: Int = 5): Result<List<SmsMessageItem>> {
        if (!hasPermission(Manifest.permission.READ_SMS)) {
            return Result.failure(SecurityException("READ_SMS permission is required"))
        }
        val contactsByNumber = if (hasPermission(Manifest.permission.READ_CONTACTS)) {
            loadAllContacts().associateBy { normalizePhoneSuffix(it.phoneNumber) }
        } else {
            emptyMap()
        }

        return runCatching {
            val items = mutableListOf<SmsMessageItem>()
            val projection = arrayOf(
                Telephony.Sms._ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE
            )
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                while (cursor.moveToNext() && items.size < limit) {
                    val sender = cursor.getString(addrIdx).orEmpty().ifBlank { "Unknown" }
                    val matchedContact = contactsByNumber[normalizePhoneSuffix(sender)]
                    items.add(
                        SmsMessageItem(
                            id = cursor.getLong(idIdx),
                            sender = sender,
                            senderName = matchedContact?.name,
                            body = cursor.getString(bodyIdx).orEmpty(),
                            timestampMillis = cursor.getLong(dateIdx)
                        )
                    )
                }
            }
            items
        }
    }

    fun getInstalledApps(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm).toString().trim()
                if (label.isEmpty()) return@mapNotNull null
                InstalledAppInfo(
                    label = label,
                    packageName = pkg,
                    isSocialMedia = pkg in SocialAppCatalog.allKnownSocialPackages
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun getSocialMediaApps(installedApps: List<InstalledAppInfo> = getInstalledApps()): List<SocialAppEntry> {
        return SocialAppCatalog.buildSocialEntries(installedApps)
    }

    fun launchAppByQuery(appQuery: String): Result<InstalledAppInfo> {
        val apps = getInstalledApps()
        val socialDef = SocialAppCatalog.findSocialDefinition(appQuery)
        if (socialDef != null) {
            val installedSocial = apps.firstOrNull { it.packageName in socialDef.packageNames }
            if (installedSocial != null) {
                return launchApp(installedSocial).map { installedSocial }
            }
            // Fallback to opening official social media web portal if native app is not installed
            return openWebUrl(socialDef.webUrl).map {
                InstalledAppInfo(
                    label = "${socialDef.nameEn} (Web)",
                    packageName = socialDef.packageNames.first(),
                    isSocialMedia = true
                )
            }
        }

        val matched = matchInstalledApp(appQuery, apps)
            ?: return Result.failure(NoSuchElementException("No matching app found for \"$appQuery\""))

        return launchApp(matched).map { matched }
    }

    fun openSocialApp(entry: SocialAppEntry): Result<String> {
        val pkg = entry.installedPackage
        if (pkg != null) {
            val app = InstalledAppInfo(
                label = entry.installedLabel ?: entry.nameEn,
                packageName = pkg,
                isSocialMedia = true
            )
            return launchApp(app).map { app.label }
        }
        return openWebUrl(entry.webUrl).map { "${entry.nameEn} (Web)" }
    }

    fun launchApp(app: InstalledAppInfo): Result<Unit> {
        return runCatching {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(app.packageName)
                ?: throw IllegalStateException("Cannot launch ${app.label}")
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
        }
    }

    fun openWebUrl(url: String): Result<Unit> {
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    data class CloseAppOutcome(
        val appLabel: String,
        val openedForceStopSettings: Boolean
    )

    @SuppressLint("MissingPermission")
    fun closeAppByQuery(
        appQuery: String,
        openForceStopSettings: Boolean = true
    ): Result<CloseAppOutcome> {
        val normalized = appQuery.trim().lowercase()
        if (normalized.contains("selam") ||
            normalized.contains("ሰላም") ||
            normalized.contains("this app") ||
            normalized.contains("assistant")
        ) {
            minimizeToHome()
            return Result.success(
                CloseAppOutcome(
                    appLabel = "Selam Voice (Protected Background App)",
                    openedForceStopSettings = false
                )
            )
        }
        val apps = getInstalledApps()
        val socialDef = SocialAppCatalog.findSocialDefinition(appQuery)
        val matched = if (socialDef != null) {
            apps.firstOrNull { it.packageName in socialDef.packageNames }
        } else {
            null
        } ?: matchInstalledApp(appQuery, apps)

        if (matched == null) {
            return if (appQuery.isBlank()) {
                minimizeToHome()
                Result.success(CloseAppOutcome(appLabel = "Current App", openedForceStopSettings = false))
            } else {
                Result.failure(NoSuchElementException("No installed app matched \"$appQuery\""))
            }
        }

        return closeSpecificApp(
            packageName = matched.packageName,
            label = matched.label,
            openForceStopSettings = openForceStopSettings
        )
    }

    @SuppressLint("MissingPermission")
    fun closeSpecificApp(
        packageName: String,
        label: String,
        openForceStopSettings: Boolean = true
    ): Result<CloseAppOutcome> {
        if (packageName == context.packageName) {
            minimizeToHome()
            return Result.success(
                CloseAppOutcome(
                    appLabel = "Selam Voice (Protected Background App)",
                    openedForceStopSettings = false
                )
            )
        }
        return runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.killBackgroundProcesses(packageName)

            if (openForceStopSettings) {
                val settingsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(settingsIntent)
            } else {
                minimizeToHome()
            }
            CloseAppOutcome(appLabel = label, openedForceStopSettings = openForceStopSettings)
        }
    }

    @SuppressLint("MissingPermission")
    fun closeAllApps(socialMediaOnly: Boolean = false): Int {
        val apps = getInstalledApps().filter { it.packageName != context.packageName }
        val targets = if (socialMediaOnly) {
            apps.filter { it.isSocialMedia }
        } else {
            apps
        }
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        var count = 0
        for (app in targets) {
            runCatching {
                am?.killBackgroundProcesses(app.packageName)
                count++
            }
        }
        minimizeToHome()
        return count
    }

    fun minimizeToHome() {
        runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(homeIntent)
        }
    }

    fun openBatteryOptimizationSettings(): Result<Unit> {
        return runCatching {
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun openAccessibilitySettings(): Result<Unit> {
        return runCatching {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun adjustVolumeOrMedia(action: String): Result<String> {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return Result.failure(IllegalStateException("AudioManager unavailable"))
        val normalized = action.trim().uppercase(Locale.US)
        return runCatching {
            when (normalized) {
                "VOLUME_UP", "UP" -> {
                    audioManager.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_RAISE,
                        AudioManager.FLAG_SHOW_UI
                    )
                    audioManager.adjustStreamVolume(
                        AudioManager.STREAM_RING,
                        AudioManager.ADJUST_RAISE,
                        0
                    )
                    "Volume increased"
                }
                "VOLUME_DOWN", "DOWN" -> {
                    audioManager.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_LOWER,
                        AudioManager.FLAG_SHOW_UI
                    )
                    "Volume decreased"
                }
                "MUTE", "SILENT" -> {
                    audioManager.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_MUTE,
                        AudioManager.FLAG_SHOW_UI
                    )
                    "Audio muted"
                }
                "UNMUTE" -> {
                    audioManager.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_UNMUTE,
                        AudioManager.FLAG_SHOW_UI
                    )
                    "Audio unmuted"
                }
                "PLAY_PAUSE", "PLAY", "PAUSE" -> {
                    dispatchMediaKey(audioManager, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                    "Toggled media playback"
                }
                "NEXT" -> {
                    dispatchMediaKey(audioManager, KeyEvent.KEYCODE_MEDIA_NEXT)
                    "Skipped to next track"
                }
                "PREVIOUS" -> {
                    dispatchMediaKey(audioManager, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                    "Returned to previous track"
                }
                else -> {
                    audioManager.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_SAME,
                        AudioManager.FLAG_SHOW_UI
                    )
                    "Opened volume slider"
                }
            }
        }
    }

    private fun dispatchMediaKey(audioManager: AudioManager, keyCode: Int) {
        val eventTime = SystemClock.uptimeMillis()
        audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
        audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0))
    }

    fun setAlarmOrTimer(hour: Int?, minute: Int?, timerMinutes: Int?): Result<String> {
        return runCatching {
            if (timerMinutes != null && timerMinutes > 0) {
                val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, timerMinutes * 60)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                "Timer set for $timerMinutes minutes"
            } else {
                val safeHour = (hour ?: 7).coerceIn(0, 23)
                val safeMinute = (minute ?: 0).coerceIn(0, 59)
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, safeHour)
                    putExtra(AlarmClock.EXTRA_MINUTES, safeMinute)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                val formatted = String.format(Locale.US, "%02d:%02d", safeHour, safeMinute)
                "Alarm prepared for $formatted"
            }
        }
    }

    fun openSystemSettingPanel(target: String): Result<String> {
        val normalized = target.trim().uppercase(Locale.US)
        return runCatching {
            val intentAction = when (normalized) {
                "WIFI" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Settings.Panel.ACTION_WIFI
                } else {
                    Settings.ACTION_WIFI_SETTINGS
                }
                "INTERNET", "DATA" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Settings.Panel.ACTION_INTERNET_CONNECTIVITY
                } else {
                    Settings.ACTION_WIRELESS_SETTINGS
                }
                "VOLUME", "SOUND" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Settings.Panel.ACTION_VOLUME
                } else {
                    Settings.ACTION_SOUND_SETTINGS
                }
                "BLUETOOTH" -> Settings.ACTION_BLUETOOTH_SETTINGS
                "DISPLAY", "BRIGHTNESS" -> Settings.ACTION_DISPLAY_SETTINGS
                "ACCESSIBILITY" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
                "LOCATION" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
                "CAMERA" -> MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA
                else -> Settings.ACTION_SETTINGS
            }
            val intent = Intent(intentAction).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Opened $normalized settings"
        }
    }

    fun performWebSearch(query: String): Result<String> {
        val clean = query.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Search query is empty"))
        return runCatching {
            val searchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                putExtra("query", clean)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (searchIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(searchIntent)
            } else {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/search?q=${Uri.encode(clean)}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(webIntent)
            }
            "Searched for \"$clean\""
        }
    }

    private fun matchInstalledApp(appQuery: String, apps: List<InstalledAppInfo>): InstalledAppInfo? {
        return apps
            .map { it to AmharicTransliterator.fuzzyScore(appQuery, it.label) }
            .filter { it.second >= 45 }
            .maxByOrNull { it.second }
            ?.first
    }

    fun getDeviceStatusSnapshot(): DeviceStatusSnapshot {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val wifiConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

        val wifiDetails = if (wifiConnected && hasPermission(Manifest.permission.ACCESS_WIFI_STATE)) {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            val linkSpeed = wm?.connectionInfo?.linkSpeed ?: -1
            if (linkSpeed > 0) "Wi-Fi Connected (${linkSpeed} Mbps)" else "Wi-Fi Connected"
        } else if (wifiConnected) {
            "Wi-Fi Connected"
        } else {
            "Wi-Fi Not Connected"
        }

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val dateFormat = SimpleDateFormat("EEE, MMM d • h:mm a", Locale.getDefault())
        return DeviceStatusSnapshot(
            wifiConnected = wifiConnected,
            wifiDetails = wifiDetails,
            batteryPercent = pct,
            isCharging = isCharging,
            torchEnabled = _torchEnabled.value,
            formattedDateTime = dateFormat.format(Date())
        )
    }

    private fun normalizePhoneSuffix(number: String): String {
        val digits = number.filter { it.isDigit() }
        return if (digits.length > 9) digits.takeLast(9) else digits
    }
}
