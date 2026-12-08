package net.primal.android.translation

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.junit.Test

class NoteTranslationShieldingTest {

    private fun roundTrip(text: String): String {
        val shielded = shieldNoteText(text)
        return restoreNoteText(shielded.payload, shielded.slots, shielded.prefix)
    }

    @Test
    fun `shield and restore round-trips nostr profile mentions`() {
        val text = "Hola nostr:npub1qqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqq, " +
            "¿cómo estás? #nostr"
        roundTrip(text) shouldBe text
    }

    @Test
    fun `shielding removes nostr entities from the payload`() {
        val npub = "npub1qqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqq"
        val shielded = shieldNoteText("Hola nostr:$npub, ¿cómo estás?")
        shielded.payload shouldNotContain npub
        shielded.slots shouldBe listOf("nostr:$npub")
    }

    @Test
    fun `nsec keys are shielded so they never reach a provider`() {
        val nsec = "nsec1qqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqq"
        val shielded = shieldNoteText("my key is $nsec do not share")
        shielded.payload shouldNotContain nsec
        roundTrip("my key is $nsec do not share") shouldBe "my key is $nsec do not share"
    }

    @Test
    fun `legacy positional mentions are shielded`() {
        val text = "Gracias #[0] y #[12] por la ayuda"
        val shielded = shieldNoteText(text)
        shielded.payload shouldNotContain "#[0]"
        shielded.payload shouldNotContain "#[12]"
        roundTrip(text) shouldBe text
    }

    @Test
    fun `urls keep trailing punctuation outside the shielded span`() {
        val text = "Mira esto: https://example.com/path?q=1. ¡Es genial!"
        val shielded = shieldNoteText(text)
        shielded.slots shouldBe listOf("https://example.com/path?q=1")
        roundTrip(text) shouldBe text
    }

    @Test
    fun `hashtags with unicode letters are shielded`() {
        val text = "Buenos días #buenosdías #nostr"
        val shielded = shieldNoteText(text)
        shielded.slots shouldBe listOf("#buenosdías", "#nostr")
        roundTrip(text) shouldBe text
    }

    @Test
    fun `lightning invoices and lnurl are shielded`() {
        val invoice = "lnbc888550n1pnp6fz9pp5als09l5nfj9pkqk7mpj6cz6075nd4v95ljz0p65n8zkz03p75t3"
        val lnurl = "lnurl1dp68gurn8ghj7ampd3kx2ar0veekzar0wd5xjtnrdakj7tnhv4kxctttdehhwm30" +
            "d3h82unvwqhkzurf9amrztmvde6hymr9w4hxumtjdaejumr0d3hx"
        val text = "Paga $invoice o usa $lnurl gracias"
        val shielded = shieldNoteText(text)
        shielded.payload shouldNotContain invoice
        shielded.payload shouldNotContain lnurl
        roundTrip(text) shouldBe text
    }

    @Test
    fun `cashu tokens and bitcoin addresses are shielded`() {
        val cashu = "cashuAeyJ0b2tlbiI6W3sicHJvb2ZzIjpbeyJpZCI6IjAwOWE2OWIyODI1M2U0ZjUiLCJhbW91bnQiOjF9XX0"
        val btc = "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq"
        val text = "Token: $cashu Dirección: $btc"
        val shielded = shieldNoteText(text)
        shielded.payload shouldNotContain cashu
        shielded.payload shouldNotContain btc
        roundTrip(text) shouldBe text
    }

    @Test
    fun `lightning addresses and emoji shortcodes are shielded`() {
        val text = "Zap a alice@getalby.com :zap: por favor"
        val shielded = shieldNoteText(text)
        shielded.slots shouldBe listOf("alice@getalby.com", ":zap:")
        roundTrip(text) shouldBe text
    }

    @Test
    fun `round-trip survives marker-like text in the source`() {
        val text = "El marcador NTX1234abcd0NTX1234abcd no debe romperse #nostr"
        roundTrip(text) shouldBe text
    }

    @Test
    fun `round-trip survives urls containing marker-like substrings`() {
        val text = "Ver https://example.com/NTXdeadbeef0NTXdeadbeef ahora"
        roundTrip(text) shouldBe text
    }

    @Test
    fun `restore tolerates provider spacing and casing changes around markers`() {
        val text = "Hola #nostr mundo"
        val shielded = shieldNoteText(text)
        val mangled = shielded.payload
            .replace("${shielded.prefix}0${shielded.prefix}", " ${shielded.prefix.lowercase()} 0 ${shielded.prefix} ")
        restoreNoteText(mangled, shielded.slots, shielded.prefix) shouldContain "#nostr"
    }

    @Test
    fun `repeated entities are restored independently`() {
        val text = "#nostr es genial, #nostr para siempre"
        roundTrip(text) shouldBe text
    }

    @Test
    fun `entity-only notes are not translatable`() {
        isTranslatableText("https://example.com/only-a-link") shouldBe false
        isTranslatableText("#nostr #bitcoin") shouldBe false
        val nostrOnly = "nostr:npub1qqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqq"
        isTranslatableText(nostrOnly) shouldBe false
    }

    @Test
    fun `emoji-only and very short notes are not translatable`() {
        isTranslatableText("🔥🔥🔥") shouldBe false
        isTranslatableText("ok") shouldBe false
        isTranslatableText("") shouldBe false
    }

    @Test
    fun `prose notes are translatable`() {
        isTranslatableText("Hola mundo, esto es una nota de prueba") shouldBe true
        isTranslatableText("GM #nostr") shouldBe false
        isTranslatableText("Buenos días a todos #nostr") shouldBe true
    }

    @Test
    fun `stripShieldMarkers leaves only the prose`() {
        val shielded = shieldNoteText("Hola mundo #nostr mira https://example.com")
        val stripped = stripShieldMarkers(shielded.payload)

        stripped.contains("Hola mundo") shouldBe true
        stripped.contains(shielded.prefix) shouldBe false
        stripped.contains("#nostr") shouldBe false
    }

    @Test
    fun `missingMarkerIndices reports dropped entities`() {
        val shielded = shieldNoteText("Hola #nostr mira https://example.com")
        shielded.slots.size shouldBe 2

        missingMarkerIndices(shielded.payload, shielded.prefix, shielded.slots.size) shouldBe emptyList()
        missingMarkerIndices("Hello world", shielded.prefix, shielded.slots.size) shouldBe listOf(0, 1)
        missingMarkerIndices("Hello world", shielded.prefix, slotCount = 0) shouldBe emptyList()
    }

    @Test
    fun `missingMarkerIndices tolerates lowercase markers with spaces`() {
        val shielded = shieldNoteText("Hola #nostr")
        val mangled = shielded.payload.replace(
            "${shielded.prefix}0${shielded.prefix}",
            "${shielded.prefix.lowercase()} 0 ${shielded.prefix.lowercase()}",
        )

        missingMarkerIndices(mangled, shielded.prefix, shielded.slots.size) shouldBe emptyList()
    }

    @Test
    fun `normalizeLanguage resolves base language`() {
        normalizeLanguage("zh-CN").base shouldBe "zh"
        normalizeLanguage("en_US").base shouldBe "en"
        normalizeLanguage("pt-BR").full shouldBe "pt-BR"
        normalizeLanguage("").base shouldBe "en"
    }
}
