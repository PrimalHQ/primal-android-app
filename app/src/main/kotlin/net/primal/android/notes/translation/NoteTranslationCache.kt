package net.primal.android.notes.translation

object NoteTranslationCache {

    private const val MAX_ENTRIES = 128

    private val entries = object : LinkedHashMap<String, CachedTranslation>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedTranslation>?): Boolean {
            return size > MAX_ENTRIES
        }
    }

    data class CachedTranslation(
        val text: String,
        val detectedSourceLanguage: String?,
        val alreadyInTargetLanguage: Boolean,
    )

    @Synchronized
    fun get(key: String): CachedTranslation? = entries[key]

    @Synchronized
    fun put(key: String, value: CachedTranslation) {
        entries[key] = value
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }

    fun key(
        text: String,
        targetLanguage: String,
        libreTranslateUrl: String,
    ): String = buildString {
        append(targetLanguage)
        append('|')
        append(libreTranslateUrl.trim().trimEnd('/').lowercase())
        append('|')
        append(text)
    }
}
