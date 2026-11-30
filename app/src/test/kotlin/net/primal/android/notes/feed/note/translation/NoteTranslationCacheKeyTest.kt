package net.primal.android.notes.feed.note.translation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class NoteTranslationCacheKeyTest {

    @Test
    fun `different note links produce different keys`() {
        assertNotEquals(
            noteTranslationCacheKey(ENDPOINT, "en", "Lee esto: https://example.org/one"),
            noteTranslationCacheKey(ENDPOINT, "en", "Lee esto: https://example.org/two"),
        )
    }

    @Test
    fun `cache is scoped by language and provider`() {
        val key = noteTranslationCacheKey(ENDPOINT, "en", NOTE)
        assertEquals(key, noteTranslationCacheKey(ENDPOINT, "en", NOTE))
        assertNotEquals(key, noteTranslationCacheKey(ENDPOINT, "fr", NOTE))
        assertNotEquals(key, noteTranslationCacheKey("https://other.example/translate", "en", NOTE))
    }

    companion object {
        private const val ENDPOINT = "https://example.org/translate"
        private const val NOTE = "Lee esto: https://example.org/one"
    }
}
