package net.primal.android.notes.translation

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test

class NetworkNoteTranslatorChunkTest {

    @Test
    fun splittingALongLineDoesNotAddLineBreaks() {
        val line = "palabra ".repeat(150).trim()
        val chunks = NetworkNoteTranslator.chunk(line, maxChars = 100)

        chunks.size shouldBe 12
        join(chunks) shouldBe line
    }

    @Test
    fun keepsLineBreaksBetweenLines() {
        val text = "hola\n" + "mundo ".repeat(40).trim() + "\nadios"
        val chunks = NetworkNoteTranslator.chunk(text, maxChars = 60)

        join(chunks) shouldBe text
    }

    @Test
    fun doesNotSplitInsideProtectedPlaceholder() {
        val prefix = "a".repeat(94)
        val text = "${prefix}PRIMALXLT0XLT trailing words"
        val chunks = NetworkNoteTranslator.chunk(text, maxChars = 100)

        chunks.none { it.text.endsWith("PRIMAL") || it.text.startsWith("XLT0XLT") } shouldBe true
        join(chunks) shouldBe text
    }

    @Test
    fun rejectsInvalidLibreTranslateUrls() {
        NetworkNoteTranslator.normalizeLibreTranslateUrl("not-a-url").shouldBeNull()
        NetworkNoteTranslator.normalizeLibreTranslateUrl("ftp://example.com").shouldBeNull()
        NetworkNoteTranslator.normalizeLibreTranslateUrl("https://lt.example.com/") shouldBe "https://lt.example.com/translate"
        NetworkNoteTranslator.normalizeLibreTranslateUrl("https://lt.example.com/translate") shouldBe "https://lt.example.com/translate"
    }

    @Test
    fun detectsMyMemorySameLanguageResponses() {
        NetworkNoteTranslator.isSameLanguageMessage("PLEASE SELECT TWO DISTINCT LANGUAGES") shouldBe true
        NetworkNoteTranslator.isSameLanguageMessage("OK") shouldBe false
    }

    private fun join(chunks: List<TranslationChunk>): String =
        chunks.mapIndexed { index, chunk ->
            if (index == 0) chunk.text else chunk.separatorBefore + chunk.text
        }.joinToString(separator = "")
}
