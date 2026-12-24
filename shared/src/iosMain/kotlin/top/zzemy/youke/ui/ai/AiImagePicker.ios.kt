package top.zzemy.youke.ui.ai

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

private class UnsupportedAiImagePicker(
    private val onUnsupportedAction: () -> Unit
) : AiImagePicker {
    override val isSupported: Boolean = false
    override fun pickImage() = onUnsupportedAction()
}

@Composable
actual fun rememberAiImagePicker(
    onImagePicked: (AiPickedImage) -> Unit,
    onError: (String) -> Unit,
    onUnsupported: () -> Unit
): AiImagePicker {
    val currentOnUnsupported by rememberUpdatedState(onUnsupported)
    return remember {
        UnsupportedAiImagePicker { currentOnUnsupported() }
    }
}
