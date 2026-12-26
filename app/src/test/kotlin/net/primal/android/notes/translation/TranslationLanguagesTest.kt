package net.primal.android.notes.translation

import io.kotest.matchers.shouldBe
import java.util.Locale
import org.junit.Test

class TranslationLanguagesTest {

    @Test
    fun normalizesChineseAndLegacyLanguageCodes() {
        TranslationLanguages.normalize("zh-Hans") shouldBe "zh-CN"
        TranslationLanguages.normalize("zh-TW") shouldBe "zh-TW"
        TranslationLanguages.normalize("in") shouldBe "id"
        TranslationLanguages.normalize("pt-BR") shouldBe "pt"
    }

    @Test
    fun blankPreferenceFallsBackToTheDeviceLanguage() {
        TranslationLanguages.resolveTarget("", Locale.US) shouldBe "en"
        TranslationLanguages.resolveTarget("es", Locale.US) shouldBe "es"
    }

    @Test
    fun comparesLanguagesWithoutRegion() {
        TranslationLanguages.sameLanguage("en-US", "en") shouldBe true
        TranslationLanguages.sameLanguage("es", "en") shouldBe false
    }
}
