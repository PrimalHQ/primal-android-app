package net.primal.android.settings.translation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TranslationSettingsViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state uses public libretranslate instance`() = runTest(dispatcher) {
        val viewModel = TranslationSettingsViewModel()
        assertEquals("https://libretranslate.com", viewModel.uiState.value.instanceUrl)
        assertEquals("en", viewModel.uiState.value.targetLanguage)
        assertTrue(!viewModel.uiState.value.apiKeyConfigured)
    }

    @Test
    fun `update instance url reflects in state`() = runTest(dispatcher) {
        val viewModel = TranslationSettingsViewModel()
        viewModel.setEvent(TranslationSettingsContract.UiEvent.UpdateInstanceUrl("https://lt.example.org"))
        advanceUntilIdle()
        assertEquals("https://lt.example.org", viewModel.uiState.value.instanceUrl)
    }

    @Test
    fun `api key configured flag tracks non-blank key`() = runTest(dispatcher) {
        val viewModel = TranslationSettingsViewModel()
        viewModel.setEvent(TranslationSettingsContract.UiEvent.UpdateApiKey("secret"))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.apiKeyConfigured)
        viewModel.setEvent(TranslationSettingsContract.UiEvent.UpdateApiKey("  "))
        advanceUntilIdle()
        assertTrue(!viewModel.uiState.value.apiKeyConfigured)
    }
}
