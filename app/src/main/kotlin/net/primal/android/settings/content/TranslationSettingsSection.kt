package net.primal.android.settings.content

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import net.primal.android.R
import net.primal.android.core.compose.PrimalDefaults
import net.primal.android.core.compose.PrimalSwitch
import net.primal.android.core.compose.settings.SettingsItem
import net.primal.android.notes.translation.NoteTranslationPreferences
import net.primal.android.notes.translation.TranslationLanguages
import net.primal.android.theme.AppTheme

@Composable
fun TranslationSettingsSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val revision by NoteTranslationPreferences.changes.collectAsState()
    val settings = remember(revision) { NoteTranslationPreferences.read(context) }
    var languagePickerVisible by remember { mutableStateOf(false) }
    var libreUrl by remember(settings.libreTranslateUrl) { mutableStateOf(settings.libreTranslateUrl) }
    var libreKey by remember(settings.libreTranslateApiKey) { mutableStateOf(settings.libreTranslateApiKey) }

    val languageLabel = if (settings.preferredLanguage.isBlank()) {
        stringResource(id = R.string.settings_translation_language_device)
    } else {
        TranslationLanguages.displayName(settings.preferredLanguage)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(8.dp))

        SettingsItem(
            headlineText = stringResource(id = R.string.settings_translation_enabled),
            supportText = stringResource(id = R.string.settings_translation_enabled_hint),
            trailingContent = {
                PrimalSwitch(
                    checked = settings.enabled,
                    onCheckedChange = { NoteTranslationPreferences.setEnabled(context, it) },
                )
            },
            onClick = { NoteTranslationPreferences.setEnabled(context, !settings.enabled) },
        )

        Spacer(modifier = Modifier.height(8.dp))

        SettingsItem(
            headlineText = stringResource(id = R.string.settings_translation_auto),
            supportText = stringResource(id = R.string.settings_translation_auto_hint),
            trailingContent = {
                PrimalSwitch(
                    checked = settings.autoTranslate,
                    onCheckedChange = { NoteTranslationPreferences.setAutoTranslate(context, it) },
                )
            },
            enabled = settings.enabled,
            onClick = { NoteTranslationPreferences.setAutoTranslate(context, !settings.autoTranslate) },
        )

        Spacer(modifier = Modifier.height(8.dp))

        SettingsItem(
            headlineText = stringResource(id = R.string.settings_translation_language),
            supportText = languageLabel,
            enabled = settings.enabled,
            onClick = { languagePickerVisible = true },
        )

        LibreTranslateFields(
            enabled = settings.enabled,
            url = libreUrl,
            apiKey = libreKey,
            onUrlChange = {
                libreUrl = it
                NoteTranslationPreferences.setLibreTranslateUrl(context, it)
            },
            onApiKeyChange = {
                libreKey = it
                NoteTranslationPreferences.setLibreTranslateApiKey(context, it)
            },
        )
    }

    if (languagePickerVisible) {
        TranslationLanguageDialog(
            preferredLanguage = settings.preferredLanguage,
            onDismiss = { languagePickerVisible = false },
            onLanguageSelected = { language ->
                NoteTranslationPreferences.setPreferredLanguage(context, language)
                languagePickerVisible = false
            },
        )
    }

}

@Composable
private fun LibreTranslateFields(
    enabled: Boolean,
    url: String,
    apiKey: String,
    onUrlChange: (String) -> Unit,
    onApiKeyChange: (String) -> Unit,
) {
    Spacer(modifier = Modifier.height(12.dp))
    OutlinedTextField(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        value = url,
        onValueChange = onUrlChange,
        enabled = enabled,
        singleLine = true,
        colors = PrimalDefaults.outlinedTextFieldColors(),
        label = { Text(text = stringResource(id = R.string.settings_translation_libretranslate_url)) },
        supportingText = {
            Text(text = stringResource(id = R.string.settings_translation_libretranslate_url_hint))
        },
    )
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedTextField(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        value = apiKey,
        onValueChange = onApiKeyChange,
        enabled = enabled,
        singleLine = true,
        colors = PrimalDefaults.outlinedTextFieldColors(),
        visualTransformation = PasswordVisualTransformation(),
        label = { Text(text = stringResource(id = R.string.settings_translation_libretranslate_key)) },
    )
    Spacer(modifier = Modifier.height(16.dp))
}

@Composable
private fun TranslationLanguageDialog(
    preferredLanguage: String,
    onDismiss: () -> Unit,
    onLanguageSelected: (String) -> Unit,
) {
    AlertDialog(
        containerColor = AppTheme.colorScheme.surfaceVariant,
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(id = R.string.settings_translation_language)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                LanguageRow(
                    label = stringResource(id = R.string.settings_translation_language_device),
                    selected = preferredLanguage.isBlank(),
                    onClick = { onLanguageSelected(TranslationLanguages.DEVICE_DEFAULT) },
                )
                TranslationLanguages.supportedLanguageTags.forEach { tag ->
                    LanguageRow(
                        label = TranslationLanguages.displayName(tag),
                        selected = preferredLanguage == tag,
                        onClick = { onLanguageSelected(tag) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(id = R.string.settings_translation_language_close))
            }
        },
    )
}

@Composable
private fun LanguageRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Text(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        text = label,
        style = AppTheme.typography.bodyLarge,
        color = if (selected) AppTheme.colorScheme.secondary else AppTheme.colorScheme.onSurface,
    )
}
