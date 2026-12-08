package net.primal.android.translation.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import net.primal.android.R
import net.primal.android.core.compose.preview.PrimalPreview
import net.primal.android.theme.AppTheme
import net.primal.android.theme.domain.PrimalTheme
import net.primal.android.translation.TranslationProviderKind
import net.primal.android.translation.languageDisplayName

/**
 * Inline "Translate / Show original" control for a note.
 *
 * The translated text itself is rendered by the caller through the regular
 * note rendering pipeline; this composable only manages the control and
 * reports the currently displayed translation via [onTranslatedTextChange]
 * (null while the original is shown).
 */
@Composable
fun NoteTranslate(
    noteId: String,
    originalText: String,
    autoTranslate: Boolean,
    onTranslatedTextChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettingsClick: (() -> Unit)? = null,
) {
    val viewModel = hiltViewModel<NoteTranslationViewModel, NoteTranslationViewModel.Factory>(
        key = "noteTranslation$noteId",
        creationCallback = { it.create(noteId = noteId, originalText = originalText) },
    )
    val state by viewModel.state.collectAsState()

    LaunchedEffect(state.showingTranslation, state.translatedText) {
        onTranslatedTextChange(if (state.showingTranslation) state.translatedText else null)
    }

    LaunchedEffect(noteId, autoTranslate) {
        if (autoTranslate) {
            viewModel.translate()
        }
    }

    NoteTranslateContent(
        modifier = modifier,
        state = state,
        onTranslateClick = { viewModel.translate() },
        onShowOriginalClick = { viewModel.showOriginal() },
        onOpenSettingsClick = onOpenSettingsClick,
    )
}

@Composable
internal fun NoteTranslateContent(
    state: NoteTranslationViewModel.UiState,
    onTranslateClick: () -> Unit,
    onShowOriginalClick: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettingsClick: (() -> Unit)? = null,
) {
    when (state.status) {
        NoteTranslationViewModel.Status.Idle -> {
            TranslateTextButton(
                modifier = modifier,
                text = stringResource(id = R.string.feed_translate),
                onClick = onTranslateClick,
            )
        }

        NoteTranslationViewModel.Status.Translating -> {
            TranslatingRow(modifier = modifier)
        }

        NoteTranslationViewModel.Status.Translated -> {
            TranslatedRow(
                modifier = modifier,
                state = state,
                onTranslateClick = onTranslateClick,
                onShowOriginalClick = onShowOriginalClick,
            )
        }

        NoteTranslationViewModel.Status.SameLanguage -> Unit

        NoteTranslationViewModel.Status.NotConfigured -> {
            NotConfiguredRow(
                modifier = modifier,
                onOpenSettingsClick = onOpenSettingsClick,
            )
        }

        NoteTranslationViewModel.Status.Failed -> {
            FailedRow(
                modifier = modifier,
                onTranslateClick = onTranslateClick,
            )
        }
    }
}

@Composable
private fun TranslatingRow(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(14.dp),
            strokeWidth = 2.dp,
            color = AppTheme.colorScheme.secondary,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(id = R.string.feed_translating),
            style = AppTheme.typography.bodySmall,
            color = AppTheme.extraColorScheme.onSurfaceVariantAlt1,
        )
    }
}

@Composable
private fun TranslatedRow(
    state: NoteTranslationViewModel.UiState,
    onTranslateClick: () -> Unit,
    onShowOriginalClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = translatedFromText(sourceLanguage = state.sourceLanguage, provider = state.provider),
            style = AppTheme.typography.bodySmall,
            color = AppTheme.extraColorScheme.onSurfaceVariantAlt1,
        )
        Spacer(modifier = Modifier.width(4.dp))
        if (state.showingTranslation) {
            TranslateTextButton(
                text = stringResource(id = R.string.feed_show_original),
                onClick = onShowOriginalClick,
            )
        } else {
            TranslateTextButton(
                text = stringResource(id = R.string.feed_translate),
                onClick = onTranslateClick,
            )
        }
    }
}

@Composable
private fun NotConfiguredRow(
    modifier: Modifier = Modifier,
    onOpenSettingsClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(id = R.string.feed_translation_not_configured),
            style = AppTheme.typography.bodySmall,
            color = AppTheme.extraColorScheme.onSurfaceVariantAlt1,
        )
        if (onOpenSettingsClick != null) {
            Spacer(modifier = Modifier.width(4.dp))
            TranslateTextButton(
                text = stringResource(id = R.string.feed_translation_open_settings),
                onClick = onOpenSettingsClick,
            )
        }
    }
}

@Composable
private fun FailedRow(
    onTranslateClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(id = R.string.feed_translation_failed),
            style = AppTheme.typography.bodySmall,
            color = AppTheme.extraColorScheme.onSurfaceVariantAlt1,
        )
        Spacer(modifier = Modifier.width(4.dp))
        TranslateTextButton(
            text = stringResource(id = R.string.feed_translation_retry),
            onClick = onTranslateClick,
        )
    }
}

@Composable
private fun translatedFromText(sourceLanguage: String?, provider: TranslationProviderKind?): String {
    val onDevice = provider == TranslationProviderKind.OnDevice
    return when {
        sourceLanguage.isNullOrBlank() && onDevice ->
            stringResource(id = R.string.feed_translated_on_device)

        sourceLanguage.isNullOrBlank() ->
            stringResource(id = R.string.feed_translated)

        onDevice ->
            stringResource(id = R.string.feed_translated_from_on_device, languageDisplayName(sourceLanguage))

        else ->
            stringResource(id = R.string.feed_translated_from, languageDisplayName(sourceLanguage))
    }
}

@Composable
private fun TranslateTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(
        modifier = modifier,
        onClick = onClick,
    ) {
        Text(
            text = text,
            style = AppTheme.typography.bodySmall,
            color = AppTheme.colorScheme.secondary,
        )
    }
}

@Preview
@Composable
fun PreviewNoteTranslateIdle() {
    PrimalPreview(primalTheme = PrimalTheme.Midnight) {
        NoteTranslateContent(
            state = NoteTranslationViewModel.UiState(),
            onTranslateClick = {},
            onShowOriginalClick = {},
        )
    }
}

@Preview
@Composable
fun PreviewNoteTranslateTranslated() {
    PrimalPreview(primalTheme = PrimalTheme.Midnight) {
        NoteTranslateContent(
            state = NoteTranslationViewModel.UiState(
                status = NoteTranslationViewModel.Status.Translated,
                translatedText = "Hello world",
                sourceLanguage = "es",
                provider = TranslationProviderKind.OnDevice,
                showingTranslation = true,
            ),
            onTranslateClick = {},
            onShowOriginalClick = {},
        )
    }
}
