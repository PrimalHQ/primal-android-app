package net.primal.data.repository.translation

/**
 * v1: LibreTranslate-first translation met in-memory LRU-cache (issue #1055).
 * Instance-URL is configureerbaar (settings); standaard publieke instantie.
 * Persistente cache (Room) en device-locale-default zijn opvolgstappen (v2).
 */
class TranslationRepository(
    private val client: LibreTranslateClient,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    suspend fun translate(text: String, targetLanguage: String, source: String = "auto"): String? {
        val key = baseUrl + "|" + source + "|" + targetLanguage + "|" + text.hashCode()
        cache[key]?.let { return it }
        val result = client.translate(baseUrl = baseUrl, text = text, source = source, target = targetLanguage)
        if (result != null) {
            if (cache.size >= MAX_CACHE) {
                val oldest = cache.keys.first()
                cache.remove(oldest)
            }
            cache[key] = result
        }
        return result
    }

    private val cache = LinkedHashMap<String, String>()

    companion object {
        const val DEFAULT_BASE_URL = "https://libretranslate.com"
        private const val MAX_CACHE = 128
    }
}
