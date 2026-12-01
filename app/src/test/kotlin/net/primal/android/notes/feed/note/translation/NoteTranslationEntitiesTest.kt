package net.primal.android.notes.feed.note.translation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NoteTranslationEntitiesTest {
    @Test
    fun `short mentions do not leak longer mentions or links`() {
        val source = "@ana, @anabel sees https://example.org/@ana."
        val protected = protectNoteTranslationEntities(source)

        assertEquals(
            "__PRIMAL_TRANSLATION_ENTITY_0__, __PRIMAL_TRANSLATION_ENTITY_1__ " +
                "sees __PRIMAL_TRANSLATION_ENTITY_2__.",
            protected.text,
        )
        assertEquals(source.replace("sees", "ve"), protected.restore(protected.text.replace("sees", "ve")))
    }

    @Test
    fun `literal placeholders survive and repeated links can be reordered`() {
        val literal = "__PRIMAL_TRANSLATION_ENTITY_0__"
        val source = "$literal https://example.org/a https://example.org/a #Topic"
        val protected = protectNoteTranslationEntities(source)
        val (original, first, second, hashtag) = protected.text.split(' ')

        assertEquals(literal, original)
        assertFalse(first == second)
        assertEquals(
            "#Topic https://example.org/a $literal https://example.org/a",
            protected.restore("$hashtag $second $original $first"),
        )
    }
}
