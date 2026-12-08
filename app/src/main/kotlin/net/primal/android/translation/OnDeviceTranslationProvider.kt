package net.primal.android.translation

import android.content.Context
import android.icu.util.ULocale
import android.os.Build
import android.os.CancellationSignal
import android.view.textclassifier.TextClassificationManager
import android.view.textclassifier.TextLanguage
import android.view.translation.TranslationCapability
import android.view.translation.TranslationContext
import android.view.translation.TranslationManager
import android.view.translation.TranslationRequest
import android.view.translation.TranslationRequestValue
import android.view.translation.TranslationResponse
import android.view.translation.TranslationResponseValue
import android.view.translation.TranslationSpec
import android.view.translation.Translator
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import net.primal.core.utils.getOrDefault
import net.primal.core.utils.getOrElse
import net.primal.core.utils.runCatching

/**
 * On-device translation through the Android framework translation service
 * (`android.view.translation`, Android 12 / API 31+), with source-language
 * detection through the framework `TextClassifier`.
 *
 * Framework only: no third-party dependencies and no bundled models. Note
 * text never leaves the device on this path; language packs are managed by
 * the device's translation service and may download on first use of a pair.
 * Devices without a translation service, and API levels below 31, report
 * [ProviderApplicability.NotApplicable] so the repository falls back to the
 * configured server provider.
 *
 * All framework calls here must run on a worker thread (the repository
 * invokes providers on its IO dispatcher); capability queries in
 * particular can take seconds and are cached briefly.
 */
@Singleton
class OnDeviceTranslationProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : TranslationProvider {

    private val stateMutex = Mutex()
    private var cachedCapabilities: CachedCapabilities? = null

    @RequiresApi(Build.VERSION_CODES.S)
    private val translators = LinkedHashMap<String, Translator>()

    override suspend fun applicability(
        text: String,
        targetLanguage: String,
        preferences: TranslationPreferences,
    ): ProviderApplicability {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return ProviderApplicability.NotApplicable("On-device translation requires Android 12 or later")
        }
        return applicabilityApi31(text = text, targetLanguage = targetLanguage)
    }

    override suspend fun translate(
        text: String,
        sourceLanguage: String?,
        targetLanguage: String,
        preferences: TranslationPreferences,
    ): ProviderResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            throw TranslationProviderException("On-device translation requires Android 12 or later")
        }
        return translateApi31(text = text, sourceLanguage = sourceLanguage, targetLanguage = targetLanguage)
    }

    /** Whether this device offers any usable on-device translation pair. */
    override suspend fun isSupported(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        return runCatching { isSupportedApi31() }.getOrDefault(false)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun applicabilityApi31(text: String, targetLanguage: String): ProviderApplicability {
        val manager = translationManager()
            ?: return ProviderApplicability.NotApplicable("No on-device translation service")
        val capabilities = loadCapabilities(manager)
        return decideOnDeviceApplicability(
            detected = detectLanguage(text),
            targetLanguage = targetLanguage,
            capabilities = capabilities,
        )
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun translateApi31(
        text: String,
        sourceLanguage: String?,
        targetLanguage: String,
    ): ProviderResult {
        val manager = translationManager()
        val source = sourceLanguage ?: detectLanguage(text)?.tag

        // Build specs from the capability the service advertised, so locale
        // forms the service understands (e.g. zh-Hant) are used verbatim.
        val capability = if (manager != null && source != null) {
            findOnDeviceCapability(
                capabilities = loadCapabilities(manager),
                sourceTag = source,
                targetTag = targetLanguage,
            )
        } else {
            null
        }

        val failure = when {
            manager == null -> "No on-device translation service"
            source == null -> "Could not detect the source language"
            capability == null -> "Language pair not supported on this device"
            else -> null
        }
        if (manager == null || source == null || capability == null) {
            throw TranslationProviderException(failure ?: "On-device translation is unavailable")
        }

        val translator = obtainTranslator(manager = manager, capability = capability)
        return try {
            val translated = translateWith(translator = translator, text = text)
            ProviderResult(text = translated, sourceLanguage = source)
        } catch (error: TranslationProviderException) {
            evictTranslator(capability)
            throw error
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun isSupportedApi31(): Boolean {
        val manager = translationManager() ?: return false
        return loadCapabilities(manager).any { it.state != OnDeviceCapabilityState.NotAvailable }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun translationManager(): TranslationManager? =
        runCatching { context.getSystemService(TranslationManager::class.java) }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.S)
    private fun detectLanguage(text: String): DetectedLanguage? {
        val classifier = context.getSystemService(TextClassificationManager::class.java)?.textClassifier
        val detectionText = stripShieldMarkers(text)
        val result = classifier
            ?.takeIf { detectionText.isNotBlank() }
            ?.let { runCatching { it.detectLanguage(TextLanguage.Request.Builder(detectionText).build()) }.getOrNull() }
            ?.takeIf { it.localeHypothesisCount > 0 }
        return result?.let { detection ->
            val locale = detection.getLocale(0)
            val tag = locale.toLanguageTag()
            if (tag.isBlank() || tag.equals(UNDETERMINED_LANGUAGE, ignoreCase = true)) {
                null
            } else {
                DetectedLanguage(tag = tag, confidence = detection.getConfidenceScore(locale))
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun loadCapabilities(manager: TranslationManager): List<OnDeviceCapability> =
        stateMutex.withLock {
            val cached = cachedCapabilities
            if (cached != null && System.currentTimeMillis() - cached.fetchedAtMillis < CAPABILITIES_TTL_MS) {
                return@withLock cached.capabilities
            }
            val capabilities = runCatching {
                manager.getOnDeviceTranslationCapabilities(
                    TranslationSpec.DATA_FORMAT_TEXT,
                    TranslationSpec.DATA_FORMAT_TEXT,
                ).map { it.toOnDeviceCapability() }
            }.getOrElse { error ->
                throw TranslationProviderException("On-device translation is unavailable", error)
            }
            cachedCapabilities = CachedCapabilities(
                capabilities = capabilities,
                fetchedAtMillis = System.currentTimeMillis(),
            )
            capabilities
        }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun TranslationCapability.toOnDeviceCapability(): OnDeviceCapability =
        OnDeviceCapability(
            sourceTag = sourceSpec.locale.toLanguageTag(),
            targetTag = targetSpec.locale.toLanguageTag(),
            state = when (state) {
                TranslationCapability.STATE_ON_DEVICE -> OnDeviceCapabilityState.OnDevice
                TranslationCapability.STATE_DOWNLOADING -> OnDeviceCapabilityState.Downloading
                TranslationCapability.STATE_AVAILABLE_TO_DOWNLOAD -> OnDeviceCapabilityState.AvailableToDownload
                else -> OnDeviceCapabilityState.NotAvailable
            },
        )

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun obtainTranslator(manager: TranslationManager, capability: OnDeviceCapability): Translator {
        val key = translatorKey(capability)
        stateMutex.withLock {
            val cached = translators[key]
            if (cached != null && !cached.isDestroyed) return cached
            translators.remove(key)
        }

        val created = createTranslator(manager = manager, capability = capability)
        return stateMutex.withLock {
            val raced = translators[key]
            if (raced != null && !raced.isDestroyed) {
                // Another caller created a translator for this pair first.
                created.destroy()
                return@withLock raced
            }
            translators[key] = created
            while (translators.size > MAX_CACHED_TRANSLATORS) {
                val eldestKey = translators.keys.first()
                translators.remove(eldestKey)?.destroy()
            }
            created
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun createTranslator(manager: TranslationManager, capability: OnDeviceCapability): Translator {
        val translationContext = runCatching {
            TranslationContext.Builder(
                TranslationSpec(ULocale.forLanguageTag(capability.sourceTag), TranslationSpec.DATA_FORMAT_TEXT),
                TranslationSpec(ULocale.forLanguageTag(capability.targetTag), TranslationSpec.DATA_FORMAT_TEXT),
            ).build()
        }.getOrElse { error ->
            throw TranslationProviderException("Could not create an on-device translator", error)
        }

        val translator = withTimeoutOrNull(CREATE_TRANSLATOR_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                runCatching {
                    manager.createOnDeviceTranslator(translationContext, context.mainExecutor) { created ->
                        if (!continuation.isActive) {
                            created?.destroy()
                        } else if (created == null) {
                            continuation.resumeWithException(
                                TranslationProviderException("Could not create an on-device translator"),
                            )
                        } else {
                            continuation.resume(created)
                        }
                    }
                }.getOrElse { error ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(
                            TranslationProviderException("Could not create an on-device translator", error),
                        )
                    }
                }
            }
        }
        return translator ?: throw TranslationProviderException("On-device translator creation timed out")
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun translateWith(translator: Translator, text: String): String {
        val request = TranslationRequest.Builder()
            .setTranslationRequestValues(listOf(TranslationRequestValue.forText(text)))
            .build()

        val translated = withTimeoutOrNull(TRANSLATE_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                val cancellationSignal = CancellationSignal()
                continuation.invokeOnCancellation { cancellationSignal.cancel() }
                runCatching {
                    translator.translate(request, cancellationSignal, context.mainExecutor) { response ->
                        val value = response
                            ?.takeIf { it.translationStatus == TranslationResponse.TRANSLATION_STATUS_SUCCESS }
                            ?.translationResponseValues
                            ?.get(0)
                        val resultText = value
                            ?.takeIf { it.statusCode == TranslationResponseValue.STATUS_SUCCESS }
                            ?.text
                            ?.toString()
                        when {
                            !continuation.isActive -> Unit
                            resultText.isNullOrEmpty() -> continuation.resumeWithException(
                                TranslationProviderException("On-device translation failed"),
                            )

                            else -> continuation.resume(resultText)
                        }
                    }
                }.getOrElse { error ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(
                            TranslationProviderException("On-device translation failed", error),
                        )
                    }
                }
            }
        }
        return translated ?: throw TranslationProviderException("On-device translation timed out")
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun evictTranslator(capability: OnDeviceCapability) {
        stateMutex.withLock {
            translators.remove(translatorKey(capability))?.destroy()
        }
    }

    private fun translatorKey(capability: OnDeviceCapability): String =
        "${capability.sourceTag}|${capability.targetTag}"

    private data class CachedCapabilities(
        val capabilities: List<OnDeviceCapability>,
        val fetchedAtMillis: Long,
    )

    private companion object {
        const val UNDETERMINED_LANGUAGE = "und"
        const val CAPABILITIES_TTL_MS = 5 * 60 * 1000L
        const val CREATE_TRANSLATOR_TIMEOUT_MS = 30_000L

        // First use of a pair may download its language pack through the
        // translation service, so allow more time than a warm translation.
        const val TRANSLATE_TIMEOUT_MS = 60_000L
        const val MAX_CACHED_TRANSLATORS = 2
    }
}
