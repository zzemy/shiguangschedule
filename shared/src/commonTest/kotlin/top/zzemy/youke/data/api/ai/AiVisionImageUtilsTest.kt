package top.zzemy.youke.data.api.ai

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AiVisionImageUtilsTest {

    @Test
    fun scalesOversizedImagesWhileKeepingAspectRatioAndSmallImagesUnchanged() {
        val small = AiVisionImageUtils.calculateScaledDimensions(1080, 1600)
        assertEquals(AiVisionImageUtils.ImageDimensions(1080, 1600), small)

        val landscape = AiVisionImageUtils.calculateScaledDimensions(3200, 1600)
        assertEquals(AiVisionImageUtils.ImageDimensions(1600, 800), landscape)

        val portrait = AiVisionImageUtils.calculateScaledDimensions(1200, 2400)
        assertEquals(AiVisionImageUtils.ImageDimensions(800, 1600), portrait)

        assertEquals(1, AiVisionImageUtils.calculateInSampleSize(1200, 1600))
        assertEquals(2, AiVisionImageUtils.calculateInSampleSize(3200, 2400))
        assertEquals(4, AiVisionImageUtils.calculateInSampleSize(6400, 4800))
    }

    @Test
    fun encodesJpegBytesToDataUrlAndBuildsOpenAiVisionPayload() {
        val dataUrl = AiVisionImageUtils.encodeJpegBytesToDataUrl(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()))
        assertTrue(dataUrl.startsWith("data:image/jpeg;base64,"))

        val imageOnlyMessage = AiVisionImageUtils.buildVisionUserMessage(
            text = "   ",
            imageDataUrls = listOf(dataUrl)
        )
        assertTrue(imageOnlyMessage.text!!.isNotBlank())
        assertEquals(listOf(dataUrl), imageOnlyMessage.imageUrls)

        val request = OpenAiCompatibleClient.buildRequestJson(
            model = "gpt-4o-mini",
            messages = listOf(imageOnlyMessage),
            includeJsonMode = true,
            maxTokens = null,
            temperature = 0.2
        )
        val contentArray = request["messages"]!!.jsonArray[0].jsonObject["content"]!!.jsonArray
        assertEquals(2, contentArray.size)
        assertEquals("text", contentArray[0].jsonObject["type"]?.jsonPrimitive?.content)
        assertEquals("image_url", contentArray[1].jsonObject["type"]?.jsonPrimitive?.content)
        assertEquals(
            dataUrl,
            contentArray[1].jsonObject["image_url"]?.jsonObject?.get("url")?.jsonPrimitive?.content
        )
    }
}
