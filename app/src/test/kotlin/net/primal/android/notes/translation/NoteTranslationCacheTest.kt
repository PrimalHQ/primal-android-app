package net.primal.android.notes.translation

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Test

class NoteTranslationCacheTest {

    @Before
    fun setUp() {
        NoteTranslationCache.clear()
    }

    @Test
    fun returnsACachedTranslationForTheSameTextAndTarget() {
        val key = NoteTranslationCache.key("hola", "en", "")
        NoteTranslationCache.put(
            key,
            NoteTranslationCache.CachedTranslation(
                text = "hello",
                detectedSourceLanguage = "es",
                alreadyInTargetLanguage = false,
            ),
        )

        NoteTranslationCache.get(key)?.text shouldBe "hello"
        NoteTranslationCache.get(NoteTranslationCache.key("hola", "fr", "")).shouldBeNull()
    }
}
