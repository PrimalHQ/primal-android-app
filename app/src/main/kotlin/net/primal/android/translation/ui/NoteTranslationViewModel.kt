package net.primal.android.translation.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.primal.android.translation.NoteTranslationRepository
import net.primal.android.translation.TranslationOutcome
import net.primal.android.translation.TranslationProviderKind
import net.primal.android.translation.asTranslationPreferences
import net.primal.android.user.accounts.active.ActiveAccountStore

@HiltViewModel(assistedFactory = NoteTranslationViewModel.Factory::class)
class NoteTranslationViewModel @AssistedInject constructor(
    @Assisted("noteId") private val noteId: String,
    @Assisted("originalText") private val originalText: String,
    private val translationRepository: NoteTranslationRepository,
    private val activeAccountStore: ActiveAccountStore,
) : ViewModel() {

    data class UiState(
        val status: Status = Status.Idle,
        val translatedText: String? = null,
        val sourceLanguage: String? = null,
        val provider: TranslationProviderKind? = null,
        val showingTranslation: Boolean = false,
    )

    enum class Status {
        Idle,
        Translating,
        Translated,
        SameLanguage,
        NotConfigured,
        Failed,
    }

    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val preferences = currentPreferences()
            val targetLanguage = preferences.resolveTargetLanguage()
            if (translationRepository.wasTranslated(noteId = noteId, targetLanguage = targetLanguage)) {
                translate()
            }
        }
    }

    fun translate() {
        val current = _state.value
        if (current.status == Status.Translating) return
        if (current.translatedText != null) {
            _state.update { it.copy(showingTranslation = true, status = Status.Translated) }
            return
        }

        _state.update { it.copy(status = Status.Translating) }
        viewModelScope.launch {
            val preferences = currentPreferences()
            when (val outcome = translationRepository.translate(originalText, preferences)) {
                is TranslationOutcome.Translated -> {
                    translationRepository.markTranslated(
                        noteId = noteId,
                        targetLanguage = outcome.targetLanguage,
                    )
                    _state.update {
                        it.copy(
                            status = Status.Translated,
                            translatedText = outcome.text,
                            sourceLanguage = outcome.sourceLanguage,
                            provider = outcome.provider,
                            showingTranslation = true,
                        )
                    }
                }

                is TranslationOutcome.SameLanguage -> {
                    _state.update { it.copy(status = Status.SameLanguage, showingTranslation = false) }
                }

                TranslationOutcome.NotTranslatable -> {
                    _state.update { it.copy(status = Status.SameLanguage, showingTranslation = false) }
                }

                TranslationOutcome.ProviderNotConfigured -> {
                    _state.update { it.copy(status = Status.NotConfigured, showingTranslation = false) }
                }

                is TranslationOutcome.Failed -> {
                    _state.update { it.copy(status = Status.Failed, showingTranslation = false) }
                }
            }
        }
    }

    fun showOriginal() {
        _state.update { it.copy(showingTranslation = false) }
    }

    private suspend fun currentPreferences() =
        activeAccountStore.activeUserAccount().contentDisplaySettings.asTranslationPreferences()

    @AssistedFactory
    interface Factory {
        fun create(
            @Assisted("noteId") noteId: String,
            @Assisted("originalText") originalText: String,
        ): NoteTranslationViewModel
    }
}
