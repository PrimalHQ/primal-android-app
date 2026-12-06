package net.primal.android.translation

import java.util.Locale

/**
 * Shielding of note entities that must never be sent to a translation
 * provider and must survive translation byte-for-byte: Nostr identifiers
 * (including `nsec`, so a pasted secret key can never leak to a provider),
 * legacy `#[n]` mentions, URLs, hashtags, custom emoji shortcodes,
 * Lightning invoices / LNURL, Cashu tokens, Bitcoin addresses and
 * e-mail / Lightning addresses.
 *
 * Protected spans are replaced with markers of the form
 * `${prefix}${index}${prefix}` where [ShieldedText.prefix] is chosen so it
 * does not occur anywhere in the source text. Restoration is a single
 * regex pass, so restored entity text is never rescanned and can never
 * collide with a marker. This keeps shield/restore a true round-trip even
 * for adversarial inputs such as URLs containing marker-like substrings.
 */
data class ShieldedText(
    val payload: String,
    val slots: List<String>,
    val prefix: String,
)

private const val BECH32 = "[qpzry9x8gf2tvdw0s3jn54khce6mua7l]"

private val ENTITY_PATTERNS: List<Regex> = listOf(
    // nostr: URIs (nsec intentionally included so a pasted secret key is
    // never sent to a translation provider).
    Regex(
        pattern = "nostr:(?:npub|nprofile|note|nevent|naddr|nrelay|nsec)1$BECH32+",
        option = RegexOption.IGNORE_CASE,
    ),
    // Bare bech32 identifiers.
    Regex(
        pattern = "\\b(?:npub|nprofile|note|nevent|naddr|nrelay|nsec)1$BECH32+\\b",
        option = RegexOption.IGNORE_CASE,
    ),
    // Legacy positional tag mentions: #[0], #[12], ...
    Regex(pattern = "#\\[\\d+\\]"),
    // Unified bitcoin URIs carrying a lightning invoice.
    Regex(
        pattern = "\\bbitcoin:\\S*?lightning=(?:lnbc|lntb|lnbcrt)[a-z0-9]+",
        option = RegexOption.IGNORE_CASE,
    ),
    // Lightning invoices and LNURL.
    Regex(pattern = "\\bln(?:bc|tb|bcrt)[a-z0-9]{20,}\\b", option = RegexOption.IGNORE_CASE),
    Regex(pattern = "\\blnurl1$BECH32+\\b", option = RegexOption.IGNORE_CASE),
    // Cashu tokens.
    Regex(pattern = "\\bcashu[AB][a-zA-Z0-9\\-_]{20,}\\b"),
    // Bitcoin addresses (bech32 + legacy base58).
    Regex(pattern = "\\bbc1$BECH32{8,}\\b", option = RegexOption.IGNORE_CASE),
    Regex(pattern = "\\b[13][a-km-zA-HJ-NP-Z1-9]{25,39}\\b"),
    // URLs (trailing sentence punctuation is peeled off below).
    Regex(pattern = "https?://\\S+", option = RegexOption.IGNORE_CASE),
    // Lightning addresses and e-mail-like tokens.
    Regex(pattern = "\\b[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}\\b"),
    // Hashtags (unicode-aware).
    Regex(pattern = "#[\\p{L}\\p{N}_]+"),
    // Custom emoji shortcodes.
    Regex(pattern = ":[a-zA-Z0-9_+-]+:"),
)

private val TRAILING_PUNCTUATION = Regex(pattern = "[.,;:!?)\\]}>'\"]+$")
private val LETTER = Regex(pattern = "\\p{L}")

private fun pickPrefix(source: String): String {
    // Deterministic candidate derived from the content hash; extended until
    // absent from the source, which guarantees markers cannot collide with
    // any entity text.
    var candidate = "NTX${hashText(source)}"
    while (source.contains(candidate)) {
        candidate = "${candidate}X"
    }
    return candidate
}

fun shieldNoteText(text: String): ShieldedText {
    val prefix = pickPrefix(text)
    val slots = mutableListOf<String>()

    var payload = text
    for (pattern in ENTITY_PATTERNS) {
        payload = pattern.replace(payload) { match ->
            var entity = match.value
            var suffix = ""

            if (entity.startsWith("http", ignoreCase = true)) {
                val trailing = TRAILING_PUNCTUATION.find(entity)?.value
                if (trailing != null && trailing.length < entity.length) {
                    suffix = trailing
                    entity = entity.dropLast(trailing.length)
                }
            }

            val index = slots.size
            slots.add(entity)
            "$prefix$index$prefix$suffix"
        }
    }

    return ShieldedText(payload = payload, slots = slots, prefix = prefix)
}

fun restoreNoteText(payload: String, slots: List<String>, prefix: String): String {
    if (slots.isEmpty()) return payload

    // Tolerate providers that lowercase the marker or insert a space around
    // the index; the prefix is absent from the source text, so this cannot
    // false-positive on restored entity content.
    val marker = Regex(
        pattern = "${Regex.escape(prefix)}\\s*(\\d+)\\s*${Regex.escape(prefix)}",
        option = RegexOption.IGNORE_CASE,
    )

    return marker.replace(payload) { match ->
        val index = match.groupValues[1].toIntOrNull()
        if (index != null && index in slots.indices) slots[index] else match.value
    }
}

fun countLetters(text: String): Int = LETTER.findAll(text).count()

/**
 * Letters in the shielded payload excluding the markers themselves (markers
 * contain letters, so counting them would make entity-only notes look like
 * prose).
 */
fun countPayloadLetters(shielded: ShieldedText): Int {
    val marker = Regex(
        pattern = "${Regex.escape(shielded.prefix)}\\d+${Regex.escape(shielded.prefix)}",
        option = RegexOption.IGNORE_CASE,
    )
    return countLetters(marker.replace(shielded.payload, " "))
}

private const val MIN_TRANSLATABLE_LETTERS = 3
private const val FNV_OFFSET_BASIS = -0x7ee3623b // 0x811c9dc5 as signed int
private const val FNV_PRIME = 0x01000193
private const val FNV_MASK = 0xFFFF_FFFFL
private const val HEX_RADIX = 16
private const val HASH_HEX_LENGTH = 8

fun isTranslatableText(text: String): Boolean {
    if (text.isBlank()) return false
    return countPayloadLetters(shieldNoteText(text)) >= MIN_TRANSLATABLE_LETTERS
}

/**
 * FNV-1a 32-bit hash, hex encoded. Used for cache keys and marker prefixes;
 * collision resistance beyond that is not required.
 */
fun hashText(text: String): String {
    var hash = FNV_OFFSET_BASIS
    for (char in text) {
        hash = hash xor char.code
        hash *= FNV_PRIME
    }
    return (hash.toLong() and FNV_MASK).toString(HEX_RADIX).padStart(HASH_HEX_LENGTH, '0')
}

data class NormalizedLanguage(val full: String, val base: String)

fun normalizeLanguage(tag: String): NormalizedLanguage {
    val cleaned = tag.trim().replace('_', '-')
    if (cleaned.isEmpty()) return NormalizedLanguage(full = "en", base = "en")

    val locale = Locale.forLanguageTag(cleaned)
    val language = locale.language.lowercase(Locale.ROOT)
    return if (language.isEmpty()) {
        val base = cleaned.substringBefore('-').lowercase(Locale.ROOT).ifEmpty { "en" }
        NormalizedLanguage(full = base, base = base)
    } else {
        NormalizedLanguage(full = locale.toLanguageTag(), base = language)
    }
}

fun languageDisplayName(tag: String, inLanguage: String = Locale.getDefault().toLanguageTag()): String {
    val locale = Locale.forLanguageTag(tag)
    val displayLocale = Locale.forLanguageTag(inLanguage)
    val name = locale.getDisplayLanguage(displayLocale)
    return name.ifEmpty { tag }
}

fun deviceLanguageTag(): String = Locale.getDefault().toLanguageTag()

/**
 * Languages offered in the translation settings picker. Values are BCP-47
 * tags; the LibreTranslate provider maps them to ISO 639-1 where needed.
 */
val translationLanguages: List<Pair<String, String>> = listOf(
    "en" to "English",
    "es" to "Español",
    "pt" to "Português",
    "de" to "Deutsch",
    "fr" to "Français",
    "it" to "Italiano",
    "nl" to "Nederlands",
    "pl" to "Polski",
    "ru" to "Русский",
    "uk" to "Українська",
    "tr" to "Türkçe",
    "ar" to "العربية",
    "fa" to "فارسی",
    "hi" to "हिन्दी",
    "id" to "Bahasa Indonesia",
    "vi" to "Tiếng Việt",
    "th" to "ไทย",
    "ja" to "日本語",
    "ko" to "한국어",
    "zh-CN" to "简体中文",
    "zh-TW" to "繁體中文",
    "sv" to "Svenska",
    "fi" to "Suomi",
    "cs" to "Čeština",
    "el" to "Ελληνικά",
    "he" to "עברית",
)
