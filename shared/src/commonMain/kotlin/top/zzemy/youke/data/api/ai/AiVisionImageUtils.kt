package top.zzemy.youke.data.api.ai

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.roundToInt

/**
 * AI 多模态图片预处理与消息构造纯函数工具。
 */
object AiVisionImageUtils {

    const val AI_IMAGE_MAX_LONG_EDGE = 1600
    const val AI_IMAGE_JPEG_QUALITY = 80
    const val JPEG_DATA_URL_PREFIX = "data:image/jpeg;base64,"
    const val DEFAULT_IMAGE_PROMPT = "请识别这张图片中的课表、调课通知、考试安排或校园日程，并按约定 JSON 格式返回结果。"

    data class ImageDimensions(
        val width: Int,
        val height: Int
    )

    /**
     * 按长边不超过 [maxLongEdge] 等比例计算目标宽高；若原图长边已不超过阈值则保持原尺寸。
     */
    fun calculateScaledDimensions(
        width: Int,
        height: Int,
        maxLongEdge: Int = AI_IMAGE_MAX_LONG_EDGE
    ): ImageDimensions {
        require(width > 0 && height > 0) { "图片宽高必须大于 0" }
        require(maxLongEdge > 0) { "最大边长限制必须大于 0" }
        val longEdge = maxOf(width, height)
        if (longEdge <= maxLongEdge) {
            return ImageDimensions(width, height)
        }
        val scale = maxLongEdge.toDouble() / longEdge.toDouble()
        val targetWidth = (width * scale).roundToInt().coerceIn(1, maxLongEdge)
        val targetHeight = (height * scale).roundToInt().coerceIn(1, maxLongEdge)
        return ImageDimensions(targetWidth, targetHeight)
    }

    /**
     * 计算 2 的幂次采样率（用于大图解码时防止内存溢出，采样后长边仍尽量不小于 [maxLongEdge]）。
     */
    fun calculateInSampleSize(
        width: Int,
        height: Int,
        maxLongEdge: Int = AI_IMAGE_MAX_LONG_EDGE
    ): Int {
        if (width <= 0 || height <= 0 || maxLongEdge <= 0) return 1
        var inSampleSize = 1
        val longEdge = maxOf(width, height)
        if (longEdge > maxLongEdge) {
            var halfLongEdge = longEdge / 2
            while (halfLongEdge / inSampleSize >= maxLongEdge) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    /**
     * 将 JPEG 字节编码为 OpenAI Vision 规范的 `data:image/jpeg;base64,...` Data URL。
     */
    @OptIn(ExperimentalEncodingApi::class)
    fun encodeJpegBytesToDataUrl(jpegBytes: ByteArray): String {
        require(jpegBytes.isNotEmpty()) { "图片数据不能为空" }
        return "$JPEG_DATA_URL_PREFIX${Base64.encode(jpegBytes)}"
    }

    /**
     * 构造包含文本与图片 Data URL 的用户消息。
     */
    fun buildVisionUserMessage(
        text: String,
        imageDataUrls: List<String>,
        defaultPromptIfEmpty: String = DEFAULT_IMAGE_PROMPT
    ): AiChatMessage {
        val validImages = imageDataUrls.map { it.trim() }.filter { it.isNotEmpty() }
        val trimmedText = text.trim()
        val effectiveText = if (trimmedText.isNotEmpty()) {
            trimmedText
        } else if (validImages.isNotEmpty()) {
            defaultPromptIfEmpty
        } else {
            ""
        }
        return AiChatMessage.user(
            text = effectiveText,
            imageUrls = validImages
        )
    }
}
