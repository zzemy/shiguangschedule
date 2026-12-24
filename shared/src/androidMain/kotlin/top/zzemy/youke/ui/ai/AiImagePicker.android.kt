package top.zzemy.youke.ui.ai

import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.zzemy.youke.data.api.ai.AiVisionImageUtils
import java.io.ByteArrayOutputStream

private class AndroidAiImagePicker(
    private val onLaunch: () -> Unit
) : AiImagePicker {
    override val isSupported: Boolean = true
    override fun pickImage() = onLaunch()
}

@Composable
actual fun rememberAiImagePicker(
    onImagePicked: (AiPickedImage) -> Unit,
    onError: (String) -> Unit,
    onUnsupported: () -> Unit
): AiImagePicker {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentOnPicked by rememberUpdatedState(onImagePicked)
    val currentOnError by rememberUpdatedState(onError)

    val handleSelectedUri: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val result = runCatching {
                    loadAndCompressImage(context, uri)
                }
                withContext(Dispatchers.Main) {
                    result.onSuccess { picked ->
                        currentOnPicked(picked)
                    }.onFailure {
                        currentOnError("读取或处理所选图片失败，请换一张图片重试")
                    }
                }
            }
        }
    }

    val pickVisualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        handleSelectedUri(uri)
    }

    val getContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        handleSelectedUri(uri)
    }

    return remember(context) {
        AndroidAiImagePicker(
            onLaunch = {
                try {
                    pickVisualMediaLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                } catch (_: ActivityNotFoundException) {
                    try {
                        getContentLauncher.launch("image/*")
                    } catch (_: Throwable) {
                        currentOnError("无法打开系统相册，请检查系统图片选择器权限或应用")
                    }
                }
            }
        )
    }
}

private fun loadAndCompressImage(context: Context, uri: Uri): AiPickedImage {
    val resolver = context.contentResolver

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
    } ?: error("无法打开所选图片")

    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        error("所选文件不是有效图片")
    }

    val orientation = runCatching {
        resolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } ?: ExifInterface.ORIENTATION_NORMAL
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val sampleSize = AiVisionImageUtils.calculateInSampleSize(
        width = bounds.outWidth,
        height = bounds.outHeight,
        maxLongEdge = AiVisionImageUtils.AI_IMAGE_MAX_LONG_EDGE
    )
    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
    }
    val decoded = resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOpts)
    } ?: error("图片解码失败")

    val oriented = applyExifOrientation(decoded, orientation)
    if (oriented !== decoded) {
        decoded.recycle()
    }

    val target = AiVisionImageUtils.calculateScaledDimensions(
        width = oriented.width,
        height = oriented.height,
        maxLongEdge = AiVisionImageUtils.AI_IMAGE_MAX_LONG_EDGE
    )
    val finalBitmap = if (target.width != oriented.width || target.height != oriented.height) {
        val scaled = Bitmap.createScaledBitmap(oriented, target.width, target.height, true)
        if (scaled !== oriented) {
            oriented.recycle()
        }
        scaled
    } else {
        oriented
    }

    val jpegBytes = ByteArrayOutputStream().use { out ->
        val ok = finalBitmap.compress(
            Bitmap.CompressFormat.JPEG,
            AiVisionImageUtils.AI_IMAGE_JPEG_QUALITY,
            out
        )
        if (!ok) error("图片 JPEG 压缩失败")
        out.toByteArray()
    }

    val dataUrl = AiVisionImageUtils.encodeJpegBytesToDataUrl(jpegBytes)
    return AiPickedImage(
        previewBitmap = finalBitmap.asImageBitmap(),
        dataUrl = dataUrl
    )
}

private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
        }
        else -> return bitmap
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}
