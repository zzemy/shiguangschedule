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
}
