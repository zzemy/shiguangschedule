package top.zzemy.youke.ui.ai

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpace
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.sun.net.httpserver.HttpServer
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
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
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import top.zzemy.youke.data.api.ai.AiScheduleRecognizer
import top.zzemy.youke.data.api.ai.OpenAiCompatibleClient
import top.zzemy.youke.data.api.exam.JwglxtClient
import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.CourseTable
import top.zzemy.youke.data.db.main.CourseTableConfig
import top.zzemy.youke.data.db.main.CourseWeek
import top.zzemy.youke.data.db.main.MainAppDatabase
import top.zzemy.youke.data.db.main.createMainDatabase
import top.zzemy.youke.data.di.AppStorage
import top.zzemy.youke.data.model.schedule_style.ScheduleGridStyleProto
import top.zzemy.youke.data.nlp.AiScheduleApplier
import top.zzemy.youke.data.repository.AiConfigRepository
import top.zzemy.youke.data.repository.AppSettingsRepository
import top.zzemy.youke.data.repository.CourseTableRepository
import top.zzemy.youke.data.repository.JwglxtClassroomRepository
import top.zzemy.youke.data.repository.JwglxtSessionRepository
import top.zzemy.youke.data.repository.ScheduleEventRepository
import top.zzemy.youke.data.repository.TimeScheduleRepository
import top.zzemy.youke.tool.NetworkPolicyChecker
import top.zzemy.youke.tool.SecureCrypto
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AiAssistantViewModelTest {

    private class InMemoryPreferencesDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            state.updateAndGet { current -> transform(current) }
    }

    private class InMemoryStyleDataStore : DataStore<ScheduleGridStyleProto> {
        private val state = MutableStateFlow(ScheduleGridStyleProto())
        override val data: Flow<ScheduleGridStyleProto> = state
        override suspend fun updateData(transform: suspend (t: ScheduleGridStyleProto) -> ScheduleGridStyleProto): ScheduleGridStyleProto =
            state.updateAndGet { current -> transform(current) }
    }

    private data class TestHarness(
        val tempRoot: java.io.File,
        val db: MainAppDatabase,
        val httpClient: HttpClient,
        val server: HttpServer,
        val testScope: CoroutineScope,
        val appSettingsRepository: AppSettingsRepository,
        val courseTableRepository: CourseTableRepository,
        val scheduleEventRepository: ScheduleEventRepository,
        val aiConfigRepository: AiConfigRepository,
        val viewModel: AiAssistantViewModel
    ) {
        fun close() {
            AiAssistantViewModel.testScopeProvider = null
            testScope.cancel()
            db.close()
            httpClient.close()
            server.stop(0)
            stopKoin()
            tempRoot.deleteRecursively()
        }
    }

    private suspend fun createHarness(
        handler: (reqBody: String, callIndex: Int) -> Pair<Int, String>
    ): TestHarness {
        val tempDir = Files.createTempDirectory("youke-ai-vm-test")
        val tempRoot = tempDir.toFile()
        val storage = object : AppStorage {
            override val filesDir: Path = tempRoot.toOkioPath()
            override val cacheDir: Path = tempRoot.toOkioPath()
            override fun getDatabasePath(dbName: String): String =
                tempRoot.resolve(dbName).absolutePath
        }
        startKoin {
            modules(module { single<AppStorage> { storage } })
        }

        val callCounter = AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val reqBody = exchange.requestBody.use { it.readBytes().toString(Charsets.UTF_8) }
            val idx = callCounter.incrementAndGet()
            val (status, respJson) = handler(reqBody, idx)
            val bytes = respJson.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()

        val httpClient = HttpClient {
            expectSuccess = false
            install(HttpTimeout) {
                requestTimeoutMillis = 5_000
                connectTimeoutMillis = 5_000
                socketTimeoutMillis = 5_000
            }
        }
        val db = createMainDatabase(storage)
        val appDataStore = InMemoryPreferencesDataStore()
        val styleDataStore = InMemoryStyleDataStore()
        val aiDataStore = InMemoryPreferencesDataStore()
        val jwglxtDataStore = InMemoryPreferencesDataStore()
        val crypto = SecureCrypto()

        val appSettingsRepo = AppSettingsRepository(
            dataStore = appDataStore,
            styleDataStore = styleDataStore,
            courseTableDao = db.courseTableDao(),
            courseTableConfigDao = db.courseTableConfigDao(),
            filesDir = storage.filesDir,
            fileSystem = FileSystem.SYSTEM
        )
        val timeScheduleRepo = TimeScheduleRepository(
            database = db,
            timeTableDao = db.timeTableDao(),
            timeSlotDao = db.timeSlotDao(),
            courseTimeBindingDao = db.courseTimeBindingDao(),
            timeTableComboDao = db.timeTableComboDao()
        )
        val courseTableRepo = CourseTableRepository(
            database = db,
            courseTableDao = db.courseTableDao(),
            courseDao = db.courseDao(),
            courseWeekDao = db.courseWeekDao(),
            timeScheduleRepository = timeScheduleRepo,
            appSettingsRepository = appSettingsRepo
        )
        val scheduleEventRepo = ScheduleEventRepository(db.scheduleEventDao())
        val aiConfigRepo = AiConfigRepository(aiDataStore, crypto)
        val port = server.address.port
        aiConfigRepo.saveConfig(
            enabled = true,
            baseUrl = "http://127.0.0.1:$port",
            model = "test-model",
            newApiKey = "sk-test-key-1234",
            wifiOnly = false,
            timeoutSeconds = 10
        )

        db.courseTableDao().insert(CourseTable(id = "table-1", name = "测试主课表", createdAt = 1L))
        db.courseTableDao().insert(CourseTable(id = "table-2", name = "副课表", createdAt = 2L))
        db.courseTableConfigDao().insertOrUpdate(
            CourseTableConfig(
                courseTableId = "table-1",
                semesterStartDate = "2026-09-07",
                semesterTotalWeeks = 20
            )
        )
        val settings = appSettingsRepo.getAppSettingsOnce()
        appSettingsRepo.insertOrUpdateAppSettings(settings.copy(currentCourseTableId = "table-1"))

        val gfx = Course(
            id = "c-gfx",
            courseTableId = "table-1",
            name = "计算机图形学",
            teacher = "张老师",
            position = "教4-415",
            day = 4,
            startSection = 3,
            endSection = 4,
            isCustomTime = false,
            customStartTime = null,
            customEndTime = null,
            colorInt = 1
        )
        courseTableRepo.upsertCourse(gfx, listOf(16, 17))

        val openAiClient = OpenAiCompatibleClient(NetworkPolicyChecker(), httpClient)
        val recognizer = AiScheduleRecognizer(aiConfigRepo, openAiClient)
        val applier = AiScheduleApplier(appSettingsRepo, courseTableRepo, scheduleEventRepo)
        val jwglxtSessionRepo = JwglxtSessionRepository(jwglxtDataStore, crypto)
        val jwglxtClient = JwglxtClient(jwglxtSessionRepo, httpClient)
        val classroomRepo = JwglxtClassroomRepository(jwglxtClient, jwglxtSessionRepo)

        val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        AiAssistantViewModel.testScopeProvider = { testScope }
        val viewModel = AiAssistantViewModel(
            appSettingsRepository = appSettingsRepo,
            courseTableRepository = courseTableRepo,
            scheduleEventRepository = scheduleEventRepo,
            timeScheduleRepository = timeScheduleRepo,
            aiConfigRepository = aiConfigRepo,
            aiScheduleRecognizer = recognizer,
            aiScheduleApplier = applier,
            jwglxtClassroomRepository = classroomRepo
        )

        return TestHarness(
            tempRoot = tempRoot,
            db = db,
            httpClient = httpClient,
            server = server,
            testScope = testScope,
            appSettingsRepository = appSettingsRepo,
            courseTableRepository = courseTableRepo,
            scheduleEventRepository = scheduleEventRepo,
            aiConfigRepository = aiConfigRepo,
            viewModel = viewModel
        )
    }

    @Test
    fun cancelSendingAndClearConversation_resetsIsSendingPreventsDuplicateSendAndGhostMessages(): Unit =
        runBlocking {
            val requestCount = AtomicInteger(0)
            val harness = createHarness { _, _ ->
                requestCount.incrementAndGet()
                Thread.sleep(500)
                200 to """{"choices":[{"message":{"content":"{\"intent\":\"CHAT\",\"reply\":\"迟到的回复\",\"events\":[],\"courseChanges\":[]}"}}]}"""
            }
            try {
                val vm = harness.viewModel
                vm.sendMessage("第一条消息")
                waitUntil { vm.uiState.value.isSending }
                // 发送中再次发送应被拦截，不重复请求
                vm.sendMessage("重复消息")
                assertEquals(1, vm.uiState.value.messages.size)
                waitUntil { requestCount.get() == 1 }

                vm.cancelSending()
                assertFalse(vm.uiState.value.isSending)

                delay(650)
                assertEquals(1, requestCount.get())
                assertEquals(1, vm.uiState.value.messages.size)

                // 清空会话中取消也不产生幽灵消息
                vm.sendMessage("第二条消息")
                waitUntil { vm.uiState.value.isSending }
                vm.clearConversation()
                assertFalse(vm.uiState.value.isSending)
                assertTrue(vm.uiState.value.messages.isEmpty())

                delay(650)
                assertTrue(vm.uiState.value.messages.isEmpty())
                assertFalse(vm.uiState.value.isSending)
            } finally {
                harness.close()
            }
        }

    @Test
    fun errorMapping404_resetsIsSendingSetsConfigureActionAndSupportsRetry(): Unit = runBlocking {
        val mode = AtomicInteger(0)
        val harness = createHarness { _, _ ->
            if (mode.get() == 0) {
                404 to """{"error":{"message":"model not found"}}"""
            } else {
                200 to """{"choices":[{"message":{"content":"{\"intent\":\"CHAT\",\"reply\":\"重试成功\",\"events\":[],\"courseChanges\":[]}"}}]}"""
            }
        }
        try {
            val vm = harness.viewModel
            vm.sendMessage("下周以及近期有什么考试安排？")
            waitUntil { !vm.uiState.value.isSending && vm.uiState.value.messages.size == 2 }

            val errMsg = vm.uiState.value.messages.last()
            assertTrue(errMsg.isError)
            assertTrue(errMsg.showConfigureAiAction)
            assertTrue(errMsg.text.contains("模型名"))

            mode.set(1)
            vm.sendMessage("下周以及近期有什么考试安排？")
            waitUntil { !vm.uiState.value.isSending && vm.uiState.value.messages.size == 4 }
            val okMsg = vm.uiState.value.messages.last()
            assertFalse(okMsg.isError)
            assertEquals("重试成功", okMsg.text)
        } finally {
            harness.close()
        }
    }

    @Test
    fun applyMessageSelections_isIdempotentReportsPartialFailureAndRejectsStaleTablePreview(): Unit =
        runBlocking {
            val assistantPayload = """
                {
                  "intent": "SCHEDULE_OR_CHANGE",
                  "reply": "已识别到课程变更与日程。",
                  "events": [
                    {
                      "type": "DAILY",
                      "title": "交实验报告",
                      "date": "2026-12-26",
                      "isAllDay": false,
                      "startTime": "20:00",
                      "endTime": null
                    }
                  ],
                  "courseChanges": [
                    {
                      "action": "CANCEL",
                      "courseName": "计算机图形学",
                      "fromWeek": 16,
                      "fromDay": 4,
                      "fromStartSection": 3,
                      "fromEndSection": 4
                    },
                    {
                      "action": "CANCEL",
                      "courseName": "高等数学",
                      "fromWeek": 16,
                      "fromDay": 1,
                      "fromStartSection": 1,
                      "fromEndSection": 2
                    }
                  ]
                }
            """.trimIndent().replace("\"", "\\\"").replace("\n", " ")

            val harness = createHarness { _, _ ->
                200 to """{"choices":[{"message":{"content":"$assistantPayload"}}]}"""
            }
            try {
                val vm = harness.viewModel
                vm.sendMessage("帮我解析通知")
                waitUntil { !vm.uiState.value.isSending && vm.uiState.value.messages.size == 2 }

                val previewMsg = vm.uiState.value.messages.last()
                assertEquals(1, previewMsg.events.size)
                assertEquals(2, previewMsg.courseChanges.size)
                assertTrue(previewMsg.courseChanges[0].canApply)
                assertFalse(previewMsg.courseChanges[1].canApply)

                // 应用勾选（valid change + valid event）
                vm.applyMessageSelections(previewMsg.id)
                waitUntil {
                    val m = vm.uiState.value.messages.last()
                    !m.isApplying && m.appliedCount == 2
                }

                // 再次调用应幂等，不重复写入
                vm.applyMessageSelections(previewMsg.id)
                delay(100)
                assertEquals(2, vm.uiState.value.messages.last().appliedCount)
                val savedEvents = harness.scheduleEventRepository.getEventsForDateFlow("table-1", "2026-12-26").first()
                assertEquals(1, savedEvents.size)

                // 再生成一条预览，然后在应用前删除课程 + 切换课表 -> 应拒绝并提示预览已失效
                vm.sendMessage("再次解析一条日程")
                waitUntil { !vm.uiState.value.isSending && vm.uiState.value.messages.size == 4 }
                val secondPreview = vm.uiState.value.messages.last()

                val curSettings = harness.appSettingsRepository.getAppSettingsOnce()
                harness.appSettingsRepository.insertOrUpdateAppSettings(
                    curSettings.copy(currentCourseTableId = "table-2")
                )

                vm.applyMessageSelections(secondPreview.id)
                waitUntil {
                    val m = vm.uiState.value.messages.last()
                    !m.isApplying && m.applyStatusMessage != null
                }

                val rejectedMsg = vm.uiState.value.messages.last()
                assertTrue(rejectedMsg.isApplyError)
                assertTrue(rejectedMsg.isPreviewStale)
                assertTrue(rejectedMsg.applyStatusMessage!!.contains("预览已失效"))
                assertEquals(0, rejectedMsg.appliedCount)
                val table2Events = harness.scheduleEventRepository.getEventsForDateFlow("table-2", "2026-12-26").first()
                assertTrue(table2Events.isEmpty())

                // 预览失效后可触发重新识别
                vm.reRecognizeMessage(rejectedMsg.id)
                waitUntil { !vm.uiState.value.isSending && vm.uiState.value.messages.size == 6 }
                assertFalse(vm.uiState.value.messages.last().isError)
            } finally {
                harness.close()
            }
        }

    @Test
    fun classroomQueryUnauthenticated_showsLoginActionAndDoesNotBlockSubsequentChat(): Unit =
        runBlocking {
            val harness = createHarness { _, callIdx ->
                if (callIdx == 1) {
                    200 to """{"choices":[{"message":{"content":"{\"intent\":\"EMPTY_CLASSROOM\",\"reply\":\"正在为你查询空教室。\",\"emptyClassroomQuery\":{\"campus\":\"仙林\",\"startSection\":3,\"endSection\":4},\"events\":[],\"courseChanges\":[]}"}}]}"""
                } else {
                    200 to """{"choices":[{"message":{"content":"{\"intent\":\"CHAT\",\"reply\":\"普通对话正常响应\",\"events\":[],\"courseChanges\":[]}"}}]}"""
                }
            }
            try {
                val vm = harness.viewModel
                vm.sendMessage("明天 3-4 节仙林有空教室吗")
                waitUntil {
                    val msg = vm.uiState.value.messages.lastOrNull()
                    msg?.classroomQuery?.status is AssistantClassroomQueryStatus.Error
                }

                assertFalse(vm.uiState.value.isSending)
                val errStatus = vm.uiState.value.messages.last().classroomQuery!!.status as AssistantClassroomQueryStatus.Error
                assertTrue(errStatus.needsJwglxtLogin)
                assertNotNull(errStatus.message)

                // 空教室失败后不卡住聊天，后续问答正常
                vm.sendMessage("你好")
                waitUntil { !vm.uiState.value.isSending && vm.uiState.value.messages.size == 4 }
                assertEquals("普通对话正常响应", vm.uiState.value.messages.last().text)
            } finally {
                harness.close()
            }
        }

    @Test
    fun inputValidationAndImageRetry_truncatesLongTextAllowsImageOnlyAndRetriesWithOriginalImage(): Unit =
        runBlocking {
            val mode = AtomicInteger(0)
            val harness = createHarness { reqBody, _ ->
                if (mode.get() == 0) {
                    503 to """{"error":{"message":"service unavailable"}}"""
                } else {
                    assertTrue(reqBody.contains("data:image/jpeg;base64,"))
                    200 to """{"choices":[{"message":{"content":"{\"intent\":\"CHAT\",\"reply\":\"图片重试识别成功\",\"events\":[],\"courseChanges\":[]}"}}]}"""
                }
            }
            try {
                val vm = harness.viewModel

                // 1. 纯空白不可发送
                vm.onInputTextChanged("   \n\t  ")
                vm.sendMessage()
                assertTrue(vm.uiState.value.messages.isEmpty())
                assertFalse(vm.uiState.value.isSending)

                // 2. 超长文本截断并提示
                val huge = "a".repeat(AiAssistantViewModel.MAX_INPUT_CHARS + 250)
                vm.onInputTextChanged(huge)
                assertEquals(AiAssistantViewModel.MAX_INPUT_CHARS, vm.uiState.value.inputText.length)
                assertNotNull(vm.uiState.value.feedbackMessage)
                vm.consumeFeedbackMessage()

                // 3. 仅图片无文字可发送，发送后输入区清空且历史保留缩略图
                vm.onInputTextChanged("   ")
                val dummyBitmap = object : ImageBitmap {
                    override val width: Int = 4
                    override val height: Int = 4
                    override val config: ImageBitmapConfig = ImageBitmapConfig.Argb8888
                    override val colorSpace: ColorSpace = ColorSpaces.Srgb
                    override val hasAlpha: Boolean = false
                    override fun readPixels(
                        buffer: IntArray,
                        startX: Int,
                        startY: Int,
                        width: Int,
                        height: Int,
                        bufferOffset: Int,
                        stride: Int
                    ) = Unit
                    override fun prepareToDraw() = Unit
                }
                val dummyImage = AiPickedImage(dummyBitmap, "data:image/jpeg;base64,AAAA")
                vm.onImageSelected(dummyImage)
                vm.sendMessage()

                waitUntil { !vm.uiState.value.isSending && vm.uiState.value.messages.size == 2 }
                assertEquals("", vm.uiState.value.inputText)
                assertEquals(null, vm.uiState.value.pendingImage)
                val firstUserMsg = vm.uiState.value.messages[0]
                assertNotNull(firstUserMsg.imageBitmap)

                val errMsg = vm.uiState.value.messages[1]
                assertTrue(errMsg.isError)
                assertTrue(errMsg.showRetryAction)
                assertTrue(errMsg.showCheckNetworkAction)
                assertNotNull(errMsg.retryImage)

                // 4. 重试复用原图片成功
                mode.set(1)
                vm.retryMessage(errMsg.id)
                waitUntil { !vm.uiState.value.isSending && vm.uiState.value.messages.size == 4 }
                val retriedUserMsg = vm.uiState.value.messages[2]
                assertNotNull(retriedUserMsg.imageBitmap)
                val retriedReply = vm.uiState.value.messages[3]
                assertFalse(retriedReply.isError)
                assertEquals("图片重试识别成功", retriedReply.text)
            } finally {
                harness.close()
            }
        }

    @Test
    fun localFastPathAndMultiTurnHistory_answersLocallyEvenWhenApiDownAndFormatsHistoryAsJson(): Unit =
        runBlocking {
            val capturedBodies = mutableListOf<String>()
            val mode = AtomicInteger(0)
            val harness = createHarness { reqBody, _ ->
                capturedBodies.add(reqBody)
                if (mode.get() == 0) {
                    500 to """{"error":{"message":"upstream down"}}"""
                } else {
                    200 to """{"choices":[{"message":{"content":"{\"intent\":\"CHAT\",\"reply\":\"今天常规课表里没有 Python，晚上补课有 Python 实验课。\",\"events\":[],\"courseChanges\":[]}"}}]}"""
                }
            }
            try {
                val vm = harness.viewModel
                // 即使远端模型 500 不可用，今天课程/冲突查询仍走本地确定性回答（不发 HTTP）
                vm.sendMessage("今天有什么课？")
                waitUntil { !vm.uiState.value.isSending && vm.uiState.value.messages.size == 2 }
                val todayReply = vm.uiState.value.messages.last()
                assertFalse(todayReply.isError)
                assertEquals(0, capturedBodies.size)

                vm.sendMessage("今天有没有冲突？")
                waitUntil { !vm.uiState.value.isSending && vm.uiState.value.messages.size == 4 }
                val conflictReply = vm.uiState.value.messages.last()
                assertFalse(conflictReply.isError)
                assertTrue(conflictReply.text.contains("没有时间冲突"))
                assertEquals(0, capturedBodies.size)

                // 模拟一次失败的 AI 请求（不得混入后续对话历史）
                mode.set(0)
                vm.sendMessage("失败的问题")
                waitUntil { !vm.uiState.value.isSending && vm.uiState.value.messages.size == 6 }
                assertTrue(vm.uiState.value.messages.last().isError)

                // 后续发送非快路径追问，历史应只包含有效对话且 assistant 为规范 JSON 摘要，当前消息最后且完整
                mode.set(1)
                capturedBodies.clear()
                vm.sendMessage("常规课今天没有 py 吧")
                waitUntil { !vm.uiState.value.isSending && vm.uiState.value.messages.size == 8 }
                val followUpReply = vm.uiState.value.messages.last()
                assertFalse(followUpReply.isError)
                assertTrue(followUpReply.text.contains("没有 Python"))
                assertEquals(1, capturedBodies.size)
                val reqJson = capturedBodies.single()
                assertFalse(reqJson.contains("失败的问题"))
                assertTrue(reqJson.contains("\\\"intent\\\":\\\"CHAT\\\""))
                assertTrue(reqJson.endsWith("\"content\":\"常规课今天没有 py 吧\"}],\"response_format\":{\"type\":\"json_object\"},\"temperature\":0.2}"))

                // AI 未开启时，快路径仍遵守开启校验提示前往设置
                harness.aiConfigRepository.saveConfig(
                    enabled = false,
                    baseUrl = "https://api.deepseek.com",
                    model = "deepseek-chat",
                    newApiKey = null,
                    wifiOnly = false,
                    timeoutSeconds = 30
                )
                vm.sendMessage("今天有什么课？")
                waitUntil { !vm.uiState.value.isSending && vm.uiState.value.messages.size == 10 }
                val disabledMsg = vm.uiState.value.messages.last()
                assertTrue(disabledMsg.isError)
                assertTrue(disabledMsg.showConfigureAiAction)
            } finally {
                harness.close()
            }
        }

    private suspend fun waitUntil(condition: () -> Boolean) {
        repeat(200) {
            if (condition()) return
            delay(15)
        }
        error("Timed out waiting for condition")
    }
}
