package com.example.util

/**
 * Phonetic Ethiopic (Fidel) to Latin transliterator for matching Amharic
 * voice transcripts against Latin-named Contacts and Installed Apps.
 */
object AmharicTransliterator {

    private val baseMap: Map<Int, String> = mapOf(
        0x1200 to "h",   // ሀ
        0x1208 to "l",   // ለ
        0x1210 to "h",   // ሐ
        0x1218 to "m",   // መ
        0x1220 to "s",   // ሠ
        0x1228 to "r",   // ረ
        0x1230 to "s",   // ሰ
        0x1238 to "sh",  // ሸ
        0x1240 to "q",   // ቀ
        0x1250 to "q",   // ቐ
        0x1260 to "b",   // በ
        0x1268 to "v",   // ቨ
        0x1270 to "t",   // ተ
        0x1278 to "ch",  // ቸ
        0x1280 to "h",   // ኀ
        0x1290 to "n",   // ነ
        0x1298 to "ny",  // ኘ
        0x12A0 to "",    // አ
        0x12A8 to "k",   // ከ
        0x12B8 to "h",   // ኸ
        0x12C8 to "w",   // ወ
        0x12D0 to "",    // ዐ
        0x12D8 to "z",   // ዘ
        0x12E0 to "zh",  // ዠ
        0x12E8 to "y",   // የ
        0x12F0 to "d",   // ደ
        0x1300 to "j",   // ጀ
        0x1308 to "g",   // ገ
        0x1320 to "t",   // ጠ
        0x1328 to "ch",  // ጨ
        0x1330 to "p",   // ጰ
        0x1338 to "ts",  // ጸ
        0x1340 to "ts",  // ፀ
        0x1348 to "f",   // ፈ
        0x1350 to "p"    // ፐ
    )

    private val orderVowels = arrayOf("e", "u", "i", "a", "ie", "", "o", "wa")

    fun transliterate(input: String): String {
        val sb = StringBuilder(input.length * 2)
        for (ch in input) {
            val code = ch.code
            if (code in 0x1200..0x1357) {
                val base = code and 0xFFF8
                val order = code and 0x0007
                val consonant = baseMap[base]
                if (consonant != null) {
                    val vowel = orderVowels.getOrElse(order) { "" }
                    if (consonant.isEmpty() && order == 0) {
                        sb.append('a')
                    } else {
                        sb.append(consonant).append(vowel)
                    }
                    continue
                }
            }
            if (ch.isLetterOrDigit() || ch.isWhitespace()) {
                sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString().trim()
    }

    fun normalizeForSearch(input: String): String {
        val hasEthiopic = input.any { it.code in 0x1200..0x137F }
        val base = if (hasEthiopic) transliterate(input) else input.lowercase()
        return base.replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun fuzzyScore(query: String, candidate: String): Int {
        val qRaw = query.trim().lowercase()
        val cRaw = candidate.trim().lowercase()
        if (qRaw.isEmpty() || cRaw.isEmpty()) return 0
        if (cRaw == qRaw) return 100
        if (cRaw.contains(qRaw)) return 85

        val qNorm = normalizeForSearch(query)
        val cNorm = normalizeForSearch(candidate)
        if (qNorm.isEmpty() || cNorm.isEmpty()) return 0
        if (cNorm == qNorm) return 95
        if (cNorm.contains(qNorm)) return 80

        val qTokens = qNorm.split(" ").filter { it.length >= 2 }
        if (qTokens.isEmpty()) return 0
        var matches = 0
        for (token in qTokens) {
            if (cNorm.contains(token)) matches++
        }
        return if (matches > 0) (matches * 60) / qTokens.size else 0
    }
}
