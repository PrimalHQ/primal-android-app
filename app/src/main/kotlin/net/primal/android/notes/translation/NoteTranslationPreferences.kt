package net.primal.android.notes.translation

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NoteTranslationSettings(
    val enabled: Boolean = true,
    val autoTranslate: Boolean = false,
    val preferredLanguage: String = TranslationLanguages.DEVICE_DEFAULT,
    val libreTranslateUrl: String = "",
    val libreTranslateApiKey: String = "",
) {
    val targetLanguage: String
        get() = TranslationLanguages.resolveTarget(preferredLanguage)

    val hasCustomLibreTranslate: Boolean
        get() = libreTranslateUrl.isNotBlank()
}

object NoteTranslationPreferences {

    private const val PREFS = "primal_note_translation"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_AUTO = "auto_translate"
    private const val KEY_LANGUAGE = "preferred_language"
    private const val KEY_LIBRE_URL = "libretranslate_url"
    private const val KEY_LIBRE_KEY = "libretranslate_api_key"

    private val revision = MutableStateFlow(0)
    val changes: StateFlow<Int> = revision.asStateFlow()

    fun read(context: Context): NoteTranslationSettings {
        val prefs = prefs(context)
        return NoteTranslationSettings(
            enabled = prefs.getBoolean(KEY_ENABLED, true),
            autoTranslate = prefs.getBoolean(KEY_AUTO, false),
            preferredLanguage = prefs.getString(KEY_LANGUAGE, TranslationLanguages.DEVICE_DEFAULT).orEmpty(),
            libreTranslateUrl = prefs.getString(KEY_LIBRE_URL, "").orEmpty(),
            libreTranslateApiKey = prefs.getString(KEY_LIBRE_KEY, "").orEmpty(),
        )
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        bump()
    }

    fun setAutoTranslate(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO, enabled).apply()
        bump()
    }

    fun setPreferredLanguage(context: Context, languageTag: String) {
        val value = languageTag.trim()
        prefs(context).edit().putString(KEY_LANGUAGE, value).apply()
        bump()
    }

    fun setLibreTranslateUrl(context: Context, url: String) {
        prefs(context).edit().putString(KEY_LIBRE_URL, url.trim()).apply()
        bump()
    }

    fun setLibreTranslateApiKey(context: Context, apiKey: String) {
        prefs(context).edit().putString(KEY_LIBRE_KEY, apiKey.trim()).apply()
        bump()
    }

    private fun bump() {
        revision.value = revision.value + 1
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
