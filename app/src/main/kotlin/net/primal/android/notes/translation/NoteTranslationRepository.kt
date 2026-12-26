package net.primal.android.notes.translation

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class NoteTranslationResult(
    val text: String,
    val alreadyInTargetLanguage: Boolean,
)

class NoteTranslationRepository(
    context: Context,
    private val networkTranslator: NetworkNoteTranslator = NetworkNoteTranslator.shared,
    private val onDeviceTranslator: OnDeviceNoteTranslator = OnDeviceNoteTranslator(context.applicationContext),
) {

    suspend fun translate(
        text: String,
        settings: NoteTranslationSettings,
    ): NoteTranslationResult = withContext(Dispatchers.IO) {
        val target = settings.targetLanguage
        val cacheKey = NoteTranslationCache.key(
            text = text,
            targetLanguage = target,
            libreTranslateUrl = settings.libreTranslateUrl,
        )
        NoteTranslationCache.get(cacheKey)?.let { cached ->
            return@withContext NoteTranslationResult(
                text = cached.text,
                alreadyInTargetLanguage = cached.alreadyInTargetLanguage,
            )
        }

        val protected = NoteTextProtector.protect(text)
        val detected = onDeviceTranslator.detectLanguage(NoteTextProtector.proseForDetection(text))
        if (TranslationLanguages.sameLanguage(detected, target)) {
            val same = NoteTranslationResult(text = text, alreadyInTargetLanguage = true)
            cache(cacheKey, same, detected)
            return@withContext same
        }

        val onDevice = if (settings.hasCustomLibreTranslate) {
            null
        } else {
            onDeviceTranslator.translate(text = protected.text, targetLanguage = target)
        }

        val translated = onDevice ?: networkTranslator.translate(
            text = protected.text,
            targetLanguage = target,
            libreTranslateUrl = settings.libreTranslateUrl,
            libreTranslateApiKey = settings.libreTranslateApiKey,
        )

        if (translated.sameLanguage) {
            val same = NoteTranslationResult(text = text, alreadyInTargetLanguage = true)
            cache(cacheKey, same, translated.detectedSourceLanguage)
            return@withContext same
        }

        val restored = NoteTextProtector.restore(translated.text, protected)?.trim()
        if (restored.isNullOrEmpty()) error("Translation was empty or lost part of the note.")

        val already = TranslationLanguages.sameLanguage(translated.detectedSourceLanguage, target) ||
            restored == text.trim()
        val result = NoteTranslationResult(
            text = if (already) text else restored,
            alreadyInTargetLanguage = already,
        )
        cache(cacheKey, result, translated.detectedSourceLanguage)
        result
    }

    private fun cache(
        key: String,
        result: NoteTranslationResult,
        detected: String?,
    ) {
        NoteTranslationCache.put(
            key = key,
            value = NoteTranslationCache.CachedTranslation(
                text = result.text,
                detectedSourceLanguage = detected,
                alreadyInTargetLanguage = result.alreadyInTargetLanguage,
            ),
        )
    }

    fun cached(
        text: String,
        settings: NoteTranslationSettings,
    ): NoteTranslationResult? {
        val cached = NoteTranslationCache.get(
            NoteTranslationCache.key(
                text = text,
                targetLanguage = settings.targetLanguage,
                libreTranslateUrl = settings.libreTranslateUrl,
            ),
        ) ?: return null
        return NoteTranslationResult(
            text = cached.text,
            alreadyInTargetLanguage = cached.alreadyInTargetLanguage,
        )
    }
}
