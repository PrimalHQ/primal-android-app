package net.primal.android.translation

import java.util.Locale

/** A language detected on-device, with the detector's confidence in [0, 1]. */
data class DetectedLanguage(
    val tag: String,
    val confidence: Float,
)

/** Readiness of an on-device language pair, mirroring the framework capability states. */
enum class OnDeviceCapabilityState {
    OnDevice,
    Downloading,
    AvailableToDownload,
    NotAvailable,
}

/** An on-device translation capability for one source/target pair, as BCP-47 tags. */
data class OnDeviceCapability(
    val sourceTag: String,
    val targetTag: String,
    val state: OnDeviceCapabilityState,
)

/**
 * Minimum detector confidence to attempt on-device translation. Below this
 * the server provider's own auto-detection is more trustworthy, so the
 * on-device provider reports itself not applicable and the chain falls back.
 */
const val MIN_DETECTION_CONFIDENCE = 0.5f

/**
 * Minimum detector confidence to declare a note already written in the
 * target language. Higher than [MIN_DETECTION_CONFIDENCE]: a wrong
 * same-language verdict silently suppresses translation, while a missed one
 * only costs a fallback attempt.
 */
const val SAME_LANGUAGE_CONFIDENCE = 0.7f

/**
 * Decides whether on-device translation applies to a note, given the
 * detected source language and the device's translation capabilities.
 * Pure logic, kept separate from the framework calls for unit testing.
 */
fun decideOnDeviceApplicability(
    detected: DetectedLanguage?,
    targetLanguage: String,
    capabilities: List<OnDeviceCapability>,
): ProviderApplicability =
    when {
        detected == null || detected.confidence < MIN_DETECTION_CONFIDENCE ->
            ProviderApplicability.NotApplicable("Source language not detected confidently")

        isSameLanguageForTranslation(detectedTag = detected.tag, targetTag = targetLanguage) ->
            if (detected.confidence >= SAME_LANGUAGE_CONFIDENCE) {
                ProviderApplicability.SameLanguage(sourceLanguage = detected.tag)
            } else {
                ProviderApplicability.NotApplicable("Possible same language, low confidence")
            }

        else -> capabilityApplicability(
            detected = detected,
            targetLanguage = targetLanguage,
            capabilities = capabilities,
        )
    }

private fun capabilityApplicability(
    detected: DetectedLanguage,
    targetLanguage: String,
    capabilities: List<OnDeviceCapability>,
): ProviderApplicability {
    val capability = findOnDeviceCapability(
        capabilities = capabilities,
        sourceTag = detected.tag,
        targetTag = targetLanguage,
    )
    return when (capability?.state) {
        OnDeviceCapabilityState.OnDevice,
        OnDeviceCapabilityState.Downloading,
        OnDeviceCapabilityState.AvailableToDownload,
        -> ProviderApplicability.Applicable(
            sourceLanguage = detected.tag,
        )

        OnDeviceCapabilityState.NotAvailable ->
            ProviderApplicability.NotApplicable("Language pair not available on this device")

        null -> ProviderApplicability.NotApplicable("Language pair not supported on this device")
    }
}

/**
 * Whether [detectedTag] counts as already written in [targetTag]: same base
 * language and compatible scripts. Simplified vs Traditional Chinese are
 * different scripts, so a zh-Hans note targeting zh-TW is still translated.
 */
fun isSameLanguageForTranslation(detectedTag: String, targetTag: String): Boolean {
    val detected = normalizeLanguage(detectedTag)
    val target = normalizeLanguage(targetTag)
    if (detected.base != target.base) return false

    val detectedScript = scriptOf(detectedTag)
    val targetScript = scriptOf(targetTag)
    return detectedScript.isEmpty() || targetScript.isEmpty() || detectedScript == targetScript
}

/**
 * Finds the best capability for a language pair. Prefers ready-to-use pairs
 * (on device, then downloading, then downloadable) and, among those, the
 * closest tag match (exact, then same base language and script, then same
 * base language).
 */
fun findOnDeviceCapability(
    capabilities: List<OnDeviceCapability>,
    sourceTag: String,
    targetTag: String,
): OnDeviceCapability? =
    capabilities
        .mapNotNull { capability ->
            val score = pairMatchScore(capability = capability, sourceTag = sourceTag, targetTag = targetTag)
            if (score == NO_MATCH) null else capability to score
        }
        .maxWithOrNull(compareBy({ stateRank(it.first.state) }, { it.second }))
        ?.first

private const val NO_MATCH = -1
private const val BASE_MATCH = 1
private const val SCRIPT_MATCH = 2
private const val EXACT_MATCH = 3

private fun pairMatchScore(
    capability: OnDeviceCapability,
    sourceTag: String,
    targetTag: String,
): Int {
    val sourceScore = tagMatchScore(capabilityTag = capability.sourceTag, requestedTag = sourceTag)
    val targetScore = tagMatchScore(capabilityTag = capability.targetTag, requestedTag = targetTag)
    return if (sourceScore == NO_MATCH || targetScore == NO_MATCH) NO_MATCH else sourceScore + targetScore
}

private fun tagMatchScore(capabilityTag: String, requestedTag: String): Int {
    val capability = normalizeLanguage(capabilityTag)
    val requested = normalizeLanguage(requestedTag)
    return when {
        capability.base != requested.base -> NO_MATCH
        capability.full.equals(requested.full, ignoreCase = true) -> EXACT_MATCH
        scriptsCompatible(capabilityTag = capabilityTag, requestedTag = requestedTag) -> SCRIPT_MATCH
        else -> BASE_MATCH
    }
}

private fun scriptsCompatible(capabilityTag: String, requestedTag: String): Boolean {
    val capabilityScript = scriptOf(capabilityTag)
    val requestedScript = scriptOf(requestedTag)
    return capabilityScript.isEmpty() || requestedScript.isEmpty() || capabilityScript == requestedScript
}

private const val RANK_ON_DEVICE = 3
private const val RANK_DOWNLOADING = 2
private const val RANK_AVAILABLE_TO_DOWNLOAD = 1
private const val RANK_NOT_AVAILABLE = 0

private fun stateRank(state: OnDeviceCapabilityState): Int =
    when (state) {
        OnDeviceCapabilityState.OnDevice -> RANK_ON_DEVICE
        OnDeviceCapabilityState.Downloading -> RANK_DOWNLOADING
        OnDeviceCapabilityState.AvailableToDownload -> RANK_AVAILABLE_TO_DOWNLOAD
        OnDeviceCapabilityState.NotAvailable -> RANK_NOT_AVAILABLE
    }

/**
 * The script subtag of a BCP-47 tag, inferring Hans/Hant for Chinese tags
 * that carry a region instead of a script (zh-CN, zh-TW, ...). Empty when
 * the tag does not determine a script.
 */
fun scriptOf(tag: String): String {
    val locale = Locale.forLanguageTag(tag.trim().replace('_', '-'))
    return when {
        locale.script.isNotEmpty() -> locale.script
        locale.language != "zh" -> ""
        else -> when (locale.country.uppercase(Locale.ROOT)) {
            "TW", "HK", "MO" -> "Hant"
            "CN", "SG", "MY" -> "Hans"
            else -> ""
        }
    }
}
