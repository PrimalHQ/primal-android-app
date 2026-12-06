package net.primal.android.translation

import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import net.primal.core.utils.Result
import net.primal.core.utils.coroutines.DispatcherProvider

sealed interface TranslationOutcome {
    data class Translated(
        val text: String,
        val sourceLanguage: String?,
        val targetLanguage: String,
    ) : TranslationOutcome

    data class SameLanguage(val sourceLanguage: String) : TranslationOutcome

    data object NotTranslatable : TranslationOutcome

    data object ProviderNotConfigured : TranslationOutcome

    data class Failed(val error: Throwable) : TranslationOutcome
}

/**
 * Orchestrates note translation: shield entities, consult the bounded
 * cache, call the configured provider with shielded text only, restore
 * entities, and fail closed (original text untouched) on any problem.
 *
 * Translation runs only when the UI asks for it (explicit tap, or the
 * user's auto-translate setting). Note text is never sent anywhere else.
 */
@Singleton
class NoteTranslationRepository @Inject constructor(
    private val provider: TranslationProvider,
    private val cache: TranslationCache,
    private val dispatcherProvider: DispatcherProvider,
) {

    suspend fun translate(noteText: String, preferences: TranslationPreferences): TranslationOutcome {
        val target = preferences.resolveTargetLanguage()
        val shielded = shieldNoteText(noteText)

        return when {
            countPayloadLetters(shielded) < MIN_TRANSLATABLE_LETTERS -> TranslationOutcome.NotTranslatable
            !preferences.isProviderConfigured -> TranslationOutcome.ProviderNotConfigured
            else -> translateConfigured(shielded = shielded, target = target, preferences = preferences)
        }
    }

    private suspend fun translateConfigured(
        shielded: ShieldedText,
        target: String,
        preferences: TranslationPreferences,
    ): TranslationOutcome {
        val endpoint = LibreTranslateProvider.normalizeLibreEndpoint(preferences.providerUrl)
        val cacheKey = TranslationCache.cacheKey(
            payload = shielded.payload,
            targetLanguage = target,
            endpoint = endpoint,
        )

        val cachedOutcome = cache.get(cacheKey)?.toOutcome(shielded = shielded, target = target)
        val outcome = if (cachedOutcome != null) {
            cachedOutcome
        } else {
            try {
                val result = withContext(dispatcherProvider.io()) {
                    provider.translate(
                        text = shielded.payload,
                        sourceLanguage = null,
                        targetLanguage = target,
                        preferences = preferences,
                    )
                }
                handleProviderResult(
                    result = result,
                    shielded = shielded,
                    target = target,
                    cacheKey = cacheKey,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: TranslationProviderException) {
                TranslationOutcome.Failed(error)
            } catch (error: IOException) {
                TranslationOutcome.Failed(error)
            }
        }

        return outcome
    }

    private fun handleProviderResult(
        result: ProviderResult,
        shielded: ShieldedText,
        target: String,
        cacheKey: String,
    ): TranslationOutcome {
        val source = result.sourceLanguage
        val targetBase = normalizeLanguage(target).base

        return if (source != null && normalizeLanguage(source).base == targetBase) {
            cache.put(cacheKey, TranslationCache.Entry(translatedPayload = null, sourceLanguage = source))
            TranslationOutcome.SameLanguage(sourceLanguage = source)
        } else {
            cache.put(
                cacheKey,
                TranslationCache.Entry(translatedPayload = result.text, sourceLanguage = source),
            )
            TranslationOutcome.Translated(
                text = restoreNoteText(result.text, shielded.slots, shielded.prefix),
                sourceLanguage = source,
                targetLanguage = target,
            )
        }
    }

    /**
     * Translates a short sample phrase so the settings screen can verify the
     * configured endpoint end-to-end. Returns the translated sample.
     */
    suspend fun testProvider(preferences: TranslationPreferences): Result<String> {
        if (!preferences.isProviderConfigured) {
            return Result.failure(TranslationProviderException("No translation endpoint configured"))
        }
        val target = preferences.resolveTargetLanguage()
        val sample = if (normalizeLanguage(target).base == "en") {
            "Hola, esto es una prueba." to "es"
        } else {
            "Hello, this is a test." to "en"
        }
        return try {
            val result = withContext(dispatcherProvider.io()) {
                provider.translate(
                    text = sample.first,
                    sourceLanguage = sample.second,
                    targetLanguage = target,
                    preferences = preferences,
                )
            }
            Result.success(result.text)
        } catch (error: CancellationException) {
            throw error
        } catch (error: TranslationProviderException) {
            Result.failure(error)
        } catch (error: IOException) {
            Result.failure(error)
        }
    }

    fun clearCache() = cache.clear()

    /**
     * Notes the user already translated in this session, so opening the
     * thread view shows the translation again (served from cache) instead
     * of asking for another tap.
     */
    private val translatedNotes = LinkedHashMap<String, String>()

    @Synchronized
    fun markTranslated(noteId: String, targetLanguage: String) {
        translatedNotes[noteId] = targetLanguage
        while (translatedNotes.size > MAX_TRACKED_NOTES) {
            translatedNotes.remove(translatedNotes.keys.first())
        }
    }

    @Synchronized
    fun wasTranslated(noteId: String, targetLanguage: String): Boolean =
        translatedNotes[noteId] == targetLanguage

    private fun TranslationCache.Entry.toOutcome(shielded: ShieldedText, target: String): TranslationOutcome =
        if (translatedPayload == null) {
            TranslationOutcome.SameLanguage(sourceLanguage = sourceLanguage ?: target)
        } else {
            TranslationOutcome.Translated(
                text = restoreNoteText(translatedPayload, shielded.slots, shielded.prefix),
                sourceLanguage = sourceLanguage,
                targetLanguage = target,
            )
        }

    private companion object {
        const val MIN_TRANSLATABLE_LETTERS = 3
        const val MAX_TRACKED_NOTES = 500
    }
}
