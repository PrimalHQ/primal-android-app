package net.primal.android.settings.translation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import net.primal.android.settings.translation.TranslationSettingsContract.UiEvent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslationSettingsScreen(viewModel: TranslationSettingsViewModel, onClose: () -> Unit) {
    val uiState = viewModel.uiState.collectAsState()

    Scaffold(
        topBar = { TopAppBar(title = { Text("Note translation") }, onNavigateBack = onClose) },
        modifier = Modifier.fillMaxSize(),
    ) { padding ->
        Column(modifier = Modifier.padding(padding).padding(16.dp)) {
            OutlinedTextField(
                value = uiState.value.instanceUrl,
                onValueChange = { viewModel.setEvent(UiEvent.UpdateInstanceUrl(it)) },
                label = { Text("LibreTranslate instance URL") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = uiState.value.targetLanguage,
                onValueChange = { viewModel.setEvent(UiEvent.UpdateTargetLanguage(it)) },
                label = { Text("Target language (ISO-code, bv. nl)") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = "",
                onValueChange = { viewModel.setEvent(UiEvent.UpdateApiKey(it)) },
                label = { Text("API key (optioneel)") },
                modifier = Modifier.fillMaxWidth(),
            )
            if (uiState.value.apiKeyConfigured) {
                Text("API key opgeslagen (session)")
            }
            Button(onClick = onClose, modifier = Modifier.padding(top = 16.dp)) {
                Text("Done")
            }
        }
    }
}
