package net.primal.android.notes.feed.note.translation

private val protectedEntity = Regex(
    pattern = """https?://\S+|nostr:\S+|\b(?:lnbc|bc1|npub1|note1|nevent1|nprofile1|naddr1)[a-zA-Z0-9]+\b|[#@][\p{L}\p{N}_.-]+""",
)

internal fun protectNoteTranslationEntities(source: String): ProtectedNoteText {
    var prefix = "__PRIMAL_TRANSLATION_ENTITY_"
    while (prefix in source) prefix += "_"

    val entities = mutableListOf<String>()
    val text = protectedEntity.replace(source) { match ->
        val entity = match.value.trimEnd('.', ',', ';', ':', ')', ']')
        val token = "$prefix${entities.size}__"
        entities += entity
        token + match.value.substring(entity.length)
    }
    return ProtectedNoteText(text, prefix, entities)
}

internal class ProtectedNoteText(
    val text: String,
    prefix: String,
    private val entities: List<String>,
) {
    private val token = Regex("""${Regex.escape(prefix)}(\d+)__""")

    fun restore(value: String): String = token.replace(value) { match ->
        match.groupValues[1].toIntOrNull()?.let(entities::getOrNull) ?: match.value
    }
}
