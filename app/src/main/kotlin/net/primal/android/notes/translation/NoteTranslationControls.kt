package net.primal.android.notes.translation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import net.primal.android.R
import net.primal.android.theme.AppTheme
import net.primal.core.utils.runCatching
import net.primal.domain.nostr.NostrEventKind

internal enum class TranslationPhase {
    Idle,
    Loading,
    Translated,
    Original,
    Error,
    SameLanguage,
}

@Stable
class NoteTranslationState internal constructor(
    val visible: Boolean,
    val translatedText: String?,
    internal val phase: TranslationPhase,
    internal val onTranslate: () -> Unit,
    internal val onShowOriginal: () -> Unit,
    internal val onShowTranslation: () -> Unit,
)

@Composable
fun rememberNoteTranslationState(
    noteId: String,
    noteText: String,
    kind: Int,
): NoteTranslationState {
    val context = LocalContext.current.applicationContext
    val revision by NoteTranslationPreferences.changes.collectAsState()
    val settings = remember(revision) { NoteTranslationPreferences.read(context) }
    val repository = remember(context) { NoteTranslationRepository(context) }
    val scope = rememberCoroutineScope()

    val offered = settings.enabled && isTranslatableKind(kind) && NoteTextProtector.hasTranslatableText(noteText)

    var phaseName by rememberSaveable(
        noteId,
        noteText,
        settings.targetLanguage,
        settings.libreTranslateUrl,
        saver = phaseNameSaver,
    ) {
        mutableStateOf(TranslationPhase.Idle.name)
    }
    var translatedText by rememberSaveable(noteId, noteText, settings.targetLanguage, settings.libreTranslateUrl) {
        mutableStateOf<String?>(null)
    }
    val phase = phaseFromName(phaseName)

    fun translate() {
        if (phase == TranslationPhase.Loading) return
        val cached = repository.cached(noteText, settings)
        if (cached != null) {
            translatedText = cached.text
            phaseName = phaseFor(cached).name
            return
        }
        phaseName = TranslationPhase.Loading.name
        scope.launch {
            val value = runCatching { repository.translate(noteText, settings) }.getOrNull()
            phaseName = phaseFor(value).name
            if (value != null) translatedText = value.text
        }
    }

    LaunchedEffect(offered, settings.autoTranslate, noteId, noteText, settings.targetLanguage) {
        if (offered && settings.autoTranslate && phaseName == TranslationPhase.Idle.name) {
            translate()
        }
    }

    val showingTranslation = shouldShowTranslation(offered, phase, translatedText)

    return NoteTranslationState(
        visible = offered,
        translatedText = if (showingTranslation) translatedText else null,
        phase = if (offered) phase else TranslationPhase.Idle,
        onTranslate = { translate() },
        onShowOriginal = { phaseName = TranslationPhase.Original.name },
        onShowTranslation = {
            if (translatedText.isNullOrEmpty()) translate() else phaseName = TranslationPhase.Translated.name
        },
    )
}

@Composable
fun NoteTranslationControls(
    state: NoteTranslationState,
    modifier: Modifier = Modifier,
) {
    if (!state.visible) return

    Row(
        modifier = modifier.padding(top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (state.phase) {
            TranslationPhase.Loading -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = AppTheme.colorScheme.secondary,
                )
                Text(
                    text = stringResource(id = R.string.note_translation_translating),
                    style = AppTheme.typography.bodySmall,
                    color = AppTheme.extraColorScheme.onSurfaceVariantAlt2,
                )
            }

            TranslationPhase.Translated -> TranslationAction(
                text = stringResource(id = R.string.note_translation_show_original),
                onClick = state.onShowOriginal,
            )

            TranslationPhase.Original -> TranslationAction(
                text = stringResource(id = R.string.note_translation_show_translation),
                onClick = state.onShowTranslation,
            )

            TranslationPhase.Error -> {
                Text(
                    text = stringResource(id = R.string.note_translation_error),
                    style = AppTheme.typography.bodySmall,
                    color = AppTheme.extraColorScheme.onSurfaceVariantAlt2,
                )
                TranslationAction(
                    text = stringResource(id = R.string.note_translation_retry),
                    onClick = state.onTranslate,
                )
            }

            TranslationPhase.SameLanguage -> Text(
                text = stringResource(id = R.string.note_translation_already_in_language),
                style = AppTheme.typography.bodySmall,
                color = AppTheme.extraColorScheme.onSurfaceVariantAlt2,
            )

            TranslationPhase.Idle -> TranslationAction(
                text = stringResource(id = R.string.note_translation_translate),
                onClick = state.onTranslate,
            )
        }
    }
}

@Composable
private fun TranslationAction(
    text: String,
    onClick: () -> Unit,
) {
    Text(
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
        text = text,
        style = AppTheme.typography.bodySmall,
        color = AppTheme.colorScheme.secondary,
    )
}

private fun phaseFor(result: NoteTranslationResult?): TranslationPhase = when {
    result == null -> TranslationPhase.Error
    result.alreadyInTargetLanguage -> TranslationPhase.SameLanguage
    else -> TranslationPhase.Translated
}

private fun isTranslatableKind(kind: Int): Boolean {
    return kind == NostrEventKind.ShortTextNote.value || kind == NostrEventKind.ShortTextNoteRepost.value
}

// Loading is tied to a coroutine that dies with the composition, so don't save it.
// Otherwise a note scrolled away mid-request comes back stuck on "Translating…".
internal fun phaseNameToSave(name: String): String =
    if (name == TranslationPhase.Loading.name) TranslationPhase.Idle.name else name

private val phaseNameSaver = Saver<MutableState<String>, String>(
    save = { phaseNameToSave(it.value) },
    restore = { mutableStateOf(phaseNameToSave(it)) },
)

private fun phaseFromName(name: String): TranslationPhase {
    return TranslationPhase.entries.firstOrNull { it.name == name } ?: TranslationPhase.Idle
}

private fun shouldShowTranslation(
    offered: Boolean,
    phase: TranslationPhase,
    translatedText: String?,
): Boolean = offered && phase == TranslationPhase.Translated && !translatedText.isNullOrEmpty()
