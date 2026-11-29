package com.example.device

import com.example.model.InstalledAppInfo
import com.example.model.SocialAppEntry
import com.example.util.AmharicTransliterator

object SocialAppCatalog {

    data class SocialDefinition(
        val id: String,
        val nameEn: String,
        val nameAm: String,
        val aliases: List<String>,
        val packageNames: List<String>,
        val webUrl: String
    )

    val definitions: List<SocialDefinition> = listOf(
        SocialDefinition(
            id = "tiktok",
            nameEn = "TikTok",
            nameAm = "ቲክቶክ",
            aliases = listOf("tiktok", "tik tok", "ቲክቶክ", "ቲክ ቶክ"),
            packageNames = listOf(
                "com.zhiliaoapp.musically",
                "com.ss.android.ugc.trill",
                "com.zhiliaoapp.musically.go"
            ),
            webUrl = "https://www.tiktok.com"
        ),
        SocialDefinition(
            id = "telegram",
            nameEn = "Telegram",
            nameAm = "ቴሌግራም",
            aliases = listOf("telegram", "ቴሌግራም", "tg"),
            packageNames = listOf(
                "org.telegram.messenger",
                "org.telegram.messenger.web",
                "org.telegram.plus",
                "org.thunderdog.challegram"
            ),
            webUrl = "https://web.telegram.org"
        ),
        SocialDefinition(
            id = "whatsapp",
            nameEn = "WhatsApp",
            nameAm = "ዋትስአፕ",
            aliases = listOf("whatsapp", "whats app", "ዋትስአፕ", "ዋትሳፕ"),
            packageNames = listOf("com.whatsapp", "com.whatsapp.w4b"),
            webUrl = "https://web.whatsapp.com"
        ),
        SocialDefinition(
            id = "facebook",
            nameEn = "Facebook",
            nameAm = "ፌስቡክ",
            aliases = listOf("facebook", "fb", "ፌስቡክ"),
            packageNames = listOf("com.facebook.katana", "com.facebook.lite"),
            webUrl = "https://m.facebook.com"
        ),
        SocialDefinition(
            id = "instagram",
            nameEn = "Instagram",
            nameAm = "ኢንስታግራም",
            aliases = listOf("instagram", "insta", "ig", "ኢንስታግራም"),
            packageNames = listOf("com.instagram.android", "com.instagram.lite"),
            webUrl = "https://www.instagram.com"
        ),
        SocialDefinition(
            id = "youtube",
            nameEn = "YouTube",
            nameAm = "ዩቲዩብ",
            aliases = listOf("youtube", "yt", "ዩቲዩብ", "ዩቱብ"),
            packageNames = listOf("com.google.android.youtube", "com.google.android.apps.youtube.music"),
            webUrl = "https://m.youtube.com"
        ),
        SocialDefinition(
            id = "messenger",
            nameEn = "Messenger",
            nameAm = "ሜሴንጀር",
            aliases = listOf("messenger", "facebook messenger", "ሜሴንጀር"),
            packageNames = listOf("com.facebook.orca", "com.facebook.mlite"),
            webUrl = "https://www.messenger.com"
        ),
        SocialDefinition(
            id = "x_twitter",
            nameEn = "X (Twitter)",
            nameAm = "ኤክስ / ትዊተር",
            aliases = listOf("x", "twitter", "ትዊተር", "ኤክስ"),
            packageNames = listOf("com.twitter.android", "com.twitter.android.lite"),
            webUrl = "https://x.com"
        ),
        SocialDefinition(
            id = "snapchat",
            nameEn = "Snapchat",
            nameAm = "ስናፕቻት",
            aliases = listOf("snapchat", "snap", "ስናፕቻት"),
            packageNames = listOf("com.snapchat.android"),
            webUrl = "https://web.snapchat.com"
        ),
        SocialDefinition(
            id = "linkedin",
            nameEn = "LinkedIn",
            nameAm = "ሊንክድኢን",
            aliases = listOf("linkedin", "ሊንክድኢን"),
            packageNames = listOf("com.linkedin.android", "com.linkedin.android.lite"),
            webUrl = "https://www.linkedin.com"
        ),
        SocialDefinition(
            id = "threads",
            nameEn = "Threads",
            nameAm = "ትሬድስ",
            aliases = listOf("threads", "ትሬድስ"),
            packageNames = listOf("com.instagram.barcelona"),
            webUrl = "https://www.threads.net"
        ),
        SocialDefinition(
            id = "reddit",
            nameEn = "Reddit",
            nameAm = "ሬዲት",
            aliases = listOf("reddit", "ሬዲት"),
            packageNames = listOf("com.reddit.frontpage"),
            webUrl = "https://www.reddit.com"
        ),
        SocialDefinition(
            id = "discord",
            nameEn = "Discord",
            nameAm = "ዲስኮርድ",
            aliases = listOf("discord", "ዲስኮርድ"),
            packageNames = listOf("com.discord"),
            webUrl = "https://discord.com/app"
        ),
        SocialDefinition(
            id = "pinterest",
            nameEn = "Pinterest",
            nameAm = "ፒንተረስት",
            aliases = listOf("pinterest", "ፒንተረስት"),
            packageNames = listOf("com.pinterest"),
            webUrl = "https://www.pinterest.com"
        ),
        SocialDefinition(
            id = "viber",
            nameEn = "Viber",
            nameAm = "ቫይበር",
            aliases = listOf("viber", "ቫይበር"),
            packageNames = listOf("com.viber.voip"),
            webUrl = "https://www.viber.com"
        ),
        SocialDefinition(
            id = "imo",
            nameEn = "IMO",
            nameAm = "አይሞ",
            aliases = listOf("imo", "አይሞ"),
            packageNames = listOf("com.imo.android.imoim", "com.imo.android.imoimlite"),
            webUrl = "https://imo.im"
        )
    )

    val allKnownSocialPackages: Set<String> = definitions.flatMap { it.packageNames }.toSet()

    fun buildSocialEntries(installedApps: List<InstalledAppInfo>): List<SocialAppEntry> {
        val byPackage = installedApps.associateBy { it.packageName }
        return definitions.map { def ->
            val installed = def.packageNames.firstNotNullOfOrNull { pkg -> byPackage[pkg] }
            SocialAppEntry(
                id = def.id,
                nameEn = def.nameEn,
                nameAm = def.nameAm,
                packageNames = def.packageNames,
                webUrl = def.webUrl,
                installedPackage = installed?.packageName,
                installedLabel = installed?.label
            )
        }
    }

    fun findSocialDefinition(query: String): SocialDefinition? {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return null
        val qNorm = AmharicTransliterator.normalizeForSearch(q)
        return definitions.firstOrNull { def ->
            def.aliases.any { alias ->
                val a = alias.lowercase()
                a == q || q.contains(a) || a.contains(q) ||
                    (qNorm.length >= 2 && AmharicTransliterator.normalizeForSearch(a) == qNorm)
            }
        }
    }
}
