package top.zzemy.youke.ui.settings.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import top.zzemy.youke.data.api.ai.OpenAiCompatibleClient
import top.zzemy.youke.data.api.ai.normalizeChatCompletionsUrl
import top.zzemy.youke.data.model.AiConfig
import top.zzemy.youke.data.repository.AiConfigRepository
import top.zzemy.youke.data.repository.AiConfigSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.core.annotation.KoinViewModel

/**
 * 常见 OpenAI 兼容服务商预设（仅填充地址与推荐模型，绝不内置密钥）。
 */
enum class AiProviderPreset(
    val displayName: String,
    val baseUrl: String?,
    val defaultModel: String?
) {
    OPENAI("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
    DEEPSEEK("DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat"),
    QWEN("通义千问", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus"),
    KIMI("Kimi", "https://api.moonshot.cn/v1", "moonshot-v1-8k"),
    OLLAMA("Ollama 本地", "http://127.0.0.1:11434/v1", "qwen2.5:7b"),
    CUSTOM("自定义", null, null);

    companion object {
        fun match(baseUrl: String): AiProviderPreset {
            val normalized = baseUrl.trim().trimEnd('/').lowercase()
            return entries.firstOrNull { preset ->
                preset.baseUrl != null && preset.baseUrl.lowercase() == normalized
            } ?: CUSTOM
        }
    }
}

sealed interface AiTestResult {
    data object Idle : AiTestResult
    data class Success(val latencyMs: Long) : AiTestResult
    data class Error(val message: String) : AiTestResult
}

data class AiSettingsUiState(
    val enabled: Boolean = false,
    val baseUrl: String = AiConfig.DEFAULT_BASE_URL,
    val model: String = AiConfig.DEFAULT_MODEL,
    val apiKeyInput: String = "",
    val hasSavedApiKey: Boolean = false,
    val apiKeyHint: String? = null,
    val decryptionError: Boolean = false,
    val wifiOnly: Boolean = false,
    val timeoutSeconds: Int = AiConfig.DEFAULT_TIMEOUT_SECONDS,
    val selectedPreset: AiProviderPreset = AiProviderPreset.OPENAI,
    val baseUrlError: String? = null,
    val modelError: String? = null,
    val apiKeyError: String? = null,
    val timeoutError: String? = null,
    val isSaving: Boolean = false,
    val isTesting: Boolean = false,
    val testResult: AiTestResult = AiTestResult.Idle,
    val feedbackMessage: String? = null,
    val isFeedbackError: Boolean = false
)

@KoinViewModel
class AiSettingsViewModel(
    private val aiConfigRepository: AiConfigRepository,
    private val openAiCompatibleClient: OpenAiCompatibleClient
) : ViewModel() {

    internal companion object {
        internal var testScopeProvider: (() -> CoroutineScope)? = null
    }

    private val activeScope: CoroutineScope = testScopeProvider?.invoke() ?: viewModelScope

    private val _uiState = MutableStateFlow(AiSettingsUiState())
    val uiState: StateFlow<AiSettingsUiState> = _uiState.asStateFlow()

    private var savedDecryptedKey: String = ""
    private var latestSnapshot: AiConfigSnapshot? = null
    private var hasLoadedInitialConfig = false
    private var testJob: Job? = null

    init {
        activeScope.launch {
            aiConfigRepository.snapshotFlow.collectLatest { snapshot ->
                latestSnapshot = snapshot
                savedDecryptedKey = snapshot.config.apiKey
                _uiState.update { current ->
                    if (!hasLoadedInitialConfig) {
                        hasLoadedInitialConfig = true
                        current.applySnapshot(snapshot)
                    } else {
                        current.copy(
                            hasSavedApiKey = snapshot.hasSavedApiKey,
                            apiKeyHint = snapshot.apiKeyHint,
                            decryptionError = snapshot.decryptionError
                        )
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        testJob?.cancel()
        testJob = null
    }

    fun cancelTest() {
        testJob?.cancel()
        testJob = null
        _uiState.update { it.copy(isTesting = false) }
    }

    /**
     * 将表单草稿重置为最近一次已持久化保存的配置，避免重新打开页内设置时残留未保存编辑。
     */
    fun resetDraftToSaved() {
        testJob?.cancel()
        testJob = null
        val snapshot = latestSnapshot
        if (snapshot != null) {
            savedDecryptedKey = snapshot.config.apiKey
            _uiState.update { current ->
                current.applySnapshot(snapshot).copy(
                    apiKeyInput = "",
                    baseUrlError = null,
                    modelError = null,
                    apiKeyError = null,
                    timeoutError = null,
                    isTesting = false,
                    testResult = AiTestResult.Idle,
                    feedbackMessage = null,
                    isFeedbackError = false
                )
            }
        } else {
            activeScope.launch {
                val fetched = aiConfigRepository.getSnapshot()
                latestSnapshot = fetched
                savedDecryptedKey = fetched.config.apiKey
                hasLoadedInitialConfig = true
                _uiState.update { current ->
                    current.applySnapshot(fetched).copy(
                        apiKeyInput = "",
                        baseUrlError = null,
                        modelError = null,
                        apiKeyError = null,
                        timeoutError = null,
                        isTesting = false,
                        testResult = AiTestResult.Idle,
                        feedbackMessage = null,
                        isFeedbackError = false
                    )
                }
            }
        }
    }

    private fun AiSettingsUiState.applySnapshot(snapshot: AiConfigSnapshot): AiSettingsUiState = copy(
        enabled = snapshot.config.enabled,
        baseUrl = snapshot.config.baseUrl,
        model = snapshot.config.model,
        hasSavedApiKey = snapshot.hasSavedApiKey,
        apiKeyHint = snapshot.apiKeyHint,
        decryptionError = snapshot.decryptionError,
        wifiOnly = snapshot.config.wifiOnly,
        timeoutSeconds = snapshot.config.timeoutSeconds,
        selectedPreset = AiProviderPreset.match(snapshot.config.baseUrl)
    )

    fun onEnabledChanged(enabled: Boolean) {
        _uiState.update { it.copy(enabled = enabled, apiKeyError = if (!enabled) null else it.apiKeyError) }
    }

    fun onPresetSelected(preset: AiProviderPreset) {
        _uiState.update { current ->
            if (preset == AiProviderPreset.CUSTOM) {
                current.copy(selectedPreset = preset, testResult = AiTestResult.Idle)
            } else {
                current.copy(
                    selectedPreset = preset,
                    baseUrl = preset.baseUrl ?: current.baseUrl,
                    model = preset.defaultModel ?: current.model,
                    baseUrlError = null,
                    modelError = null,
                    testResult = AiTestResult.Idle
                )
            }
        }
    }

    fun onBaseUrlChanged(value: String) {
        _uiState.update {
            it.copy(
                baseUrl = value,
                selectedPreset = AiProviderPreset.match(value),
                baseUrlError = null,
                testResult = AiTestResult.Idle
            )
        }
    }

    fun onModelChanged(value: String) {
        _uiState.update { it.copy(model = value, modelError = null, testResult = AiTestResult.Idle) }
    }

    fun onApiKeyInputChanged(value: String) {
        _uiState.update { it.copy(apiKeyInput = value, apiKeyError = null, testResult = AiTestResult.Idle) }
    }

    fun onWifiOnlyChanged(wifiOnly: Boolean) {
        _uiState.update { it.copy(wifiOnly = wifiOnly) }
    }

    fun onTimeoutSecondsChanged(seconds: Int) {
        val timeoutErr = if (seconds !in AiConfig.MIN_TIMEOUT_SECONDS..AiConfig.MAX_TIMEOUT_SECONDS) {
            "超时时间需在 ${AiConfig.MIN_TIMEOUT_SECONDS}-${AiConfig.MAX_TIMEOUT_SECONDS} 秒之间"
        } else {
            null
        }
        _uiState.update { it.copy(timeoutSeconds = seconds, timeoutError = timeoutErr) }
    }

    private data class FieldValidationResult(
        val baseUrlError: String? = null,
        val modelError: String? = null,
        val apiKeyError: String? = null,
        val timeoutError: String? = null
    ) {
        val hasError: Boolean
            get() = baseUrlError != null || modelError != null || apiKeyError != null || timeoutError != null

        val firstErrorMessage: String?
            get() = baseUrlError ?: modelError ?: apiKeyError ?: timeoutError
    }

    private fun validateFields(
        current: AiSettingsUiState,
        requireApiKey: Boolean
    ): FieldValidationResult {
        val trimmedBaseUrl = current.baseUrl.trim()
        val trimmedModel = current.model.trim()
        val trimmedKeyInput = current.apiKeyInput.trim()

        val baseUrlErr = normalizeChatCompletionsUrl(trimmedBaseUrl).exceptionOrNull()?.message
        val modelErr = if (trimmedModel.isEmpty()) "模型名称不能为空" else null
        val apiKeyErr = when {
            !requireApiKey -> null
            trimmedKeyInput.isNotEmpty() -> null
            savedDecryptedKey.isNotEmpty() && !current.decryptionError -> null
            current.decryptionError -> "本地密钥解密失败，请重新输入 API Key"
            else -> "请填写 API Key"
        }
        val timeoutErr = if (current.timeoutSeconds !in AiConfig.MIN_TIMEOUT_SECONDS..AiConfig.MAX_TIMEOUT_SECONDS) {
            "超时时间需在 ${AiConfig.MIN_TIMEOUT_SECONDS}-${AiConfig.MAX_TIMEOUT_SECONDS} 秒之间"
        } else {
            null
        }
        return FieldValidationResult(
            baseUrlError = baseUrlErr,
            modelError = modelErr,
            apiKeyError = apiKeyErr,
            timeoutError = timeoutErr
        )
    }

    fun saveConfig() {
        val current = _uiState.value
        if (current.isSaving || current.isTesting) return
        val trimmedBaseUrl = current.baseUrl.trim()
        val trimmedModel = current.model.trim()
        val trimmedKeyInput = current.apiKeyInput.trim()

        val validation = validateFields(current, requireApiKey = current.enabled)
        if (validation.hasError) {
            _uiState.update {
                it.copy(
                    baseUrlError = validation.baseUrlError,
                    modelError = validation.modelError,
                    apiKeyError = validation.apiKeyError,
                    timeoutError = validation.timeoutError,
                    feedbackMessage = validation.firstErrorMessage,
                    isFeedbackError = true
                )
            }
            return
        }

        activeScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    baseUrlError = null,
                    modelError = null,
                    apiKeyError = null,
                    timeoutError = null
                )
            }
            val result = aiConfigRepository.saveConfig(
                enabled = current.enabled,
                baseUrl = trimmedBaseUrl,
                model = trimmedModel,
                newApiKey = trimmedKeyInput.ifEmpty { null },
                wifiOnly = current.wifiOnly,
                timeoutSeconds = current.timeoutSeconds
            )
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            baseUrl = trimmedBaseUrl,
                            model = trimmedModel,
                            apiKeyInput = "",
                            feedbackMessage = "AI 配置已保存",
                            isFeedbackError = false
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            feedbackMessage = error.message ?: "保存失败，请重试",
                            isFeedbackError = true
                        )
                    }
                }
            )
        }
    }

    fun clearApiKey() {
        activeScope.launch {
            aiConfigRepository.clearApiKey()
            savedDecryptedKey = ""
            _uiState.update {
                it.copy(
                    apiKeyInput = "",
                    hasSavedApiKey = false,
                    apiKeyHint = null,
                    decryptionError = false,
                    apiKeyError = null,
                    testResult = AiTestResult.Idle,
                    feedbackMessage = "已清除本地保存的 API Key",
                    isFeedbackError = false
                )
            }
        }
    }

    fun testConnection() {
        val current = _uiState.value
        if (current.isTesting || current.isSaving) return

        val validation = validateFields(current, requireApiKey = true)
        if (validation.hasError) {
            _uiState.update {
                it.copy(
                    baseUrlError = validation.baseUrlError,
                    modelError = validation.modelError,
                    apiKeyError = validation.apiKeyError,
                    timeoutError = validation.timeoutError,
                    testResult = AiTestResult.Error(validation.firstErrorMessage ?: "请检查配置字段")
                )
            }
            return
        }

        val candidateKey = current.apiKeyInput.trim().ifEmpty { savedDecryptedKey }
        val candidateConfig = AiConfig(
            enabled = current.enabled,
            baseUrl = current.baseUrl.trim(),
            model = current.model.trim(),
            apiKey = candidateKey,
            wifiOnly = current.wifiOnly,
            timeoutSeconds = current.timeoutSeconds
        )

        testJob?.cancel()
        testJob = activeScope.launch {
            _uiState.update {
                it.copy(
                    isTesting = true,
                    baseUrlError = null,
                    modelError = null,
                    apiKeyError = null,
                    timeoutError = null,
                    testResult = AiTestResult.Idle
                )
            }
            try {
                val result = openAiCompatibleClient.testConnection(candidateConfig)
                result.fold(
                    onSuccess = { latencyMs ->
                        _uiState.update {
                            it.copy(isTesting = false, testResult = AiTestResult.Success(latencyMs))
                        }
                    },
                    onFailure = { err ->
                        _uiState.update {
                            it.copy(
                                isTesting = false,
                                testResult = AiTestResult.Error(err.message ?: "连接测试失败")
                            )
                        }
                    }
                )
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isTesting = false) }
                throw e
            }
        }
    }

    fun consumeFeedbackMessage() {
        _uiState.update { it.copy(feedbackMessage = null, isFeedbackError = false) }
    }
}
