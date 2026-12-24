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

private const val MAX_PICKED_IMAGE_BYTES = 25L * 1024L * 1024L
private const val MAX_PICKED_IMAGE_DIMENSION = 20_000
private const val MAX_ENCODED_DATA_URL_CHARS = 4 * 1024 * 1024

private class ImagePickFriendlyException(message: String) : Exception(message)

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
                val result = try {
                    Result.success(loadAndCompressImage(context, uri))
                } catch (e: ImagePickFriendlyException) {
                    Result.failure(e)
                } catch (_: SecurityException) {
                    Result.failure(ImagePickFriendlyException("没有权限读取所选图片，请重新授权或换一张图片"))
                } catch (_: OutOfMemoryError) {
                    Result.failure(ImagePickFriendlyException("图片分辨率过大，请换一张较小的图片重试"))
                } catch (_: Throwable) {
                    Result.failure(ImagePickFriendlyException("读取或压缩所选图片失败，请换一张图片重试"))
                }
                withContext(Dispatchers.Main) {
                    result.onSuccess { picked ->
                        currentOnPicked(picked)
                    }.onFailure { err ->
                        currentOnError(err.message ?: "读取或处理所选图片失败，请换一张图片重试")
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

    return remember(context, pickVisualMediaLauncher, getContentLauncher) {
        AndroidAiImagePicker(
            onLaunch = {
                try {
                    pickVisualMediaLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                } catch (_: ActivityNotFoundException) {
                    try {
                        getContentLauncher.launch("image/*")
                    } catch (_: SecurityException) {
                        currentOnError("无法访问系统相册（权限被拒绝），请在系统设置中检查权限")
                    } catch (_: Throwable) {
                        currentOnError("无法打开系统相册，请检查系统图片选择器")
                    }
                } catch (_: SecurityException) {
                    currentOnError("无法访问系统相册（权限被拒绝），请在系统设置中检查权限")
                } catch (_: Throwable) {
                    currentOnError("无法打开系统相册，请稍后重试")
                }
            }
        )
    }
}

private fun loadAndCompressImage(context: Context, uri: Uri): AiPickedImage {
    val resolver = context.contentResolver

    val declaredBytes = runCatching {
        resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
    }.getOrDefault(-1L)
    if (declaredBytes > MAX_PICKED_IMAGE_BYTES) {
        throw ImagePickFriendlyException("图片文件过大（超过 25 MB），请选择较小的图片")
    }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
    } ?: throw ImagePickFriendlyException("无法打开所选图片，请重新选择")

    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        throw ImagePickFriendlyException("所选文件不是有效图片或已损坏，请换一张重试")
    }
    if (bounds.outWidth > MAX_PICKED_IMAGE_DIMENSION || bounds.outHeight > MAX_PICKED_IMAGE_DIMENSION) {
        throw ImagePickFriendlyException("图片尺寸过大，请选择分辨率较低的图片")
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
    } ?: throw ImagePickFriendlyException("图片解码失败，文件可能已损坏")

    var oriented: Bitmap? = null
    var finalBitmap: Bitmap? = null
    try {
        oriented = applyExifOrientation(decoded, orientation)
        if (oriented !== decoded) {
            decoded.recycle()
        }

        val target = AiVisionImageUtils.calculateScaledDimensions(
            width = oriented.width,
            height = oriented.height,
            maxLongEdge = AiVisionImageUtils.AI_IMAGE_MAX_LONG_EDGE
        )
        finalBitmap = if (target.width != oriented.width || target.height != oriented.height) {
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
            if (!ok) throw ImagePickFriendlyException("图片压缩失败，请换一张图片重试")
            out.toByteArray()
        }
        if (jpegBytes.isEmpty()) {
            throw ImagePickFriendlyException("图片编码结果为空，请换一张图片重试")
        }

        val dataUrl = AiVisionImageUtils.encodeJpegBytesToDataUrl(jpegBytes)
        if (dataUrl.length > MAX_ENCODED_DATA_URL_CHARS) {
            throw ImagePickFriendlyException("图片压缩后仍过大，请裁剪或选择较小的图片")
        }

        return AiPickedImage(
            previewBitmap = finalBitmap.asImageBitmap(),
            dataUrl = dataUrl
        )
    } catch (e: Throwable) {
        if (!decoded.isRecycled) decoded.recycle()
        if (oriented != null && oriented !== decoded && !oriented.isRecycled) oriented.recycle()
        if (finalBitmap != null && finalBitmap !== oriented && !finalBitmap.isRecycled) finalBitmap.recycle()
        throw e
    }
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
