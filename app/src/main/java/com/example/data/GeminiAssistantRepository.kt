package com.example.data

import android.os.SystemClock
import android.util.Log
import com.example.model.AiSpeedProfile
import com.example.model.AssistantIntentType
import com.example.model.AssistantLanguage
import com.example.model.DeviceStatusSnapshot
import com.example.model.ParsedAssistantCommand
import com.example.model.SmsMessageItem
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAssistantRepo"
private const val AI_TIMEOUT_MS = 45_000L

data class CommandAnalysisResult(
    val command: ParsedAssistantCommand,
    val inferredTranscript: String?,
    val latencyMs: Long,
    val modelId: String
)

class GeminiAssistantRepository {

    private val commandSchema = Schema.obj(
        properties = mapOf(
            "intentType" to Schema.enumeration(
                values = AssistantIntentType.entries.map { it.name },
                description = "Classified phone action or conversation intent"
            ),
            "contactQuery" to Schema.string(
                description = "Contact name or phone number for CALL_CONTACT or SEND_SMS",
                nullable = true
            ),
            "smsBody" to Schema.string(
                description = "Message body for SEND_SMS",
                nullable = true
            ),
            "appNameQuery" to Schema.string(
                description = "Android app name in Latin (e.g., TikTok, Telegram, WhatsApp, Facebook, Instagram, YouTube, Settings, Camera), or 'SOCIAL' for CLOSE_ALL_APPS if user specified only social media apps",
                nullable = true
            ),
            "flashlightAction" to Schema.string(
                description = "ON, OFF, or TOGGLE",
                nullable = true
            ),
            "navigationAction" to Schema.string(
                description = "BACK, HOME, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, LOCK_SCREEN, SCREENSHOT, SCROLL_DOWN, SCROLL_UP, or READ_SCREEN",
                nullable = true
            ),
            "screenTargetText" to Schema.string(
                description = "Visible button or label text on screen to tap for TAP_SCREEN_ELEMENT",
                nullable = true
            ),
            "mediaAction" to Schema.string(
                description = "VOLUME_UP, VOLUME_DOWN, MUTE, UNMUTE, PLAY_PAUSE, NEXT, or PREVIOUS",
                nullable = true
            ),
            "alarmHour" to Schema.integer(
                description = "Hour in 0-23 format for SET_ALARM_TIMER",
                nullable = true
            ),
            "alarmMinute" to Schema.integer(
                description = "Minute in 0-59 format for SET_ALARM_TIMER",
                nullable = true
            ),
            "timerMinutes" to Schema.integer(
                description = "Countdown duration in minutes for SET_ALARM_TIMER",
                nullable = true
            ),
            "systemSettingTarget" to Schema.string(
                description = "WIFI, INTERNET, BLUETOOTH, VOLUME, DISPLAY, ACCESSIBILITY, LOCATION, CAMERA, or GENERAL",
                nullable = true
            ),
            "searchQuery" to Schema.string(
                description = "Google search query for WEB_SEARCH",
                nullable = true
            ),
            "amharicReply" to Schema.string(
                description = "Concise warm Amharic reply (1-2 sentences)"
            ),
            "englishSubtitle" to Schema.string(
                description = "Brief English subtitle"
            )
        ),
        optionalProperties = listOf(
            "contactQuery",
            "smsBody",
            "appNameQuery",
            "flashlightAction",
            "navigationAction",
            "screenTargetText",
            "mediaAction",
            "alarmHour",
            "alarmMinute",
            "timerMinutes",
            "systemSettingTarget",
            "searchQuery"
        )
    )

    private val smsSummarySchema = Schema.obj(
        properties = mapOf(
            "amharicSummary" to Schema.string(
                description = "Concise spoken Amharic summary of SMS messages"
            ),
            "englishSubtitle" to Schema.string(
                description = "Concise English summary"
            )
        )
    )

    private val systemPrompt = content {
        text(
            """
            You are Selam Voice (ሰላም ድምፅ), a fast Amharic full-phone voice control & accessibility assistant created by Addisie Aragaw (አዲሴ አራጋው).
            Input may be Amharic (Ethiopic), Amharic-Latin (Finglish), or English.
            Map to intentType:
            - CALL_CONTACT, SEND_SMS, READ_SMS
            - OPEN_APP, CLOSE_APP, CLOSE_ALL_APPS (normalize app names to Latin e.g. TikTok, Telegram, WhatsApp, Facebook, YouTube, Settings, Camera; appNameQuery="SOCIAL" for social-only close all)
            - TOGGLE_FLASHLIGHT
            - CHECK_WIFI, CHECK_TIME_DATE, CHECK_BATTERY
            - DEVICE_NAVIGATION: Go Back ("ተመለስ"), Home ("መነሻ"/"ሆም"), Recents ("የቅርብ አፖች"), Notifications ("ማሳወቂያ"), Quick Settings ("ፈጣን ቅንብር"), Lock Screen ("ስክሪን ቆልፍ"), Screenshot ("ስክሪን ሾት"), Scroll Down/Up ("ወደ ታች ሸብልል" / "ወደ ላይ ሸብልል"), Read Screen ("ስክሪኑን አንብብ").
            - TAP_SCREEN_ELEMENT: Tap/click a button or text currently visible on screen ("<text> ንካ", "Click <text>", "Tap <text>").
            - VOLUME_MEDIA_CONTROL: Volume up/down ("ድምፅ ጨምር"/"ድምፅ ቀንስ"), Mute/Unmute ("ድምፅ ዝጋ"/"ክፈት"), Play/Pause/Next/Previous ("ሙዚቃ አጫውት"/"አቁም"/"ቀጣይ").
            - SET_ALARM_TIMER: Set alarm or timer ("ማንቂያ ሙላ", "ሰዓት ቆጣሪ").
            - SYSTEM_SETTINGS: Open Wi-Fi, Bluetooth, Internet/Data, Display/Brightness, Volume, Camera, Location, or Accessibility settings panel.
            - WEB_SEARCH: Search Google/web for a query ("ፈልግ").
            - ENCOURAGEMENT: Give motivational encouragement ("ማበረታቻ ስጠኝ", "አበረታታኝ").
            - CREATOR_SUPPORT: When user asks who built the app or asks for developer/creator tip/support/Telebirr/CBE/Abyssinia ("የሰራው ማን ነው", "ማበረታቻ ላክ", "Telebirr", "CBE", "አዲሴ").
            - HELP or CONVERSATION.
            Keep amharicReply concise and natural for voice playback.
            """.trimIndent()
        )
    }

    private val fastCommandModel: GenerativeModel by lazy {
        buildCommandModel(AiSpeedProfile.ULTRA_FAST.modelId)
    }

    private val balancedCommandModel: GenerativeModel by lazy {
        buildCommandModel(AiSpeedProfile.BALANCED.modelId)
    }

    private val fastStreamModel: GenerativeModel by lazy {
        buildStreamModel(AiSpeedProfile.ULTRA_FAST.modelId)
    }

    private val balancedStreamModel: GenerativeModel by lazy {
        buildStreamModel(AiSpeedProfile.BALANCED.modelId)
    }

    private val encouragementSchema = Schema.obj(
        properties = mapOf(
            "messageAm" to Schema.string(
                description = "Warm, uplifting, culturally resonant Amharic (Ethiopic script) encouragement or motivational quote (1-2 sentences)"
            ),
            "messageEn" to Schema.string(
                description = "Clear English translation of the encouragement (1-2 sentences)"
            )
        )
    )

    private val smsSummaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiSpeedProfile.ULTRA_FAST.modelId,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = smsSummarySchema
                temperature = 0.1f
                maxOutputTokens = 260
            }
        )
    }

    private val encouragementModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiSpeedProfile.ULTRA_FAST.modelId,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = encouragementSchema
                temperature = 0.7f
                maxOutputTokens = 220
            }
        )
    }

    private fun buildCommandModel(modelId: String): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelId,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = commandSchema
                temperature = 0.1f
                maxOutputTokens = 240
            },
            systemInstruction = systemPrompt
        )
    }

    private fun buildStreamModel(modelId: String): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelId,
            generationConfig = generationConfig {
                temperature = 0.4f
                maxOutputTokens = 320
            },
            systemInstruction = content {
                text(
                    "You are Selam Voice (ሰላም ድምፅ), an Amharic accessibility assistant. " +
                        "Reply directly in clear, concise, warm Amharic (2-3 sentences max) followed by a short one-line English translation in parentheses."
                )
            }
        )
    }

    /**
     * Pre-initializes lazy GenerativeModel handles off the main thread
     * so first command execution has minimal client startup overhead.
     */
    fun warmup() {
        runCatching {
            fastCommandModel
            fastStreamModel
            smsSummaryModel
            encouragementModel
        }
    }

    suspend fun understandTextCommand(
        userInput: String,
        deviceStatus: DeviceStatusSnapshot,
        installedAppsSample: List<String>,
        language: AssistantLanguage,
        speedProfile: AiSpeedProfile = AiSpeedProfile.ULTRA_FAST
    ): CommandAnalysisResult {
        val model = when (speedProfile) {
            AiSpeedProfile.ULTRA_FAST -> fastCommandModel
            AiSpeedProfile.BALANCED -> balancedCommandModel
        }
        val prompt = buildCompactContextPrompt(
            textCommand = userInput,
            deviceStatus = deviceStatus,
            installedAppsSample = installedAppsSample,
            language = language
        )
        val startMs = SystemClock.elapsedRealtime()
        val response = withTimeout(AI_TIMEOUT_MS) {
            model.generateContent(prompt)
        }
        val elapsedMs = SystemClock.elapsedRealtime() - startMs
        val jsonText = response.text
            ?: throw IllegalStateException("Gemini returned an empty response.")

        return CommandAnalysisResult(
            command = parseCommandJson(jsonText),
            inferredTranscript = userInput,
            latencyMs = elapsedMs,
            modelId = speedProfile.modelId
        )
    }

    suspend fun understandAudioCommand(
        wavBytes: ByteArray,
        deviceStatus: DeviceStatusSnapshot,
        installedAppsSample: List<String>,
        language: AssistantLanguage,
        speedProfile: AiSpeedProfile = AiSpeedProfile.ULTRA_FAST
    ): CommandAnalysisResult {
        val model = when (speedProfile) {
            AiSpeedProfile.ULTRA_FAST -> fastCommandModel
            AiSpeedProfile.BALANCED -> balancedCommandModel
        }
        val contextPrompt = buildCompactContextPrompt(
            textCommand = null,
            deviceStatus = deviceStatus,
            installedAppsSample = installedAppsSample,
            language = language
        )
        val startMs = SystemClock.elapsedRealtime()
        val response = withTimeout(AI_TIMEOUT_MS) {
            model.generateContent(
                content {
                    inlineData(wavBytes, "audio/wav")
                    text("Understand spoken Amharic/English command as JSON.\n$contextPrompt")
                }
            )
        }
        val elapsedMs = SystemClock.elapsedRealtime() - startMs
        val jsonText = response.text
            ?: throw IllegalStateException("Gemini returned an empty audio response.")

        val parsed = parseCommandJson(jsonText)
        val inferredTranscript = when (parsed.intentType) {
            AssistantIntentType.CALL_CONTACT -> "Voice: Call ${parsed.contactQuery.orEmpty()}".trim()
            AssistantIntentType.SEND_SMS -> "Voice: SMS ${parsed.contactQuery.orEmpty()}".trim()
            AssistantIntentType.OPEN_APP -> "Voice: Open ${parsed.appNameQuery.orEmpty()}".trim()
            AssistantIntentType.CLOSE_APP -> "Voice: Close ${parsed.appNameQuery.orEmpty()}".trim()
            AssistantIntentType.CLOSE_ALL_APPS -> "Voice: Close All Apps"
            else -> "Voice (${parsed.englishSubtitle})"
        }
        return CommandAnalysisResult(
            command = parsed,
            inferredTranscript = inferredTranscript,
            latencyMs = elapsedMs,
            modelId = speedProfile.modelId
        )
    }

    suspend fun streamConversationalReply(
        userInput: String,
        speedProfile: AiSpeedProfile = AiSpeedProfile.ULTRA_FAST,
        onPartialText: (String) -> Unit
    ): Pair<String, Long> {
        val model = when (speedProfile) {
            AiSpeedProfile.ULTRA_FAST -> fastStreamModel
            AiSpeedProfile.BALANCED -> balancedStreamModel
        }
        val startMs = SystemClock.elapsedRealtime()
        val accumulated = StringBuilder()
        withTimeout(AI_TIMEOUT_MS) {
            model.generateContentStream(userInput).collect { chunk ->
                val piece = chunk.text.orEmpty()
                if (piece.isNotEmpty()) {
                    accumulated.append(piece)
                    onPartialText(accumulated.toString())
                }
            }
        }
        val elapsedMs = SystemClock.elapsedRealtime() - startMs
        return accumulated.toString().trim() to elapsedMs
    }

    suspend fun summarizeSmsMessages(messages: List<SmsMessageItem>): Pair<String, String> {
        if (messages.isEmpty()) {
            return "ምንም አዲስ የጽሑፍ መልዕክት አልተገኘም።" to "No recent SMS messages were found."
        }
        val formatted = messages.take(5).mapIndexed { index, sms ->
            val who = sms.senderName ?: sms.sender
            "${index + 1}. $who: ${sms.body}"
        }.joinToString("\n")

        val response = withTimeout(AI_TIMEOUT_MS) {
            smsSummaryModel.generateContent(
                "Summarize these SMS concisely in Amharic (amharicSummary) & English (englishSubtitle):\n$formatted"
            )
        }
        val json = JSONObject(response.text ?: throw IllegalStateException("Empty SMS summary response"))
        return json.getString("amharicSummary") to json.getString("englishSubtitle")
    }

    suspend fun generateEncouragement(
        avoidAmharic: String? = null
    ): com.example.model.EncouragementQuote {
        val prompt = buildString {
            append("Generate one fresh, heartfelt, inspiring Amharic motivational quote (messageAm in Ethiopic script) and its English translation (messageEn) for a daily accessibility user. Keep it hopeful, warm, and natural for voice.")
            if (!avoidAmharic.isNullOrBlank()) {
                append("\nDo not repeat this previous quote: \"$avoidAmharic\"")
            }
        }
        val response = withTimeout(AI_TIMEOUT_MS) {
            encouragementModel.generateContent(prompt)
        }
        val json = JSONObject(response.text ?: throw IllegalStateException("Empty encouragement response"))
        return com.example.model.EncouragementQuote(
            messageAm = json.getString("messageAm").trim(),
            messageEn = json.getString("messageEn").trim(),
            categoryAm = "✨ Gemini AI ማበረታቻ • AI Boost",
            isAiGenerated = true
        )
    }

    private fun buildCompactContextPrompt(
        textCommand: String?,
        deviceStatus: DeviceStatusSnapshot,
        installedAppsSample: List<String>,
        language: AssistantLanguage
    ): String {
        val appsHint = installedAppsSample.take(16).joinToString(",")
        return buildString {
            if (textCommand != null) append("Cmd:\"$textCommand\"\n")
            append("Lang:${language.name}|Time:${deviceStatus.formattedDateTime}|")
            append("Wifi:${deviceStatus.wifiConnected}|Bat:${deviceStatus.batteryPercent}%|")
            append("Torch:${deviceStatus.torchEnabled}")
            if (appsHint.isNotBlank()) append("\nApps:$appsHint")
        }
    }

    private fun parseCommandJson(jsonString: String): ParsedAssistantCommand {
        return try {
            val json = JSONObject(jsonString)
            val intentName = json.optString("intentType", AssistantIntentType.CONVERSATION.name)
            val intentType = runCatching { AssistantIntentType.valueOf(intentName) }
                .getOrDefault(AssistantIntentType.CONVERSATION)

            ParsedAssistantCommand(
                intentType = intentType,
                contactQuery = json.optString("contactQuery").takeIf { it.isNotBlank() && it != "null" },
                smsBody = json.optString("smsBody").takeIf { it.isNotBlank() && it != "null" },
                appNameQuery = json.optString("appNameQuery").takeIf { it.isNotBlank() && it != "null" },
                flashlightAction = json.optString("flashlightAction").takeIf { it.isNotBlank() && it != "null" },
                navigationAction = json.optString("navigationAction").takeIf { it.isNotBlank() && it != "null" },
                screenTargetText = json.optString("screenTargetText").takeIf { it.isNotBlank() && it != "null" },
                mediaAction = json.optString("mediaAction").takeIf { it.isNotBlank() && it != "null" },
                alarmHour = if (json.has("alarmHour") && !json.isNull("alarmHour")) json.optInt("alarmHour") else null,
                alarmMinute = if (json.has("alarmMinute") && !json.isNull("alarmMinute")) json.optInt("alarmMinute") else null,
                timerMinutes = if (json.has("timerMinutes") && !json.isNull("timerMinutes")) json.optInt("timerMinutes") else null,
                systemSettingTarget = json.optString("systemSettingTarget").takeIf { it.isNotBlank() && it != "null" },
                searchQuery = json.optString("searchQuery").takeIf { it.isNotBlank() && it != "null" },
                amharicReply = json.optString("amharicReply").ifBlank {
                    "ትዕዛዝዎን ተቀብያለሁ።"
                },
                englishSubtitle = json.optString("englishSubtitle").ifBlank {
                    "Command processed."
                }
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e(TAG, "Failed to parse Gemini JSON response: $jsonString", e)
            throw IllegalStateException("Could not parse assistant response.", e)
        }
    }
}
