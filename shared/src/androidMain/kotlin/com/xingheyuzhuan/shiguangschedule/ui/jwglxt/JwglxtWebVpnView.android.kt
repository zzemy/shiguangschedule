package com.xingheyuzhuan.shiguangschedule.ui.jwglxt

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.xingheyuzhuan.shiguangschedule.data.api.exam.JwglxtClient
import java.lang.ref.WeakReference

private const val WEBVPN_ROOT_URL = "https://vpn.njupt.edu.cn:8443"
private const val JS_BRIDGE_NAME = "SGJwglxt"

private const val MOBILE_CHROME_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

/**
 * Android 端 WebVPN 脚本控制器，持有 WebView 弱引用并在主线程执行 JS。
 */
actual class WebVpnController actual constructor() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var webViewRef: WeakReference<WebView>? = null

    internal fun attach(webView: WebView) {
        webViewRef = WeakReference(webView)
    }

    internal fun detach(webView: WebView) {
        if (webViewRef?.get() === webView) {
            webViewRef = null
        }
    }

    actual fun evaluate(js: String) {
        if (js.isBlank()) return
        val execute = {
            webViewRef?.get()?.evaluateJavascript(js, null)
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            execute()
        } else {
            mainHandler.post { execute() }
        }
    }

    actual fun readCookies(url: String): String? {
        val cookieManager = CookieManager.getInstance()
        cookieManager.flush()
        val merged = linkedMapOf<String, String>()
        cookieManager.getCookie(WEBVPN_ROOT_URL)?.let { raw ->
            merged.putAll(JwglxtClient.parseCookieHeader(raw))
        }
        if (url.isNotBlank() && !url.equals(WEBVPN_ROOT_URL, ignoreCase = true)) {
            cookieManager.getCookie(url)?.let { raw ->
                merged.putAll(JwglxtClient.parseCookieHeader(raw))
            }
        }
        if (merged.isEmpty()) return null
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }
}

private class JwglxtJsBridge(
    private val onMessageCallback: (String) -> Unit
) {
    @JavascriptInterface
    @Suppress("Unused")
    fun onMessage(payload: String) {
        onMessageCallback(payload)
    }
}

/**
 * Android 端教务系统 WebVPN 内嵌浏览器实现，基于原生 android.webkit.WebView。
 */
@SuppressLint("JavascriptInterface", "SetJavaScriptEnabled")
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
    val currentOnUrlChanged by rememberUpdatedState(onUrlChanged)
    val currentOnPageFinished by rememberUpdatedState(onPageFinished)
    val currentOnMessage by rememberUpdatedState(onMessage)
    val currentOnCookiesCaptured by rememberUpdatedState(onCookiesCaptured)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadedInitialUrl by remember { mutableStateOf("") }
    var lastNotifiedUrl by remember { mutableStateOf("") }

    // 仅在外部传入的初始 url 发生变化时触发重新加载，避免重组打断用户当前页面操作
    LaunchedEffect(url) {
        if (url.isNotBlank() && url != loadedInitialUrl) {
            webViewRef?.let { wv ->
                loadedInitialUrl = url
                wv.loadUrl(url)
            }
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        databaseEnabled = true
                        javaScriptCanOpenWindowsAutomatically = true
                        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        userAgentString = MOBILE_CHROME_USER_AGENT
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        setSupportZoom(true)
                        builtInZoomControls = true
                        displayZoomControls = false
                    }

                    val webView = this
                    CookieManager.getInstance().apply {
                        setAcceptCookie(true)
                        setAcceptThirdPartyCookies(webView, true)
                    }

                    addJavascriptInterface(
                        JwglxtJsBridge { payload ->
                            mainHandler.post { currentOnMessage(payload) }
                        },
                        JS_BRIDGE_NAME
                    )

                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            // 所有跳转（含 SSO 重定向与 WebVPN 内部路径）均在当前 WebView 内加载
                            return false
                        }

                        override fun onPageStarted(
                            view: WebView?,
                            url: String?,
                            favicon: Bitmap?
                        ) {
                            if (!url.isNullOrBlank()) {
                                lastNotifiedUrl = url
                                currentOnUrlChanged(url)
                            }
                        }

                        override fun doUpdateVisitedHistory(
                            view: WebView?,
                            url: String?,
                            isReload: Boolean
                        ) {
                            // 兼容前端路由 pushState/replaceState 导致的地址变更
                            if (!url.isNullOrBlank() && url != lastNotifiedUrl) {
                                lastNotifiedUrl = url
                                currentOnUrlChanged(url)
                            }
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (!url.isNullOrBlank()) {
                                if (url.startsWith(WEBVPN_ROOT_URL, ignoreCase = true)) {
                                    controller.readCookies(url)?.let { cookies ->
                                        currentOnCookiesCaptured(cookies)
                                    }
                                }
                                currentOnPageFinished(url)
                            }
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?
                        ): Boolean {
                            view?.let { wv ->
                                controller.detach(wv)
                                (wv.parent as? ViewGroup)?.removeView(wv)
                                wv.destroy()
                            }
                            if (webViewRef === view) {
                                webViewRef = null
                            }
                            return true
                        }
                    }

                    webViewRef = this
                    controller.attach(this)
                    if (url.isNotBlank()) {
                        loadedInitialUrl = url
                        loadUrl(url)
                    }
                }
            },
            update = { webView ->
                webViewRef = webView
                controller.attach(webView)
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                controller.detach(wv)
                wv.stopLoading()
                wv.webChromeClient = null
                wv.webViewClient = object : WebViewClient() {
                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?
                    ): Boolean = true
                }
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.destroy()
            }
            webViewRef = null
        }
    }
}
