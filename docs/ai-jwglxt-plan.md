> 历史规划文档，部分内容已过时，以 [README.md](../README.md) 为准。

# 拾光南邮 AI 日程识别与教务系统演进规划

> 仓库：`D:\Folders\demo\shiguangschedule`  
> 分支：`njupt`（南邮定制 fork，上游基准 `v2.2.0 / babfb6c`）  
> 文档性质：只读调研与可直接执行的工程规划（不修改业务代码、不执行 `git commit`）  
> 标注约定：  
> - **`[已核实]`**：已通过直接读取源码、资源配置或 Git 提交历史确认的事实；  
> - **`[待验证]`**：依赖第三方 API 行为、教务接口实测或真机系统环境确认的假设。

---

## 0. 核心结论（结论先行）

### 0.1 首要推荐：先做哪 3 件事
1. **第一件 — Phase 1：教务 P0 缺陷止血与敏感备份加固（预计 3.5h）**
   - 修复空教室「现在」大节时段表 `MAJOR_PERIOD_SLOTS` 与南邮真实作息错位 Bug（`JwglxtClassroomSection.kt:124-131`）。
   - 补全已解析但未展示的高价值字段：`ImportedExamCard` 补展示座位号/备注（`detail`）与教师（`teacher`），`GradeCourseRowCard` 补展示考试性质与考核方式（`scoreDetail`）。
   - 清理 `TodayScheduleScreen.kt` 遗留考试同步空壳代码，并在 Android 自动备份规则中补齐 `api_config.preferences_pb`。
2. **第二件 — Phase 2：AI 设置、加密存储与核心网络解析底座（预计 7.5h）**
   - 在 `SettingsScreen` 高级设置新增「AI 智能识别」二级页（`Destination.AiSettings`）。
   - 新建独立 `AiConfigRepository`（`@Named("AiConfig")`，`ai_config.preferences_pb`）+ `SecureCrypto` 加密存储 API Key，排除一切备份。
   - 实现 `OpenAiCompatibleClient`、`AiSchedulePromptBuilder`、`AiScheduleResponseParser` 与 `commonTest` 容错单测，支持「测试连接」与错误分级提示。
3. **第三件 — Phase 3：今日日程 AI 单条/批量识别与本地兜底闭环（预计 6.0h）**
   - 在 `TodayScheduleScreen.kt` 的 `AddScheduleEventBottomSheet` 增加「AI 识别」入口，同时完整保留本地 `SmartScheduleParser` 实时解析与手动编辑能力。
   - 支持单条一键填入、多条勾选批量导入（复用 `TodayScheduleViewModel.batchAddEvents`）、多周次展开以及无 Key/限流/超时/解析失败时自动回退本地解析。

### 0.2 关键架构结论摘要
- **AI 存储隔离 `[已核实]`**：严格参考 `WebVpnCredentialRepository.kt` 的独立 DataStore + `SecureCrypto` 隔离方式，不放入 `AppSettingsModel`，不进入 `BackupRepository` 白名单（仅 `COURSE`/`STYLE`/`APP_SETTINGS`）。
- **跨平台 `expect/actual` 边界 `[已核实]`**：
  - `OpenAiCompatibleClient`、`AiSchedulePromptBuilder`、`AiScheduleResponseParser`、`AiConfigRepository` 全部置于 `commonMain`，无需 `expect/actual`；
  - 仅「仅 Wi-Fi 使用」开关需新增轻量 `expect class NetworkPolicyChecker()`（`androidMain` 使用 `ConnectivityManager`）；
  - **已核实平台缺口**：`iosMain` 当前缺少 `SecureCrypto.ios.kt`，若未来开启 iOS 打包需同步补齐 Keychain 实现，当前 Android/JVM 构建不受影响。
- **教务功能边界 `[已核实]`**：依据 `docs/jwglxt-full-plan.md` 与技能记录，排名 `N309110`、培养方案 `N1532`、毕业审核 `N105508`、自主学分 `N4780`、教材明细 `N759020` 在实测账号无可用数据，不纳入规划；选课/重修/评教等写入类操作只提示跳转、不代做。
- **上游同步取舍 `[已核实]`**：选择性仅移植 `d017332` 的 Android 15+/17 勿扰与静音修复逻辑（预计 5.5h），桥接到现有 `AppSettingsRepository` 与 `WidgetRepository`；暂缓 `a4702c6`（依赖尚未合入的 `AndroidAppSettingsModel` 等大重构）与 `c630985`（fork 未接入 CalDAV）。

---

## A. AI 能力方案设计（OpenAI 兼容自然语言批量解析）

### A.1 现状盘点与数据模型边界 `[已核实]`

1. **现有本地解析器**：
   - 位置：`shared/src/commonMain/kotlin/com/xingheyuzhuan/shiguangschedule/data/nlp/SmartScheduleParser.kt`（817 行，`object SmartScheduleParser`）。
   - 能力：基于正则提取单条 `ParseResult`，支持 `TYPE_DAILY = "DAILY"`、`TYPE_EXAM = "EXAM"`、`TYPE_MAKEUP = "MAKEUP"`，内置南邮 1-12 节作息 `SECTION_TIME_RANGES`（第 1-5 节 `08:00-12:15`、第 6-9 节 `14:00-17:20`、第 10-12 节 `18:30-20:55`）及南邮常见楼栋词库。
   - 调用点：仅 `shared/src/commonMain/kotlin/com/xingheyuzhuan/shiguangschedule/ui/today/TodayScheduleScreen.kt:1262-1269`。
2. **`ScheduleEvent` 与 `DraftState` 字段对照**：
   - `ScheduleEvent`（`shared/.../data/db/main/ScheduleEvent.kt:20-34`）：
     - `id: String`（UUID）
     - `courseTableId: String`（所属课表 ID）
     - `title: String`（标题，如「数学期末考」/「交微积分作业」）
     - `type: String`（`"DAILY"` / `"EXAM"` / `"MAKEUP"`）
     - `date: String`（`"YYYY-MM-DD"`）
     - `startTime: String?`（`"HH:MM"`，全天为 `null`）
     - `endTime: String?`（`"HH:MM"`，全天为 `null`）
     - `location: String?`（教室/考场/地点）
     - `detail: String?`（座位号/备注/详情）
     - `teacher: String?`（任课或监考教师）
     - `isCompleted: Boolean = false`
     - `colorInt: Int? = null`
   - `DraftState`（`TodayScheduleScreen.kt:266-287`）：
     - `smartInput: String`
     - `type: String`
     - `title: String`
     - `date: String`
     - `isAllDay: Boolean`
     - `startTime: String`
     - `endTime: String`
     - `location: String`
     - `detail: String`
     - `teacher: String`
   - **字段差距与处理策略**：
     - 现有 `ScheduleEvent` **没有**周次（`weeks`）或重复规则字段（周期课程存储于 `Course` + `CourseWeek`）。若用户输入包含跨周（如「第 8-10 周 周三 1-2 节高数补课」），客户端在解析预览阶段结合 `semesterStartDate` 或 `currentWeek` 换算每周对应日期，展开为多条 `ScheduleEvent`（并在 `detail` 附注 `第W周`）。
     - `TodayScheduleScreen.kt:1530` 当前仅在 `workingDraft.type == "MAKEUP"` 时渲染 `teacher` 输入框，建议放宽为 `workingDraft.type == "MAKEUP" || workingDraft.type == "EXAM" || workingDraft.teacher.isNotBlank()`，防止 AI 识别出考试监考/任课老师后无法在表单查看或修改。
     - `TodayScheduleViewModel.batchAddEvents(events: List<ScheduleEvent>)`（`TodayScheduleViewModel.kt:190-202`）已实现批量落库并触发 `PlatformWidgetRefresher.refreshNextClassWidget()`，可直接复用。

### A.2 设置项与安全存储设计

#### 1. 导航与入口位置
- **`Navigation.kt`**：
  - 在 `Destination` 新增 `@Serializable data object AiSettings : Destination`；
  - 在 `navSerializersModule`（L105-145）注册 `subclass(Destination.AiSettings::class)`。
- **`App.kt`**：
  - 在 `ScreenContent`（L235-330）增加 `Destination.AiSettings -> AiSettingsScreen(onBack)`。
- **双入口布局**：
  - **主入口**：`SettingsScreen.kt` 的 `AdvancedSettingsSection`（L405-465）新增 `SettingItem`「AI 智能识别」，副标题动态展示状态（「未开启」/「未配置密钥」/「已启用 · <model>」）。
  - **快捷入口**：`TodayScheduleScreen.kt` 的 `AddScheduleEventBottomSheet` 内，若 AI 未开启或未配置密钥，展示「去配置 AI」按钮，点击先保留 `addDraft` 草稿并关闭抽屉，再调用 `onNavigate(Destination.AiSettings)`。

#### 2. 配置模型与界面状态
新建 `shared/src/commonMain/kotlin/com/xingheyuzhuan/shiguangschedule/data/model/AiConfig.kt`：
```kotlin
data class AiConfig(
    val enabled: Boolean = false,
    val baseUrl: String = DEFAULT_BASE_URL,
    val model: String = DEFAULT_MODEL,
    val apiKey: String = "",
    val wifiOnly: Boolean = false,
    val timeoutSeconds: Int = DEFAULT_TIMEOUT_SECONDS
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()

    val isReady: Boolean
        get() = enabled && isConfigured

    companion object {
        const val DEFAULT_BASE_URL = "https://api.openai.com/v1"
        const val DEFAULT_MODEL = "gpt-4o-mini"
        const val DEFAULT_TIMEOUT_SECONDS = 25
        const val MIN_TIMEOUT_SECONDS = 10
        const val MAX_TIMEOUT_SECONDS = 60
    }
}
```

新建 `shared/src/commonMain/kotlin/com/xingheyuzhuan/shiguangschedule/ui/settings/ai/AiSettingsScreen.kt` 与 `AiSettingsViewModel.kt`（`@KoinViewModel`）：
- **UI 状态模型 `AiSettingsUiState`**：
  - `enabled: Boolean`
  - `baseUrl: String`
  - `model: String`
  - `apiKeyInput: String`（仅用于当前编辑，不回填已保存明文）
  - `hasSavedApiKey: Boolean`
  - `apiKeyHint: String?`（如 `••••1234`）
  - `decryptionError: Boolean`
  - `wifiOnly: Boolean`
  - `timeoutSeconds: Int`
  - `isTesting: Boolean`
  - `testResult: AiTestResult`（`Idle` / `Success(latencyMs)` / `Error(message)`）
- **表单元素规划**（风格对齐 `BackupScreen.kt`）：
  1. **隐私与功能说明卡**：顶部明确告知「功能默认关闭；启用后仅发送待识别文本、今日日期及学校作息规则，绝不发送课表、成绩、学号或已存日程；密钥本地加密且排除备份」。
  2. **启用总开关（`Switch`）**：控制 `enabled`，默认 `false`。
  3. **服务商预设示例芯片（`FilterChip`）**：一键回填 `baseUrl` 与推荐 `model`（OpenAI / DeepSeek / 通义千问兼容 / 本地 Ollama），绝不内置 Key。
  4. **API Base URL 输入框**：支持标准地址或中转站路径。
  5. **API Key 输入框**：`PasswordVisualTransformation()`；`hasSavedApiKey == true` 时提示「已加密保存（尾号 `••••1234`），留空保持不变」（参考 `BackupViewModel.kt:88-105`），并提供「清除密钥」操作。
  6. **模型名称输入框**：如 `gpt-4o-mini`、`deepseek-chat`。
  7. **仅 Wi-Fi / 非计费网络开关**：通过 `isPlatformSupported(TargetPlatform.ANDROID)` 仅在 Android 端渲染，默认 `false`。
  8. **请求超时选择**：芯片选择 `15s` / `25s` / `40s` / `60s`（默认 `25s`）。
  9. **操作栏**：「测试连接」`OutlinedButton` + 「保存设置」`Button`。

#### 3. 独立 DataStore 与加密存储契约
- **`DataStoreModule.kt`** 新增：
  ```kotlin
  @Single
  @Named("AiConfig")
  fun provideAiConfigDataStore(
      @Named("FilesDir") filesDir: Path
  ): DataStore<Preferences> {
      return PreferenceDataStoreFactory.createWithPath(
          produceFile = { filesDir / "datastore" / "ai_config.preferences_pb" }
      )
  }
  ```
- **新建 `AiConfigRepository`**（`shared/.../data/repository/AiConfigRepository.kt`，`@Single`）：
  - 构造注入 `@Named("AiConfig") private val dataStore: DataStore<Preferences>` 与 `private val secureCrypto: SecureCrypto`（参考 `WebVpnCredentialRepository.kt:33-85`）。
  - Preferences Keys 定义：
    - `ai_enabled`（`booleanPreferencesKey`）
    - `ai_base_url`（`stringPreferencesKey`）
    - `ai_model`（`stringPreferencesKey`）
    - `ai_wifi_only`（`booleanPreferencesKey`）
    - `ai_timeout_seconds`（`intPreferencesKey`）
    - `ai_privacy_acknowledged`（`booleanPreferencesKey`）
    - `ai_encrypted_api_key`（`stringPreferencesKey`）
    - `ai_crypto_iv`（`stringPreferencesKey`）
    - `ai_api_key_hint`（`stringPreferencesKey`，仅存末 4 位脱敏后缀，如 `••••1234`）
  - 暴露流与操作方法：
    - `val configFlow: Flow<AiConfig>`
    - `val privacyAcknowledgedFlow: Flow<Boolean>`
    - `val apiKeyHintFlow: Flow<String?>`
    - `suspend fun saveConfig(enabled: Boolean, baseUrl: String, model: String, newApiKey: String?, wifiOnly: Boolean, timeoutSeconds: Int): Result<Unit>`
    - `suspend fun acknowledgePrivacy()`
    - `suspend fun clearApiKey()`
  - 加密异常兜底：
    - 当 `newApiKey` 非空时必须调用 `secureCrypto.encrypt(trimmed)`；若返回 `null` 直接返回 `Result.failure`，**严禁明文降级写入**；
    - 当 `newApiKey` 为空或 null 时，保留原有 `ai_encrypted_api_key` 与 `ai_crypto_iv`；
    - 读取时若密文与 IV 非空但 `secureCrypto.decrypt` 返回 `null`（如系统恢复导致 Keystore 失效），内存 `apiKey` 返回 `""` 并置解密失败标识提示重填。
  - 核心仓储实现参考骨架（与 `WebVpnCredentialRepository.kt` 同构）：
    ```kotlin
    @Single
    class AiConfigRepository(
        @Named("AiConfig") private val dataStore: DataStore<Preferences>,
        private val secureCrypto: SecureCrypto
    ) {
        val configFlow: Flow<AiConfig> = dataStore.data.map { prefs ->
            val encrypted = prefs[KEY_ENCRYPTED_API_KEY]
            val iv = prefs[KEY_CRYPTO_IV]
            val decryptedKey = if (!encrypted.isNullOrBlank() && !iv.isNullOrBlank()) {
                secureCrypto.decrypt(encrypted, iv).orEmpty()
            } else {
                ""
            }
            AiConfig(
                enabled = prefs[KEY_ENABLED] ?: false,
                baseUrl = prefs[KEY_BASE_URL] ?: AiConfig.DEFAULT_BASE_URL,
                model = prefs[KEY_MODEL] ?: AiConfig.DEFAULT_MODEL,
                apiKey = decryptedKey,
                wifiOnly = prefs[KEY_WIFI_ONLY] ?: false,
                timeoutSeconds = (prefs[KEY_TIMEOUT_SECONDS] ?: AiConfig.DEFAULT_TIMEOUT_SECONDS)
                    .coerceIn(AiConfig.MIN_TIMEOUT_SECONDS, AiConfig.MAX_TIMEOUT_SECONDS)
            )
        }
    }
    ```
- **双层排除备份**：
  - 应用内导出/WebDAV 备份：`BackupRepository.kt:30-34` 白名单仅含 `COURSE`/`STYLE`/`APP_SETTINGS`，天然排除 `AiConfig`；
  - 系统自动备份与设备迁移：在 `androidApp/src/main/res/xml/backup_rules.xml` 与 `data_extraction_rules.xml` 的 `<full-backup-content>`、`<cloud-backup>`、`<device-transfer>` 均追加：
    - `<exclude domain="file" path="datastore/ai_config.preferences_pb" />`
    - `<exclude domain="file" path="datastore/api_config.preferences_pb" />`（顺带补齐已有 WebDAV 敏感仓 `[已核实当前缺失]`）

#### 4. 「测试连接」按钮与错误提示
- 点击「测试连接」时，`AiSettingsViewModel` 组装候选 `AiConfig`（若输入框 Key 为空且已有已存 Key，取当前仓库解密 Key），调用 `OpenAiCompatibleClient.testConnection(candidate)`：
  - 发送最小探活请求：`POST <normalizedUrl>`，`{"model": "...", "messages": [{"role": "user", "content": "Reply OK"}], "max_tokens": 8, "temperature": 0}`。
  - 不优先采用 `GET /models` 的原因 `[待验证]`：部分中转站或本地网关不开放 `/models`，或 `/models` 不校验账户额度与指定模型权限。
- 错误分级提示映射：
  - `InvalidUrl` → 「Base URL 格式无效，请以 http:// 或 https:// 开头」
  - `HttpStatus(401/403)` → 「API Key 无效或无权访问该模型」
  - `HttpStatus(404)` → 「接口路径或模型名不存在，请核对 Base URL（通常含 /v1）与模型名」
  - `HttpStatus(429)` → 「请求过于频繁或账户余额不足（HTTP 429）」
  - `NonJsonResponse` → 「服务未返回有效 JSON，请确认 Base URL 正确」
  - `Timeout / NetworkError` → 「连接超时或网络不可达，请检查网络或适当调大超时」

### A.3 网络层设计（Ktor）

1. **新建独立 `OpenAiCompatibleClient`**（`shared/.../data/api/ai/OpenAiCompatibleClient.kt`，`@Single`）：
   - **独立 `HttpClient`**：不复用 `JwglxtClient` / `WebDavClient` 的无协商客户端，参考 `JwglxtClient.kt:357-366` 内部持有专用 `HttpClient`：
     - 安装 `ContentNegotiation(Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false })`；
     - 安装 `HttpTimeout`，`connectTimeoutMillis = 10_000L`，单次请求通过 `timeout { requestTimeoutMillis = ...; socketTimeoutMillis = ... }` 使用 `config.timeoutSeconds * 1000L`；
     - 设置 `expectSuccess = false`，手工检查 HTTP 状态码并读取 OpenAI 标准错误体 `{"error": {"message", "type", "code"}}`；
     - **零日志泄露**：严禁挂载 `ktor-client-logging` 的 Header/Body 日志插件；对异常摘要执行 `sanitizeSecrets(msg)` 屏蔽 `sk-...` 与 `Bearer ...` 字符串。
2. **核心接口与异常密封类**：
   ```kotlin
   sealed class AiClientException(message: String, cause: Throwable? = null) : Exception(message, cause) {
       class InvalidConfig(message: String) : AiClientException(message)
       class WifiRequired(message: String = "已开启「仅 Wi-Fi 使用」，当前为计费移动网络") : AiClientException(message)
       class AuthError(message: String) : AiClientException(message)
       class RateLimitError(message: String) : AiClientException(message)
       class ModelOrEndpointError(message: String) : AiClientException(message)
       class NetworkError(message: String, cause: Throwable? = null) : AiClientException(message, cause)
       class ResponseFormatError(message: String, cause: Throwable? = null) : AiClientException(message, cause)
   }
   ```
   - 公开挂起方法与执行链路：
     - `suspend fun testConnection(config: AiConfig): Result<Long>`（返回耗时毫秒）
     - `suspend fun parseScheduleInput(config: AiConfig, systemPrompt: String, userInput: String): Result<String>`（返回模型文本内容）
     - 内部执行流程：
       1. 校验 `config.baseUrl` / `model` / `apiKey` 非空，且若 `config.wifiOnly == true` 调用 `networkPolicyChecker.isUnmeteredOrWifi()`（不满足抛 `WifiRequired`）；
       2. `normalizeChatCompletionsUrl(config.baseUrl)` 解析请求地址；
       3. `httpClient.post(url)` 携带 `Authorization: Bearer <key>` 与 `ContentType.Application.Json`，在 `timeout { ... }` 块设置 `config.timeoutSeconds * 1000L`；
       4. 若 HTTP 400 且报错含 `response_format`/`json_object`，去掉 `responseFormat` 重试 1 次；
       5. 若 HTTP 429/502/503/504，等待 `800ms` 后最多重试 1 次；
       6. 解析成功返回 `choices[0].message.content`，错误消息统一经过 `sanitizeSecrets(...)` 脱敏。
3. **URL 规范化纯函数 `normalizeChatCompletionsUrl(rawBaseUrl: String): Result<String>`**：
   - `trim()` 后剥离末尾全部 `/`；
   - 仅允许 `http://` 或 `https://`，拒绝空白或换行字符；
   - 若以 `/chat/completions` 结尾（忽略大小写）→ 保留；
   - 若以 `/v1` 结尾（忽略大小写）→ 追加 `/chat/completions`；
   - 否则 → 追加 `/v1/chat/completions`。
4. **重试、降级与协程取消**：
   - `401 / 403 / 404 / 422`：不重试，直接抛对应 `AiClientException`；
   - `400` 兼容降级 `[待验证]`：若请求带 `response_format = {"type":"json_object"}` 返回 400 且错误文本包含 `response_format` / `json_object` / `unsupported`，自动去掉 `response_format` 重试 1 次；
   - `429 / 502 / 503 / 504`：最多退避重试 1 次（`delay(800)`），仍失败则返回对应错误并提示走本地识别；
   - **协程取消**：捕获异常时遇到 `CancellationException` 必须直接 `throw e`，确保关闭弹窗或点击「取消识别」立即中止网络请求。
5. **仅 Wi-Fi 检查（`NetworkPolicyChecker`）**：
   - `shared/src/commonMain/kotlin/.../tool/NetworkPolicyChecker.kt`：
     `expect class NetworkPolicyChecker() { fun isUnmeteredOrWifi(): Boolean }`
   - `androidMain`：使用 `ConnectivityManager.activeNetwork` + `NetworkCapabilities` 判断 `NET_CAPABILITY_NOT_METERED` 或 `TRANSPORT_WIFI`（`AndroidManifest.xml:6` 已存在 `ACCESS_NETWORK_STATE` `[已核实]`）；
   - `jvmMain` / `iosMain`：直接返回 `true`。

### A.4 Prompt、输出 Schema 与容错解析

#### 1. System Prompt 模板（`AiSchedulePromptBuilder`）
```text
你是校园日程解析助手。请把用户输入解析为严格符合约定结构的单个 JSON 对象，不要输出解释文字或 Markdown 代码块。

当前上下文：
- 今天日期：{{todayIso}}（{{weekdayCn}}）
- 学期开学日期（第1周周一）：{{semesterStartDateOrUnset}}
- 当前教学周：{{currentWeekOrUnknown}}
- 南邮标准节次作息：第1节 08:00-08:45，第2节 08:50-09:35，第3节 09:50-10:35，第4节 10:40-11:25，第5节 11:30-12:15，第6节 14:00-14:45，第7节 14:50-15:35，第8节 15:45-16:30，第9节 16:35-17:20，第10节 18:30-19:15，第11节 19:20-20:05，第12节 20:10-20:55。

输出 JSON 必须遵循以下格式：
{
  "events": [
    {
      "type": "DAILY | EXAM | MAKEUP",
      "title": "简短清晰的标题（必填）",
      "date": "YYYY-MM-DD",
      "isAllDay": false,
      "startTime": "HH:MM 或 null",
      "endTime": "HH:MM 或 null",
      "location": "地点/教室/考场 或 null",
      "teacher": "教师姓名 或 null",
      "detail": "座位号/作业要求/原调课说明 或 null",
      "weeks": [8, 9, 10] 或 null
    }
  ]
}

解析规则：
1. 若一段话包含多个时间点或多项事项，必须拆分为 events 数组中的多个元素。
2. type 仅允许 DAILY（作业/会议/日常）、EXAM（考试/测验/答辩）、MAKEUP（补课/调课/实验加课）。
3. 相对日期（今天/明天/周五/下周三/第10周周三）结合上下文换算为具体 YYYY-MM-DD。
4. 全天或未提具体钟点/节次时设 isAllDay=true、startTime=null、endTime=null；若提节次则按作息表换算；仅提开始时间且无法确定结束时间时 endTime 置 null。
5. 仅当用户输入明确包含多个重复周次（如“第8-10周每周三”）时填写 weeks 整数数组；单次事件 weeks 置 null。
6. 严禁编造原文中不存在的教室、教师或座位号。
```

#### 2. 多事件 JSON Schema 输出示例
示例 1（多条混合）：`“本周五晚8点前交计网实验报告；下周三第6-7节在教3-206高数补课，李老师，带作业本；1月5号上午9点到11点线代期末考教2-101座位18”`
```json
{
  "events": [
    {
      "type": "DAILY",
      "title": "提交计网实验报告",
      "date": "2026-12-25",
      "isAllDay": false,
      "startTime": "20:00",
      "endTime": null,
      "location": null,
      "teacher": null,
      "detail": "20:00 前提交",
      "weeks": null
    },
    {
      "type": "MAKEUP",
      "title": "高等数学补课",
      "date": "2026-12-30",
      "isAllDay": false,
      "startTime": "14:00",
      "endTime": "15:35",
      "location": "教3-206",
      "teacher": "李老师",
      "detail": "带作业本",
      "weeks": null
    },
    {
      "type": "EXAM",
      "title": "线性代数期末考试",
      "date": "2027-01-05",
      "isAllDay": false,
      "startTime": "09:00",
      "endTime": "11:00",
      "location": "教2-101",
      "teacher": null,
      "detail": "座位号 18",
      "weeks": null
    }
  ]
}
```

示例 2（跨周补课）：`“第8到10周每周三下午6-7节计算机网络实验补课，实验楼302，王老师”`
```json
{
  "events": [
    {
      "type": "MAKEUP",
      "title": "计算机网络实验补课",
      "date": "2026-10-28",
      "isAllDay": false,
      "startTime": "14:00",
      "endTime": "15:35",
      "location": "实验楼302",
      "teacher": "王老师",
      "detail": "第8-10周每周三",
      "weeks": [8, 9, 10]
    }
  ]
}
```

#### 3. 容错解析器 `AiScheduleResponseParser`
新建 `shared/src/commonMain/kotlin/com/xingheyuzhuan/shiguangschedule/data/nlp/AiScheduleResponseParser.kt`：
```kotlin
@Serializable
internal data class AiRawEventDto(
    val type: String? = null,
    val title: String? = null,
    val date: String? = null,
    val isAllDay: Boolean? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val location: String? = null,
    val teacher: String? = null,
    val detail: String? = null,
    val weeks: List<Int>? = null
)

@Serializable
internal data class AiRawEnvelopeDto(
    val events: List<AiRawEventDto> = emptyList()
)
```
1. **外层文本剥离**：
   - 正则清除推理模型输出的 `<think>[\s\S]*?</think>`；
   - 剥离首尾 Markdown 代码围栏 ```` ```json ```` / ```` ``` ````；
   - 若前后仍混杂非 JSON 文本，提取首个 `{` 至末尾 `}`（或 `[` 至 `]`）。
2. **多结构兼容**：
   - `Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }`；
   - 兼容 `{"events": [...]}`、单事件对象 `{"title": ...}` 以及顶层数组 `[...]`。
3. **逐字段校验与安全回退**：
   - `title`：`trim()` 后为空的条目直接剔除；
   - `type`：转大写后仅接收 `DAILY`/`EXAM`/`MAKEUP`，其余回退 `"DAILY"`；
   - `date`：匹配 `^\d{4}-\d{2}-\d{2}$` 且 `LocalDate.parse` 成功；缺失或非法时回退 `today` 并置 `hasUncertainDate = true`；
   - `startTime` / `endTime`：正则 `^([01]?\d|2[0-3]):([0-5]\d)$` 补零为 `HH:MM`；若 `isAllDay == true` 或 `startTime` 非法，起止时间均置 `null` 且 `isAllDay = true`；若 `endTime != null && endTime <= startTime`，将 `endTime` 置 `null`（避免触发 `TodayScheduleScreen.kt:1291` 的 `timeRangeInvalid`）；
   - **多周次展开**：当 `weeks` 去重排序后 `size > 1`（上限截断 20 周），利用 `semesterStartDate` 或 `currentWeek` + `date.dayOfWeek` 计算各周目标日期并展开为独立 `AiScheduleCandidate`（`detail` 附注 `第W周`）；若无法推算基准周则保留单条并在 `detail` 附注原周次；
   - 若最终有效条目数为 0，返回 `Result.failure`，由上层触发本地 `SmartScheduleParser` 兜底。

### A.5 `TodayScheduleScreen` 交互流程设计

1. **ViewModel 状态与操作（`TodayScheduleViewModel.kt`）**：
   ```kotlin
   data class AiScheduleCandidate(
       val id: String,
       val title: String,
       val type: String,
       val date: LocalDate,
       val startTime: String?,
       val endTime: String?,
       val isAllDay: Boolean,
       val location: String?,
       val teacher: String?,
       val detail: String?,
       val hasUncertainDate: Boolean = false,
       val weekLabel: String? = null
   )

   sealed interface AiParseUiState {
       data object Idle : AiParseUiState
       data object Loading : AiParseUiState
       data class Success(
           val candidates: List<AiScheduleCandidate>,
           val selectedIds: Set<String>
       ) : AiParseUiState
       data class Error(
           val message: String,
           val usedLocalFallback: Boolean
       ) : AiParseUiState
   }
   ```
   - 新增方法：`parseWithAi(...)`、`cancelAiParse()`、`toggleCandidateSelected(id)`、`toggleSelectAllCandidates()`、`saveSelectedAiCandidates()`、`consumeCandidateToDraft(id)`、`clearAiParseState()`。
2. **BottomSheet 状态流转（`AddScheduleEventBottomSheet`, L1340-1410）**：
   - **未启用/未配置 AI**：保持现有本地 `SmartScheduleParser` 实时识别卡片，输入框下放「开启 AI 可一次识别多条 · 去配置」按钮（保存 `addDraft` 后跳转 `Destination.AiSettings`）。
   - **已启用 AI**：输入框下方出现「✨ AI 识别」按钮（`smartInput.isNotBlank()` 可点）；首次点击弹出一次隐私告知弹窗，确认后记录 `ai_privacy_acknowledged = true` 并发起请求。
   - **Loading 态**：按钮切为「取消识别」+ 进度指示，不锁死下方手动表单，下滑关闭自动取消任务。
   - **Success 单条（`size == 1`）**：展示带「✨ AI 识别」徽标的建议卡，点击「一键填入」覆盖 `workingDraft`，用户可在下方表单继续微调后点「保存事项」。
   - **Success 多条（`size > 1`）**：在表单上方展开「AI 识别到 N 条日程」列表卡片：
     - 顶栏显示「已选 X / N」及「全选 / 取消全选」；
     - 每条包含 `Checkbox`（默认全选）、类型标签、标题、日期时间（不确定日期高亮提醒）、地点/教师/备注，以及「填入微调」按钮（写入下方表单单独修改）；
     - 底部主按钮「批量保存选中 (X) 条」→ 调用 `batchAddEvents`，成功后清空 `addDraft` 与 `aiParseState` 并关闭抽屉。
   - **Error / 仅 Wi-Fi 拦截态**：展示简短错误提示（含「重试」），并自动显示本地 `SmartScheduleParser` 的识别卡片兜底。
   - **`Candidate -> DraftState / ScheduleEvent` 映射与手动编辑保留**：
     - 点击「一键填入」或「填入微调」时，将候选条目映射到 `workingDraft`（保留用户原本未清空或仅替换当前字段，同时清空或保留 `smartInput` 供再次微调）；
     - 表单中 `type`（`DAILY`/`EXAM`/`MAKEUP`）、日期选择器、全天开关、`TimePicker`、`location`、`teacher`、`detail` 全部维持可手改；
     - 批量保存时通过 `TodayScheduleViewModel.batchAddEvents` 直接落库，不经过单一 `DraftState` 限制。
3. **新增 Compose 组件拆分（置于 `ui/today/` 或 `TodayScheduleScreen.kt` 内部）**：
   - `AiInputActionRow`：负责展示「✨ AI 识别 / 取消识别」按钮，以及未配置时的「去配置 AI」引导入口；
   - `AiPrivacyNoticeDialog`：首次使用时弹出一次性提示，说明发送内容范围与本地加密策略；
   - `AiBatchCandidatesSection`：多条结果卡片列表，含顶部「已选 X/N + 全选/取消全选」、每行复选框与「填入微调」、底部「批量保存选中 (X) 条」主按钮；
   - `AiParseFallbackBanner`：网络错误/超 Wi-Fi 限制/JSON 解析失败时的紧凑错误提示条（带「重试」按钮，并指引使用下方的本地解析建议卡）。

### A.6 隐私合规与测试设计

1. **隐私红线**：
   - 默认关闭；仅发送待识别文本、今天日期、学期周次基准与南邮作息表；
   - **绝不发送**：课表课程、成绩、学号、教务会话或本地已有日程；
   - API Key 仅通过 `SecureCrypto` 加密落盘，排除一切备份与日志。
2. **测试用例清单**：
   - `shared/src/commonTest/.../data/nlp/AiScheduleResponseParserTest.kt`（12+ 用例）：
     1. 多条混合类型 JSON 解析；
     2. 单对象 / 顶层数组 JSON 兼容；
     3. `<think>` + ```` ```json ```` 包裹清洗；
     4. 未知 `type` 回退 `DAILY`；
     5. `isAllDay = true` 强制清空时间；
     6. 非法时间置空、`endTime <= startTime` 自动修正；
     7. 非法日期回退 `today` 并置 `hasUncertainDate = true`；
     8. 空标题剔除与全空返回 Failure；
     9. 截断/非 JSON 文本返回 Failure；
     10. `weeks` 结合 `semesterStartDate` 展开多条；
     11. `weeks` 结合 `currentWeek` 展开多条；
     12. 超长 `weeks` 数组截断保护。
   - `shared/src/commonTest/.../data/api/ai/OpenAiUrlNormalizerTest.kt`（6+ 用例）：覆盖带 `/v1`、无 `/v1`、已带 `/chat/completions`、尾斜杠、局域网 `http://`、非法协议/空白拒绝。
   - 真实 API 验证：仅保留 `@Ignore` 的 `shared/src/jvmTest/.../OpenAiCompatibleClientManualTest.kt`（读取环境变量），绝不将真实 Key 或联网测试提交仓库。

---

## B. 教务系统（jwglxt）功能完备度审计与优化清单

### B.1 模块逐项审计 `[已核实]`

1. **登录与 WebVPN 双通道**（`JwglxtClient.kt:401-650`, `JwglxtSessionRepository.kt`, `WebVpnCredentialRepository.kt`, `WebVpnScreen.kt:251-650`, `ExamCenterViewModel.kt:1620-1665`）
   - 现状：支持直连 RSA 登录（12h 会话）、WebVPN WebView 自动登录（8h 有效会话）、`executeWithWebVpnFallback` 自动回退、加密记住密码与静默登录遮罩。
   - 缺口：
     - 4 个 Tab 的未登录引导卡片均缺少「WebVPN 登录」直达按钮；
     - `WebVpnScreen.kt` 脚本未顺带抓取当前学期课表；
     - 直连输入学号失败转 WebVPN 时未将该学号带入预填。

2. **考试 Tab**（`ExamCenterScreen.kt:445-700, 1650-1860`, `ExamCenterViewModel.kt:1095-1600`, `JwglxtClient.kt:1458-1513`, `ExamEnhancementSection.kt`）
   - 现状：支持个人考试 + 教务处公开表兜底、课表匹配、同场多考场合并、6h 节流更新、变更快照通知、下一场考试倒计时、`D-X` 徽标与去重导入。
   - 缺口：
     - `JwglxtClient.mapJsonObjectToExamItem` 与 `importExamEvents` 已将 `seat` / `examName` / `college` / `courseCode` 写入 `ScheduleEvent.detail`，并写入 `teacher`，但 **`ImportedExamCard`（`ExamCenterScreen.kt:1804-1858`）未渲染 `detail` 与 `teacher`**；
     - `TodayScheduleScreen.kt:319,387,403,416` 残留了无触发入口的 `showNjuptExamSyncSheet` 与 `onOpenNjuptSync = {}` 死代码。

3. **成绩 Tab**（`JwglxtClient.kt:710-865, 1320-1425`, `ExamCenterViewModel.kt:590-755`, `ExamCenterScreen.kt:701-840, 2050-2704`）
   - 现状：近 12 学期查询、4h 缓存、缺失学期 Banner、新出分提醒、加权 GPA 概览、6 档 GPA 分布条、课程性质筛选、挂科红标。
   - 缺口：
     - `fetchGradesForSemesters`（`JwglxtClient.kt:770-810`）**严格串行 12 次 POST 请求**，弱网耗时高；
     - **`GradeCourseRowCard`（`ExamCenterScreen.kt:2553-2671`）未展示已解析的 `scoreDetail`**（含考核方式、重修/补考性质、学分绩点）；
     - 缺失学期重试会触发整轮全量重拉；缺乏排除指定课程算模拟 GPA 的交互。

4. **课表 Tab**（`ExamCenterViewModel.kt:756-1090`, `JwglxtScheduleSection.kt`, `ExamCenterScreen.kt:841-990`）
   - 现状：近 8 学期 + 下学期切换、周视图网格 + 冲突分列 + 时间红线 + 下节课倒计时、详情 Sheet、一键增量导入本地课表。
   - 缺口：
     - 仅有 30m 内存缓存，冷启动必重拉；
     - `JwglxtScheduleSection.kt:105-115` 硬编码用 `SmartScheduleParser.SECTION_TIME_RANGES`（第 6 节 `14:00`），未对齐本地 `TimeSlot`（如 `njupt_01.js:10` 第 6 节 `13:45`）；
     - 导入弹窗 `ScheduleImportConfirmDialog` 只报总门数，未预览「新增 X / 更新 Y / 跳过 Z」及本地多出课程提示；
     - 下学期空课表未区分提示「可能尚未发布」。

5. **空教室 Tab**（`JwglxtClient.kt:940-1060`, `JwglxtClassroom.kt`, `JwglxtClassroomSection.kt`）
   - 现状：3 校区拉取、教学楼/类别/关键词/座位数/可借用/收藏过滤、收藏置顶、详情 Sheet、顶部「现在」状态卡。
   - 缺口：
     - **P0 时段错位 Bug `[已核实]`**：`JwglxtClassroomSection.kt:124-131` 的 `MAJOR_PERIOD_SLOTS` 写死 `5-6 节 · 13:30`、`9-10 节 · 18:30`，与南邮真实作息（**1-5 节上午，第 5 节 11:30-12:15；6-9 节下午；10-12 节晚上**）错位，导致下午/晚上当前大节及是否有课判定错误；
     - **核心缺口 `[待验证]`**：`fetchClassroomsLocked`（L994-996）传 `qssj=""`/`jssj=""`/`sjfw1=""`，仅拉静态场地库，需实测 `/cdjy/cdjy_cxKxcdlb.html` 按时段查空闲能力；
     - 校区与楼栋筛选未持久化。

### B.2 教务系统优先级优化清单

- **P0-1：修复空教室「现在」大节与南邮作息错位**（预计 **1.5h**）
  - 文件：`shared/.../ui/exam/JwglxtClassroomSection.kt:118-165`、`shared/src/commonTest/.../JwglxtClassroomTest.kt`
  - 现状问题 `[已核实]`：`MAJOR_PERIOD_SLOTS` 把第 3 大节写为 `5-6 节 · 13:30`、第 5 大节写为 `9-10 节 · 18:30`，而南邮真实作息为：
    - 上午 1-5 节：`1-2 节 (08:00-09:35)`、`3-4 节 (09:50-11:25)`、`第 5 节 (11:30-12:15)`
    - 下午 6-9 节：`6-7 节 (14:00-15:35 / 13:45-15:20)`、`8-9 节 (15:45-17:20)`
    - 晚上 10-12 节：`10-11 节 (18:30-20:05)`、`第 12 节 (20:10-20:55)`（或 10-12 连续大节 `18:30-20:55`）
  - 改动要点：在 `resolveClassroomNowStatus` 中优先读取用户当前本地课表 `TimeSlot` 计算当前大节（无本地配置时回退 `SmartScheduleParser.SECTION_TIME_RANGES`），消除下午/晚上「你正在上什么课」判定错位，同步修正 `JwglxtClassroomTest.kt` 的测试预期。
- **P0-2：补全已导入考试座位/备注与成绩考试性质展示**（预计 **1.0h**）
  - 文件：`shared/.../ui/exam/ExamCenterScreen.kt:1804-1858, 2553-2671`
  - 改动要点：`ImportedExamCard` 增加展示 `event.detail`（座位号/考试名）与 `event.teacher`；`GradeCourseRowCard` 副标题追加 `item.scoreDetail`（考核方式/重修/补考）。
- **P0-3：清理 `TodayScheduleScreen` 遗留考试同步空壳**（预计 **1.0h**）
  - 文件：`shared/.../ui/today/TodayScheduleScreen.kt:319,387,403,416,1840-2543`、`TodayScheduleViewModel.kt`
  - 改动要点：移除废弃 `showNjuptExamSyncSheet`、`onOpenNjuptSync = {}` 及不再触发的 `NjuptExamSyncBottomSheet` 路径，保留 `.ics` 导入。
- **P1-1：空教室按日期/节次筛选实时空闲（先抓包实测）**（预计 **4.0h**）
  - 文件：`JwglxtClient.kt:940-1060`、`JwglxtClassroom.kt`、`JwglxtClassroomSection.kt`
  - 实测前置步骤 `[待验证]`：在 `JwglxtWebVpnClientTest.kt`（或临时 `jvmTest`）使用真实校园网/WebVPN Cookie 对比 `/cdjy/cdjy_cxKxcdlb.html?doType=query&gnmkdm=N2155` 在不同参数组合下的返回条目数与字段变化：
    1. 对照组（现状）：`qssj=""`、`jssj=""`、`sjfw1=""`、`jyfs="1"`（仙林共 323 条）；
    2. 实验组 A：填入正方周次/星期/节次掩码或时间范围（`zcd` / `xqj` / `jcd` / `qssj` / `jssj`）；
    3. 实验组 B：切换 `jyfs`（`1` vs `0`）检查是否过滤出真正无课占用场地。
  - 改动要点：仅当实验组确认教务后端真实过滤空闲场地时，再在 `JwglxtClassroomQuery` 新增 `date`/`startSection`/`endSection` 与「现在空闲 / 自选时段」筛选芯片；若教务服务端不按节次过滤，则保持本地静态检索并优化楼栋与收藏体验。
- **P1-2：成绩 12 学期限流并发提速与缺失学期单独重拉**（预计 **2.0h**）
  - 文件：`JwglxtClient.kt:770-810`、`ExamCenterViewModel.kt:640-715`
  - 改动要点：
    - `fetchGradesForSemesters`（L770-810）当前逐个 `for ((xnm, xqm) in semesters)` 串行请求；改为使用 `Semaphore(3)` 并发 3 路拉取并用原索引排序合并，弱网下可将 12 次串行等待压缩至约 1/3；
    - 保持会话失效校验：一旦某路抛出 `WebVpnSessionExpiredException` 或登录态失效，取消同批其余请求并统一触发重登提示；
    - 点击缺失学期 Banner 时新增 `retryMissingGradeSemesters()`，仅重拉 `missingGradeSemesters` 列表并合并进现有 `grades` 与缓存，避免重刷已成功学期。
- **P1-3：教务课表持久化缓存与本地作息时间对齐**（预计 **3.0h**）
  - 文件：`DataStoreModule.kt`、`ExamCenterViewModel.kt:756-880`、`JwglxtScheduleSection.kt:105-115`
  - 改动要点：
    - 新增独立 `jwglxt_schedule.preferences_pb`（或在 `JwglxtGrade` 同级策略下按 `(xnm, xqm)` 缓存最近一次课表 JSON 与时间戳），同时在 `backup_rules.xml` / `data_extraction_rules.xml` 排除备份；
    - `JwglxtScheduleSection.kt` 的 `sectionTimeMinutes` 优先从 `TimeScheduleRepository.observeEffectiveTimeSlots(tableId, today)` 读取用户当前课表节次，无配置时回退 `SmartScheduleParser.SECTION_TIME_RANGES`。
- **P1-4：课表导入本地前精确差量预览与退课提醒**（预计 **2.0h**）
  - 文件：`JwglxtScheduleSection.kt:215-315, 680-720`、`ExamCenterScreen.kt:1180-1215`
  - 改动要点：
    - 点击「导入到本地课表」时，在弹窗展示前先在后台线程运行 `planJwglxtScheduleImport` 并比对「本地有而教务无」的课程集合；
    - `ScheduleImportConfirmDialog` 明确展示「新增 X 门、更新 Y 门、跳过 Z 门；本地另有 K 门课程未出现在教务课表中（可能为已退选或手动加课）」，不自动删除本地课程，避免误删用户手工加课。
- **P1-5：未登录引导增加 WebVPN 直达与顺带抓课表**（预计 **2.5h**）
  - 文件：`ExamCenterScreen.kt:2005`、`JwglxtScheduleSection.kt:475`、`JwglxtClassroomSection.kt:190`、`WebVpnScreen.kt:140-160`
  - 改动要点：4 个 Tab 引导卡加「WebVPN 登录」按钮；直连输入学号转 WebVPN 时内存预填；`WebVpnScreen` 同步脚本顺带抓当前学期课表。
- **P2-1：成绩模拟 GPA 计算器与成绩单摘要复制**（预计 **2.5h**）
  - 文件：`ExamCenterScreen.kt:2090-2200`
  - 改动要点：支持「仅看必修 / 临时排除某门课」重算模拟 GPA，支持一键复制文本汇总。
- **P2-2：空教室常用校区/楼栋记忆与下学期空态优化**（预计 **1.5h**）
  - 文件：`AppSettingsRepository.kt`、`ExamCenterViewModel.kt`、`JwglxtScheduleSection.kt`
  - 改动要点：记住上次选中的 `campusId` 与教学楼；下学期无排课时文案提示「下学期课表可能尚未发布」。

---

## C. 上游新提交评估（对比 fork 当前架构）

### C.1 Fork 与上游现状差异 `[已核实]`
- `njupt` fork 在 `v2.2.0`（`babfb6c`）之后未合入上游后续的 `AndroidAppSettingsModel` / `AndroidAppSettingsRepository` 拆分及 `ScheduleQueryRepository` 重构。
- Fork 当前：`AppSettingsModel`（`AppSettingsModel.kt:95-190`）存放通知与自动模式配置；`DndSchedulerWorker.kt` 与 `CourseNotificationWorker.kt` 依赖 `WidgetRepository.getWidgetCoursesByDateRange(...)`；`CourseAlarmReceiver.toggleMode` 直接调用 `nm.setInterruptionFilter` 与 `audioManager.ringerMode = ...`。

### C.2 逐提交适配评估与取舍

1. **`a4702c6`（重构跨平台课程提醒与调度逻辑）**
   - 上游改动 `[已核实]`：新增共享 `ScheduleQueryRepository`（241 行）、`ScheduleQueryModels.kt`、`CourseNotificationScheduler.kt`，解除通知对 `WidgetRepository` 的依赖。
   - 适配评估：强依赖尚未合入的 `AndroidAppSettingsRepository` 等平台设置拆分，直接合并会产生大面积 DI 与模型冲突（预计 8~12h），且核心收益在 Desktop 端通知统一。
   - **结论**：**暂不移植**，留待下次大版本向 `origin/dev` 同步时一并对齐。
2. **`d017332`（修复 Android 17 后台静音失效与 Android 15+ 重启自动勿扰）**
   - 上游改动 `[已核实]`：
     - `AutoModeControlService.kt`（108 行）：瞬时 `specialUse` 前台服务执行 `setRingerMode`，修复 Android 17 后台切静音失效；
     - `AutoModeController.kt`（574 行）：Android 15+ 使用显式 `AutomaticZenRule` 并清理旧隐式规则，修复重启后自动进入勿扰，提供互斥保护的 `enterMode`/`exitOnClassEnd`/`reconcileState`；
     - `DndScheduleCalculator` 纯函数；
     - `AndroidManifest.xml` 增加 `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE` 及时间/更新/精确闹钟权限广播监听。
   - **移植映射清单（预计 5.5h）**：
     - 迁入 `androidApp/.../service/AutoModeControlService.kt` 与 `AutoModeController.kt`；
     - 在 `AutoModeController` 中把 `AndroidAppSettingsRepository` 替换为 fork 现有的 `AppSettingsRepository`（fork 的 `AutoControlMode` 仅含 `DND`/`SILENT`，用 `settings.autoModeEnabled` 判断总开关）：
       ```kotlin
       // 桥接逻辑：若 !settings.autoModeEnabled 则调用 cleanupOnDisableLocked；
       // 否则传入 settings.autoControlMode (DND / SILENT) 与 shouldBeModeOn
       val settings = appSettingsRepository.getAppSettingsOnce()
       if (!settings.autoModeEnabled) {
           AutoModeController.cleanupOnDisable(applicationContext)
       } else {
           AutoModeController.reconcileState(applicationContext, settings.autoControlMode, shouldBeModeOn)
       }
       ```
     - 在 `DndSchedulerWorker.kt` 引入 `DndScheduleCalculator`，保留对现有 `WidgetRepository.getWidgetCoursesByDateRange` 的查课调用，把 `buildOffsetBlocks` 改为纯函数调用并在 `doWork()` 中执行 `reconcileState(...)`；
     - 在 `CourseAlarmReceiver.kt` 把 `toggleMode` 委托给 `AutoModeController.enterMode` / `exitOnClassEnd(..., preferForegroundService = true)`；
     - 在 `AndroidManifest.xml` 补齐 `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`<service>` 与 `BootReceiver` 的 `MY_PACKAGE_REPLACED` / `TIME_SET` / `TIMEZONE_CHANGED` / `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` 过滤，并同步 4 份 `strings.xml`。
3. **`c630985`（改进 CalDAV 日历同步与 ICS 重复事件支持）**
   - 上游改动 `[已核实]`：改动 `CalDavClient.kt`、`CalendarIcsWriter.kt` 等，升级 `xmlutil` 到 `1.0.2.1`。
   - **结论**：经全文检索当前 fork 未接入 CalDAV（`rg -n "caldav|CalDav"` 无匹配），收益为 0，**明确暂缓**。

---

## D. 分期路线、风险点与验收标准

### D.1 分批实施顺序与工时估算（每批可独立编译与验收）

1. **Phase 1：教务 P0 修复与敏感备份加固（预计 3.5h）**
   - 改动：`JwglxtClassroomSection.kt`、`JwglxtClassroomTest.kt`、`ExamCenterScreen.kt`、`TodayScheduleScreen.kt`、`TodayScheduleViewModel.kt`、`backup_rules.xml`、`data_extraction_rules.xml`。
   - 编译与单测：`.\gradlew.bat :shared:testJvmTest :androidApp:assembleDebug` 全部通过；
   - 功能验收：
     - 手测 14:00、18:30 等时段空教室「现在」大节与当前课程匹配正确；
     - 已导入考试卡片展示座位号/详情与教师；
     - 成绩列表卡片展示考核方式/重修标志；
     - `TodayScheduleScreen` 新建事项无多余空壳入口。
2. **Phase 2：AI 配置、加密存储、网络与解析单测（预计 7.5h）**
   - 新增：`AiConfig.kt`、`AiConfigRepository.kt`、`NetworkPolicyChecker.kt`（各平台 actual）、`OpenAiCompatibleClient.kt`、`AiSchedulePromptBuilder.kt`、`AiScheduleResponseParser.kt`、`AiSettingsScreen.kt`、`AiSettingsViewModel.kt` 及 18+ 单测；
   - 修改：`DataStoreModule.kt`、`Navigation.kt`、`App.kt`、`SettingsScreen.kt`；
   - 编译与单测：`.\gradlew.bat :shared:testJvmTest :androidApp:assembleDebug` 全部通过（含 Koin 编译期 DI 生成校验）；
   - 功能验收：
     - 断网下测试开关切换、Key 加密保存、留空保留原密钥、清除密钥均正常；
     - 使用 `@Ignore` 临时测试连真实 OpenAI 兼容服务验证「测试连接」与错误分级提示，确认 Logcat 无 Key 泄露。
3. **Phase 3：今日日程 AI 单条/批量识别与兜底闭环（预计 6.0h）**
   - 改动：`TodayScheduleViewModel.kt`、`TodayScheduleScreen.kt`；
   - 编译与单测：`.\gradlew.bat :shared:testJvmTest :androidApp:assembleDebug` 全部通过；
   - 功能验收（端到端 4 场景）：
     1. 一句话拆出多条日程 → 勾选批量保存成功，今日列表与桌面小组件同步刷新；
     2. 单条一键填入表单 → 手动微调时间/地点/教师后保存；
     3. 断网 / 仅 Wi-Fi 拦截 / 限流 / 错 Key → 提示原因并无缝回退本地 `SmartScheduleParser`；
     4. 默认未启用 AI 时零外部网络请求。
4. **Phase 4：选择性移植上游 `d017332` 自动模式修复（预计 5.5h）**
   - 新增：`AutoModeControlService.kt`、`AutoModeController.kt`；
   - 修改：`DndSchedulerWorker.kt`、`CourseAlarmReceiver.kt`、`SyncManager.kt`、`AndroidManifest.xml`、4 份 `strings.xml`；
   - 编译与真机验收：`.\gradlew.bat :androidApp:assembleDebug` 通过；Android 15+ 真机/模拟器重启不误进勿扰，静音/勿扰切换与 `reconcileState` 校准日志正常。
5. **Phase 5：教务 P1/P2 体验深化（预计 13.5h，按需拆分子批次）**
   - 前置门禁：先用 `jvmTest` 实测 `/cdjy/cdjy_cxKxcdlb.html` 时段空闲参数 `[待验证]`；
   - 交付顺序：空教室时段筛选（4.0h）→ 成绩 3 路并发与局部重试（2.0h）→ 课表持久化缓存与本地作息对齐（3.0h）→ 导入差量预览（2.0h）→ WebVPN 引导直达与顺带抓课表（2.5h）。

### D.2 关键技术风险与规避策略

- **Android 17 `FOREGROUND_SERVICE_SPECIAL_USE` 超时与审核 `[待验证]`**：`AutoModeControlService.onStartCommand` 必须无条件首行调用 `startTransientForeground()` 再由 `try/finally` 退出，并保留 `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` 声明。
- **OpenAI 兼容接口差异 `[待验证]`**：部分代理不支持 `response_format: json_object`（报 400）或输出 `<think>` 块。客户端自动降级无 `response_format` 重试 1 次，解析器强剥离并全失败回退本地正则。
- **Koin 编译期注解扫描 `[已核实]`**：本项目使用 `koin-compiler`（`@ComponentScan`、`@Single`、`@Named`、`@KoinViewModel`），新增 `@Named("AiConfig")` 等组件后必须执行全量 Gradle 构建校验生成的 DI 图。
- **KMP 跨平台边界 `[已核实]`**：仅 `NetworkPolicyChecker` 需 `expect/actual`；此外 `iosMain` 当前缺少 `SecureCrypto.ios.kt`，若后续构建 iOS 需先补 Keychain 实现。
- **空教室时段接口不确定性 `[待验证]`**：严禁未抓包实测先写假过滤 UI，Phase 5 第一步必须用 `jvmTest` 实测教务响应。

### D.3 涉及文件总览清单（Phase 1 - Phase 4 优先范围）

1. **新增文件（13 个）**：
   - `shared/src/commonMain/kotlin/.../data/model/AiConfig.kt`
   - `shared/src/commonMain/kotlin/.../data/repository/AiConfigRepository.kt`
   - `shared/src/commonMain/kotlin/.../data/api/ai/OpenAiCompatibleClient.kt`
   - `shared/src/commonMain/kotlin/.../data/nlp/AiSchedulePromptBuilder.kt`
   - `shared/src/commonMain/kotlin/.../data/nlp/AiScheduleResponseParser.kt`
   - `shared/src/commonMain/kotlin/.../tool/NetworkPolicyChecker.kt`（及 `androidMain`/`jvmMain`/`iosMain` 3 个 actual）
   - `shared/src/commonMain/kotlin/.../ui/settings/ai/AiSettingsScreen.kt` & `AiSettingsViewModel.kt`
   - `shared/src/commonTest/kotlin/.../data/nlp/AiScheduleResponseParserTest.kt` & `OpenAiUrlNormalizerTest.kt`
   - `androidApp/src/main/kotlin/.../service/AutoModeControlService.kt` & `AutoModeController.kt`（Phase 4）
2. **修改文件（16 个）**：
   - Phase 1：`JwglxtClassroomSection.kt`、`JwglxtClassroomTest.kt`、`ExamCenterScreen.kt`、`TodayScheduleScreen.kt`、`TodayScheduleViewModel.kt`、`backup_rules.xml`、`data_extraction_rules.xml`
   - Phase 2：`DataStoreModule.kt`、`Navigation.kt`、`App.kt`、`SettingsScreen.kt`
   - Phase 3：`TodayScheduleViewModel.kt`、`TodayScheduleScreen.kt`
   - Phase 4：`DndSchedulerWorker.kt`、`CourseAlarmReceiver.kt`、`SyncManager.kt`、`AndroidManifest.xml`、4 份 `strings.xml`

---

## E. 总结建议

首要推荐按 **Phase 1（3.5h）→ Phase 2（7.5h）→ Phase 3（6.0h）** 连续推进（共约 **17 小时**）：优先止血教务高感知问题，同时上线安全加密、支持多条批量识别且离线可兜底的 AI 日程能力；随后按需在 **Phase 4（5.5h）** 移植 `d017332` 消除 Android 15+/17 勿扰静音隐患，最后迭代 **Phase 5**。
