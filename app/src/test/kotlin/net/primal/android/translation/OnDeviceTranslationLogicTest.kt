package net.primal.android.translation

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.Test

class OnDeviceTranslationLogicTest {

    private fun capability(
        source: String,
        target: String,
        state: OnDeviceCapabilityState = OnDeviceCapabilityState.OnDevice,
    ) = OnDeviceCapability(sourceTag = source, targetTag = target, state = state)

    private fun detected(tag: String, confidence: Float) = DetectedLanguage(tag = tag, confidence = confidence)

    @Test
    fun `provider order puts on-device first in auto mode`() {
        resolveProviderOrder(TranslationProviderMode.Auto, libreConfigured = true) shouldBe
            listOf(TranslationProviderKind.OnDevice, TranslationProviderKind.LibreTranslate)
        resolveProviderOrder(TranslationProviderMode.Auto, libreConfigured = false) shouldBe
            listOf(TranslationProviderKind.OnDevice)
    }

    @Test
    fun `provider order contains only the server in libre only mode`() {
        resolveProviderOrder(TranslationProviderMode.LibreOnly, libreConfigured = true) shouldBe
            listOf(TranslationProviderKind.LibreTranslate)
        resolveProviderOrder(TranslationProviderMode.LibreOnly, libreConfigured = false) shouldBe
            emptyList()
    }

    @Test
    fun `provider mode storage round-trips and defaults to auto`() {
        TranslationProviderMode.fromStorage("auto") shouldBe TranslationProviderMode.Auto
        TranslationProviderMode.fromStorage("libre_only") shouldBe TranslationProviderMode.LibreOnly
        TranslationProviderMode.fromStorage("") shouldBe TranslationProviderMode.Auto
        TranslationProviderMode.fromStorage("unknown") shouldBe TranslationProviderMode.Auto
    }

    @Test
    fun `missing or low-confidence detection is not applicable`() {
        val capabilities = listOf(capability("es", "en"))

        decideOnDeviceApplicability(null, "en", capabilities)
            .shouldBeInstanceOf<ProviderApplicability.NotApplicable>()
        decideOnDeviceApplicability(detected("es", 0.4f), "en", capabilities)
            .shouldBeInstanceOf<ProviderApplicability.NotApplicable>()
    }

    @Test
    fun `confident same-language detection returns SameLanguage`() {
        val outcome = decideOnDeviceApplicability(detected("en", 0.95f), "en", emptyList())
        outcome.shouldBeInstanceOf<ProviderApplicability.SameLanguage>()
        outcome.sourceLanguage shouldBe "en"
    }

    @Test
    fun `unconfident same-language detection defers to the fallback`() {
        decideOnDeviceApplicability(detected("en", 0.6f), "en", emptyList())
            .shouldBeInstanceOf<ProviderApplicability.NotApplicable>()
    }

    @Test
    fun `supported pair with a ready model is applicable`() {
        val outcome = decideOnDeviceApplicability(
            detected("es", 0.9f),
            "en",
            listOf(capability("es", "en")),
        )
        outcome.shouldBeInstanceOf<ProviderApplicability.Applicable>()
        outcome.sourceLanguage shouldBe "es"
    }

    @Test
    fun `downloadable and downloading pairs are applicable`() {
        decideOnDeviceApplicability(
            detected("es", 0.9f),
            "en",
            listOf(capability("es", "en", OnDeviceCapabilityState.AvailableToDownload)),
        ).shouldBeInstanceOf<ProviderApplicability.Applicable>()

        decideOnDeviceApplicability(
            detected("es", 0.9f),
            "en",
            listOf(capability("es", "en", OnDeviceCapabilityState.Downloading)),
        ).shouldBeInstanceOf<ProviderApplicability.Applicable>()
    }

    @Test
    fun `unavailable and unsupported pairs are not applicable`() {
        decideOnDeviceApplicability(
            detected("es", 0.9f),
            "en",
            listOf(capability("es", "en", OnDeviceCapabilityState.NotAvailable)),
        ).shouldBeInstanceOf<ProviderApplicability.NotApplicable>()

        decideOnDeviceApplicability(
            detected("es", 0.9f),
            "ja",
            listOf(capability("es", "en")),
        ).shouldBeInstanceOf<ProviderApplicability.NotApplicable>()
    }

    @Test
    fun `capability matching prefers ready pairs over downloadable ones`() {
        val downloadableExact = capability("es", "en", OnDeviceCapabilityState.AvailableToDownload)
        val readyBase = capability("es", "en-GB", OnDeviceCapabilityState.OnDevice)

        findOnDeviceCapability(listOf(downloadableExact, readyBase), "es", "en") shouldBe readyBase
    }

    @Test
    fun `capability matching prefers exact tags among ready pairs`() {
        val baseMatch = capability("es", "en-GB")
        val exactMatch = capability("es", "en")

        findOnDeviceCapability(listOf(baseMatch, exactMatch), "es", "en") shouldBe exactMatch
    }

    @Test
    fun `capability matching handles chinese script variants`() {
        val traditional = capability("zh-Hans", "zh-Hant")

        findOnDeviceCapability(listOf(traditional), "zh-CN", "zh-TW") shouldBe traditional
    }

    @Test
    fun `capability matching returns null for unsupported pairs`() {
        findOnDeviceCapability(listOf(capability("es", "en")), "fr", "en") shouldBe null
        findOnDeviceCapability(emptyList(), "es", "en") shouldBe null
    }

    @Test
    fun `same language checks base language and script compatibility`() {
        isSameLanguageForTranslation("es", "es") shouldBe true
        isSameLanguageForTranslation("pt-BR", "pt") shouldBe true
        isSameLanguageForTranslation("es", "en") shouldBe false
        isSameLanguageForTranslation("zh", "zh-CN") shouldBe true
        isSameLanguageForTranslation("zh-Hans", "zh-TW") shouldBe false
        isSameLanguageForTranslation("zh-CN", "zh-TW") shouldBe false
        isSameLanguageForTranslation("zh-Hant", "zh-TW") shouldBe true
    }

    @Test
    fun `script detection infers chinese scripts from region`() {
        scriptOf("zh-TW") shouldBe "Hant"
        scriptOf("zh-HK") shouldBe "Hant"
        scriptOf("zh-CN") shouldBe "Hans"
        scriptOf("zh-Hans") shouldBe "Hans"
        scriptOf("zh") shouldBe ""
        scriptOf("en") shouldBe ""
    }
}
