package top.zzemy.youke.data.api.ai

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.sun.net.httpserver.HttpServer
import top.zzemy.youke.data.db.main.ScheduleEvent
import top.zzemy.youke.data.model.AiConfig
import top.zzemy.youke.data.nlp.AiAssistantIntent
import top.zzemy.youke.data.repository.AiConfigRepository
import top.zzemy.youke.tool.NetworkPolicyChecker
import top.zzemy.youke.tool.SecureCrypto
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AiScheduleRecognizerTest {

    private class FakePreferencesDataStore : DataStore<Preferences> {
        override val data: Flow<Preferences> = flowOf(emptyPreferences())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            emptyPreferences()
    }

    @Test
    fun chatWithAssistant_handlesPlainTextRetriesMalformedJsonPropagatesAuthErrorAndInjectsTodayEvents(): Unit =
        runBlocking {
            val mode = AtomicInteger(0)
            val requestCount = AtomicInteger(0)
            val capturedBodies = mutableListOf<String>()

            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.createContext("/") { exchange ->
                val reqBody = exchange.requestBody.use { it.readBytes().toString(Charsets.UTF_8) }
                capturedBodies.add(reqBody)
                val callNum = requestCount.incrementAndGet()

                when (mode.get()) {
                    0 -> {
                        // 纯文本回复（无 JSON），不应报错
                        val body = """{"choices":[{"message":{"content":"下周以及近期暂无已导入的考试安排。"}}]}"""
                            .toByteArray(Charsets.UTF_8)
                        exchange.responseHeaders.add("Content-Type", "application/json")
                        exchange.sendResponseHeaders(200, body.size.toLong())
                        exchange.responseBody.use { it.write(body) }
                    }
                    1 -> {
                        // 第 1 次返回残缺 JSON，第 2 次重试后返回合法 JSON
                        val content = if (callNum == 1) {
                            "{broken json"
                        } else {
                            """{\"intent\":\"CHAT\",\"reply\":\"今天共有 1 节补课：[补课] Python 实验课。\",\"events\":[],\"courseChanges\":[]}"""
                        }
                        val body = """{"choices":[{"message":{"content":"$content"}}]}"""
                            .toByteArray(Charsets.UTF_8)
                        exchange.responseHeaders.add("Content-Type", "application/json")
                        exchange.sendResponseHeaders(200, body.size.toLong())
                        exchange.responseBody.use { it.write(body) }
                    }
                    else -> {
                        // 鉴权错误不得被当成纯文本吞掉
                        val body = """{"error":{"message":"invalid api key"}}""".toByteArray(Charsets.UTF_8)
                        exchange.responseHeaders.add("Content-Type", "application/json")
                        exchange.sendResponseHeaders(401, body.size.toLong())
                        exchange.responseBody.use { it.write(body) }
                    }
                }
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

            try {
                val port = server.address.port
                val config = AiConfig(
                    enabled = true,
                    baseUrl = "http://127.0.0.1:$port",
                    model = "test-model",
                    apiKey = "test-key",
                    wifiOnly = false,
                    timeoutSeconds = 10
                )
                val recognizer = AiScheduleRecognizer(
                    aiConfigRepository = AiConfigRepository(FakePreferencesDataStore(), SecureCrypto()),
                    openAiCompatibleClient = OpenAiCompatibleClient(
                        networkPolicyChecker = NetworkPolicyChecker(),
                        httpClient = httpClient
                    )
                )
                val makeup = ScheduleEvent(
                    id = "m-1",
                    courseTableId = "t-1",
                    title = "Python 实验课",
                    type = "MAKEUP",
                    date = "2026-12-24",
                    startTime = "18:30",
                    endTime = "20:05",
                    location = "计算机学科楼108"
                )

                // 0: 纯文本回答 + todayEvents 注入校验
                mode.set(0)
                requestCount.set(0)
                capturedBodies.clear()
                val plainResult = recognizer.chatWithAssistantWithConfig(
                    config = config,
                    userMessage = "下周以及近期有什么考试安排？",
                    today = LocalDate(2026, 12, 24),
                    currentWeek = 17,
                    todayEvents = listOf(makeup)
                )
                assertEquals(1, requestCount.get())
                assertEquals(AiAssistantIntent.CHAT, plainResult.intent)
                assertEquals("下周以及近期暂无已导入的考试安排。", plainResult.reply)
                assertTrue(plainResult.isPlainTextFallback)
                assertTrue(capturedBodies.single().contains("Python 实验课"))
                assertTrue(capturedBodies.single().contains("计算机学科楼108"))

                // 1: 损坏 JSON 时自动带严格 JSON 提醒重试一次
                mode.set(1)
                requestCount.set(0)
                val retryResult = recognizer.chatWithAssistantWithConfig(
                    config = config,
                    userMessage = "今天有什么课？",
                    today = LocalDate(2026, 12, 24),
                    currentWeek = 17,
                    todayEvents = listOf(makeup)
                )
                assertEquals(2, requestCount.get())
                assertEquals(AiAssistantIntent.CHAT, retryResult.intent)
                assertTrue(retryResult.reply.contains("Python 实验课"))

                // 2: 401 AuthError 正常抛出而不降级为纯文本
                mode.set(2)
                requestCount.set(0)
                assertFailsWith<AiClientException.AuthError> {
                    recognizer.chatWithAssistantWithConfig(
                        config = config,
                        userMessage = "你好",
                        today = LocalDate(2026, 12, 24)
                    )
                }
            } finally {
                httpClient.close()
                server.stop(0)
            }
        }

    @Test
    fun trimConversationHistory_capsCountAndCharsPreservesOrderAndDropsOldImages() {
        val longHistory = (1..12).map { idx ->
            val prefix = "消息$idx:"
            val content = prefix + "测".repeat(900)
            if (idx % 2 == 1) {
                AiChatMessage.user(content, imageUrls = listOf("data:image/jpeg;base64,AAAA"))
            } else {
                AiChatMessage.assistant(content)
            }
        }

        val trimmed = AiScheduleRecognizer.trimConversationHistory(
            history = listOf(AiChatMessage.system("should-strip")) + longHistory,
            maxMessages = 8,
            maxTotalChars = 2_000,
            maxItemChars = 500
        )

        assertTrue(trimmed.size <= 8)
        assertTrue(trimmed.sumOf { it.text.orEmpty().length } <= 2_050)
        assertTrue(trimmed.none { it.role == AiChatMessage.ROLE_SYSTEM })
        assertTrue(trimmed.all { it.imageUrls.isEmpty() })
        assertEquals(AiChatMessage.ROLE_USER, trimmed.first().role)
        assertTrue(trimmed.last().text!!.startsWith("消息12:"))
        assertTrue(trimmed.last().text!!.endsWith("…"))

        // JSON 摘要形式的历史 assistant 消息截断后仍应保持合法 JSON
        val longAssistantJson = AiScheduleRecognizer.formatAssistantHistoryJson(
            reply = "课程安排：" + "高数".repeat(400),
            intent = "CHAT",
            maxTotalChars = 1_200
        )
        val trimmedJsonHistory = AiScheduleRecognizer.trimConversationHistory(
            history = listOf(
                AiChatMessage.user("今天有什么课"),
                AiChatMessage.assistant(longAssistantJson)
            ),
            maxItemChars = 200
        )
        assertEquals(2, trimmedJsonHistory.size)
        val assistantMsgText = trimmedJsonHistory[1].text!!
        assertTrue(assistantMsgText.length <= 200)
        assertTrue(assistantMsgText.startsWith("{") && assistantMsgText.endsWith("}"))
        assertTrue(AiScheduleRecognizer.extractAssistantReplyFromHistory(assistantMsgText).endsWith("…"))
    }

    @Test
    fun isRepeatedReply_detectsRepeatsWithoutFalsePositivesOnGreetingsOrFollowUps() {
        val prev = "[补课] Python 实验课 18:30-20:10（第10-11节）@计算机学科楼108；今天日程：12:30 年级大会。"
        assertTrue(AiScheduleRecognizer.isRepeatedReply(prev, prev))
        assertTrue(
            AiScheduleRecognizer.isRepeatedReply(
                prev,
                "好的，[补课] Python 实验课 18:30-20:10（第10-11节）@计算机学科楼108，今天日程 12:30 年级大会"
            )
        )
        assertFalse(AiScheduleRecognizer.isRepeatedReply(prev, "你好！请问有什么可以帮您？"))
        assertFalse(
            AiScheduleRecognizer.isRepeatedReply(
                "今天（12月24日）共3节课：线性代数（1-2节）、计算机图形学（3-4节）、C语言（8-9节）。",
                "明天（12月25日）共2节课：操作系统（3-4节）、大学物理（6-7节）。"
            )
        )
        assertFalse(
            AiScheduleRecognizer.isRepeatedReply(
                "今天第16周没有Python课。",
                "明天第16周没有Python课。"
            )
        )
        assertFalse(
            AiScheduleRecognizer.isRepeatedReply(
                prev,
                "今天常规课表里没有 Python 课程，晚上 10-11 节是补课的 Python 实验课。"
            )
        )
    }

    @Test
    fun chatWithAssistant_retriesOnceOnRepeatAndFallsBackLocallyIfStillRepeating(): Unit =
        runBlocking {
            val mode = AtomicInteger(0)
            val requestCount = AtomicInteger(0)
            val capturedBodies = mutableListOf<String>()

            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.createContext("/") { exchange ->
                val reqBody = exchange.requestBody.use { it.readBytes().toString(Charsets.UTF_8) }
                capturedBodies.add(reqBody)
                val callNum = requestCount.incrementAndGet()

                val replyText = when (mode.get()) {
                    // 0: 第一次复读，第二次恢复正常回答
                    0 -> if (callNum == 1) {
                        "[补课] Python 实验课 18:30-20:10（第10-11节）@计算机学科楼108；今天日程：12:30 年级大会。"
                    } else {
                        "今天常规课表里没有 Python 课程，晚上 10-11 节是补课的 Python 实验课。"
                    }
                    // 1: 两次都复读 -> 不得无限重试，切换为本地确定性澄清
                    1 -> "[补课] Python 实验课 18:30-20:10（第10-11节）@计算机学科楼108；今天日程：12:30 年级大会。"
                    // 2: 正常追问“那明天呢” -> 不误判重复，仅请求 1 次
                    else -> "明天（12月25日）第3-4节有操作系统。"
                }
                val escaped = replyText.replace("\"", "\\\"")
                val body = """{"choices":[{"message":{"content":"{\"intent\":\"CHAT\",\"reply\":\"$escaped\",\"events\":[],\"courseChanges\":[]}"}}]}"""
                    .toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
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
            try {
                val port = server.address.port
                val config = AiConfig(
                    enabled = true,
                    baseUrl = "http://127.0.0.1:$port",
                    model = "test-model",
                    apiKey = "test-key",
                    wifiOnly = false,
                    timeoutSeconds = 10
                )
                val recognizer = AiScheduleRecognizer(
                    aiConfigRepository = AiConfigRepository(FakePreferencesDataStore(), SecureCrypto()),
                    openAiCompatibleClient = OpenAiCompatibleClient(
                        networkPolicyChecker = NetworkPolicyChecker(),
                        httpClient = httpClient
                    )
                )
                val prevReply = "[补课] Python 实验课 18:30-20:10（第10-11节）@计算机学科楼108；今天日程：12:30 年级大会。"
                val history = listOf(
                    AiChatMessage.user("今天有什么课？"),
                    AiChatMessage.assistant(AiScheduleRecognizer.formatAssistantHistoryJson(prevReply))
                )
                val regularCourse = top.zzemy.youke.data.db.main.CourseWithWeeks(
                    course = top.zzemy.youke.data.db.main.Course(
                        id = "c-1",
                        courseTableId = "t-1",
                        name = "线性代数",
                        teacher = "李老师",
                        position = "教2-101",
                        day = 4,
                        startSection = 1,
                        endSection = 2,
                        isCustomTime = false,
                        customStartTime = null,
                        customEndTime = null,
                        colorInt = 1
                    ),
                    weeks = listOf(top.zzemy.youke.data.db.main.CourseWeek("c-1", 17))
                )
                val makeup = ScheduleEvent(
                    id = "m-1",
                    courseTableId = "t-1",
                    title = "Python 实验课",
                    type = "MAKEUP",
                    date = "2026-12-24",
                    startTime = "18:30",
                    endTime = "20:10",
                    location = "计算机学科楼108"
                )

                // 0: 复读自动重试一次成功
                mode.set(0)
                requestCount.set(0)
                capturedBodies.clear()
                val recovered = recognizer.chatWithAssistantWithConfig(
                    config = config,
                    userMessage = "常规课今天没有 py 吧",
                    conversationHistory = history,
                    today = LocalDate(2026, 12, 24),
                    currentWeek = 17,
                    todayCourses = listOf(regularCourse),
                    todayEvents = listOf(makeup)
                )
                assertEquals(2, requestCount.get())
                assertTrue(capturedBodies[1].contains("不要重复上一条回答"))
                assertTrue(recovered.reply.contains("没有 Python 课程"))

                // 1: 连续两次复读 -> 最多重试 1 次（总计 2 次请求），并用本地数据替代复读文本
                mode.set(1)
                requestCount.set(0)
                val fallback = recognizer.chatWithAssistantWithConfig(
                    config = config,
                    userMessage = "我是说今天没有常规课的 Python 课吧",
                    conversationHistory = history,
                    today = LocalDate(2026, 12, 24),
                    currentWeek = 17,
                    todayCourses = listOf(regularCourse),
                    todayEvents = listOf(makeup)
                )
                assertEquals(2, requestCount.get())
                assertFalse(AiScheduleRecognizer.isRepeatedReply(prevReply, fallback.reply))
                assertTrue(fallback.reply.contains("今天常规课表里没有 Python 相关课程"))
                assertTrue(fallback.reply.contains("[补课] Python 实验课"))

                // 2: 正常追问不误判，仅请求 1 次
                mode.set(2)
                requestCount.set(0)
                val followUp = recognizer.chatWithAssistantWithConfig(
                    config = config,
                    userMessage = "那明天呢",
                    conversationHistory = history,
                    today = LocalDate(2026, 12, 24),
                    currentWeek = 17,
                    todayCourses = listOf(regularCourse),
                    todayEvents = listOf(makeup)
                )
                assertEquals(1, requestCount.get())
                assertEquals("明天（12月25日）第3-4节有操作系统。", followUp.reply)
            } finally {
                httpClient.close()
                server.stop(0)
            }
        }

    @Test
    fun openAiClient_handlesErrorMappingsFallbackOversizedAndRedactsSecrets(): Unit = runBlocking {
        val mode = AtomicInteger(0)
        val requestBodies = mutableListOf<String>()

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val reqBody = exchange.requestBody.use { it.readBytes().toString(Charsets.UTF_8) }
            requestBodies.add(reqBody)

            when (mode.get()) {
                // 0: 服务端不支持 response_format -> 自动去掉重试成功
                0 -> {
                    if (reqBody.contains("response_format")) {
                        val err = """{"error":{"message":"response_format json_object is not supported"}}""".toByteArray()
                        exchange.sendResponseHeaders(400, err.size.toLong())
                        exchange.responseBody.use { it.write(err) }
                    } else {
                        val ok = """{"choices":[{"message":{"content":"{\"intent\":\"CHAT\",\"reply\":\"回退成功\",\"events\":[],\"courseChanges\":[]}"}}]}""".toByteArray()
                        exchange.sendResponseHeaders(200, ok.size.toLong())
                        exchange.responseBody.use { it.write(ok) }
                    }
                }
                // 1: 404 模型名错
                1 -> {
                    val err = """{"error":{"message":"model not found"}}""".toByteArray()
                    exchange.sendResponseHeaders(404, err.size.toLong())
                    exchange.responseBody.use { it.write(err) }
                }
                // 2: 429 限流
                2 -> {
                    val err = """{"error":{"message":"rate limit exceeded"}}""".toByteArray()
                    exchange.sendResponseHeaders(429, err.size.toLong())
                    exchange.responseBody.use { it.write(err) }
                }
                // 3: 500 服务端错误
                3 -> {
                    val err = """{"error":{"message":"upstream internal error"}}""".toByteArray()
                    exchange.sendResponseHeaders(500, err.size.toLong())
                    exchange.responseBody.use { it.write(err) }
                }
                // 4: HTTP 200 返回非 OpenAI 结构
                4 -> {
                    val bad = """{"ok":true,"data":"not openai choices"}""".toByteArray()
                    exchange.sendResponseHeaders(200, bad.size.toLong())
                    exchange.responseBody.use { it.write(bad) }
                }
                // 5: HTTP 200 内嵌 error 字段
                else -> {
                    val err200 = """{"error":{"message":"insufficient quota for sk-secret123456"}}""".toByteArray()
                    exchange.sendResponseHeaders(200, err200.size.toLong())
                    exchange.responseBody.use { it.write(err200) }
                }
            }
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

        try {
            val port = server.address.port
            val secretKey = "sk-my-very-secret-key-9876"
            val config = AiConfig(
                enabled = true,
                baseUrl = "http://127.0.0.1:$port",
                model = "bad-model",
                apiKey = secretKey,
                wifiOnly = false,
                timeoutSeconds = 12
            )
            val client = OpenAiCompatibleClient(
                networkPolicyChecker = NetworkPolicyChecker(),
                httpClient = httpClient
            )

            mode.set(0)
            requestBodies.clear()
            val fallbackReply = client.complete(
                config = config,
                messages = listOf(AiChatMessage.user("hi")),
                jsonMode = true
            )
            assertTrue(fallbackReply.contains("回退成功"))
            assertEquals(2, requestBodies.size)
            assertTrue(requestBodies[0].contains("response_format"))
            assertFalse(requestBodies[1].contains("response_format"))

            mode.set(1)
            val err404 = assertFailsWith<AiClientException.ModelOrEndpointError> {
                client.complete(config, listOf(AiChatMessage.user("hi")))
            }
            assertTrue(err404.message!!.contains("模型名"))

            mode.set(2)
            assertFailsWith<AiClientException.RateLimitError> {
                client.complete(config, listOf(AiChatMessage.user("hi")))
            }

            mode.set(3)
            assertFailsWith<AiClientException.NetworkError> {
                client.complete(config, listOf(AiChatMessage.user("hi")))
            }

            mode.set(4)
            assertFailsWith<AiClientException.ResponseFormatError> {
                client.complete(config, listOf(AiChatMessage.user("hi")))
            }

            mode.set(5)
            val err200 = assertFailsWith<AiClientException.RateLimitError> {
                client.complete(config, listOf(AiChatMessage.user("hi")))
            }
            assertFalse(err200.message!!.contains("sk-secret123456"))

            // 脱敏：API Key、Cookie、base64 图片绝不泄漏
            val redacted = OpenAiCompatibleClient.sanitizeSecrets(
                "Authorization: Bearer $secretKey; JSESSIONID=ABC12345; data:image/jpeg;base64,ABCDEF==",
                apiKey = secretKey
            )
            assertFalse(redacted.contains(secretKey))
            assertFalse(redacted.contains("ABC12345"))
            assertFalse(redacted.contains("ABCDEF=="))

            val imgMsg = AiChatMessage.user("看图", listOf("data:image/jpeg;base64,XYZ123"))
            assertFalse(imgMsg.toString().contains("XYZ123"))
        } finally {
            httpClient.close()
            server.stop(0)
        }
    }
}
