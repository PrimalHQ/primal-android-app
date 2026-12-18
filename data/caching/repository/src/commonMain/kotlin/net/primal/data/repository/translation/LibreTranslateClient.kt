package net.primal.data.repository.translation

import io.github.aakira.napier.Napier
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val TAG = "LibreTranslateClient"
private const val MAX_RESPONSE_CHARS = 512 * 1024

@Serializable
data class LibreTranslateResponse(val translatedText: String = "")

@Serializable
private data class TranslateRequest(
    val q: String,
    val source: String,
    val target: String,
    val format: String = "text",
    val api_key: String? = null,
)

/**
 * Minimal LibreTranslate client (issue #1055).
 * LibreTranslate-first: geen vendor lock-in, self-host friendly, optionele API-key.
 */
class LibreTranslateClient(private val httpClient: HttpClient) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun translate(
        baseUrl: String,
        text: String,
        source: String = "auto",
        target: String,
        apiKey: String? = null,
    ): String? {
        if (text.isBlank()) return null
        val url = baseUrl.trimEnd('/') + "/translate"
        val payload = json.encodeToString(
            TranslateRequest.serializer(),
            TranslateRequest(q = text, source = source, target = target, api_key = apiKey?.takeIf { it.isNotBlank() }),
        )
        return try {
            val body = httpClient.preparePost(url) {
                header(HttpHeaders.ContentType, "application/json")
                setBody(payload)
            }.execute { response ->
                if (!response.status.isSuccess()) {
                    Napier.d(tag = TAG) { "HTTP ${response.status} for $url" }
                    return@execute null
                }
                response.bodyAsText()
            } ?: return null
            if (body.length > MAX_RESPONSE_CHARS) {
                Napier.d(tag = TAG) { "Response too large for $url" }
                return null
            }
            json.decodeFromString(LibreTranslateResponse.serializer(), body)
                .translatedText
                .takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            Napier.d(tag = TAG) { "Translate failed: ${e.message}" }
            null
        }
    }
}
