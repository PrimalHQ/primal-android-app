package net.primal.android.notes.translation

object NoteTextProtector {

    private const val DEFAULT_NAMESPACE = "PRIMALXLT"
    private const val MIN_TRANSLATABLE_LETTERS = 3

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

    data class ProtectedText(
        val text: String,
        val tokens: List<String>,
        val namespace: String = DEFAULT_NAMESPACE,
    ) {
        fun placeholder(index: Int): String = "${namespace}${index}XLT"
    }

    private fun chooseNamespace(source: String): String {
        var ns = DEFAULT_NAMESPACE
        val upper = source.uppercase()
        while (upper.contains(ns)) ns += "Q"
        return ns
    }

    fun protect(source: String): ProtectedText {
        val ns = chooseNamespace(source)
        val tokens = mutableListOf<String>()
        val protectedText = tokenPattern.replace(source) { match ->
            val index = tokens.size
            tokens += match.value
            "${ns}${index}XLT"
        }
        return ProtectedText(text = protectedText, tokens = tokens, namespace = ns)
    }

    fun restore(translated: String, protected: ProtectedText): String? {
        if (protected.tokens.isEmpty()) return translated
        val pattern = Regex(
            pattern = "${Regex.escape(protected.namespace)}\\s*(\\d+)\\s*XLT",
            option = RegexOption.IGNORE_CASE,
        )
        val seen = IntArray(protected.tokens.size)
        var unknown = false
        val restored = pattern.replace(translated) { match ->
            val index = match.groupValues[1].toIntOrNull()
            if (index != null && index in protected.tokens.indices) {
                seen[index]++
                protected.tokens[index]
            } else {
                unknown = true
                match.value
            }
        }
        // a dropped or repeated placeholder means a link, mention or invoice went missing
        val intact = !unknown && seen.all { it == 1 }
        return if (intact) restored else null
    }

    fun proseForDetection(source: String): String =
        tokenPattern.replace(source, " ").trim()

    fun hasTranslatableText(source: String): Boolean {
        val stripped = tokenPattern.replace(source, " ")
        return stripped.count { it.isLetter() } >= MIN_TRANSLATABLE_LETTERS
    }
}
