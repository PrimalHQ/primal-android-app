package net.primal.android.notes.translation

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test

class NoteTextProtectorTest {

    @Test
    fun protectsUrlsMentionsHashtagsAndNostrEntities() {
        val source = "gm https://primal.net/home " +
            "nostr:npub1qqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqq8q8q #nostr @alice"
        val protected = NoteTextProtector.protect(source)

        protected.text shouldNotContain "https://primal.net/home"
        protected.text shouldNotContain "#nostr"
        protected.tokens.size shouldBe 4

        val restored = NoteTextProtector.restore(protected.text, protected)
        restored shouldBe source
    }

    @Test
    fun preservesLiteralParenthesizedTokensAndPlaceholderText() {
        val source = "Form (T1) and [T0] with https://example.com and PRIMALXLT0XLT"
        val protected = NoteTextProtector.protect(source)
        val restored = NoteTextProtector.restore(protected.text, protected)
        restored shouldBe source
    }

    @Test
    fun restoresPlaceholdersEvenWhenSpacesAreInserted() {
        val protected = NoteTextProtector.protect("see https://example.com please")
        val mangled = protected.text.replace(protected.placeholder(0), "${protected.namespace} 0 XLT")
        NoteTextProtector.restore(mangled, protected) shouldBe "see https://example.com please"
    }

    @Test
    fun failsWhenAPlaceholderIsMissing() {
        val protected = NoteTextProtector.protect("read https://example.com and ping @alice")
        protected.tokens.size shouldBe 2
        val dropped = protected.text.replace(protected.placeholder(1), "")
        NoteTextProtector.restore(dropped, protected).shouldBeNull()
    }

    @Test
    fun failsWhenAPlaceholderIsDuplicated() {
        val protected = NoteTextProtector.protect("read https://example.com and ping @alice")
        val duplicated = protected.text + " " + protected.placeholder(0)
        NoteTextProtector.restore(duplicated, protected).shouldBeNull()
    }

    @Test
    fun notesWithOnlyLinksAreNotOfferedForTranslation() {
        NoteTextProtector.hasTranslatableText("https://example.com #nostr") shouldBe false
        NoteTextProtector.hasTranslatableText("ok https://example.com") shouldBe false
        NoteTextProtector.hasTranslatableText("hola https://example.com") shouldBe true
    }
}
