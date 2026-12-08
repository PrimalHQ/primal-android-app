package net.primal.android.translation

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

class LibreTranslateProviderTest {

    @Test
    fun `normalizeLibreEndpoint trims trailing slashes and translate suffix`() {
        LibreTranslateProvider.normalizeLibreEndpoint("https://translate.example/") shouldBe
            "https://translate.example"
        LibreTranslateProvider.normalizeLibreEndpoint("https://translate.example/translate") shouldBe
            "https://translate.example"
        LibreTranslateProvider.normalizeLibreEndpoint("  https://translate.example///  ") shouldBe
            "https://translate.example"
        LibreTranslateProvider.normalizeLibreEndpoint("") shouldBe ""
    }

    @Test
    fun `isValidLibreEndpoint accepts http and https urls with a host`() {
        LibreTranslateProvider.isValidLibreEndpoint("https://translate.example") shouldBe true
        LibreTranslateProvider.isValidLibreEndpoint("http://localhost:5000") shouldBe true
        LibreTranslateProvider.isValidLibreEndpoint("https://translate.example/translate") shouldBe true
    }

    @Test
    fun `isValidLibreEndpoint rejects invalid urls`() {
        LibreTranslateProvider.isValidLibreEndpoint("") shouldBe false
        LibreTranslateProvider.isValidLibreEndpoint("not a url") shouldBe false
        LibreTranslateProvider.isValidLibreEndpoint("ftp://translate.example") shouldBe false
        LibreTranslateProvider.isValidLibreEndpoint("translate.example") shouldBe false
    }

    @Test
    fun `toLibreLanguageCode maps bcp47 tags to libretranslate codes`() {
        LibreTranslateProvider.toLibreLanguageCode("en") shouldBe "en"
        LibreTranslateProvider.toLibreLanguageCode("pt-BR") shouldBe "pt"
        LibreTranslateProvider.toLibreLanguageCode("zh-CN") shouldBe "zh"
        LibreTranslateProvider.toLibreLanguageCode("zh-TW") shouldBe "zt"
    }

    @Test
    fun `buildLibreRequestBody includes query languages and format`() {
        val body = LibreTranslateProvider.buildLibreRequestBody(
            text = "Hola",
            sourceLanguage = null,
            targetLanguage = "en",
            apiKey = "",
        )
        body["q"]?.jsonPrimitive?.content shouldBe "Hola"
        body["source"]?.jsonPrimitive?.content shouldBe "auto"
        body["target"]?.jsonPrimitive?.content shouldBe "en"
        body["format"]?.jsonPrimitive?.content shouldBe "text"
        body.containsKey("api_key") shouldBe false
    }

    @Test
    fun `buildLibreRequestBody includes api key only when set`() {
        val body = LibreTranslateProvider.buildLibreRequestBody(
            text = "Hola",
            sourceLanguage = "es",
            targetLanguage = "zh-TW",
            apiKey = "secret-key",
        )
        body["source"]?.jsonPrimitive?.content shouldBe "es"
        body["target"]?.jsonPrimitive?.content shouldBe "zt"
        body["api_key"]?.jsonPrimitive?.content shouldBe "secret-key"
    }

    @Test
    fun `parseLibreResponse extracts translation and detected language`() {
        val result = LibreTranslateProvider.parseLibreResponse(
            """{"translatedText":"Hello world","detectedLanguage":{"language":"es","confidence":92}}""",
        )
        result.text shouldBe "Hello world"
        result.sourceLanguage shouldBe "es"
    }

    @Test
    fun `parseLibreResponse tolerates missing detected language`() {
        val result = LibreTranslateProvider.parseLibreResponse("""{"translatedText":"Hello"}""")
        result.text shouldBe "Hello"
        result.sourceLanguage shouldBe null
    }

    @Test
    fun `parseLibreResponse rejects missing translation`() {
        shouldThrow<TranslationProviderException> {
            LibreTranslateProvider.parseLibreResponse("""{"error":"bad request"}""")
        }.message shouldContain "no translation"
    }

    @Test
    fun `parseLibreResponse rejects malformed json`() {
        shouldThrow<TranslationProviderException> {
            LibreTranslateProvider.parseLibreResponse("not json")
        }
    }
}
