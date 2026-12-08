package net.primal.android.translation

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bounded in-memory LRU cache for translation results.
 *
 * Entries are keyed by shielded-payload hash + target language + provider
 * scope (provider mode and endpoint), so switching provider or language
 * never serves a stale result. The cache is deliberately not persisted:
 * translated note text should not be written to disk, and entries are
 * cheap to recompute.
 */
@Singleton
class TranslationCache @Inject constructor() {

    data class Entry(
        /** Translated shielded payload; null marks a same-language verdict. */
        val translatedPayload: String?,
        val sourceLanguage: String?,
        /** Provider that produced this entry, so cached results keep their attribution. */
        val provider: TranslationProviderKind = TranslationProviderKind.LibreTranslate,
    )

    private val entries = LinkedHashMap<String, Entry>(INITIAL_CAPACITY, LOAD_FACTOR, true)
    private var totalBytes: Int = 0

    @Synchronized
    fun get(key: String): Entry? = entries[key]

    @Synchronized
    fun put(key: String, entry: Entry) {
        entries.remove(key)?.let { totalBytes -= it.sizeBytes() }
        entries[key] = entry
        totalBytes += entry.sizeBytes()
        evict()
    }

    @Synchronized
    fun clear() {
        entries.clear()
        totalBytes = 0
    }

    @Synchronized
    fun size(): Int = entries.size

    private fun evict() {
        val iterator = entries.entries.iterator()
        while ((entries.size > MAX_ENTRIES || totalBytes > MAX_BYTES) && iterator.hasNext()) {
            val eldest = iterator.next()
            totalBytes -= eldest.value.sizeBytes()
            iterator.remove()
        }
    }

    private fun Entry.sizeBytes(): Int =
        (translatedPayload?.length ?: 0) * BYTES_PER_CHAR + (sourceLanguage?.length ?: 0) * BYTES_PER_CHAR

    companion object {
        const val MAX_ENTRIES = 200
        const val MAX_BYTES = 256 * 1024
        private const val BYTES_PER_CHAR = 2
        private const val INITIAL_CAPACITY = 16
        private const val LOAD_FACTOR = 0.75f

        fun cacheKey(
            payload: String,
            targetLanguage: String,
            providerScope: String,
        ): String = "${hashText(payload)}:$targetLanguage:${hashText(providerScope)}"
    }
}
