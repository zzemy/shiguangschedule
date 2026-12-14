package com.xingheyuzhuan.shiguangschedule.ui.jwglxt

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * WebVPN 内嵌浏览器脚本控制器，用于在跨平台公共层向页面注入并执行 JavaScript。
 */
expect class WebVpnController() {
    /**
     * 在当前页面上下文中执行指定的 JavaScript 脚本。
     */
    fun evaluate(js: String)

    /**
     * 读取当前 WebView Cookie 存储中与指定地址（及 WebVPN 主域名）关联的 Cookie 头字符串。
     */
    fun readCookies(url: String): String?
}

/**
 * 教务系统 WebVPN 跨平台内嵌浏览器组件。
 *
 * @param url 初始加载的 URL
 * @param controller 用于执行 JavaScript 的控制器
 * @param modifier 布局修饰符
 * @param onUrlChanged 页面开始加载或地址变化时的回调
 * @param onPageFinished 页面加载完成时的回调
 * @param onMessage 页面通过 `SGJwglxt.onMessage` 回传消息时的回调
 * @param onCookiesCaptured 页面加载完成时提取到 WebVPN Cookie 的回调
 */
@Composable
expect fun JwglxtWebVpnView(
    url: String,
    controller: WebVpnController,
    modifier: Modifier,
    onUrlChanged: (String) -> Unit,
    onPageFinished: (String) -> Unit,
    onMessage: (String) -> Unit = {},
    onCookiesCaptured: (String) -> Unit = {}
)
