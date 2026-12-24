package top.zzemy.youke.ui.ai

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.runBlocking
import okio.Path
import okio.Path.Companion.toOkioPath
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import top.zzemy.youke.data.api.ai.OpenAiCompatibleClient
import top.zzemy.youke.data.di.AppStorage
import top.zzemy.youke.data.repository.AiConfigRepository
import top.zzemy.youke.tool.NetworkPolicyChecker
import top.zzemy.youke.tool.SecureCrypto
import top.zzemy.youke.ui.settings.ai.AiProviderPreset
import top.zzemy.youke.ui.settings.ai.AiSettingsViewModel
import top.zzemy.youke.ui.settings.ai.AiTestResult
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AiInTabSettingsTest {

    private class InMemoryPreferencesDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            return state.updateAndGet { current -> transform(current) }
        }
    }

    @Test
    fun pendingOpenSettingsRequest_setsAndClearsOnConsume() {
        AiAssistantPendingRequest.openSettings = false
        assertFalse(AiAssistantPendingRequest.consumeOpenSettings())

        AiAssistantPendingRequest.requestOpenSettings()
        assertTrue(AiAssistantPendingRequest.openSettings)

        assertTrue(AiAssistantPendingRequest.consumeOpenSettings())
        assertFalse(AiAssistantPendingRequest.openSettings)
        assertFalse(AiAssistantPendingRequest.consumeOpenSettings())
    }

    @Test
    fun saveConfigRefreshesAvailabilityAndResetDraftDiscardsUnsavedEdits(): Unit = runBlocking {
        val tempDir = Files.createTempDirectory("youke-ai-settings-test")
        val tempRoot = tempDir.toFile()
        startKoin {
            modules(
                module {
                    single<AppStorage> {
                        object : AppStorage {
                            override val filesDir: Path = tempRoot.toOkioPath()
                            override val cacheDir: Path = tempRoot.toOkioPath()
                            override fun getDatabasePath(dbName: String): String =
                                tempRoot.resolve(dbName).absolutePath
                        }
                    }
                }
            )
        }
        val httpClient = HttpClient()
        val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        AiSettingsViewModel.testScopeProvider = { testScope }
        try {
            val dataStore = InMemoryPreferencesDataStore()
            val repository = AiConfigRepository(dataStore, SecureCrypto())
            val client = OpenAiCompatibleClient(NetworkPolicyChecker(), httpClient)
            val settingsViewModel = AiSettingsViewModel(repository, client)

            // 等待初始快照加载
            waitUntil { settingsViewModel.uiState.value.baseUrl.isNotBlank() }

            // 初始未启用、未配置
            val initialAvailability = repository.snapshotFlow.first().toAvailabilityState()
            assertFalse(initialAvailability.isEnabled)
            assertFalse(initialAvailability.isReady)

            // 模拟在 AI 页内设置修改并保存
            settingsViewModel.onEnabledChanged(true)
            settingsViewModel.onPresetSelected(AiProviderPreset.DEEPSEEK)
            settingsViewModel.onModelChanged("deepseek-chat")
            settingsViewModel.onApiKeyInputChanged("sk-test-placeholder-1234")
            settingsViewModel.saveConfig()

            waitUntil {
                !settingsViewModel.uiState.value.isSaving &&
                    settingsViewModel.uiState.value.hasSavedApiKey &&
                    settingsViewModel.uiState.value.feedbackMessage != null
            }

            // 保存后 repository.snapshotFlow 映射出的可用状态应立即就绪
            val updatedAvailability = repository.snapshotFlow.first().toAvailabilityState()
            assertTrue(updatedAvailability.isEnabled)
            assertTrue(updatedAvailability.isConfigured)
            assertTrue(updatedAvailability.isReady)
            assertEquals("deepseek-chat", updatedAvailability.modelName)
            assertEquals("", settingsViewModel.uiState.value.apiKeyInput)

            // 未保存修改后通过 resetDraftToSaved() 重置，应回到持久化配置
            settingsViewModel.onEnabledChanged(false)
            settingsViewModel.onModelChanged("unsaved-model")
            settingsViewModel.onApiKeyInputChanged("unsaved-temp-input")
            settingsViewModel.resetDraftToSaved()

            assertTrue(settingsViewModel.uiState.value.enabled)
            assertEquals("deepseek-chat", settingsViewModel.uiState.value.model)
            assertEquals("", settingsViewModel.uiState.value.apiKeyInput)
            assertNull(settingsViewModel.uiState.value.feedbackMessage)
        } finally {
            AiSettingsViewModel.testScopeProvider = null
            testScope.cancel()
            httpClient.close()
            stopKoin()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun fieldValidationAndPresetSwitch_reportsPerFieldErrorsAndPreservesTypedKey(): Unit = runBlocking {
        val tempDir = Files.createTempDirectory("youke-ai-settings-validation-test")
        val tempRoot = tempDir.toFile()
        startKoin {
            modules(
                module {
                    single<AppStorage> {
                        object : AppStorage {
                            override val filesDir: Path = tempRoot.toOkioPath()
                            override val cacheDir: Path = tempRoot.toOkioPath()
                            override fun getDatabasePath(dbName: String): String =
                                tempRoot.resolve(dbName).absolutePath
                        }
                    }
                }
            )
        }
        val httpClient = HttpClient()
        val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        AiSettingsViewModel.testScopeProvider = { testScope }
        try {
            val dataStore = InMemoryPreferencesDataStore()
            val repository = AiConfigRepository(dataStore, SecureCrypto())
            val client = OpenAiCompatibleClient(NetworkPolicyChecker(), httpClient)
            val vm = AiSettingsViewModel(repository, client)

            waitUntil { vm.uiState.value.baseUrl.isNotBlank() }

            // 1. 切换预设不覆盖用户已填 Key
            vm.onApiKeyInputChanged("sk-user-typed-key")
            vm.onPresetSelected(AiProviderPreset.QWEN)
            assertEquals("sk-user-typed-key", vm.uiState.value.apiKeyInput)
            assertEquals(AiProviderPreset.QWEN.baseUrl, vm.uiState.value.baseUrl)
            assertEquals(AiProviderPreset.QWEN.defaultModel, vm.uiState.value.model)

            // 2. 字段校验定位到各自字段（Base URL 无效 / 模型为空 / Key 为空 / 超时越界）
            vm.onEnabledChanged(true)
            vm.onBaseUrlChanged("invalid-url-without-scheme")
            vm.onModelChanged("  ")
            vm.onApiKeyInputChanged("")
            vm.onTimeoutSecondsChanged(5)
            vm.saveConfig()

            val stateAfterInvalidSave = vm.uiState.value
            assertNotNull(stateAfterInvalidSave.baseUrlError)
            assertNotNull(stateAfterInvalidSave.modelError)
            assertNotNull(stateAfterInvalidSave.apiKeyError)
            assertNotNull(stateAfterInvalidSave.timeoutError)
            assertFalse(stateAfterInvalidSave.isSaving)

            // 3. 测试连接校验同样定位到字段
            vm.testConnection()
            assertTrue(vm.uiState.value.testResult is AiTestResult.Error)
            assertNotNull(vm.uiState.value.baseUrlError)
            assertNotNull(vm.uiState.value.modelError)
            assertNotNull(vm.uiState.value.apiKeyError)
            assertNotNull(vm.uiState.value.timeoutError)

            // 4. 修改对应字段立即清除错误
            vm.onBaseUrlChanged("https://api.openai.com/v1")
            assertNull(vm.uiState.value.baseUrlError)
            vm.onModelChanged("gpt-4o-mini")
            assertNull(vm.uiState.value.modelError)
            vm.onApiKeyInputChanged("sk-valid-1234")
            assertNull(vm.uiState.value.apiKeyError)
            vm.onTimeoutSecondsChanged(30)
            assertNull(vm.uiState.value.timeoutError)
        } finally {
            AiSettingsViewModel.testScopeProvider = null
            testScope.cancel()
            httpClient.close()
            stopKoin()
            tempRoot.deleteRecursively()
        }
    }

    private suspend fun waitUntil(condition: () -> Boolean) {
        repeat(100) {
            if (condition()) return
            delay(10)
        }
        error("Timed out waiting for condition")
    }
}
