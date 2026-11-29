package com.example.model

enum class AssistantLanguage(val labelAm: String, val labelEn: String) {
    AMHARIC("አማርኛ", "Amharic"),
    BILINGUAL("ሁለቱም", "Bilingual"),
    ENGLISH("English", "English")
}

enum class ListeningMode(val labelAm: String, val labelEn: String) {
    GEMINI_LIVE("ቀጥታ ውይይት", "Gemini 3.8 Live"),
    SPEECH_RECOGNIZER("ፈጣን ንግግር", "Device Speech"),
    GEMINI_AUDIO("ቀጥታ አማርኛ AI", "Gemini Audio AI")
}

enum class AiSpeedProfile(val modelId: String, val labelAm: String, val labelEn: String) {
    ULTRA_FAST("gemini-3.5-flash-lite", "እጅግ ፈጣን", "Ultra-Fast"),
    BALANCED("gemini-3.8-flash", "መደበኛ", "Balanced")
}

enum class VoiceOrbState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    LIVE_CONNECTING,
    LIVE_ACTIVE
}

enum class LiveSessionStatus {
    DISCONNECTED,
    CONNECTING,
    ACTIVE
}

enum class AssistantIntentType {
    CALL_CONTACT,
    SEND_SMS,
    READ_SMS,
    OPEN_APP,
    CLOSE_APP,
    CLOSE_ALL_APPS,
    TOGGLE_FLASHLIGHT,
    CHECK_WIFI,
    CHECK_TIME_DATE,
    CHECK_BATTERY,
    DEVICE_NAVIGATION,
    TAP_SCREEN_ELEMENT,
    VOLUME_MEDIA_CONTROL,
    SET_ALARM_TIMER,
    SYSTEM_SETTINGS,
    WEB_SEARCH,
    ENCOURAGEMENT,
    CREATOR_SUPPORT,
    CONVERSATION,
    HELP
}

object CreatorSupportInfo {
    const val CREATOR_NAME_AM = "አዲሴ አራጋው"
    const val CREATOR_NAME_EN = "Addisie Aragaw"
    const val TELEBIRR_NUMBER = "0942320888"
    const val CBE_ACCOUNT = "1000282540634"
    const val ABYSSINIA_ACCOUNT = "66833787"

    fun spokenAmharicSummary(): String =
        "ይህን መተግበሪያ የሰራው $CREATOR_NAME_AM ነው። " +
            "ማበረታቻ ለመላክ በቴሌብር $TELEBIRR_NUMBER፣ " +
            "በኢትዮጵያ ንግድ ባንክ $CBE_ACCOUNT፣ " +
            "ወይም በአቢሲኒያ ባንክ $ABYSSINIA_ACCOUNT መጠቀም ይችላሉ።"

    fun englishSummary(): String =
        "Created by $CREATOR_NAME_EN • Telebirr: $TELEBIRR_NUMBER • CBE: $CBE_ACCOUNT • Abyssinia: $ABYSSINIA_ACCOUNT"
}

data class EncouragementQuote(
    val messageAm: String,
    val messageEn: String,
    val categoryAm: String = "የዕለቱ ማበረታቻ • Daily Boost",
    val isAiGenerated: Boolean = false
)

object EncouragementCatalog {
    val quotes: List<EncouragementQuote> = listOf(
        EncouragementQuote(
            messageAm = "ቀስ በቀስ እንቁላል በእግሩ ይሄዳል፤ አትቸኩል፣ በርታ — ዛሬ ያደረግኸው ትንሽ ጥረት ነገ ትልቅ ድል ይሆናል።",
            messageEn = "Step by step, every small effort you make today builds tomorrow's great victory. Keep going!"
        ),
        EncouragementQuote(
            messageAm = "ከፍታው ሩቅ ቢመስልም፣ በትዕግሥትና በተስፋ የሚራመድ ሰው ሁልጊዜ ይደርሳል።",
            messageEn = "Even when the summit seems far, patience and hope always carry you to the top."
        ),
        EncouragementQuote(
            messageAm = "ራስህን እመን! በውስጥህ ያለው ጥንካሬና ብርሃን ከሚገጥምህ ማንኛውም ፈተና ይበልጣል።",
            messageEn = "Believe in yourself! The strength and light inside you are greater than any challenge ahead."
        ),
        EncouragementQuote(
            messageAm = "እያንዳንዱ አዲስ ቀን ለአዲስ ጅማሬ፣ ለብሩህ ተስፋና ለመልካም ለውጥ የተሰጠ ውድ ዕድል ነው።",
            messageEn = "Every new day is a precious gift for a fresh start, bright hope, and positive change."
        ),
        EncouragementQuote(
            messageAm = "ድካም ሲሰማህ አትቁም — እረፍት ውሰድ፣ ትንፋሽ ሰብስብ፣ ከዚያም በአዲስ ጉልበት ወደ ፊት ቀጥል።",
            messageEn = "When you feel tired, rest and catch your breath—never give up on your journey."
        ),
        EncouragementQuote(
            messageAm = "ጨለማው ቢረዝምም ንጋቱ አይቀርም፤ የዛሬው ትዕግሥትህ የነገውን ደስታ ያመጣልሃል።",
            messageEn = "No matter how long the night, dawn always arrives; today's patience brings tomorrow's joy."
        ),
        EncouragementQuote(
            messageAm = "ትላንት ያለፈውን አስተምሮሃል፣ ዛሬ ደግሞ አዲስ መልካም ታሪክ የምትጽፍበት ቀን ነው።",
            messageEn = "Yesterday taught you wisdom; today is your day to write a bright new chapter."
        ),
        EncouragementQuote(
            messageAm = "የምትችለውን ያህል በፍቅርና በትጋት ሥራ — መልካም ዘር ሁልጊዜ መልካም ፍሬ ያፈራል።",
            messageEn = "Do what you can with care and dedication—good seeds always bring a rich harvest."
        )
    )

    fun dailyQuote(): EncouragementQuote {
        val dayIndex = ((System.currentTimeMillis() / 86_400_000L) % quotes.size).toInt()
        return quotes[dayIndex.coerceIn(quotes.indices)]
    }

    fun nextQuote(currentAm: String?): EncouragementQuote {
        val candidates = quotes.filter { it.messageAm != currentAm }
        return (candidates.ifEmpty { quotes }).random()
    }
}

data class ParsedAssistantCommand(
    val intentType: AssistantIntentType,
    val contactQuery: String? = null,
    val smsBody: String? = null,
    val appNameQuery: String? = null,
    val flashlightAction: String? = null,
    val navigationAction: String? = null,
    val screenTargetText: String? = null,
    val mediaAction: String? = null,
    val alarmHour: Int? = null,
    val alarmMinute: Int? = null,
    val timerMinutes: Int? = null,
    val systemSettingTarget: String? = null,
    val searchQuery: String? = null,
    val amharicReply: String,
    val englishSubtitle: String
)

data class DeviceContact(
    val id: String,
    val name: String,
    val phoneNumber: String
)

data class SmsMessageItem(
    val id: Long,
    val sender: String,
    val senderName: String?,
    val body: String,
    val timestampMillis: Long
)

data class InstalledAppInfo(
    val label: String,
    val packageName: String,
    val isSocialMedia: Boolean = false
)

data class SocialAppEntry(
    val id: String,
    val nameEn: String,
    val nameAm: String,
    val packageNames: List<String>,
    val webUrl: String,
    val installedPackage: String? = null,
    val installedLabel: String? = null
) {
    val isInstalled: Boolean get() = installedPackage != null
}

data class DeviceStatusSnapshot(
    val wifiConnected: Boolean = false,
    val wifiDetails: String = "",
    val batteryPercent: Int = -1,
    val isCharging: Boolean = false,
    val torchEnabled: Boolean = false,
    val formattedDateTime: String = ""
)

sealed interface PendingAction {
    data class ConfirmCall(
        val contactName: String,
        val phoneNumber: String
    ) : PendingAction

    data class ConfirmSms(
        val contactName: String,
        val phoneNumber: String,
        val messageBody: String
    ) : PendingAction

    data class ChooseContact(
        val actionForSms: Boolean,
        val smsBody: String?,
        val candidates: List<DeviceContact>
    ) : PendingAction
}

data class AssistantTurn(
    val id: String,
    val userTranscript: String,
    val amharicReply: String,
    val englishSubtitle: String,
    val intentType: AssistantIntentType,
    val actionSummary: String? = null,
    val smsMessages: List<SmsMessageItem> = emptyList(),
    val responseLatencyMs: Long? = null,
    val modelUsed: String? = null,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class AssistantSettings(
    val backgroundServiceEnabled: Boolean = true,
    val shakeToWakeEnabled: Boolean = true,
    val shakeSensitivity: Float = 0.55f,
    val voiceFeedbackEnabled: Boolean = true,
    val speechRate: Float = 0.95f,
    val confirmSensitiveActions: Boolean = true,
    val darkHighContrast: Boolean = true,
    val preferredLanguage: AssistantLanguage = AssistantLanguage.AMHARIC,
    val listeningMode: ListeningMode = ListeningMode.SPEECH_RECOGNIZER,
    val aiSpeedProfile: AiSpeedProfile = AiSpeedProfile.ULTRA_FAST,
    val autoStopOnSilence: Boolean = true
)

data class PermissionStatusItem(
    val permission: String,
    val titleAm: String,
    val titleEn: String,
    val description: String,
    val granted: Boolean
)
