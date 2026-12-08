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
        var applicabilityResult: ProviderApplicability = ProviderApplicability.Applicable(sourceLanguage = null),
        var result: ProviderResult = ProviderResult(text = "Hello world", sourceLanguage = "es"),
        var failure: Throwable? = null,
        var transform: ((String) -> String)? = null,
    ) : TranslationProvider {
        var calls: Int = 0
        var applicabilityCalls: Int = 0
        var lastText: String? = null
        var lastSourceLanguage: String? = null

        override suspend fun applicability(
            text: String,
            targetLanguage: String,
            preferences: TranslationPreferences,
        ): ProviderApplicability {
            applicabilityCalls++
            return applicabilityResult
        }

        override suspend fun translate(
            text: String,
            sourceLanguage: String?,
            targetLanguage: String,
            preferences: TranslationPreferences,
        ): ProviderResult {
            calls++
            lastText = text
            lastSourceLanguage = sourceLanguage
            failure?.let { throw it }
            val transformed = transform?.invoke(text)
            return if (transformed != null) {
                ProviderResult(text = transformed, sourceLanguage = result.sourceLanguage)
            } else {
                result
            }
        }
    }

    private val testDispatchers = object : DispatcherProvider {
        override fun io(): CoroutineDispatcher = Dispatchers.Unconfined
        override fun main(): CoroutineDispatcher = Dispatchers.Unconfined
    }

    private fun repository(
        onDevice: FakeProvider = FakeProvider(
            applicabilityResult = ProviderApplicability.NotApplicable("unsupported in test"),
        ),
        libre: FakeProvider = FakeProvider(),
    ) = NoteTranslationRepository(
        onDeviceProvider = onDevice,
        libreProvider = libre,
        cache = TranslationCache(),
        dispatcherProvider = testDispatchers,
    )

    private val libreOnlyConfigured = TranslationPreferences(
        targetLanguage = "en",
        providerUrl = "https://translate.example",
        providerMode = TranslationProviderMode.LibreOnly,
    )

    private val autoConfigured = TranslationPreferences(
        targetLanguage = "en",
        providerUrl = "https://translate.example",
        providerMode = TranslationProviderMode.Auto,
    )

    private val autoUnconfigured = TranslationPreferences(
        targetLanguage = "en",
        providerUrl = "",
        providerMode = TranslationProviderMode.Auto,
    )

    private fun onDeviceApplicable(
        transform: ((String) -> String)? = null,
        result: ProviderResult = ProviderResult(text = "Hello world", sourceLanguage = "es"),
    ) = FakeProvider(
        applicabilityResult = ProviderApplicability.Applicable(sourceLanguage = "es"),
        result = result,
        transform = transform,
    )

    @Test
    fun `translates prose and restores entities via server in libre only mode`() =
        runTest {
            val libre = FakeProvider()
            val outcome = repository(libre = libre).translate("Hola mundo #nostr", libreOnlyConfigured)

            outcome.shouldBeInstanceOf<TranslationOutcome.Translated>()
            outcome.text shouldBe "Hello world"
            outcome.sourceLanguage shouldBe "es"
            outcome.targetLanguage shouldBe "en"
            outcome.provider shouldBe TranslationProviderKind.LibreTranslate
            libre.calls shouldBe 1
        }

    @Test
    fun `entities are never sent to the provider`() =
        runTest {
            val libre = FakeProvider()
            val nsec = "nsec1qqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqq"
            val npub = "npub1qqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqq"
            repository(libre = libre).translate(
                "Hola nostr:$npub mi clave es $nsec mira https://example.com #nostr",
                libreOnlyConfigured,
            )

            val sent = libre.lastText ?: ""
            sent.contains(nsec) shouldBe false
            sent.contains(npub) shouldBe false
            sent.contains("https://example.com") shouldBe false
            sent.contains("#nostr") shouldBe false
        }

    @Test
    fun `entity-only notes short-circuit without calling any provider`() =
        runTest {
            val onDevice = onDeviceApplicable()
            val libre = FakeProvider()
            val outcome = repository(onDevice, libre).translate("https://example.com/only-link", autoConfigured)

            outcome shouldBe TranslationOutcome.NotTranslatable
            onDevice.calls shouldBe 0
            libre.calls shouldBe 0
        }

    @Test
    fun `libre only mode without a server fails closed without consulting on-device`() =
        runTest {
            val onDevice = onDeviceApplicable()
            val libre = FakeProvider()
            val outcome = repository(onDevice, libre).translate(
                "Hola mundo esto es una nota",
                TranslationPreferences(
                    targetLanguage = "en",
                    providerUrl = "",
                    providerMode = TranslationProviderMode.LibreOnly,
                ),
            )

            outcome shouldBe TranslationOutcome.ProviderNotConfigured
            onDevice.applicabilityCalls shouldBe 0
            libre.calls shouldBe 0
        }

    @Test
    fun `auto mode without any applicable provider fails closed`() =
        runTest {
            val libre = FakeProvider()
            val outcome = repository(libre = libre).translate("Hola mundo esto es una nota", autoUnconfigured)

            outcome shouldBe TranslationOutcome.ProviderNotConfigured
            libre.calls shouldBe 0
        }

    @Test
    fun `auto mode translates on device without a configured server`() =
        runTest {
            val onDevice = onDeviceApplicable(transform = { it.replace("Hola", "Hello").replace("mundo", "world") })
            val libre = FakeProvider()
            val outcome = repository(onDevice, libre).translate("Hola mundo #nostr", autoUnconfigured)

            outcome.shouldBeInstanceOf<TranslationOutcome.Translated>()
            outcome.text shouldBe "Hello world #nostr"
            outcome.sourceLanguage shouldBe "es"
            outcome.provider shouldBe TranslationProviderKind.OnDevice
            onDevice.calls shouldBe 1
            onDevice.lastSourceLanguage shouldBe "es"
            libre.calls shouldBe 0
        }

    @Test
    fun `auto mode falls back to server when on-device is not applicable`() =
        runTest {
            val libre = FakeProvider()
            val outcome = repository(libre = libre).translate("Hola mundo #nostr", autoConfigured)

            outcome.shouldBeInstanceOf<TranslationOutcome.Translated>()
            outcome.provider shouldBe TranslationProviderKind.LibreTranslate
            libre.calls shouldBe 1
        }

    @Test
    fun `auto mode falls back to server when on-device translation fails`() =
        runTest {
            val onDevice = onDeviceApplicable().apply { failure = TranslationProviderException("model error") }
            val libre = FakeProvider()
            val outcome = repository(onDevice, libre).translate("Hola mundo esto es una nota", autoConfigured)

            outcome.shouldBeInstanceOf<TranslationOutcome.Translated>()
            outcome.provider shouldBe TranslationProviderKind.LibreTranslate
            onDevice.calls shouldBe 1
            libre.calls shouldBe 1
        }

    @Test
    fun `auto mode returns Failed when on-device fails and no server is configured`() =
        runTest {
            val onDevice = onDeviceApplicable().apply { failure = TranslationProviderException("model error") }
            val outcome = repository(onDevice = onDevice).translate("Hola mundo esto es una nota", autoUnconfigured)

            outcome.shouldBeInstanceOf<TranslationOutcome.Failed>()
        }

    @Test
    fun `on-device result that drops entity markers falls back to server`() =
        runTest {
            // The fake returns plain text without the shield markers, simulating
            // an on-device model that dropped the hashtag slot.
            val onDevice = onDeviceApplicable()
            val libre = FakeProvider()
            val outcome = repository(onDevice, libre).translate("Hola mundo #nostr", autoConfigured)

            outcome.shouldBeInstanceOf<TranslationOutcome.Translated>()
            outcome.provider shouldBe TranslationProviderKind.LibreTranslate
            onDevice.calls shouldBe 1
            libre.calls shouldBe 1
        }

    @Test
    fun `on-device same-language verdict short-circuits and is cached`() =
        runTest {
            val onDevice = FakeProvider(
                applicabilityResult = ProviderApplicability.SameLanguage(sourceLanguage = "en"),
            )
            val libre = FakeProvider()
            val repo = repository(onDevice, libre)

            val first = repo.translate("Hello world this is a note", autoConfigured)
            first.shouldBeInstanceOf<TranslationOutcome.SameLanguage>()
            first.sourceLanguage shouldBe "en"

            val second = repo.translate("Hello world this is a note", autoConfigured)
            second.shouldBeInstanceOf<TranslationOutcome.SameLanguage>()
            onDevice.applicabilityCalls shouldBe 1
            libre.calls shouldBe 0
        }

    @Test
    fun `server same-language detection returns SameLanguage and caches the verdict`() =
        runTest {
            val libre = FakeProvider(result = ProviderResult(text = "Hello world", sourceLanguage = "en"))
            val repo = repository(libre = libre)

            val first = repo.translate("Hello world this is a note", libreOnlyConfigured)
            first.shouldBeInstanceOf<TranslationOutcome.SameLanguage>()
            first.sourceLanguage shouldBe "en"

            val second = repo.translate("Hello world this is a note", libreOnlyConfigured)
            second.shouldBeInstanceOf<TranslationOutcome.SameLanguage>()
            libre.calls shouldBe 1
        }

    @Test
    fun `second translation of the same note is served from cache with provider attribution`() =
        runTest {
            val onDevice = onDeviceApplicable(transform = { it.replace("Hola", "Hello") })
            val repo = repository(onDevice = onDevice)

            repo.translate("Hola mundo #nostr", autoUnconfigured)
            val second = repo.translate("Hola mundo #nostr", autoUnconfigured)

            second.shouldBeInstanceOf<TranslationOutcome.Translated>()
            second.provider shouldBe TranslationProviderKind.OnDevice
            onDevice.calls shouldBe 1
        }

    @Test
    fun `switching provider mode does not serve the other mode's cached result`() =
        runTest {
            val onDevice = onDeviceApplicable(transform = { it.replace("Hola", "Hello") })
            val libre = FakeProvider()
            val repo = repository(onDevice, libre)

            val autoOutcome = repo.translate("Hola mundo #nostr", autoConfigured)
            autoOutcome.shouldBeInstanceOf<TranslationOutcome.Translated>()
            autoOutcome.provider shouldBe TranslationProviderKind.OnDevice

            val libreOutcome = repo.translate("Hola mundo #nostr", libreOnlyConfigured)
            libreOutcome.shouldBeInstanceOf<TranslationOutcome.Translated>()
            libreOutcome.provider shouldBe TranslationProviderKind.LibreTranslate
            libre.calls shouldBe 1
        }

    @Test
    fun `provider failure returns Failed outcome`() =
        runTest {
            val libre = FakeProvider(failure = TranslationProviderException("boom"))
            val outcome = repository(libre = libre).translate("Hola mundo esto es una nota", libreOnlyConfigured)

            outcome.shouldBeInstanceOf<TranslationOutcome.Failed>()
        }

    @Test
    fun `translated notes are remembered per target language`() =
        runTest {
            val repo = repository()
            repo.markTranslated(noteId = "note1", targetLanguage = "en")
            repo.wasTranslated(noteId = "note1", targetLanguage = "en") shouldBe true
            repo.wasTranslated(noteId = "note1", targetLanguage = "es") shouldBe false
            repo.wasTranslated(noteId = "note2", targetLanguage = "en") shouldBe false
        }

    @Test
    fun `testProvider returns failure when nothing is configured`() =
        runTest {
            val libreOnly = repository().testProvider(
                TranslationPreferences(providerUrl = "", providerMode = TranslationProviderMode.LibreOnly),
            )
            libreOnly.isFailure shouldBe true

            val auto = repository().testProvider(autoUnconfigured)
            auto.isFailure shouldBe true
        }

    @Test
    fun `testProvider returns sample translation from the server in libre only mode`() =
        runTest {
            val result = repository().testProvider(libreOnlyConfigured)
            result.getOrNull() shouldBe "Hello world"
        }

    @Test
    fun `testProvider uses on-device translation in auto mode without a server`() =
        runTest {
            val onDevice = onDeviceApplicable(transform = { "Hello, this is a test." })
            val result = repository(onDevice = onDevice).testProvider(autoUnconfigured)
            result.getOrNull() shouldBe "Hello, this is a test."
        }

    @Test
    fun `testProvider falls back to the server when on-device cannot translate the sample`() =
        runTest {
            val onDevice = onDeviceApplicable().apply { failure = TranslationProviderException("model error") }
            val result = repository(onDevice = onDevice).testProvider(autoConfigured)
            result.getOrNull() shouldBe "Hello world"
        }
}
