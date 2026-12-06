package net.primal.android.translation

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import net.primal.core.utils.coroutines.DispatcherProvider
import org.junit.Test

class NoteTranslationRepositoryTest {

    private class FakeProvider(
        var result: ProviderResult = ProviderResult(text = "Hello world", sourceLanguage = "es"),
        var failure: Throwable? = null,
    ) : TranslationProvider {
        var calls: Int = 0
        var lastText: String? = null

        override suspend fun translate(
            text: String,
            sourceLanguage: String?,
            targetLanguage: String,
            preferences: TranslationPreferences,
        ): ProviderResult {
            calls++
            lastText = text
            failure?.let { throw it }
            return result
        }
    }

    private val testDispatchers = object : DispatcherProvider {
        override fun io(): CoroutineDispatcher = Dispatchers.Unconfined
        override fun main(): CoroutineDispatcher = Dispatchers.Unconfined
    }

    private fun repository(provider: FakeProvider) = NoteTranslationRepository(
        provider = provider,
        cache = TranslationCache(),
        dispatcherProvider = testDispatchers,
    )

    private val configured = TranslationPreferences(
        targetLanguage = "en",
        providerUrl = "https://translate.example",
    )

    @Test
    fun `translates prose and restores entities`() = runTest {
        val provider = FakeProvider()
        val outcome = repository(provider).translate("Hola mundo #nostr", configured)

        outcome.shouldBeInstanceOf<TranslationOutcome.Translated>()
        outcome.text shouldBe "Hello world"
        outcome.sourceLanguage shouldBe "es"
        outcome.targetLanguage shouldBe "en"
        provider.calls shouldBe 1
    }

    @Test
    fun `entities are never sent to the provider`() = runTest {
        val provider = FakeProvider()
        val nsec = "nsec1qqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqq"
        val npub = "npub1qqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqq"
        repository(provider).translate(
            "Hola nostr:$npub mi clave es $nsec mira https://example.com #nostr",
            configured,
        )

        val sent = provider.lastText ?: ""
        sent.contains(nsec) shouldBe false
        sent.contains(npub) shouldBe false
        sent.contains("https://example.com") shouldBe false
        sent.contains("#nostr") shouldBe false
    }

    @Test
    fun `entity-only notes short-circuit without calling the provider`() = runTest {
        val provider = FakeProvider()
        val outcome = repository(provider).translate("https://example.com/only-link", configured)

        outcome shouldBe TranslationOutcome.NotTranslatable
        provider.calls shouldBe 0
    }

    @Test
    fun `missing provider configuration fails closed`() = runTest {
        val provider = FakeProvider()
        val outcome = repository(provider).translate(
            "Hola mundo esto es una nota",
            TranslationPreferences(targetLanguage = "en", providerUrl = ""),
        )

        outcome shouldBe TranslationOutcome.ProviderNotConfigured
        provider.calls shouldBe 0
    }

    @Test
    fun `same-language detection returns SameLanguage and caches the verdict`() = runTest {
        val provider = FakeProvider(result = ProviderResult(text = "Hello world", sourceLanguage = "en"))
        val repo = repository(provider)

        val first = repo.translate("Hello world this is a note", configured)
        first.shouldBeInstanceOf<TranslationOutcome.SameLanguage>()
        first.sourceLanguage shouldBe "en"

        val second = repo.translate("Hello world this is a note", configured)
        second.shouldBeInstanceOf<TranslationOutcome.SameLanguage>()
        provider.calls shouldBe 1
    }

    @Test
    fun `second translation of the same note is served from cache`() = runTest {
        val provider = FakeProvider()
        val repo = repository(provider)

        repo.translate("Hola mundo #nostr", configured)
        val second = repo.translate("Hola mundo #nostr", configured)

        second.shouldBeInstanceOf<TranslationOutcome.Translated>()
        provider.calls shouldBe 1
    }

    @Test
    fun `provider failure returns Failed outcome`() = runTest {
        val provider = FakeProvider(failure = TranslationProviderException("boom"))
        val outcome = repository(provider).translate("Hola mundo esto es una nota", configured)

        outcome.shouldBeInstanceOf<TranslationOutcome.Failed>()
    }

    @Test
    fun `translated notes are remembered per target language`() = runTest {
        val repo = repository(FakeProvider())
        repo.markTranslated(noteId = "note1", targetLanguage = "en")
        repo.wasTranslated(noteId = "note1", targetLanguage = "en") shouldBe true
        repo.wasTranslated(noteId = "note1", targetLanguage = "es") shouldBe false
        repo.wasTranslated(noteId = "note2", targetLanguage = "en") shouldBe false
    }

    @Test
    fun `testProvider returns failure when not configured`() = runTest {
        val result = repository(FakeProvider()).testProvider(TranslationPreferences(providerUrl = ""))
        result.isFailure shouldBe true
    }

    @Test
    fun `testProvider returns sample translation when provider works`() = runTest {
        val result = repository(FakeProvider()).testProvider(configured)
        result.getOrNull() shouldBe "Hello world"
    }
}
