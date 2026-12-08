package net.primal.android.settings.translation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import net.primal.android.R
import net.primal.android.core.compose.PrimalDefaults
import net.primal.android.core.compose.PrimalOutlinedTextField
import net.primal.android.core.compose.PrimalScaffold
import net.primal.android.core.compose.PrimalSwitch
import net.primal.android.core.compose.PrimalTopAppBar
import net.primal.android.core.compose.button.PrimalFilledButton
import net.primal.android.core.compose.button.PrimalLoadingButton
import net.primal.android.core.compose.icons.PrimalIcons
import net.primal.android.core.compose.icons.primaliconpack.ArrowBack
import net.primal.android.core.compose.settings.SettingsItem
import net.primal.android.settings.translation.TranslationSettingsContract.TestState
import net.primal.android.settings.translation.TranslationSettingsContract.UiEvent
import net.primal.android.theme.AppTheme
import net.primal.android.translation.TranslationProviderMode
import net.primal.android.translation.deviceLanguageTag
import net.primal.android.translation.languageDisplayName
import net.primal.android.translation.translationLanguages

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslationSettingsScreen(viewModel: TranslationSettingsViewModel, onClose: () -> Unit) {
    val uiState = viewModel.uiState.collectAsState()

    TranslationSettingsScreen(
        state = uiState.value,
        onClose = onClose,
        eventPublisher = { viewModel.setEvent(it) },
    )
}

@Composable
@ExperimentalMaterial3Api
private fun TranslationSettingsScreen(
    state: TranslationSettingsContract.UiState,
    onClose: () -> Unit,
    eventPublisher: (UiEvent) -> Unit,
) {
    var showLanguagePicker by remember { mutableStateOf(false) }

    if (showLanguagePicker) {
        LanguagePickerDialog(
            selectedLanguage = state.targetLanguage,
            onDismiss = { showLanguagePicker = false },
            onLanguageSelected = { tag ->
                eventPublisher(UiEvent.UpdateTargetLanguage(tag))
                showLanguagePicker = false
            },
        )
    }

    PrimalScaffold(
        modifier = Modifier,
        topBar = {
            PrimalTopAppBar(
                title = stringResource(id = R.string.settings_translation_title),
                navigationIcon = PrimalIcons.ArrowBack,
                navigationIconContentDescription = stringResource(id = R.string.accessibility_back_button),
                onNavigationIconClick = onClose,
            )
        },
        content = { paddingValues ->
            Column(
                modifier = Modifier
                    .background(color = AppTheme.colorScheme.surfaceVariant)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(paddingValues)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.Top,
            ) {
                Spacer(modifier = Modifier.height(16.dp))
                TranslationIntroSection(
                    state = state,
                    onLanguageClick = { showLanguagePicker = true },
                    eventPublisher = eventPublisher,
                )
                Spacer(modifier = Modifier.height(24.dp))
                ProviderModeSection(state = state, eventPublisher = eventPublisher)
                Spacer(modifier = Modifier.height(24.dp))
                ProviderFieldsSection(state = state, eventPublisher = eventPublisher)
                Spacer(modifier = Modifier.height(16.dp))
                ProviderActionsSection(state = state, eventPublisher = eventPublisher)
                Spacer(modifier = Modifier.height(24.dp))
                CacheSection(state = state, eventPublisher = eventPublisher)
                Spacer(modifier = Modifier.height(32.dp))
            }
        },
    )
}

@Composable
private fun TranslationIntroSection(
    state: TranslationSettingsContract.UiState,
    onLanguageClick: () -> Unit,
    eventPublisher: (UiEvent) -> Unit,
) {
    Text(
        text = stringResource(id = R.string.settings_translation_description),
        style = AppTheme.typography.bodyMedium,
        color = AppTheme.extraColorScheme.onSurfaceVariantAlt1,
    )

    Spacer(modifier = Modifier.height(16.dp))

    SettingsItem(
        headlineText = stringResource(id = R.string.settings_translation_target_language),
        supportText = targetLanguageLabel(state.targetLanguage),
        onClick = onLanguageClick,
    )

    Spacer(modifier = Modifier.height(8.dp))

    SettingsItem(
        headlineText = stringResource(id = R.string.settings_translation_auto_translate),
        supportText = stringResource(id = R.string.settings_translation_auto_translate_hint),
        trailingContent = {
            PrimalSwitch(
                checked = state.autoTranslate,
                onCheckedChange = { eventPublisher(UiEvent.UpdateAutoTranslate(enabled = it)) },
            )
        },
        onClick = { eventPublisher(UiEvent.UpdateAutoTranslate(enabled = !state.autoTranslate)) },
    )
}

@Composable
private fun ProviderModeSection(
    state: TranslationSettingsContract.UiState,
    eventPublisher: (UiEvent) -> Unit,
) {
    Text(
        text = stringResource(id = R.string.settings_translation_provider_title),
        style = AppTheme.typography.titleMedium,
        color = AppTheme.colorScheme.onPrimary,
    )

    Spacer(modifier = Modifier.height(8.dp))

    ProviderModeItem(
        headlineText = stringResource(id = R.string.settings_translation_mode_auto),
        supportText = stringResource(id = R.string.settings_translation_mode_auto_hint),
        selected = state.providerMode == TranslationProviderMode.Auto,
        onClick = { eventPublisher(UiEvent.UpdateProviderMode(TranslationProviderMode.Auto)) },
    )

    Spacer(modifier = Modifier.height(8.dp))

    ProviderModeItem(
        headlineText = stringResource(id = R.string.settings_translation_mode_libre_only),
        supportText = stringResource(id = R.string.settings_translation_mode_libre_only_hint),
        selected = state.providerMode == TranslationProviderMode.LibreOnly,
        onClick = { eventPublisher(UiEvent.UpdateProviderMode(TranslationProviderMode.LibreOnly)) },
    )

    Spacer(modifier = Modifier.height(8.dp))

    Text(
        text = stringResource(
            id = if (state.onDeviceAvailable) {
                R.string.settings_translation_on_device_available
            } else {
                R.string.settings_translation_on_device_unavailable
            },
        ),
        style = AppTheme.typography.bodySmall,
        color = AppTheme.extraColorScheme.onSurfaceVariantAlt1,
    )
}

@Composable
private fun ProviderModeItem(
    headlineText: String,
    supportText: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    SettingsItem(
        headlineText = headlineText,
        supportText = supportText,
        trailingContent = {
            if (selected) {
                Icon(
                    modifier = Modifier.size(20.dp),
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = AppTheme.colorScheme.secondary,
                )
            }
        },
        onClick = onClick,
    )
}

@Composable
private fun ProviderFieldsSection(
    state: TranslationSettingsContract.UiState,
    eventPublisher: (UiEvent) -> Unit,
) {
    Text(
        text = stringResource(id = R.string.settings_translation_server_title),
        style = AppTheme.typography.titleMedium,
        color = AppTheme.colorScheme.onPrimary,
    )

    Spacer(modifier = Modifier.height(8.dp))

    Text(
        text = stringResource(id = R.string.settings_translation_provider_hint),
        style = AppTheme.typography.bodyMedium,
        color = AppTheme.extraColorScheme.onSurfaceVariantAlt1,
    )

    Spacer(modifier = Modifier.height(16.dp))

    PrimalOutlinedTextField(
        header = stringResource(id = R.string.settings_translation_provider_url),
        value = state.providerUrl,
        onValueChange = { eventPublisher(UiEvent.UpdateProviderUrl(it)) },
        isError = state.providerUrlError,
    )

    if (state.providerUrlError) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(id = R.string.settings_translation_provider_url_error),
            style = AppTheme.typography.bodySmall,
            color = AppTheme.colorScheme.error,
        )
    }

    Spacer(modifier = Modifier.height(8.dp))

    TextButton(
        onClick = { eventPublisher(UiEvent.UsePublicInstance) },
    ) {
        Text(
            text = stringResource(id = R.string.settings_translation_use_public_instance),
            style = AppTheme.typography.bodyMedium,
            color = AppTheme.colorScheme.secondary,
        )
    }

    Spacer(modifier = Modifier.height(8.dp))

    OutlinedTextField(
        modifier = Modifier.fillMaxWidth(),
        value = state.providerApiKey,
        onValueChange = { eventPublisher(UiEvent.UpdateProviderApiKey(it)) },
        label = { Text(text = stringResource(id = R.string.settings_translation_provider_api_key)) },
        visualTransformation = PasswordVisualTransformation(),
        singleLine = true,
        colors = PrimalDefaults.outlinedTextFieldColors(),
        shape = AppTheme.shapes.medium,
    )
}

@Composable
private fun ProviderActionsSection(
    state: TranslationSettingsContract.UiState,
    eventPublisher: (UiEvent) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PrimalLoadingButton(
            modifier = Modifier.weight(1f),
            text = stringResource(id = R.string.settings_translation_test),
            loading = state.testState is TestState.Running,
            enabled = state.testState !is TestState.Running,
            onClick = { eventPublisher(UiEvent.TestProvider) },
        )
        PrimalFilledButton(
            modifier = Modifier.weight(1f),
            onClick = { eventPublisher(UiEvent.SaveProvider) },
        ) {
            Text(text = stringResource(id = R.string.settings_translation_save))
        }
    }

    when (val testState = state.testState) {
        is TestState.Success -> {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(
                    id = R.string.settings_translation_test_success,
                    testState.sampleTranslation,
                ),
                style = AppTheme.typography.bodyMedium,
                color = AppTheme.colorScheme.secondary,
            )
        }

        TestState.Failed -> {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(id = R.string.settings_translation_test_failed),
                style = AppTheme.typography.bodyMedium,
                color = AppTheme.colorScheme.error,
            )
        }

        else -> Unit
    }
}

@Composable
private fun CacheSection(
    state: TranslationSettingsContract.UiState,
    eventPublisher: (UiEvent) -> Unit,
) {
    SettingsItem(
        headlineText = stringResource(id = R.string.settings_translation_clear_cache),
        supportText = if (state.cacheCleared) {
            stringResource(id = R.string.settings_translation_cache_cleared)
        } else {
            stringResource(id = R.string.settings_translation_clear_cache_hint)
        },
        onClick = { eventPublisher(UiEvent.ClearCache) },
    )

    Spacer(modifier = Modifier.height(24.dp))

    Text(
        text = stringResource(id = R.string.settings_translation_privacy_note),
        style = AppTheme.typography.bodySmall,
        color = AppTheme.extraColorScheme.onSurfaceVariantAlt1,
    )
}

@Composable
private fun targetLanguageLabel(selectedLanguage: String): String {
    if (selectedLanguage.isBlank()) {
        return stringResource(
            id = R.string.settings_translation_device_language,
            languageDisplayName(deviceLanguageTag()),
        )
    }
    return translationLanguages.firstOrNull { it.first == selectedLanguage }?.second
        ?: languageDisplayName(selectedLanguage)
}

@Composable
private fun LanguagePickerDialog(
    selectedLanguage: String,
    onDismiss: () -> Unit,
    onLanguageSelected: (String) -> Unit,
) {
    val options = remember {
        listOf("" to "") + translationLanguages
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(id = R.string.settings_translation_target_language)) },
        text = {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(options) { (tag, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onLanguageSelected(tag) }
                            .padding(vertical = 12.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            modifier = Modifier.weight(1f),
                            text = if (tag.isBlank()) {
                                stringResource(
                                    id = R.string.settings_translation_device_language,
                                    languageDisplayName(deviceLanguageTag()),
                                )
                            } else {
                                label
                            },
                            style = AppTheme.typography.bodyLarge,
                            color = AppTheme.colorScheme.onSurface,
                        )
                        if (tag == selectedLanguage) {
                            Icon(
                                modifier = Modifier.size(20.dp),
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = AppTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(id = R.string.settings_translation_cancel))
            }
        },
    )
}
