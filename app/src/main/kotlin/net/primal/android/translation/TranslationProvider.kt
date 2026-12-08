package net.primal.android.translation

data class ProviderResult(
    val text: String,
    val sourceLanguage: String?,
)

class TranslationProviderException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** Identifies which backend produced a translation. */
enum class TranslationProviderKind {
    OnDevice,
    LibreTranslate,
}

/**
 * Whether a provider can handle a specific translation request at all.
 * [NotApplicable] is not a failure: the repository simply moves on to the
 * next provider in the chain (or reports that translation is not set up
 * when no provider applies).
 */
sealed interface ProviderApplicability {
    /** The provider can translate; [sourceLanguage] is set when it already detected one. */
    data class Applicable(val sourceLanguage: String?) : ProviderApplicability

    /** The text is already in the target language; no translation is needed. */
    data class SameLanguage(val sourceLanguage: String) : ProviderApplicability

    /** This provider cannot handle the request (unsupported API level, language pair, ...). */
    data class NotApplicable(val reason: String) : ProviderApplicability
}

/**
 * A translation backend. Implementations receive shielded text only (see
 * [shieldNoteText]); raw note entities never reach a provider.
 */
interface TranslationProvider {

    /**
     * Reports whether this provider can handle [text] for [targetLanguage].
     * Providers that always can (such as a configured remote endpoint) keep
     * the default. Implementations must be callable from a worker thread.
     */
    suspend fun applicability(
        text: String,
        targetLanguage: String,
        preferences: TranslationPreferences,
    ): ProviderApplicability = ProviderApplicability.Applicable(sourceLanguage = null)

    suspend fun translate(
        text: String,
        sourceLanguage: String?,
        targetLanguage: String,
        preferences: TranslationPreferences,
    ): ProviderResult

    /**
     * Whether this provider can work on this device at all, for settings
     * display. Defaults to true; the on-device provider reports false when
     * the device has no usable translation service.
     */
    suspend fun isSupported(): Boolean = true
}

/**
 * The provider chain for [mode], in attempt order. In [TranslationProviderMode.Auto]
 * the on-device provider goes first and the configured server is the fallback;
 * in [TranslationProviderMode.LibreOnly] only the server is attempted. An
 * empty chain means translation is not set up.
 */
fun resolveProviderOrder(mode: TranslationProviderMode, libreConfigured: Boolean): List<TranslationProviderKind> =
    when (mode) {
        TranslationProviderMode.Auto -> buildList {
            add(TranslationProviderKind.OnDevice)
            if (libreConfigured) add(TranslationProviderKind.LibreTranslate)
        }

        TranslationProviderMode.LibreOnly ->
            if (libreConfigured) listOf(TranslationProviderKind.LibreTranslate) else emptyList()
    }
