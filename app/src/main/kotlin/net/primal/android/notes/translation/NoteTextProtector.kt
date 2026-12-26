package net.primal.android.notes.translation

object NoteTextProtector {

    private val tokenPattern = Regex(
        pattern = listOf(
            """https?://[^\s<>"'\]]+""",
            """nostr:[a-z0-9]+""",
            """\b(?:npub|note|nevent|nprofile|naddr|nrelay)1[02-9ac-hj-np-z]{6,}\b""",
            """\b(?:lnbc|lntb|lnbcrt|lntbs|lightning:)[0-9a-z]+\b""",
            """\blnurl[0-9a-z]+\b""",
            """\bcashu[A-Za-z0-9_-]+\b""",
            """\bbc1[02-9ac-hj-np-z]{11,87}\b""",
            """(?<![\w/])@[A-Za-z0-9_]+(?:\.[A-Za-z0-9_]+)*""",
            """(?<![\w/])#[\p{L}\p{N}_]+""",
        ).joinToString(separator = "|"),
        option = RegexOption.IGNORE_CASE,
    )

    private val placeholderPattern = Regex(
        pattern = """[\[\(]\s*[\[\(]?\s*T\s*(\d+)\s*[\]\)]\s*[\]\)]?""",
        option = RegexOption.IGNORE_CASE,
    )

    data class ProtectedText(
        val text: String,
        val tokens: List<String>,
    )

    fun protect(source: String): ProtectedText {
        val tokens = mutableListOf<String>()
        val protectedText = tokenPattern.replace(source) { match ->
            val index = tokens.size
            tokens += match.value
            placeholder(index)
        }
        return ProtectedText(text = protectedText, tokens = tokens)
    }

    fun restore(translated: String, tokens: List<String>): String? {
        val seen = IntArray(tokens.size)
        var unknown = false
        val restored = placeholderPattern.replace(translated) { match ->
            val index = match.groupValues[1].toIntOrNull()
            if (index != null && index in tokens.indices) {
                seen[index]++
                tokens[index]
            } else {
                unknown = true
                match.value
            }
        }
        // a dropped or repeated placeholder means a link, mention or invoice went missing
        val intact = tokens.isEmpty() || (!unknown && seen.all { it == 1 })
        return if (intact) restored else null
    }

    fun placeholder(index: Int): String = "[[T$index]]"

    fun hasTranslatableText(source: String): Boolean {
        val stripped = tokenPattern.replace(source, " ")
        return stripped.any { it.isLetter() }
    }
}
