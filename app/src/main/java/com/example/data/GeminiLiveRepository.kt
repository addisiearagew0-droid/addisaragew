package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.LiveGenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveAudioConversationConfig
import com.google.firebase.ai.type.liveGenerationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

private const val TAG = "GeminiLiveRepo"
private const val LIVE_MODEL_ID = "gemini-3.8-live"
private const val CONNECT_TIMEOUT_MS = 25_000L

@OptIn(PublicPreviewAPI::class)
class GeminiLiveRepository {

    private var activeSession: LiveSession? = null

    private val toolDeclarations = listOf(
        FunctionDeclaration(
            name = "toggle_flashlight",
            description = "Turn the Android device flashlight/torch ON, OFF, or TOGGLE it.",
            parameters = mapOf(
                "action" to Schema.enumeration(
                    values = listOf("ON", "OFF", "TOGGLE"),
                    description = "Desired flashlight state"
                )
            )
        ),
        FunctionDeclaration(
            name = "get_device_status",
            description = "Check current Wi-Fi status, battery level, charging state, flashlight state, and current time/date.",
            parameters = emptyMap()
        ),
        FunctionDeclaration(
            name = "read_latest_sms",
            description = "Read the most recent incoming SMS text messages on the user's phone.",
            parameters = emptyMap()
        ),
        FunctionDeclaration(
            name = "open_app",
            description = "Open an installed Android or social media app by name (e.g., TikTok, Telegram, WhatsApp, Facebook, Instagram, YouTube, Settings, Camera). Opens official web app if a social app is not installed.",
            parameters = mapOf(
                "appName" to Schema.string(description = "Name of the app to open")
            )
        ),
        FunctionDeclaration(
            name = "close_app",
            description = "Close or stop a specific installed mobile or social media app by name (stops background processes and opens Force Stop settings if needed).",
            parameters = mapOf(
                "appName" to Schema.string(description = "Name of the app to close")
            )
        ),
        FunctionDeclaration(
            name = "close_all_apps",
            description = "Close all mobile apps or all social media apps by stopping their background processes and minimizing to Home screen.",
            parameters = mapOf(
                "socialMediaOnly" to Schema.boolean(description = "True to close only social media apps, false to close all mobile apps")
            )
        ),
        FunctionDeclaration(
            name = "call_contact",
            description = "Place or prepare a phone call to a contact name or phone number.",
            parameters = mapOf(
                "contactQuery" to Schema.string(description = "Contact name or phone number")
            )
        ),
        FunctionDeclaration(
            name = "send_sms",
            description = "Send or prepare an SMS message to a contact name or phone number.",
            parameters = mapOf(
                "contactQuery" to Schema.string(description = "Recipient contact name or phone number"),
                "messageBody" to Schema.string(description = "Message text to send")
            )
        ),
        FunctionDeclaration(
            name = "get_encouragement",
            description = "Get and display a fresh Amharic and English motivational quote or word of encouragement when the user asks for encouragement or motivation.",
            parameters = emptyMap()
        ),
        FunctionDeclaration(
            name = "phone_navigation",
            description = "Perform full-phone global navigation or screen reading: BACK, HOME, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, LOCK_SCREEN, SCREENSHOT, SCROLL_DOWN, SCROLL_UP, or READ_SCREEN.",
            parameters = mapOf(
                "action" to Schema.enumeration(
                    values = listOf(
                        "BACK", "HOME", "RECENTS", "NOTIFICATIONS",
                        "QUICK_SETTINGS", "LOCK_SCREEN", "SCREENSHOT",
                        "SCROLL_DOWN", "SCROLL_UP", "READ_SCREEN"
                    ),
                    description = "Global phone navigation or screen reading action"
                )
            )
        ),
        FunctionDeclaration(
            name = "tap_screen_text",
            description = "Tap or click a button or text item currently visible on the phone screen by voice.",
            parameters = mapOf(
                "targetText" to Schema.string(description = "Visible label or button text to tap")
            )
        ),
        FunctionDeclaration(
            name = "control_volume_media",
            description = "Control phone volume or media playback: VOLUME_UP, VOLUME_DOWN, MUTE, UNMUTE, PLAY_PAUSE, NEXT, or PREVIOUS.",
            parameters = mapOf(
                "action" to Schema.enumeration(
                    values = listOf("VOLUME_UP", "VOLUME_DOWN", "MUTE", "UNMUTE", "PLAY_PAUSE", "NEXT", "PREVIOUS"),
                    description = "Volume or media action"
                )
            )
        ),
        FunctionDeclaration(
            name = "set_alarm_or_timer",
            description = "Set an Android alarm or countdown timer by voice.",
            parameters = mapOf(
                "hour" to Schema.integer(description = "Alarm hour 0-23", nullable = true),
                "minute" to Schema.integer(description = "Alarm minute 0-59", nullable = true),
                "timerMinutes" to Schema.integer(description = "Timer duration in minutes", nullable = true)
            )
        ),
        FunctionDeclaration(
            name = "open_system_panel",
            description = "Open system quick panels or settings: WIFI, INTERNET, BLUETOOTH, VOLUME, DISPLAY, ACCESSIBILITY, LOCATION, CAMERA, or GENERAL.",
            parameters = mapOf(
                "target" to Schema.string(description = "System setting or panel target")
            )
        ),
        FunctionDeclaration(
            name = "web_search",
            description = "Perform a Google / web search by voice.",
            parameters = mapOf(
                "query" to Schema.string(description = "Search query")
            )
        ),
        FunctionDeclaration(
            name = "get_creator_support_info",
            description = "Get creator attribution (Addisie Aragaw / አዲሴ አራጋው) and encouragement/tip accounts (Telebirr, CBE, Bank of Abyssinia).",
            parameters = emptyMap()
        )
    )

    private val liveModel: LiveGenerativeModel by lazy {
        Firebase.ai.liveModel(
            modelName = LIVE_MODEL_ID,
            generationConfig = liveGenerationConfig {
                responseModality = ResponseModality.AUDIO
                speechConfig = SpeechConfig(voice = Voice("Aoede"))
                inputAudioTranscription = AudioTranscriptionConfig()
                outputAudioTranscription = AudioTranscriptionConfig()
            },
            tools = listOf(Tool.functionDeclarations(toolDeclarations)),
            systemInstruction = content {
                text(
                    """
                    You are Selam Voice (ሰላም ድምፅ), a warm, real-time Amharic full-phone control & accessibility voice assistant running on gemini-3.8-live, created by Addisie Aragaw (አዲሴ አራጋው).
                    Speak naturally and concisely in Amharic (or English if the user speaks English).
                    When the user asks to control ANY part of the phone (Back, Home, Recents, Notifications, Quick Settings, Lock Screen, Screenshot, Scroll, Read Screen, Tap screen text, Volume/Media, Alarm/Timer, Wi-Fi/Bluetooth/Settings panels, Flashlight, SMS, Calls, Open/Close Apps, Close All Apps, Web Search, Daily Encouragement, or Creator Support info), invoke the corresponding function tool right away and speak the result clearly.
                    Keep answers short, friendly, and easy to follow for screen-free accessibility users.
                    """.trimIndent()
                )
            }
        )
    }

    fun isActive(): Boolean {
        val session = activeSession ?: return false
        return !session.isClosed() && session.isAudioConversationActive()
    }

    suspend fun startLiveConversation(
        onToolCall: (FunctionCallPart) -> JsonObject,
        onTranscript: (userText: String?, assistantText: String?) -> Unit,
        onSessionEnded: (reason: String?) -> Unit
    ) {
        stopLiveConversation()

        val session = withTimeout(CONNECT_TIMEOUT_MS) {
            liveModel.connect()
        }
        activeSession = session

        val conversationConfig = liveAudioConversationConfig {
            enableInterruptions = true
            functionCallHandler = { call ->
                val resultJson = try {
                    onToolCall(call)
                } catch (e: Exception) {
                    Log.e(TAG, "Tool execution error for ${call.name}", e)
                    buildJsonObject {
                        put("status", "error")
                        put("message", e.localizedMessage ?: "Tool execution failed")
                    }
                }
                FunctionResponsePart(
                    name = call.name,
                    response = resultJson,
                    id = call.id
                )
            }
            transcriptHandler = { input, output ->
                onTranscript(
                    input?.text?.takeIf { it.isNotBlank() },
                    output?.text?.takeIf { it.isNotBlank() }
                )
            }
            goAwayHandler = { goAway ->
                Log.w(TAG, "Live session received GoAway: $goAway")
                onSessionEnded("Live session closed by server.")
            }
        }

        try {
            session.startAudioConversation(conversationConfig)
        } catch (e: CancellationException) {
            throw e
        }
    }

    suspend fun sendTextToLiveSession(text: String) {
        val session = activeSession ?: throw IllegalStateException("No active Live session.")
        if (session.isClosed()) throw IllegalStateException("Live session is closed.")
        session.send(text, turnComplete = true)
    }

    suspend fun stopLiveConversation() {
        val session = activeSession
        activeSession = null
        if (session != null) {
            runCatching { session.stopAudioConversation() }
            runCatching { session.close() }
        }
    }

    fun stringArg(call: FunctionCallPart, key: String): String {
        val element = call.args[key] as? JsonPrimitive ?: return ""
        return element.content
    }

    fun booleanArg(call: FunctionCallPart, key: String, default: Boolean = false): Boolean {
        val element = call.args[key] as? JsonPrimitive ?: return default
        return element.booleanOrNull ?: default
    }

    fun intArg(call: FunctionCallPart, key: String): Int? {
        val element = call.args[key] as? JsonPrimitive ?: return null
        return element.intOrNull
    }
}
