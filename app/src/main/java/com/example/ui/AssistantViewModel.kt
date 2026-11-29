package com.example.ui

import android.Manifest
import android.app.Application
import android.os.Build
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CommandAnalysisResult
import com.example.data.GeminiAssistantRepository
import com.example.data.GeminiLiveRepository
import com.example.data.SettingsRepository
import com.example.device.DeviceActionHelper
import com.example.device.VoiceInputManager
import com.example.device.VoiceOutputManager
import com.example.device.WavAudioRecorder
import com.example.model.AiSpeedProfile
import com.example.model.AssistantIntentType
import com.example.model.AssistantLanguage
import com.example.model.AssistantSettings
import com.example.model.AssistantTurn
import com.example.model.CreatorSupportInfo
import com.example.model.DeviceContact
import com.example.model.DeviceStatusSnapshot
import com.example.model.EncouragementCatalog
import com.example.model.EncouragementQuote
import com.example.model.InstalledAppInfo
import com.example.model.ListeningMode
import com.example.model.LiveSessionStatus
import com.example.model.ParsedAssistantCommand
import com.example.model.PendingAction
import com.example.model.PermissionStatusItem
import com.example.model.SmsMessageItem
import com.example.model.SocialAppEntry
import com.example.model.VoiceOrbState
import com.example.service.SelamAccessibilityService
import com.example.service.ServiceStatusHolder
import com.example.service.VoiceAssistantForegroundService
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.PublicPreviewAPI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

private const val TAG = "AssistantViewModel"

data class AssistantUiState(
    val settings: AssistantSettings = AssistantSettings(),
    val orbState: VoiceOrbState = VoiceOrbState.IDLE,
    val liveStatus: LiveSessionStatus = LiveSessionStatus.DISCONNECTED,
    val liveUserTranscript: String = "",
    val liveModelTranscript: String = "",
    val audioLevel: Float = 0f,
    val partialTranscript: String = "",
    val turns: List<AssistantTurn> = emptyList(),
    val pendingAction: PendingAction? = null,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val lastLatencyMs: Long? = null,
    val deviceStatus: DeviceStatusSnapshot = DeviceStatusSnapshot(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val socialApps: List<SocialAppEntry> = emptyList(),
    val contacts: List<DeviceContact> = emptyList(),
    val latestSms: List<SmsMessageItem> = emptyList(),
    val serviceRunning: Boolean = false,
    val accessibilityControlEnabled: Boolean = false,
    val permissions: List<PermissionStatusItem> = emptyList(),
    val currentEncouragement: EncouragementQuote = EncouragementCatalog.dailyQuote(),
    val isRefreshingEncouragement: Boolean = false,
    val supportedCreatorUids: Set<String> = emptySet()
)

class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val settingsRepo = SettingsRepository(context)
    private val geminiRepo = GeminiAssistantRepository()
    private val liveRepo = GeminiLiveRepository()
    private val deviceHelper = DeviceActionHelper(context)
    private val voiceOutput = VoiceOutputManager(context)
    private val voiceInput = VoiceInputManager(context)
    private val wavRecorder = WavAudioRecorder(context)

    private var activeListenJob: Job? = null
    private var liveSessionJob: Job? = null

    private val _uiState = MutableStateFlow(AssistantUiState())
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

    init {
        refreshPermissionsAndDevice()

        viewModelScope.launch(Dispatchers.IO) {
            geminiRepo.warmup()
        }

        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
                if (settings.backgroundServiceEnabled) {
                    VoiceAssistantForegroundService.startOrUpdate(
                        context = context,
                        shakeEnabled = settings.shakeToWakeEnabled,
                        sensitivity = settings.shakeSensitivity
                    ).onFailure { err ->
                        Log.w(TAG, "Unable to auto-start background service", err)
                    }
                }
            }
        }

        viewModelScope.launch {
            deviceHelper.torchEnabled.collect { enabled ->
                _uiState.update {
                    it.copy(deviceStatus = it.deviceStatus.copy(torchEnabled = enabled))
                }
            }
        }

        viewModelScope.launch {
            voiceOutput.isSpeaking.collect { speaking ->
                _uiState.update { state ->
                    val nextOrb = when {
                        speaking && state.orbState == VoiceOrbState.IDLE -> VoiceOrbState.SPEAKING
                        !speaking && state.orbState == VoiceOrbState.SPEAKING -> VoiceOrbState.IDLE
                        else -> state.orbState
                    }
                    state.copy(orbState = nextOrb)
                }
            }
        }

        viewModelScope.launch {
            ServiceStatusHolder.isRunning.collect { running ->
                _uiState.update { it.copy(serviceRunning = running) }
            }
        }

        viewModelScope.launch {
            SelamAccessibilityService.isConnected.collect { connected ->
                _uiState.update { it.copy(accessibilityControlEnabled = connected) }
            }
        }

        viewModelScope.launch {
            settingsRepo.supportedCreatorUidsFlow.collect { uids ->
                _uiState.update { it.copy(supportedCreatorUids = uids) }
            }
        }
    }

    fun refreshPermissionsAndDevice() {
        val perms = buildList {
            add(
                PermissionStatusItem(
                    permission = Manifest.permission.RECORD_AUDIO,
                    titleAm = "ማይክሮፎን (Microphone)",
                    titleEn = "Voice listening & Amharic commands",
                    description = "Required for hands-free listening",
                    granted = deviceHelper.hasPermission(Manifest.permission.RECORD_AUDIO)
                )
            )
            add(
                PermissionStatusItem(
                    permission = Manifest.permission.READ_CONTACTS,
                    titleAm = "እውቂያዎች (Contacts)",
                    titleEn = "Look up contacts by Amharic or English name",
                    description = "Used to match names when calling or texting",
                    granted = deviceHelper.hasPermission(Manifest.permission.READ_CONTACTS)
                )
            )
            add(
                PermissionStatusItem(
                    permission = Manifest.permission.CALL_PHONE,
                    titleAm = "ስልክ መደወል (Phone Call)",
                    titleEn = "Place phone calls directly by voice",
                    description = "Falls back to Dialer if not granted",
                    granted = deviceHelper.hasPermission(Manifest.permission.CALL_PHONE)
                )
            )
            add(
                PermissionStatusItem(
                    permission = Manifest.permission.SEND_SMS,
                    titleAm = "መልዕክት መላክ (Send SMS)",
                    titleEn = "Send SMS messages hands-free",
                    description = "Required to send texts via voice",
                    granted = deviceHelper.hasPermission(Manifest.permission.SEND_SMS)
                )
            )
            add(
                PermissionStatusItem(
                    permission = Manifest.permission.READ_SMS,
                    titleAm = "መልዕክት ማንበብ (Read SMS)",
                    titleEn = "Read recent SMS messages aloud",
                    description = "Required to read and summarize inbox",
                    granted = deviceHelper.hasPermission(Manifest.permission.READ_SMS)
                )
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(
                    PermissionStatusItem(
                        permission = Manifest.permission.POST_NOTIFICATIONS,
                        titleAm = "ማሳወቂያ (Notifications)",
                        titleEn = "Persistent Quick-Listen notification",
                        description = "Required on Android 13+ for Quick-Listen bar",
                        granted = deviceHelper.hasPermission(Manifest.permission.POST_NOTIFICATIONS)
                    )
                )
            }
        }

        val status = deviceHelper.getDeviceStatusSnapshot()
        val apps = deviceHelper.getInstalledApps()
        val social = deviceHelper.getSocialMediaApps(apps)
        val contacts = deviceHelper.loadAllContacts()

        _uiState.update {
            it.copy(
                permissions = perms,
                deviceStatus = status,
                installedApps = apps,
                socialApps = social,
                contacts = contacts
            )
        }
    }

    fun startListening(forceMode: ListeningMode? = null) {
        if (!deviceHelper.hasPermission(Manifest.permission.RECORD_AUDIO)) {
            _uiState.update {
                it.copy(
                    errorMessage = "እባክዎ መጀመሪያ የማይክሮፎን ፈቃድ ይስጡ። (Please grant Microphone permission first.)"
                )
            }
            return
        }

        voiceOutput.stop()
        clearMessages()

        val mode = forceMode ?: _uiState.value.settings.listeningMode
        when (mode) {
            ListeningMode.GEMINI_LIVE -> startLiveConversation()
            ListeningMode.SPEECH_RECOGNIZER -> {
                if (voiceInput.isSpeechRecognitionAvailable()) {
                    startSpeechRecognizerFlow()
                } else {
                    startGeminiAudioFlow()
                }
            }
            ListeningMode.GEMINI_AUDIO -> startGeminiAudioFlow()
        }
    }

    fun stopListening() {
        voiceInput.stopSpeechRecognition()
        wavRecorder.stopRecording()
        if (_uiState.value.orbState == VoiceOrbState.LISTENING) {
            _uiState.update { it.copy(orbState = VoiceOrbState.IDLE, audioLevel = 0f) }
        }
    }

    @OptIn(PublicPreviewAPI::class)
    fun startLiveConversation() {
        if (!deviceHelper.hasPermission(Manifest.permission.RECORD_AUDIO)) {
            _uiState.update {
                it.copy(
                    errorMessage = "እባክዎ መጀመሪያ የማይክሮፎን ፈቃድ ይስጡ። (Microphone permission required for Gemini Live.)"
                )
            }
            return
        }

        stopListening()
        voiceOutput.stop()
        clearMessages()

        liveSessionJob?.cancel()
        liveSessionJob = viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    orbState = VoiceOrbState.LIVE_CONNECTING,
                    liveStatus = LiveSessionStatus.CONNECTING,
                    liveUserTranscript = "",
                    liveModelTranscript = "",
                    statusMessage = "ከ Gemini 3.8 Live ጋር በመገናኘት ላይ... (Connecting...)"
                )
            }

            try {
                _uiState.update {
                    it.copy(
                        orbState = VoiceOrbState.LIVE_ACTIVE,
                        liveStatus = LiveSessionStatus.ACTIVE,
                        statusMessage = null
                    )
                }
                liveRepo.startLiveConversation(
                    onToolCall = { call -> handleLiveToolCall(call) },
                    onTranscript = { userText, assistantText ->
                        _uiState.update { state ->
                            state.copy(
                                liveUserTranscript = userText?.let {
                                    (state.liveUserTranscript + " " + it).trim().takeLast(280)
                                } ?: state.liveUserTranscript,
                                liveModelTranscript = assistantText?.let {
                                    (state.liveModelTranscript + " " + it).trim().takeLast(400)
                                } ?: state.liveModelTranscript
                            )
                        }
                    },
                    onSessionEnded = { reason ->
                        _uiState.update {
                            it.copy(
                                orbState = VoiceOrbState.IDLE,
                                liveStatus = LiveSessionStatus.DISCONNECTED,
                                statusMessage = reason
                            )
                        }
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini Live session error", e)
                _uiState.update {
                    it.copy(
                        orbState = VoiceOrbState.IDLE,
                        liveStatus = LiveSessionStatus.DISCONNECTED,
                        statusMessage = null,
                        errorMessage = e.localizedMessage ?: "Gemini Live connection failed."
                    )
                }
            }
        }
    }

    fun stopLiveConversation() {
        val lastUser = _uiState.value.liveUserTranscript
        val lastModel = _uiState.value.liveModelTranscript
        liveSessionJob?.cancel()
        liveSessionJob = null
        viewModelScope.launch(Dispatchers.IO) {
            liveRepo.stopLiveConversation()
            _uiState.update { state ->
                val updatedTurns = if (lastUser.isNotBlank() || lastModel.isNotBlank()) {
                    val liveTurn = AssistantTurn(
                        id = UUID.randomUUID().toString(),
                        userTranscript = lastUser.ifBlank { "Live Voice Session" },
                        amharicReply = lastModel.ifBlank { "የቀጥታ ውይይቱ ተጠናቋል።" },
                        englishSubtitle = "Gemini 3.8 Live Conversation",
                        intentType = AssistantIntentType.CONVERSATION,
                        actionSummary = "Live Audio",
                        modelUsed = "gemini-3.8-live"
                    )
                    listOf(liveTurn) + state.turns.take(19)
                } else {
                    state.turns
                }
                state.copy(
                    orbState = VoiceOrbState.IDLE,
                    liveStatus = LiveSessionStatus.DISCONNECTED,
                    liveUserTranscript = "",
                    liveModelTranscript = "",
                    turns = updatedTurns,
                    statusMessage = "የቀጥታ ውይይት ቆሟል። (Live session ended.)"
                )
            }
        }
    }

    @OptIn(PublicPreviewAPI::class)
    private fun handleLiveToolCall(call: FunctionCallPart): JsonObject {
        return when (call.name) {
            "toggle_flashlight" -> {
                val action = liveRepo.stringArg(call, "action").ifBlank { "TOGGLE" }
                val res = deviceHelper.toggleFlashlight(action)
                val isOn = res.getOrNull()
                if (isOn != null) {
                    _uiState.update { it.copy(deviceStatus = it.deviceStatus.copy(torchEnabled = isOn)) }
                    buildJsonObject {
                        put("status", "ok")
                        put("flashlightOn", isOn)
                    }
                } else {
                    buildJsonObject {
                        put("status", "error")
                        put("message", res.exceptionOrNull()?.localizedMessage ?: "Flashlight unavailable")
                    }
                }
            }

            "get_device_status" -> {
                val snap = deviceHelper.getDeviceStatusSnapshot()
                _uiState.update { it.copy(deviceStatus = snap) }
                buildJsonObject {
                    put("wifiConnected", snap.wifiConnected)
                    put("wifiDetails", snap.wifiDetails)
                    put("batteryPercent", snap.batteryPercent)
                    put("isCharging", snap.isCharging)
                    put("flashlightOn", snap.torchEnabled)
                    put("dateTime", snap.formattedDateTime)
                }
            }

            "read_latest_sms" -> {
                val smsRes = deviceHelper.readLatestSms(limit = 3)
                val list = smsRes.getOrNull()
                if (list == null) {
                    buildJsonObject {
                        put("status", "error")
                        put("message", smsRes.exceptionOrNull()?.localizedMessage ?: "READ_SMS permission required")
                    }
                } else {
                    _uiState.update { it.copy(latestSms = list) }
                    val summaryText = if (list.isEmpty()) {
                        "No recent SMS messages."
                    } else {
                        list.joinToString(" | ") { "${it.senderName ?: it.sender}: ${it.body}" }
                    }
                    buildJsonObject {
                        put("status", "ok")
                        put("count", list.size)
                        put("messages", summaryText)
                    }
                }
            }

            "open_app" -> {
                val appName = liveRepo.stringArg(call, "appName")
                deviceHelper.launchAppByQuery(appName).fold(
                    onSuccess = { app ->
                        buildJsonObject {
                            put("status", "ok")
                            put("openedApp", app.label)
                        }
                    },
                    onFailure = { err ->
                        buildJsonObject {
                            put("status", "not_found")
                            put("message", err.localizedMessage ?: "App not found")
                        }
                    }
                )
            }

            "close_app" -> {
                val appName = liveRepo.stringArg(call, "appName")
                deviceHelper.closeAppByQuery(appName, openForceStopSettings = true).fold(
                    onSuccess = { outcome ->
                        buildJsonObject {
                            put("status", "ok")
                            put("closedApp", outcome.appLabel)
                            put("openedForceStopSettings", outcome.openedForceStopSettings)
                        }
                    },
                    onFailure = { err ->
                        buildJsonObject {
                            put("status", "not_found")
                            put("message", err.localizedMessage ?: "App not found")
                        }
                    }
                )
            }

            "close_all_apps" -> {
                val socialOnly = liveRepo.booleanArg(call, "socialMediaOnly", default = false)
                val count = deviceHelper.closeAllApps(socialMediaOnly = socialOnly)
                buildJsonObject {
                    put("status", "ok")
                    put("closedCount", count)
                    put("socialMediaOnly", socialOnly)
                    put("minimizedToHome", true)
                }
            }

            "call_contact" -> {
                val query = liveRepo.stringArg(call, "contactQuery")
                val matches = resolveContactMatches(query)
                when {
                    matches.isEmpty() -> buildJsonObject {
                        put("status", "not_found")
                        put("message", "No contact matched $query")
                    }
                    matches.size == 1 -> {
                        val target = matches.first()
                        if (_uiState.value.settings.confirmSensitiveActions) {
                            _uiState.update {
                                it.copy(pendingAction = PendingAction.ConfirmCall(target.name, target.phoneNumber))
                            }
                            buildJsonObject {
                                put("status", "awaiting_confirmation")
                                put("contactName", target.name)
                                put("phoneNumber", target.phoneNumber)
                            }
                        } else {
                            deviceHelper.placePhoneCall(target.phoneNumber)
                            buildJsonObject {
                                put("status", "calling")
                                put("contactName", target.name)
                            }
                        }
                    }
                    else -> {
                        _uiState.update {
                            it.copy(
                                pendingAction = PendingAction.ChooseContact(
                                    actionForSms = false,
                                    smsBody = null,
                                    candidates = matches
                                )
                            )
                        }
                        buildJsonObject {
                            put("status", "multiple_matches")
                            put("count", matches.size)
                        }
                    }
                }
            }

            "send_sms" -> {
                val query = liveRepo.stringArg(call, "contactQuery")
                val body = liveRepo.stringArg(call, "messageBody")
                val matches = resolveContactMatches(query)
                when {
                    matches.isEmpty() -> buildJsonObject {
                        put("status", "not_found")
                        put("message", "No contact matched $query")
                    }
                    body.isBlank() -> buildJsonObject {
                        put("status", "missing_body")
                        put("message", "Message text is required")
                    }
                    matches.size == 1 -> {
                        val target = matches.first()
                        if (_uiState.value.settings.confirmSensitiveActions) {
                            _uiState.update {
                                it.copy(pendingAction = PendingAction.ConfirmSms(target.name, target.phoneNumber, body))
                            }
                            buildJsonObject {
                                put("status", "awaiting_confirmation")
                                put("contactName", target.name)
                            }
                        } else {
                            deviceHelper.sendSms(target.phoneNumber, body)
                            buildJsonObject {
                                put("status", "sent")
                                put("contactName", target.name)
                            }
                        }
                    }
                    else -> {
                        _uiState.update {
                            it.copy(
                                pendingAction = PendingAction.ChooseContact(
                                    actionForSms = true,
                                    smsBody = body,
                                    candidates = matches
                                )
                            )
                        }
                        buildJsonObject {
                            put("status", "multiple_matches")
                            put("count", matches.size)
                        }
                    }
                }
            }

            "get_encouragement" -> {
                val next = EncouragementCatalog.nextQuote(_uiState.value.currentEncouragement.messageAm)
                _uiState.update { it.copy(currentEncouragement = next) }
                buildJsonObject {
                    put("status", "ok")
                    put("messageAm", next.messageAm)
                    put("messageEn", next.messageEn)
                }
            }

            "phone_navigation" -> {
                val action = liveRepo.stringArg(call, "action").ifBlank { "HOME" }
                val a11y = SelamAccessibilityService.current()
                when {
                    action.equals("HOME", ignoreCase = true) -> {
                        if (a11y != null) a11y.performNavigationAction("HOME") else deviceHelper.minimizeToHome()
                        buildJsonObject { put("status", "ok"); put("action", "HOME") }
                    }
                    a11y == null -> {
                        buildJsonObject {
                            put("status", "accessibility_required")
                            put("message", "Enable Selam Full Voice Control in Android Accessibility Settings to control other screens by voice.")
                        }
                    }
                    action.equals("READ_SCREEN", ignoreCase = true) -> {
                        val items = a11y.readVisibleScreenText()
                        buildJsonObject {
                            put("status", "ok")
                            put("screenText", items.joinToString(" | ").ifBlank { "No readable text found." })
                        }
                    }
                    else -> {
                        val ok = a11y.performNavigationAction(action)
                        buildJsonObject {
                            put("status", if (ok) "ok" else "failed")
                            put("action", action)
                        }
                    }
                }
            }

            "tap_screen_text" -> {
                val target = liveRepo.stringArg(call, "targetText")
                val a11y = SelamAccessibilityService.current()
                if (a11y == null) {
                    buildJsonObject {
                        put("status", "accessibility_required")
                        put("message", "Enable Selam Full Voice Control in Android Accessibility Settings to tap items by voice.")
                    }
                } else {
                    val tapped = a11y.tapElementByText(target)
                    buildJsonObject {
                        put("status", if (tapped) "ok" else "not_found")
                        put("targetText", target)
                    }
                }
            }

            "control_volume_media" -> {
                val action = liveRepo.stringArg(call, "action").ifBlank { "VOLUME_UP" }
                deviceHelper.adjustVolumeOrMedia(action).fold(
                    onSuccess = { msg -> buildJsonObject { put("status", "ok"); put("message", msg) } },
                    onFailure = { err -> buildJsonObject { put("status", "error"); put("message", err.localizedMessage ?: "Audio control failed") } }
                )
            }

            "set_alarm_or_timer" -> {
                val hour = liveRepo.intArg(call, "hour")
                val minute = liveRepo.intArg(call, "minute")
                val timerMin = liveRepo.intArg(call, "timerMinutes")
                deviceHelper.setAlarmOrTimer(hour, minute, timerMin).fold(
                    onSuccess = { msg -> buildJsonObject { put("status", "ok"); put("message", msg) } },
                    onFailure = { err -> buildJsonObject { put("status", "error"); put("message", err.localizedMessage ?: "Clock unavailable") } }
                )
            }

            "open_system_panel" -> {
                val target = liveRepo.stringArg(call, "target").ifBlank { "GENERAL" }
                deviceHelper.openSystemSettingPanel(target).fold(
                    onSuccess = { msg -> buildJsonObject { put("status", "ok"); put("message", msg) } },
                    onFailure = { err -> buildJsonObject { put("status", "error"); put("message", err.localizedMessage ?: "Panel unavailable") } }
                )
            }

            "web_search" -> {
                val query = liveRepo.stringArg(call, "query")
                deviceHelper.performWebSearch(query).fold(
                    onSuccess = { msg -> buildJsonObject { put("status", "ok"); put("message", msg) } },
                    onFailure = { err -> buildJsonObject { put("status", "error"); put("message", err.localizedMessage ?: "Search unavailable") } }
                )
            }

            "get_creator_support_info" -> {
                buildJsonObject {
                    put("status", "ok")
                    put("creatorAm", CreatorSupportInfo.CREATOR_NAME_AM)
                    put("creatorEn", CreatorSupportInfo.CREATOR_NAME_EN)
                    put("telebirr", CreatorSupportInfo.TELEBIRR_NUMBER)
                    put("cbe", CreatorSupportInfo.CBE_ACCOUNT)
                    put("abyssinia", CreatorSupportInfo.ABYSSINIA_ACCOUNT)
                }
            }

            else -> buildJsonObject {
                put("status", "unsupported_tool")
            }
        }
    }

    private fun startSpeechRecognizerFlow() {
        val langTag = when (_uiState.value.settings.preferredLanguage) {
            AssistantLanguage.AMHARIC -> "am-ET"
            AssistantLanguage.BILINGUAL -> "am-ET"
            AssistantLanguage.ENGLISH -> "en-US"
        }

        _uiState.update {
            it.copy(
                orbState = VoiceOrbState.LISTENING,
                partialTranscript = "",
                audioLevel = 0.1f
            )
        }

        voiceInput.startSpeechRecognition(
            languageTag = langTag,
            onRmsChanged = { rms ->
                _uiState.update { it.copy(audioLevel = rms) }
            },
            onPartialResult = { partial ->
                _uiState.update { it.copy(partialTranscript = partial) }
            },
            onFinalResult = { finalText ->
                _uiState.update { it.copy(partialTranscript = finalText, audioLevel = 0f) }
                submitTextCommand(finalText)
            },
            onError = { message, code ->
                Log.w(TAG, "SpeechRecognizer error ($code): $message")
                if (code == android.speech.SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                    code == android.speech.SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
                ) {
                    _uiState.update {
                        it.copy(
                            orbState = VoiceOrbState.IDLE,
                            audioLevel = 0f,
                            statusMessage = "Switching to Gemini Direct Audio AI for Amharic speech..."
                        )
                    }
                    startGeminiAudioFlow()
                } else {
                    _uiState.update {
                        it.copy(
                            orbState = VoiceOrbState.IDLE,
                            audioLevel = 0f,
                            errorMessage = message
                        )
                    }
                }
            }
        )
    }

    private fun startGeminiAudioFlow() {
        activeListenJob?.cancel()
        activeListenJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    orbState = VoiceOrbState.LISTENING,
                    partialTranscript = "በቀጥታ አማርኛ በማዳመጥ ላይ... (Listening with auto-stop...)",
                    audioLevel = 0.15f
                )
            }

            val audioResult = wavRecorder.recordUntilStopped(
                maxDurationMs = 8_000L,
                autoStopOnSilence = _uiState.value.settings.autoStopOnSilence,
                onAmplitude = { amp ->
                    _uiState.update { it.copy(audioLevel = amp) }
                }
            )

            audioResult.onFailure { err ->
                _uiState.update {
                    it.copy(
                        orbState = VoiceOrbState.IDLE,
                        audioLevel = 0f,
                        partialTranscript = "",
                        errorMessage = err.localizedMessage ?: "Audio capture failed."
                    )
                }
                return@launch
            }

            val wavBytes = audioResult.getOrThrow()
            _uiState.update {
                it.copy(
                    orbState = VoiceOrbState.THINKING,
                    audioLevel = 0f,
                    partialTranscript = "ፈጣን Gemini AI ትንተና..."
                )
            }

            try {
                val status = deviceHelper.getDeviceStatusSnapshot()
                val appLabels = _uiState.value.installedApps.map { it.label }
                val analysis = geminiRepo.understandAudioCommand(
                    wavBytes = wavBytes,
                    deviceStatus = status,
                    installedAppsSample = appLabels,
                    language = _uiState.value.settings.preferredLanguage,
                    speedProfile = _uiState.value.settings.aiSpeedProfile
                )
                executeParsedCommand(
                    userTranscript = analysis.inferredTranscript ?: "Voice command",
                    analysis = analysis,
                    snapshot = status
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini audio processing failed", e)
                _uiState.update {
                    it.copy(
                        orbState = VoiceOrbState.IDLE,
                        partialTranscript = "",
                        errorMessage = e.localizedMessage ?: "Failed to process voice audio with Gemini."
                    )
                }
            }
        }
    }

    fun submitTextCommand(commandText: String) {
        val trimmed = commandText.trim()
        if (trimmed.isEmpty()) return

        if (_uiState.value.liveStatus == LiveSessionStatus.ACTIVE) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching {
                    liveRepo.sendTextToLiveSession(trimmed)
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(errorMessage = err.localizedMessage ?: "Failed to send text to Live session.")
                    }
                }
            }
            return
        }

        clearMessages()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    orbState = VoiceOrbState.THINKING,
                    partialTranscript = trimmed
                )
            }

            try {
                val status = deviceHelper.getDeviceStatusSnapshot()
                val appLabels = _uiState.value.installedApps.map { it.label }
                val analysis = geminiRepo.understandTextCommand(
                    userInput = trimmed,
                    deviceStatus = status,
                    installedAppsSample = appLabels,
                    language = _uiState.value.settings.preferredLanguage,
                    speedProfile = _uiState.value.settings.aiSpeedProfile
                )
                executeParsedCommand(trimmed, analysis, status)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini text command failed", e)
                _uiState.update {
                    it.copy(
                        orbState = VoiceOrbState.IDLE,
                        partialTranscript = "",
                        errorMessage = e.localizedMessage ?: "Failed to understand command."
                    )
                }
            }
        }
    }

    private suspend fun executeParsedCommand(
        userTranscript: String,
        analysis: CommandAnalysisResult,
        snapshot: DeviceStatusSnapshot
    ) {
        val parsed: ParsedAssistantCommand = analysis.command
        var replyAm = parsed.amharicReply
        var subtitleEn = parsed.englishSubtitle
        var actionSummary: String? = null
        var smsList: List<SmsMessageItem> = emptyList()
        var pending: PendingAction? = null

        when (parsed.intentType) {
            AssistantIntentType.TOGGLE_FLASHLIGHT -> {
                deviceHelper.toggleFlashlight(parsed.flashlightAction).fold(
                    onSuccess = { isOn ->
                        replyAm = if (isOn) "የስልኩ ባትሪ መብራት በርቷል።" else "የስልኩ ባትሪ መብራት ጠፍቷል።"
                        subtitleEn = if (isOn) "Flashlight turned ON." else "Flashlight turned OFF."
                        actionSummary = subtitleEn
                    },
                    onFailure = { err ->
                        replyAm = "የስልኩን ባትሪ መቆጣጠር አልተቻለም።"
                        subtitleEn = err.localizedMessage ?: "Flashlight unavailable."
                        actionSummary = subtitleEn
                    }
                )
            }

            AssistantIntentType.CHECK_WIFI -> {
                replyAm = if (snapshot.wifiConnected) {
                    "ዋይፋይ ተገናኝቷል። ${snapshot.wifiDetails}"
                } else {
                    "ዋይፋይ አልተገናኘም።"
                }
                subtitleEn = snapshot.wifiDetails
                actionSummary = snapshot.wifiDetails
            }

            AssistantIntentType.CHECK_BATTERY -> {
                val pct = snapshot.batteryPercent
                replyAm = if (pct >= 0) {
                    val chargingText = if (snapshot.isCharging) "እና ቻርጅ እየሞላ ነው" else ""
                    "የባትሪው መጠን $pct ፐርሰንት ነው $chargingText።".trim()
                } else {
                    "የባትሪውን ሁኔታ ማንበብ አልተቻለም።"
                }
                subtitleEn = if (pct >= 0) {
                    "Battery: $pct%${if (snapshot.isCharging) " (Charging)" else ""}"
                } else {
                    "Battery status unavailable"
                }
                actionSummary = subtitleEn
            }

            AssistantIntentType.CHECK_TIME_DATE -> {
                actionSummary = snapshot.formattedDateTime
            }

            AssistantIntentType.READ_SMS -> {
                deviceHelper.readLatestSms(limit = 5).fold(
                    onSuccess = { messages ->
                        smsList = messages
                        _uiState.update { it.copy(latestSms = messages) }
                        if (messages.isEmpty()) {
                            replyAm = "በቅርብ ጊዜ የመጣ የጽሑፍ መልዕክት የለም።"
                            subtitleEn = "No recent SMS messages found."
                            actionSummary = "Inbox empty"
                        } else {
                            val (amSummary, enSummary) = geminiRepo.summarizeSmsMessages(messages)
                            replyAm = amSummary
                            subtitleEn = enSummary
                            actionSummary = "Read ${messages.size} SMS messages"
                        }
                    },
                    onFailure = { err ->
                        replyAm = "መልዕክቶችን ለማንበብ የSMS ፈቃድ ያስፈልጋል።"
                        subtitleEn = err.localizedMessage ?: "READ_SMS permission required."
                        actionSummary = "Permission required"
                    }
                )
            }

            AssistantIntentType.OPEN_APP -> {
                val query = parsed.appNameQuery.orEmpty()
                if (query.isBlank()) {
                    replyAm = "የትኛውን መተግበሪያ መክፈት ይፈልጋሉ?"
                    subtitleEn = "Which app would you like to open?"
                } else {
                    deviceHelper.launchAppByQuery(query).fold(
                        onSuccess = { app ->
                            replyAm = "${app.label} እየተከፈተ ነው።"
                            subtitleEn = "Opening ${app.label}..."
                            actionSummary = "Opened ${app.label}"
                        },
                        onFailure = {
                            replyAm = "\"$query\" የተባለ መተግበሪያ አልተገኘም።"
                            subtitleEn = "Could not find installed app \"$query\"."
                            actionSummary = "App not found"
                        }
                    )
                }
            }

            AssistantIntentType.CLOSE_APP -> {
                val query = parsed.appNameQuery.orEmpty()
                deviceHelper.closeAppByQuery(query, openForceStopSettings = true).fold(
                    onSuccess = { outcome ->
                        if (outcome.openedForceStopSettings) {
                            replyAm = "የ${outcome.appLabel} ዳራ ሂደቶች ተቋርጠዋል። ሙሉ በሙሉ ለመዝጋት የመተግበሪያ ቅንብሩ ላይ Force Stop ይንኩ።"
                            subtitleEn = "Stopped background processes for ${outcome.appLabel} & opened App Info for Force Stop."
                            actionSummary = "Close ${outcome.appLabel}"
                        } else if (outcome.appLabel.contains("Selam Voice")) {
                            replyAm = "ሰላም ድምፅ አይዘጋም፤ በጀርባ ክፍት ሆኖ መስራቱን ይቀጥላል።"
                            subtitleEn = "Selam Voice stays running in the background and does not close."
                            actionSummary = "Background Active"
                        } else {
                            replyAm = "ወደ መነሻ ገጽ ተመልሷል።"
                            subtitleEn = "Minimized active screen to Home."
                            actionSummary = "Minimized to Home"
                        }
                    },
                    onFailure = {
                        replyAm = "\"$query\" የተባለ መተግበሪያ አልተጫነም።"
                        subtitleEn = "Installed app \"$query\" was not found to close."
                        actionSummary = "App not found"
                    }
                )
            }

            AssistantIntentType.CLOSE_ALL_APPS -> {
                val socialOnly = parsed.appNameQuery?.contains("social", ignoreCase = true) == true ||
                    userTranscript.contains("social", ignoreCase = true) ||
                    userTranscript.contains("ማህበራዊ")
                val count = deviceHelper.closeAllApps(socialMediaOnly = socialOnly)
                if (socialOnly) {
                    replyAm = "የ$count ማህበራዊ ሚዲያ መተግበሪያዎች ተቋርጠዋል፤ ሰላም ድምፅ ግን በጀርባ ክፍት ሆኖ ይቀጥላል።"
                    subtitleEn = "Stopped $count social media apps; Selam Voice keeps running in background."
                    actionSummary = "Closed $count social apps"
                } else {
                    replyAm = "የ$count የሞባይል መተግበሪያዎች ተቋርጠዋል፤ ሰላም ድምፅ ግን በጀርባ ክፍት ሆኖ ይቀጥላል።"
                    subtitleEn = "Stopped $count mobile apps; Selam Voice keeps running in background."
                    actionSummary = "Closed $count apps"
                }
            }

            AssistantIntentType.CALL_CONTACT -> {
                val query = parsed.contactQuery.orEmpty()
                val matches = resolveContactMatches(query)
                when {
                    matches.isEmpty() -> {
                        replyAm = if (deviceHelper.hasPermission(Manifest.permission.READ_CONTACTS)) {
                            "\"$query\" በእውቂያዎች ውስጥ አልተገኘም።"
                        } else {
                            "እውቂያዎችን ለመፈለግ የContacts ፈቃድ ያስፈልጋል።"
                        }
                        subtitleEn = "Contact \"$query\" not found."
                    }
                    matches.size == 1 -> {
                        val target = matches.first()
                        if (_uiState.value.settings.confirmSensitiveActions) {
                            pending = PendingAction.ConfirmCall(target.name, target.phoneNumber)
                            replyAm = "ወደ ${target.name} (${target.phoneNumber}) ልደውል? እባክዎ ያረጋግጡ።"
                            subtitleEn = "Confirm calling ${target.name}?"
                            actionSummary = "Awaiting confirmation"
                        } else {
                            val direct = deviceHelper.placePhoneCall(target.phoneNumber).getOrDefault(false)
                            replyAm = "ወደ ${target.name} እየተደወለ ነው።"
                            subtitleEn = if (direct) "Calling ${target.name}..." else "Opening dialer for ${target.name}..."
                            actionSummary = subtitleEn
                        }
                    }
                    else -> {
                        pending = PendingAction.ChooseContact(
                            actionForSms = false,
                            smsBody = null,
                            candidates = matches
                        )
                        replyAm = "ከ ${matches.size} እውቂያዎች መካከል አንዱን ይምረጡ።"
                        subtitleEn = "Multiple contacts matched. Please choose one."
                        actionSummary = "Choose contact"
                    }
                }
            }

            AssistantIntentType.SEND_SMS -> {
                val query = parsed.contactQuery.orEmpty()
                val msgBody = parsed.smsBody.orEmpty()
                val matches = resolveContactMatches(query)
                when {
                    matches.isEmpty() -> {
                        replyAm = "\"$query\" በእውቂያዎች ውስጥ አልተገኘም።"
                        subtitleEn = "Recipient \"$query\" not found."
                    }
                    msgBody.isBlank() -> {
                        replyAm = "ምን የሚል መልዕክት ልላክ?"
                        subtitleEn = "Please include the message text to send."
                    }
                    matches.size == 1 -> {
                        val target = matches.first()
                        if (_uiState.value.settings.confirmSensitiveActions) {
                            pending = PendingAction.ConfirmSms(target.name, target.phoneNumber, msgBody)
                            replyAm = "ለ${target.name} \"$msgBody\" የሚል መልዕክት ልላክ? ያረጋግጡ።"
                            subtitleEn = "Confirm sending SMS to ${target.name}?"
                            actionSummary = "Awaiting SMS confirmation"
                        } else {
                            deviceHelper.sendSms(target.phoneNumber, msgBody).fold(
                                onSuccess = {
                                    replyAm = "መልዕክቱ ለ${target.name} ተልኳል።"
                                    subtitleEn = "SMS sent to ${target.name}."
                                    actionSummary = subtitleEn
                                },
                                onFailure = { err ->
                                    replyAm = "መልዕክቱን መላክ አልተቻለም።"
                                    subtitleEn = err.localizedMessage ?: "Failed to send SMS."
                                    actionSummary = subtitleEn
                                }
                            )
                        }
                    }
                    else -> {
                        pending = PendingAction.ChooseContact(
                            actionForSms = true,
                            smsBody = msgBody,
                            candidates = matches
                        )
                        replyAm = "መልዕክቱን ለማን መላክ ይፈልጋሉ? ይምረጡ።"
                        subtitleEn = "Select recipient for SMS."
                        actionSummary = "Choose recipient"
                    }
                }
            }

            AssistantIntentType.DEVICE_NAVIGATION -> {
                val navAction = parsed.navigationAction?.uppercase() ?: "HOME"
                val a11y = SelamAccessibilityService.current()
                when {
                    navAction == "HOME" -> {
                        if (a11y != null) a11y.performNavigationAction("HOME") else deviceHelper.minimizeToHome()
                        replyAm = "ወደ ስልኩ መነሻ ገጽ ተመልሷል።"
                        subtitleEn = "Returned to Home screen."
                        actionSummary = "Home"
                    }
                    a11y == null -> {
                        deviceHelper.openAccessibilitySettings()
                        replyAm = "ሙሉ ስልክዎን በድምፅ ለመቆጣጠር በAccessibility Settings ውስጥ \"Selam Full Voice Control\" የሚለውን ያብሩ።"
                        subtitleEn = "Enable Selam Full Voice Control in Accessibility Settings."
                        actionSummary = "Enable Voice Control"
                    }
                    navAction == "READ_SCREEN" -> {
                        val texts = a11y.readVisibleScreenText()
                        if (texts.isEmpty()) {
                            replyAm = "በዚህ ስክሪን ላይ የሚነበብ ጽሑፍ አልተገኘም።"
                            subtitleEn = "No readable screen text found."
                        } else {
                            val joined = texts.joinToString(" • ")
                            replyAm = "በስክሪኑ ላይ ያለው፦ $joined"
                            subtitleEn = "Screen content: $joined"
                        }
                        actionSummary = "Read Screen"
                    }
                    else -> {
                        val ok = a11y.performNavigationAction(navAction)
                        if (ok) {
                            actionSummary = navAction.lowercase().replace('_', ' ')
                        } else {
                            replyAm = "ይህን የስክሪን ትዕዛዝ መፈጸም አልተቻለም።"
                            subtitleEn = "Could not perform $navAction."
                        }
                    }
                }
            }

            AssistantIntentType.TAP_SCREEN_ELEMENT -> {
                val target = parsed.screenTargetText.orEmpty()
                val a11y = SelamAccessibilityService.current()
                when {
                    target.isBlank() -> {
                        replyAm = "በስክሪኑ ላይ የትኛውን ቁልፍ ልንካ?"
                        subtitleEn = "Which screen item should I tap?"
                    }
                    a11y == null -> {
                        deviceHelper.openAccessibilitySettings()
                        replyAm = "ቁልፎችን በድምፅ ለመንካት በAccessibility Settings ውስጥ Selam Full Voice Control ያብሩ።"
                        subtitleEn = "Enable Selam Full Voice Control to tap items by voice."
                        actionSummary = "Enable Voice Control"
                    }
                    else -> {
                        val tapped = a11y.tapElementByText(target)
                        if (tapped) {
                            replyAm = "\"$target\" ተነክቷል።"
                            subtitleEn = "Tapped \"$target\"."
                            actionSummary = "Tapped $target"
                        } else {
                            replyAm = "በስክሪኑ ላይ \"$target\" አልተገኘም።"
                            subtitleEn = "\"$target\" was not found on the current screen."
                            actionSummary = "Not found"
                        }
                    }
                }
            }

            AssistantIntentType.VOLUME_MEDIA_CONTROL -> {
                val act = parsed.mediaAction ?: "VOLUME_UP"
                deviceHelper.adjustVolumeOrMedia(act).fold(
                    onSuccess = { msg ->
                        actionSummary = msg
                    },
                    onFailure = { err ->
                        replyAm = "የድምፅ መቆጣጠሪያው አልሰራም።"
                        subtitleEn = err.localizedMessage ?: "Audio control unavailable."
                    }
                )
            }

            AssistantIntentType.SET_ALARM_TIMER -> {
                deviceHelper.setAlarmOrTimer(
                    hour = parsed.alarmHour,
                    minute = parsed.alarmMinute,
                    timerMinutes = parsed.timerMinutes
                ).fold(
                    onSuccess = { msg ->
                        actionSummary = msg
                    },
                    onFailure = { err ->
                        replyAm = "የማንቂያ ሰዓቱን መክፈት አልተቻለም።"
                        subtitleEn = err.localizedMessage ?: "Alarm app unavailable."
                    }
                )
            }

            AssistantIntentType.SYSTEM_SETTINGS -> {
                val target = parsed.systemSettingTarget ?: "GENERAL"
                deviceHelper.openSystemSettingPanel(target).fold(
                    onSuccess = { msg ->
                        actionSummary = msg
                    },
                    onFailure = { err ->
                        replyAm = "ቅንብሩን መክፈት አልተቻለም።"
                        subtitleEn = err.localizedMessage ?: "Settings unavailable."
                    }
                )
            }

            AssistantIntentType.WEB_SEARCH -> {
                val q = parsed.searchQuery.orEmpty()
                deviceHelper.performWebSearch(q).fold(
                    onSuccess = { msg ->
                        actionSummary = msg
                    },
                    onFailure = { err ->
                        replyAm = "መፈለግ አልተቻለም።"
                        subtitleEn = err.localizedMessage ?: "Search unavailable."
                    }
                )
            }

            AssistantIntentType.ENCOURAGEMENT -> {
                val boost = EncouragementQuote(
                    messageAm = replyAm,
                    messageEn = subtitleEn,
                    categoryAm = "✨ የድምፅ ማበረታቻ • Voice Boost",
                    isAiGenerated = true
                )
                _uiState.update { it.copy(currentEncouragement = boost) }
                actionSummary = "ማበረታቻ • Encouragement"
            }

            AssistantIntentType.CREATOR_SUPPORT -> {
                replyAm = CreatorSupportInfo.spokenAmharicSummary()
                subtitleEn = CreatorSupportInfo.englishSummary()
                actionSummary = "አዘጋጅ: ${CreatorSupportInfo.CREATOR_NAME_AM}"
            }

            AssistantIntentType.CONVERSATION,
            AssistantIntentType.HELP -> Unit
        }

        val turn = AssistantTurn(
            id = UUID.randomUUID().toString(),
            userTranscript = userTranscript,
            amharicReply = replyAm,
            englishSubtitle = subtitleEn,
            intentType = parsed.intentType,
            actionSummary = actionSummary,
            smsMessages = smsList,
            responseLatencyMs = analysis.latencyMs,
            modelUsed = analysis.modelId
        )

        _uiState.update {
            it.copy(
                orbState = VoiceOrbState.IDLE,
                partialTranscript = "",
                lastLatencyMs = analysis.latencyMs,
                turns = listOf(turn) + it.turns.take(19),
                pendingAction = pending,
                deviceStatus = deviceHelper.getDeviceStatusSnapshot()
            )
        }

        if (_uiState.value.settings.voiceFeedbackEnabled) {
            voiceOutput.speak(
                amharicText = replyAm,
                englishFallback = subtitleEn,
                speechRate = _uiState.value.settings.speechRate
            )
        }
    }

    private fun resolveContactMatches(query: String): List<DeviceContact> {
        if (query.isBlank()) return emptyList()
        val digitsOnly = query.filter { it.isDigit() || it == '+' }
        if (digitsOnly.length >= 6 && query.none { it.isLetter() }) {
            return listOf(DeviceContact(id = digitsOnly, name = digitsOnly, phoneNumber = digitsOnly))
        }
        return deviceHelper.findContacts(query)
    }

    fun confirmPendingAction() {
        val pending = _uiState.value.pendingAction ?: return
        when (pending) {
            is PendingAction.ConfirmCall -> {
                val direct = deviceHelper.placePhoneCall(pending.phoneNumber).getOrDefault(false)
                val am = "ወደ ${pending.contactName} እየተደወለ ነው።"
                val en = if (direct) "Calling ${pending.contactName}..." else "Opening dialer for ${pending.contactName}..."
                appendSystemTurn("Confirm call: ${pending.contactName}", am, en, AssistantIntentType.CALL_CONTACT)
            }

            is PendingAction.ConfirmSms -> {
                deviceHelper.sendSms(pending.phoneNumber, pending.messageBody).fold(
                    onSuccess = {
                        val am = "መልዕክቱ ለ${pending.contactName} ተልኳል።"
                        val en = "SMS sent to ${pending.contactName}."
                        appendSystemTurn("Confirm SMS: ${pending.contactName}", am, en, AssistantIntentType.SEND_SMS)
                    },
                    onFailure = { err ->
                        _uiState.update {
                            it.copy(
                                pendingAction = null,
                                errorMessage = err.localizedMessage ?: "Failed to send SMS (check SEND_SMS permission)."
                            )
                        }
                        return
                    }
                )
            }

            is PendingAction.ChooseContact -> return
        }
        _uiState.update { it.copy(pendingAction = null) }
    }

    fun selectCandidateContact(contact: DeviceContact) {
        val pending = _uiState.value.pendingAction as? PendingAction.ChooseContact ?: return
        if (pending.actionForSms && !pending.smsBody.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    pendingAction = PendingAction.ConfirmSms(
                        contactName = contact.name,
                        phoneNumber = contact.phoneNumber,
                        messageBody = pending.smsBody
                    )
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    pendingAction = PendingAction.ConfirmCall(
                        contactName = contact.name,
                        phoneNumber = contact.phoneNumber
                    )
                )
            }
        }
    }

    fun cancelPendingAction() {
        _uiState.update {
            it.copy(
                pendingAction = null,
                statusMessage = "ተግባሩ ተሰርዟል። (Action cancelled.)"
            )
        }
    }

    private fun appendSystemTurn(
        userText: String,
        amharic: String,
        english: String,
        intentType: AssistantIntentType
    ) {
        val turn = AssistantTurn(
            id = UUID.randomUUID().toString(),
            userTranscript = userText,
            amharicReply = amharic,
            englishSubtitle = english,
            intentType = intentType,
            actionSummary = english
        )
        _uiState.update { it.copy(turns = listOf(turn) + it.turns.take(19)) }
        if (_uiState.value.settings.voiceFeedbackEnabled) {
            voiceOutput.speak(amharic, english, _uiState.value.settings.speechRate)
        }
    }

    fun toggleFlashlightQuick() {
        deviceHelper.toggleFlashlight().fold(
            onSuccess = { isOn ->
                val msg = if (isOn) "ባትሪ በርቷል (Flashlight ON)" else "ባትሪ ጠፍቷል (Flashlight OFF)"
                _uiState.update {
                    it.copy(
                        statusMessage = msg,
                        deviceStatus = it.deviceStatus.copy(torchEnabled = isOn)
                    )
                }
            },
            onFailure = { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Flashlight unavailable") }
            }
        )
    }

    fun triggerReadSmsQuick() {
        submitTextCommand("መልዕክቶቼን አንብብ (Read my latest SMS messages)")
    }

    fun callContactQuick(contact: DeviceContact) {
        if (_uiState.value.settings.confirmSensitiveActions) {
            _uiState.update {
                it.copy(pendingAction = PendingAction.ConfirmCall(contact.name, contact.phoneNumber))
            }
        } else {
            deviceHelper.placePhoneCall(contact.phoneNumber)
        }
    }

    fun launchInstalledApp(app: InstalledAppInfo) {
        deviceHelper.launchApp(app).fold(
            onSuccess = {
                _uiState.update {
                    it.copy(statusMessage = "${app.label} እየተከፈተ ነው... (Opening ${app.label})")
                }
            },
            onFailure = { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Cannot open ${app.label}") }
            }
        )
    }

    fun closeInstalledApp(app: InstalledAppInfo) {
        deviceHelper.closeSpecificApp(
            packageName = app.packageName,
            label = app.label,
            openForceStopSettings = true
        ).fold(
            onSuccess = {
                _uiState.update {
                    it.copy(
                        statusMessage = "የ${app.label} ዳራ ሂደቶች ተቋርጠዋል። (Stopped ${app.label}; tap Force Stop if needed.)"
                    )
                }
            },
            onFailure = { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Cannot close ${app.label}") }
            }
        )
    }

    fun openSocialApp(entry: SocialAppEntry) {
        deviceHelper.openSocialApp(entry).fold(
            onSuccess = { openedName ->
                _uiState.update {
                    it.copy(statusMessage = "$openedName እየተከፈተ ነው... (Opening $openedName)")
                }
            },
            onFailure = { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Cannot open ${entry.nameEn}") }
            }
        )
    }

    fun closeSocialApp(entry: SocialAppEntry) {
        val pkg = entry.installedPackage
        if (pkg == null) {
            _uiState.update {
                it.copy(statusMessage = "${entry.nameEn} አልተጫነም። (${entry.nameEn} is not installed.)")
            }
            return
        }
        deviceHelper.closeSpecificApp(
            packageName = pkg,
            label = entry.installedLabel ?: entry.nameEn,
            openForceStopSettings = true
        ).fold(
            onSuccess = { outcome ->
                _uiState.update {
                    it.copy(
                        statusMessage = "የ${outcome.appLabel} ዳራ ሂደቶች ተቋርጠዋል። (Stopped ${outcome.appLabel}; tap Force Stop if needed.)"
                    )
                }
            },
            onFailure = { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Cannot close ${entry.nameEn}") }
            }
        )
    }

    fun closeAllApps(socialMediaOnly: Boolean) {
        val count = deviceHelper.closeAllApps(socialMediaOnly = socialMediaOnly)
        val msg = if (socialMediaOnly) {
            "የ$count ማህበራዊ ሚዲያ አፖች ተቋርጠዋል፤ ሰላም ድምፅ በጀርባ ክፍት ነው። (Stopped $count social apps; Selam stays active.)"
        } else {
            "የ$count አፖች ተቋርጠዋል፤ ሰላም ድምፅ በጀርባ ክፍት ነው። (Stopped $count apps; Selam stays active.)"
        }
        _uiState.update { it.copy(statusMessage = msg) }
    }

    fun openBatteryOptimizationSettings() {
        deviceHelper.openBatteryOptimizationSettings().onFailure { err ->
            _uiState.update {
                it.copy(errorMessage = err.localizedMessage ?: "Unable to open battery settings.")
            }
        }
    }

    fun activateAlwaysBackgroundProcess() {
        viewModelScope.launch {
            settingsRepo.setBackgroundServiceEnabled(true)
            val s = _uiState.value.settings
            VoiceAssistantForegroundService.startOrUpdate(
                context = context,
                shakeEnabled = s.shakeToWakeEnabled,
                sensitivity = s.shakeSensitivity
            ).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            statusMessage = "ሰላም ድምፅ ሁልጊዜ በጀርባ ይሰራል። (Always-on background process is active & protected.)"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(errorMessage = err.localizedMessage ?: "Could not start background service.")
                    }
                }
            )
        }
    }

    fun setBackgroundServiceEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setBackgroundServiceEnabled(enabled)
            val s = _uiState.value.settings
            if (enabled) {
                VoiceAssistantForegroundService.startOrUpdate(
                    context = context,
                    shakeEnabled = s.shakeToWakeEnabled,
                    sensitivity = s.shakeSensitivity
                ).onFailure { err ->
                    settingsRepo.setBackgroundServiceEnabled(false)
                    _uiState.update {
                        it.copy(errorMessage = err.localizedMessage ?: "Could not start background service.")
                    }
                }
            } else {
                VoiceAssistantForegroundService.stop(context)
            }
        }
    }

    fun setShakeToWakeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setShakeToWakeEnabled(enabled)
        }
    }

    fun setShakeSensitivity(value: Float) {
        viewModelScope.launch {
            settingsRepo.setShakeSensitivity(value)
        }
    }

    fun setVoiceFeedbackEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setVoiceFeedbackEnabled(enabled)
            if (!enabled) voiceOutput.stop()
        }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch {
            settingsRepo.setSpeechRate(rate)
        }
    }

    fun setConfirmSensitiveActions(confirm: Boolean) {
        viewModelScope.launch {
            settingsRepo.setConfirmSensitiveActions(confirm)
        }
    }

    fun setDarkHighContrast(dark: Boolean) {
        viewModelScope.launch {
            settingsRepo.setDarkHighContrast(dark)
        }
    }

    fun setPreferredLanguage(language: AssistantLanguage) {
        viewModelScope.launch {
            settingsRepo.setPreferredLanguage(language)
        }
    }

    fun setListeningMode(mode: ListeningMode) {
        viewModelScope.launch {
            settingsRepo.setListeningMode(mode)
        }
    }

    fun setAiSpeedProfile(profile: AiSpeedProfile) {
        viewModelScope.launch {
            settingsRepo.setAiSpeedProfile(profile)
        }
    }

    fun setAutoStopOnSilence(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setAutoStopOnSilence(enabled)
        }
    }

    fun openAccessibilityControlSettings() {
        deviceHelper.openAccessibilitySettings().onFailure { err ->
            _uiState.update {
                it.copy(errorMessage = err.localizedMessage ?: "Unable to open accessibility settings.")
            }
        }
    }

    fun speakCreatorSupportInfo() {
        voiceOutput.stop()
        voiceOutput.speak(
            amharicText = CreatorSupportInfo.spokenAmharicSummary(),
            englishFallback = CreatorSupportInfo.englishSummary(),
            speechRate = _uiState.value.settings.speechRate
        )
    }

    fun markCreatorSupportedLocal(uid: String) {
        viewModelScope.launch {
            settingsRepo.markCreatorSupportedLocal(uid)
        }
    }

    fun speakCurrentEncouragement() {
        val quote = _uiState.value.currentEncouragement
        voiceOutput.stop()
        voiceOutput.speak(
            amharicText = quote.messageAm,
            englishFallback = quote.messageEn,
            speechRate = _uiState.value.settings.speechRate
        )
    }

    fun refreshEncouragement(speakAloud: Boolean = false) {
        val currentAm = _uiState.value.currentEncouragement.messageAm
        val immediate = EncouragementCatalog.nextQuote(currentAm)
        _uiState.update {
            it.copy(
                currentEncouragement = immediate,
                isRefreshingEncouragement = true
            )
        }
        viewModelScope.launch {
            val fresh = runCatching {
                geminiRepo.generateEncouragement(avoidAmharic = currentAm)
            }.getOrElse { immediate }
            _uiState.update {
                it.copy(
                    currentEncouragement = fresh,
                    isRefreshingEncouragement = false
                )
            }
            if (speakAloud && _uiState.value.settings.voiceFeedbackEnabled) {
                voiceOutput.stop()
                voiceOutput.speak(
                    amharicText = fresh.messageAm,
                    englishFallback = fresh.messageEn,
                    speechRate = _uiState.value.settings.speechRate
                )
            }
        }
    }

    fun stopSpeaking() {
        voiceOutput.stop()
    }

    fun clearHistory() {
        _uiState.update { it.copy(turns = emptyList(), pendingAction = null) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    override fun onCleared() {
        liveSessionJob?.cancel()
        voiceInput.stopSpeechRecognition()
        wavRecorder.stopRecording()
        voiceOutput.shutdown()
        deviceHelper.release()
        super.onCleared()
    }
}
