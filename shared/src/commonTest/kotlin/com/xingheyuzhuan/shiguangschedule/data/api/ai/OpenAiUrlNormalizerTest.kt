package com.xingheyuzhuan.shiguangschedule.data.api.ai

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpenAiUrlNormalizerTest {

    @Test
    fun normalizesStandardV1AndTrailingSlashes() {
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            normalizeChatCompletionsUrl("https://api.openai.com/v1").getOrThrow()
        )
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            normalizeChatCompletionsUrl("  https://api.openai.com/v1///  ").getOrThrow()
        )
        assertEquals(
            "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions",
            normalizeChatCompletionsUrl("https://dashscope.aliyuncs.com/compatible-mode/v1/").getOrThrow()
        )
    }

    @Test
    fun appendsV1ChatCompletionsWhenMissing() {
        assertEquals(
            "https://api.deepseek.com/v1/chat/completions",
            normalizeChatCompletionsUrl("https://api.deepseek.com").getOrThrow()
        )
        assertEquals(
            "http://192.168.1.20:11434/v1/chat/completions",
            normalizeChatCompletionsUrl("http://192.168.1.20:11434/").getOrThrow()
        )
    }

    @Test
    fun doesNotDuplicateFullChatCompletionsEndpoint() {
        assertEquals(
            "https://proxy.example.com/v1/chat/completions",
            normalizeChatCompletionsUrl("https://proxy.example.com/v1/chat/completions").getOrThrow()
        )
        assertEquals(
            "https://proxy.example.com/custom/chat/completions",
            normalizeChatCompletionsUrl("https://proxy.example.com/custom/chat/completions/").getOrThrow()
        )
    }

    @Test
    fun rejectsInvalidUrls() {
        assertTrue(normalizeChatCompletionsUrl("").isFailure)
        assertTrue(normalizeChatCompletionsUrl("   ").isFailure)
        assertTrue(normalizeChatCompletionsUrl("api.openai.com/v1").isFailure)
        assertTrue(normalizeChatCompletionsUrl("ftp://api.openai.com/v1").isFailure)
        assertTrue(normalizeChatCompletionsUrl("https://").isFailure)
        assertTrue(normalizeChatCompletionsUrl("https://api.openai.com/v1\n/extra").isFailure)
    }

    @Test
    fun buildsTextAndMultimodalMessagesCorrectly() {
        val textRequest = OpenAiCompatibleClient.buildRequestJson(
            model = "gpt-4o-mini",
            messages = listOf(
                AiChatMessage.system("sys"),
                AiChatMessage.user("hello")
            ),
            includeJsonMode = true,
            maxTokens = 128,
            temperature = 0.2
        )
        assertEquals("json_object", textRequest["response_format"]?.jsonObject?.get("type")?.jsonPrimitive?.content)
        val firstContent = textRequest["messages"]!!.jsonArray[1].jsonObject["content"]!!
        assertFalse(firstContent is JsonArray)
        assertEquals("hello", firstContent.jsonPrimitive.content)

        val visionRequest = OpenAiCompatibleClient.buildRequestJson(
            model = "gpt-4o",
            messages = listOf(
                AiChatMessage.user(
                    text = "识别课表截图",
                    imageUrls = listOf("data:image/png;base64,AAAA")
                )
            ),
            includeJsonMode = false,
            maxTokens = null,
            temperature = null
        )
        assertFalse(visionRequest.containsKey("response_format"))
        val contentArray = visionRequest["messages"]!!.jsonArray[0].jsonObject["content"]!!.jsonArray
        assertEquals(2, contentArray.size)
        assertEquals("text", contentArray[0].jsonObject["type"]?.jsonPrimitive?.content)
        assertEquals("image_url", contentArray[1].jsonObject["type"]?.jsonPrimitive?.content)
        assertEquals(
            "data:image/png;base64,AAAA",
            contentArray[1].jsonObject["image_url"]?.jsonObject?.get("url")?.jsonPrimitive?.content
        )
    }

    @Test
    fun extractsStringAndArrayContentAndRedactsSecrets() {
        val strResp = """{"choices":[{"message":{"content":"{\"events\":[]}"}}]}"""
        assertEquals("""{"events":[]}""", OpenAiCompatibleClient.extractChatCompletionContent(strResp))

        val arrResp = """
            {
              "choices": [
                {
                  "message": {
                    "content": [
                      {"type": "text", "text": "hello "},
                      {"type": "text", "text": "world"}
                    ]
                  }
                }
              ]
            }
        """.trimIndent()
        assertEquals("hello world", OpenAiCompatibleClient.extractChatCompletionContent(arrResp))

        assertFailsWith<AiClientException.ResponseFormatError> {
            OpenAiCompatibleClient.extractChatCompletionContent("""{"choices":[{"message":{"content":""}}]}""")
        }

        val redacted = OpenAiCompatibleClient.sanitizeSecrets(
            message = "Unauthorized with Bearer sk-secret1234567890 and custom-secret-key",
            apiKey = "custom-secret-key"
        )
        assertFalse(redacted.contains("sk-secret1234567890"))
        assertFalse(redacted.contains("custom-secret-key"))
    }
}
