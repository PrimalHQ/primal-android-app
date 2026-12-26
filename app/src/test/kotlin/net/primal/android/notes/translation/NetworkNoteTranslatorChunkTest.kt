package net.primal.android.notes.translation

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

    private fun join(chunks: List<TranslationChunk>): String =
        chunks.mapIndexed { index, chunk ->
            if (index == 0) chunk.text else chunk.separatorBefore + chunk.text
        }.joinToString(separator = "")
}
