package com.xingheyuzhuan.shiguangschedule.ui.jwglxt

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign

/**
 * iOS 端 WebVPN 控制器空实现，保证跨平台编译通过。
 */
actual class WebVpnController actual constructor() {
    actual fun evaluate(js: String) {
        // iOS 端暂不支持 WebVPN 内嵌浏览器
    }

    actual fun readCookies(url: String): String? = null
}

/**
 * iOS 端暂不支持 WebVPN 内嵌访问，展示提示占位。
 */
@Composable
actual fun JwglxtWebVpnView(
    url: String,
    controller: WebVpnController,
    modifier: Modifier,
    onUrlChanged: (String) -> Unit,
    onPageFinished: (String) -> Unit,
    onMessage: (String) -> Unit,
    onCookiesCaptured: (String) -> Unit
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "iOS 暂不支持 WebVPN",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
