package net.primal.android.notes.translation

import android.content.Context
import android.icu.util.ULocale
import android.os.Build
import android.os.CancellationSignal
import android.view.textclassifier.TextClassificationManager
import android.view.textclassifier.TextLanguage
import android.view.translation.TranslationContext
import android.view.translation.TranslationManager
import android.view.translation.TranslationRequest
import android.view.translation.TranslationRequestValue
import android.view.translation.TranslationResponse
import android.view.translation.TranslationSpec
import android.view.translation.Translator
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import net.primal.core.utils.runCatching

class OnDeviceNoteTranslator(
    private val context: Context,
) {

    suspend fun translate(text: String, targetLanguage: String): NetworkTranslation? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return withTimeoutOrNull(ON_DEVICE_TIMEOUT_MS) {
            runCatching { translateOnDevice(text, targetLanguage) }.getOrNull()
        }
    }

    fun detectLanguage(text: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching { detectLanguageOrNull(text) }.getOrNull()
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun detectLanguageOrNull(text: String): String? {
        val classifier = context.getSystemService(TextClassificationManager::class.java)?.textClassifier
        val result = classifier?.detectLanguage(TextLanguage.Request.Builder(text).build())
        return if (result != null && result.localeHypothesisCount > 0) {
            result.getLocale(0).language
        } else {
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun translateOnDevice(text: String, targetLanguage: String): NetworkTranslation? {
        val manager = context.getSystemService(TranslationManager::class.java)
        val sourceLanguage = detectLanguage(text) ?: "und"
        val alreadyTarget = TranslationLanguages.sameLanguage(sourceLanguage, targetLanguage)
        return when {
            manager == null -> null
            alreadyTarget -> NetworkTranslation(text = text, detectedSourceLanguage = sourceLanguage)
            else -> translateWithManager(manager, text, sourceLanguage, targetLanguage)
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun translateWithManager(
        manager: TranslationManager,
        text: String,
        sourceLanguage: String,
        targetLanguage: String,
    ): NetworkTranslation? {
        val translationContext = TranslationContext.Builder(
            TranslationSpec(ULocale.forLanguageTag(sourceLanguage), TranslationSpec.DATA_FORMAT_TEXT),
            TranslationSpec(ULocale.forLanguageTag(targetLanguage), TranslationSpec.DATA_FORMAT_TEXT),
        ).build()
        val executor = ContextCompat.getMainExecutor(context)
        val translator = awaitTranslator(manager, translationContext, executor)
        val translated = translator?.let { active ->
            try {
                readTranslation(active, text, executor)
            } finally {
                active.destroy()
            }
        }
        return translated?.let { NetworkTranslation(it, sourceLanguage) }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun readTranslation(
        translator: Translator,
        text: String,
        executor: Executor,
    ): String? {
        val response = awaitTranslation(translator, text, executor)
        val success = response?.translationStatus == TranslationResponse.TRANSLATION_STATUS_SUCCESS
        val translated = if (success) {
            response.translationResponseValues.get(0)?.text?.toString()?.trim().orEmpty()
        } else {
            ""
        }
        return translated.ifEmpty { null }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun awaitTranslator(
        manager: TranslationManager,
        translationContext: TranslationContext,
        executor: Executor,
    ): Translator? = suspendCancellableCoroutine { continuation ->
        manager.createOnDeviceTranslator(translationContext, executor) { translator ->
            if (continuation.isActive) continuation.resume(translator)
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun awaitTranslation(
        translator: Translator,
        text: String,
        executor: Executor,
    ): TranslationResponse? = suspendCancellableCoroutine { continuation ->
        val cancellation = CancellationSignal()
        continuation.invokeOnCancellation { cancellation.cancel() }
        val request = TranslationRequest.Builder()
            .setTranslationRequestValues(listOf(TranslationRequestValue.forText(text)))
            .build()
        translator.translate(request, cancellation, executor) { response ->
            if (continuation.isActive) continuation.resume(response)
        }
    }

    private companion object {
        const val ON_DEVICE_TIMEOUT_MS = 8_000L
    }
}
