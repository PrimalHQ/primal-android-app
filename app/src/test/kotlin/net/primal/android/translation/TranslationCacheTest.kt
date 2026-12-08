package net.primal.android.translation

import io.kotest.matchers.shouldBe
import org.junit.Test

class TranslationCacheTest {

    private fun entry(text: String) = TranslationCache.Entry(translatedPayload = text, sourceLanguage = "es")

    @Test
    fun `get returns stored entry`() {
        val cache = TranslationCache()
        cache.put("k1", entry("hola"))
        cache.get("k1")?.translatedPayload shouldBe "hola"
        cache.get("missing") shouldBe null
    }

    @Test
    fun `get refreshes LRU position`() {
        val cache = TranslationCache()
        repeat(TranslationCache.MAX_ENTRIES) { cache.put("k$it", entry("v$it")) }
        cache.get("k0")
        cache.put("overflow", entry("new"))
        cache.get("k0")?.translatedPayload shouldBe "v0"
        cache.get("k1") shouldBe null
    }

    @Test
    fun `evicts eldest entries beyond max entries`() {
        val cache = TranslationCache()
        repeat(TranslationCache.MAX_ENTRIES + 10) { cache.put("k$it", entry("v$it")) }
        cache.size() shouldBe TranslationCache.MAX_ENTRIES
        cache.get("k0") shouldBe null
        val lastIndex = TranslationCache.MAX_ENTRIES + 9
        cache.get("k$lastIndex")?.translatedPayload shouldBe "v$lastIndex"
    }

    @Test
    fun `evicts entries beyond max bytes`() {
        val cache = TranslationCache()
        val bigText = "x".repeat(TranslationCache.MAX_BYTES / 4)
        cache.put("big1", entry(bigText))
        cache.put("big2", entry(bigText))
        cache.put("big3", entry(bigText))
        cache.get("big1") shouldBe null
        cache.get("big3")?.translatedPayload shouldBe bigText
    }

    @Test
    fun `put replaces existing entry without growing size`() {
        val cache = TranslationCache()
        cache.put("k", entry("one"))
        cache.put("k", entry("two"))
        cache.size() shouldBe 1
        cache.get("k")?.translatedPayload shouldBe "two"
    }

    @Test
    fun `clear removes all entries`() {
        val cache = TranslationCache()
        cache.put("k", entry("v"))
        cache.clear()
        cache.size() shouldBe 0
        cache.get("k") shouldBe null
    }

    @Test
    fun `cache key separates payload language and endpoint`() {
        val base = TranslationCache.cacheKey("payload", "en", "https://a.example")
        TranslationCache.cacheKey("payload", "es", "https://a.example") shouldBeDifferentFrom base
        TranslationCache.cacheKey("payload", "en", "https://b.example") shouldBeDifferentFrom base
        TranslationCache.cacheKey("other", "en", "https://a.example") shouldBeDifferentFrom base
    }

    @Test
    fun `cache key separates provider scopes`() {
        val auto = TranslationCache.cacheKey("payload", "en", "auto|https://a.example")
        TranslationCache.cacheKey("payload", "en", "libre_only|https://a.example") shouldBeDifferentFrom auto
    }

    @Test
    fun `entries keep their provider attribution`() {
        val cache = TranslationCache()
        cache.put(
            "k",
            TranslationCache.Entry(
                translatedPayload = "hola",
                sourceLanguage = "es",
                provider = TranslationProviderKind.OnDevice,
            ),
        )
        cache.get("k")?.provider shouldBe TranslationProviderKind.OnDevice
        entry("x").provider shouldBe TranslationProviderKind.LibreTranslate
    }

    private infix fun String.shouldBeDifferentFrom(other: String) {
        (this != other) shouldBe true
    }
}
