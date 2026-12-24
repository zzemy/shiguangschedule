package top.zzemy.youke.ui.ai

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

/**
 * 已压缩并准备好发送给 AI 视觉模型的单张图片。
 *
 * 重写 [toString] 避免在任何调试/状态输出中意外打印 base64 内容。
 */
class AiPickedImage(
    val previewBitmap: ImageBitmap,
    val dataUrl: String
) {
    override fun toString(): String =
        "AiPickedImage(preview=${previewBitmap.width}x${previewBitmap.height}, dataUrlLength=${dataUrl.length})"

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AiPickedImage) return false
        return dataUrl == other.dataUrl && previewBitmap == other.previewBitmap
    }

    override fun hashCode(): Int {
        var result = previewBitmap.hashCode()
        result = 31 * result + dataUrl.hashCode()
        return result
    }
}

/**
 * AI 助手跨平台相册图片选择器接口。
 */
interface AiImagePicker {
    val isSupported: Boolean
    fun pickImage()
}

/**
 * 获取当前平台的 AI 助手相册图片选择器实例。
 */
@Composable
expect fun rememberAiImagePicker(
    onImagePicked: (AiPickedImage) -> Unit,
    onError: (String) -> Unit,
    onUnsupported: () -> Unit
): AiImagePicker
