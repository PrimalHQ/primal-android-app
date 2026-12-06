package net.primal.android.translation

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import java.io.IOException
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import net.primal.core.networking.factory.HttpClientFactory
import net.primal.core.utils.runCatching

data class ProviderResult(
    val text: String,
    val sourceLanguage: String?,
)

class TranslationProviderException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/**
 * A translation backend. Implementations receive shielded text only (see
 * [shieldNoteText]); raw note entities never reach a provider.
 */
interface TranslationProvider {
    suspend fun translate(
        text: String,
        sourceLanguage: String?,
        targetLanguage: String,
        preferences: TranslationPreferences,
    ): ProviderResult
}

/**
 * LibreTranslate-compatible provider.
 *
 * There is no bundled endpoint and no bundled API key: the user configures
 * their own (self-hosted or public) instance in settings, and translation
 * stays unavailable until they do. Only documented API surface is used
 * (`POST /translate`); no undocumented third-party endpoints.
 *
 * The HTTP client intentionally does not install the default logging
 * configuration, so note text is never written to logs.
 */
@Singleton
class LibreTranslateProvider @Inject constructor() : TranslationProvider {

    private val httpClient: HttpClient by lazy {
        HttpClientFactory.createHttpClient {
            install(ContentNegotiation) {
                json(json = providerJson)
            }
            install(HttpTimeout) {
                requestTimeoutMillis = REQUEST_TIMEOUT_MS
                connectTimeoutMillis = CONNECT_TIMEOUT_MS
                socketTimeoutMillis = REQUEST_TIMEOUT_MS
            }
            expectSuccess = false
        }
    }

    override suspend fun translate(
        text: String,
        sourceLanguage: String?,
        targetLanguage: String,
        preferences: TranslationPreferences,
    ): ProviderResult {
        val base = normalizeLibreEndpoint(preferences.providerUrl)
        if (base.isEmpty()) {
            throw TranslationProviderException("No translation endpoint configured")
        }

        val response = try {
            httpClient.post("$base/translate") {
                contentType(ContentType.Application.Json)
                setBody(
                    buildLibreRequestBody(
                        text = text,
                        sourceLanguage = sourceLanguage,
                        targetLanguage = targetLanguage,
                        apiKey = preferences.providerApiKey,
                    ).toString(),
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: IOException) {
            throw TranslationProviderException("Translation request failed", error)
        } catch (error: IllegalArgumentException) {
            throw TranslationProviderException("Translation request failed", error)
        }

        if (!response.status.isSuccess()) {
            throw TranslationProviderException("Translation request failed (${response.status.value})")
        }

        return try {
            parseLibreResponse(response.bodyAsText())
        } catch (error: CancellationException) {
            throw error
        } catch (error: IOException) {
            throw TranslationProviderException("Translation request failed", error)
        }
    }

    companion object {
        private const val REQUEST_TIMEOUT_MS = 15_000L
        private const val CONNECT_TIMEOUT_MS = 10_000L

        private val providerJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        fun normalizeLibreEndpoint(endpoint: String): String =
            endpoint.trim().trimEnd('/').removeSuffix("/translate").trimEnd('/')

        fun isValidLibreEndpoint(endpoint: String): Boolean {
            val normalized = normalizeLibreEndpoint(endpoint)
            val uri = if (normalized.isEmpty()) {
                null
            } else {
                runCatching { URI(normalized) }.getOrNull()
            }
            val scheme = uri?.scheme?.lowercase()
            return (scheme == "https" || scheme == "http") && !uri?.host.isNullOrBlank()
        }

        /** LibreTranslate expects ISO 639-1 codes; `zt` is its Traditional Chinese code. */
        fun toLibreLanguageCode(tag: String): String {
            val normalized = normalizeLanguage(tag)
            return if (normalized.full.equals("zh-TW", ignoreCase = true)) "zt" else normalized.base
        }

        fun buildLibreRequestBody(
            text: String,
            sourceLanguage: String?,
            targetLanguage: String,
            apiKey: String,
        ): JsonObject = buildJsonObject {
            put("q", text)
            put("source", sourceLanguage?.let { toLibreLanguageCode(it) } ?: "auto")
            put("target", toLibreLanguageCode(targetLanguage))
            put("format", "text")
            if (apiKey.isNotBlank()) {
                put("api_key", apiKey)
            }
        }

        fun parseLibreResponse(body: String): ProviderResult {
            val root = runCatching { providerJson.parseToJsonElement(body).jsonObject }.getOrNull()
                ?: throw TranslationProviderException("Translation provider returned an invalid response")

            val translated = root["translatedText"]?.jsonPrimitive?.contentOrNull
            if (translated.isNullOrEmpty()) {
                throw TranslationProviderException("Translation provider returned no translation")
            }

            val detected = root["detectedLanguage"]?.jsonObject?.get("language")?.jsonPrimitive?.contentOrNull
            return ProviderResult(text = translated, sourceLanguage = detected)
        }
    }
}
