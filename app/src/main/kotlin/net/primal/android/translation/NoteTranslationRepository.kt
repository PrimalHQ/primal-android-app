package net.primal.android.translation

import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import net.primal.android.translation.di.LibreProvider
import net.primal.android.translation.di.OnDeviceProvider
import net.primal.core.utils.Result
import net.primal.core.utils.coroutines.DispatcherProvider
import net.primal.core.utils.getOrDefault
import net.primal.core.utils.runCatching

sealed interface TranslationOutcome {
    data class Translated(
        val text: String,
        val sourceLanguage: String?,
        val targetLanguage: String,
        val provider: TranslationProviderKind,
    ) : TranslationOutcome

    data class SameLanguage(val sourceLanguage: String) : TranslationOutcome

    data object NotTranslatable : TranslationOutcome

    data object ProviderNotConfigured : TranslationOutcome

    data class Failed(val error: Throwable) : TranslationOutcome
}

/**
 * Orchestrates note translation: shield entities, consult the bounded
 * cache, then attempt the providers in the user's configured order
 * (on-device first in automatic mode, with the configured server as
 * fallback). Providers only ever receive shielded text, entities are
 * restored afterwards, and any problem fails closed with the original
 * text untouched.
 *
 * Translation runs only when the UI asks for it (explicit tap, or the
 * user's auto-translate setting). Note text is never sent anywhere else.
 */
@Singleton
class NoteTranslationRepository @Inject constructor(
    @OnDeviceProvider private val onDeviceProvider: TranslationProvider,
    @LibreProvider private val libreProvider: TranslationProvider,
    private val cache: TranslationCache,
    private val dispatcherProvider: DispatcherProvider,
) {

    suspend fun translate(noteText: String, preferences: TranslationPreferences): TranslationOutcome {
        val target = preferences.resolveTargetLanguage()
        val shielded = shieldNoteText(noteText)
        val order = resolveProviderOrder(
            mode = preferences.providerMode,
            libreConfigured = preferences.isLibreConfigured,
        )
        val cacheKey = TranslationCache.cacheKey(
            payload = shielded.payload,
            targetLanguage = target,
            providerScope = providerScope(preferences),
        )
        val cached = cache.get(cacheKey)

        return when {
            countPayloadLetters(shielded) < MIN_TRANSLATABLE_LETTERS ->
                TranslationOutcome.NotTranslatable

            order.isEmpty() -> TranslationOutcome.ProviderNotConfigured
            cached != null -> cached.toOutcome(shielded = shielded, target = target)
            else -> attemptProviders(
                order = order,
                shielded = shielded,
                target = target,
                preferences = preferences,
                cacheKey = cacheKey,
            )
        }
    }

    private suspend fun attemptProviders(
        order: List<TranslationProviderKind>,
        shielded: ShieldedText,
        target: String,
        preferences: TranslationPreferences,
        cacheKey: String,
    ): TranslationOutcome {
        var outcome: TranslationOutcome? = null
        var lastFailure: Throwable? = null

        for (kind in order) {
            if (outcome != null) break
            when (val attempt = attemptProvider(kind, shielded, target, preferences)) {
                is ProviderAttempt.Translated -> outcome = handleProviderResult(
                    result = attempt.result,
                    provider = kind,
                    shielded = shielded,
                    target = target,
                    cacheKey = cacheKey,
                )

                is ProviderAttempt.SameLanguage -> {
                    cache.put(
                        cacheKey,
                        TranslationCache.Entry(
                            translatedPayload = null,
                            sourceLanguage = attempt.sourceLanguage,
                            provider = kind,
                        ),
                    )
                    outcome = TranslationOutcome.SameLanguage(sourceLanguage = attempt.sourceLanguage)
                }

                is ProviderAttempt.Failed -> lastFailure = attempt.error
                ProviderAttempt.NotApplicable -> Unit
            }
        }

        // No provider produced a result. A recorded failure means a provider
        // applied but errored (retryable); without one, nothing on this
        // device can translate yet, so point the user at setup.
        return outcome ?: lastFailure?.let { TranslationOutcome.Failed(it) }
            ?: TranslationOutcome.ProviderNotConfigured
    }

    private suspend fun attemptProvider(
        kind: TranslationProviderKind,
        shielded: ShieldedText,
        target: String,
        preferences: TranslationPreferences,
    ): ProviderAttempt {
        val provider = providerFor(kind)
        return try {
            val applicability = withContext(dispatcherProvider.io()) {
                provider.applicability(
                    text = shielded.payload,
                    targetLanguage = target,
                    preferences = preferences,
                )
            }
            when (applicability) {
                is ProviderApplicability.Applicable -> translateWithProvider(
                    kind = kind,
                    sourceLanguage = applicability.sourceLanguage,
                    shielded = shielded,
                    target = target,
                    preferences = preferences,
                )

                is ProviderApplicability.SameLanguage ->
                    ProviderAttempt.SameLanguage(sourceLanguage = applicability.sourceLanguage)

                is ProviderApplicability.NotApplicable -> ProviderAttempt.NotApplicable
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: TranslationProviderException) {
            ProviderAttempt.Failed(error)
        } catch (error: IOException) {
            ProviderAttempt.Failed(error)
        }
    }

    private suspend fun translateWithProvider(
        kind: TranslationProviderKind,
        sourceLanguage: String?,
        shielded: ShieldedText,
        target: String,
        preferences: TranslationPreferences,
    ): ProviderAttempt {
        val result = withContext(dispatcherProvider.io()) {
            providerFor(kind).translate(
                text = shielded.payload,
                sourceLanguage = sourceLanguage,
                targetLanguage = target,
                preferences = preferences,
            )
        }

        // On-device models occasionally drop or rewrite the alphanumeric
        // shield markers. Losing a marker would silently drop a mention or
        // link from the rendered note, so reject such results and let the
        // chain fall back. The server provider keeps its lenient restore.
        if (kind == TranslationProviderKind.OnDevice) {
            val missing = missingMarkerIndices(
                translatedPayload = result.text,
                prefix = shielded.prefix,
                slotCount = shielded.slots.size,
            )
            if (missing.isNotEmpty()) {
                return ProviderAttempt.Failed(
                    TranslationProviderException("On-device translation dropped note entities"),
                )
            }
        }

        return ProviderAttempt.Translated(result)
    }

    private fun handleProviderResult(
        result: ProviderResult,
        provider: TranslationProviderKind,
        shielded: ShieldedText,
        target: String,
        cacheKey: String,
    ): TranslationOutcome {
        val source = result.sourceLanguage
        val targetBase = normalizeLanguage(target).base

        return if (source != null && normalizeLanguage(source).base == targetBase) {
            cache.put(
                cacheKey,
                TranslationCache.Entry(translatedPayload = null, sourceLanguage = source, provider = provider),
            )
            TranslationOutcome.SameLanguage(sourceLanguage = source)
        } else {
            cache.put(
                cacheKey,
                TranslationCache.Entry(translatedPayload = result.text, sourceLanguage = source, provider = provider),
            )
            TranslationOutcome.Translated(
                text = restoreNoteText(result.text, shielded.slots, shielded.prefix),
                sourceLanguage = source,
                targetLanguage = target,
                provider = provider,
            )
        }
    }

    /**
     * Translates a short sample phrase through the configured provider
     * chain so the settings screen can verify setup end-to-end. Returns
     * the translated sample from the first provider that succeeds.
     */
    suspend fun testProvider(preferences: TranslationPreferences): Result<String> {
        val order = resolveProviderOrder(
            mode = preferences.providerMode,
            libreConfigured = preferences.isLibreConfigured,
        )
        if (order.isEmpty()) {
            return Result.failure(TranslationProviderException("No translation provider configured"))
        }

        val target = preferences.resolveTargetLanguage()
        val sample = if (normalizeLanguage(target).base == "en") {
            "Hola, esto es una prueba." to "es"
        } else {
            "Hello, this is a test." to "en"
        }

        var result: Result<String>? = null
        var lastFailure: Throwable? = null
        for (kind in order) {
            if (result != null) break
            when (val attempt = testWithProvider(kind, sample, target, preferences)) {
                is ProviderAttempt.Translated -> result = Result.success(attempt.result.text)
                is ProviderAttempt.SameLanguage -> result = Result.success(sample.first)
                is ProviderAttempt.Failed -> lastFailure = attempt.error
                ProviderAttempt.NotApplicable -> Unit
            }
        }
        return result ?: Result.failure(
            lastFailure ?: TranslationProviderException("No translation provider available"),
        )
    }

    private suspend fun testWithProvider(
        kind: TranslationProviderKind,
        sample: Pair<String, String>,
        target: String,
        preferences: TranslationPreferences,
    ): ProviderAttempt {
        val provider = providerFor(kind)
        return try {
            val applicability = withContext(dispatcherProvider.io()) {
                provider.applicability(text = sample.first, targetLanguage = target, preferences = preferences)
            }
            when (applicability) {
                is ProviderApplicability.Applicable -> {
                    val result = withContext(dispatcherProvider.io()) {
                        provider.translate(
                            text = sample.first,
                            sourceLanguage = applicability.sourceLanguage ?: sample.second,
                            targetLanguage = target,
                            preferences = preferences,
                        )
                    }
                    ProviderAttempt.Translated(result)
                }

                is ProviderApplicability.SameLanguage ->
                    ProviderAttempt.SameLanguage(sourceLanguage = applicability.sourceLanguage)

                is ProviderApplicability.NotApplicable -> ProviderAttempt.NotApplicable
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: TranslationProviderException) {
            ProviderAttempt.Failed(error)
        } catch (error: IOException) {
            ProviderAttempt.Failed(error)
        }
    }

    /** Whether this device offers on-device translation, for the settings screen. */
    suspend fun isOnDeviceTranslationSupported(): Boolean =
        runCatching { withContext(dispatcherProvider.io()) { onDeviceProvider.isSupported() } }
            .getOrDefault(false)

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
    fun wasTranslated(noteId: String, targetLanguage: String): Boolean = translatedNotes[noteId] == targetLanguage

    private fun providerFor(kind: TranslationProviderKind): TranslationProvider =
        when (kind) {
            TranslationProviderKind.OnDevice -> onDeviceProvider
            TranslationProviderKind.LibreTranslate -> libreProvider
        }

    private fun providerScope(preferences: TranslationPreferences): String {
        val endpoint = LibreTranslateProvider.normalizeLibreEndpoint(preferences.providerUrl)
        return "${preferences.providerMode.storageValue}|$endpoint"
    }

    private fun TranslationCache.Entry.toOutcome(shielded: ShieldedText, target: String): TranslationOutcome =
        if (translatedPayload == null) {
            TranslationOutcome.SameLanguage(sourceLanguage = sourceLanguage ?: target)
        } else {
            TranslationOutcome.Translated(
                text = restoreNoteText(translatedPayload, shielded.slots, shielded.prefix),
                sourceLanguage = sourceLanguage,
                targetLanguage = target,
                provider = provider,
            )
        }

    private sealed interface ProviderAttempt {
        data class Translated(val result: ProviderResult) : ProviderAttempt
        data class SameLanguage(val sourceLanguage: String) : ProviderAttempt
        data class Failed(val error: Throwable) : ProviderAttempt
        data object NotApplicable : ProviderAttempt
    }

    private companion object {
        const val MIN_TRANSLATABLE_LETTERS = 3
        const val MAX_TRACKED_NOTES = 500
    }
}
