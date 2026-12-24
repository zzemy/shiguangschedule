package top.zzemy.youke.ui.jwglxt

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.mp.KoinPlatform
import top.zzemy.youke.data.api.exam.JwglxtClient
import kotlin.coroutines.resume

private const val SILENT_WEBVPN_ENTRY_URL = "https://vpn.njupt.edu.cn:8443/"
private const val SILENT_WEBVPN_ROOT_URL = "https://vpn.njupt.edu.cn:8443"
private const val SILENT_WEBVPN_LOGIN_TIMEOUT_MILLIS = 35_000L
private const val SILENT_MOBILE_CHROME_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

private enum class SilentLoginStage {
    Idle,
    SendingSso,
    FillingCredentials,
    EnteringPortal,
    EnteringJwglxt
}

/**
 * Android 端后台静默 WebVPN 登录实现：使用 applicationContext 创建离屏 1x1 WebView
 * 驱动与 WebVpnScreen 相同的自动登录状态机，完成后提取 WebVPN 前缀与 Cookie 并销毁 WebView。
 */
@SuppressLint("SetJavaScriptEnabled")
actual suspend fun performSilentWebVpnLogin(
    studentId: String,
    password: String
): SilentWebVpnLoginResult {
    val trimmedId = studentId.trim()
    if (trimmedId.isEmpty() || password.isEmpty()) {
        return SilentWebVpnLoginResult.Failure("学号或密码为空，请手动通过 WebVPN 登录")
    }

    val appContext = runCatching {
        KoinPlatform.getKoin().get<Context>().applicationContext
    }.getOrNull() ?: return SilentWebVpnLoginResult.Failure("无法初始化后台登录环境")

    val result = withTimeoutOrNull(SILENT_WEBVPN_LOGIN_TIMEOUT_MILLIS) {
        suspendCancellableCoroutine { cont ->
            val mainHandler = Handler(Looper.getMainLooper())
            var webView: WebView? = null
            var stage = SilentLoginStage.Idle
            var hasSubmittedCredentials = false
            var lastKnownBasePath: String? = null
            var lastNotifiedUrl = ""
            var completed = false

            fun destroyWebViewOnMain() {
                val wv = webView ?: return
                webView = null
                runCatching {
                    wv.stopLoading()
                    wv.loadUrl("about:blank")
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
            }

            fun finish(loginResult: SilentWebVpnLoginResult) {
                if (completed) return
                completed = true
                destroyWebViewOnMain()
                if (cont.isActive) {
                    cont.resume(loginResult)
                }
            }

            fun evaluateScript(js: String) {
                val wv = webView ?: return
                if (completed) return
                runCatching {
                    wv.evaluateJavascript(js, null)
                }.onFailure {
                    finish(SilentWebVpnLoginResult.Failure("后台登录脚本执行异常，请手动通过 WebVPN 登录"))
                }
            }

            fun dispatchForUrl(url: String, fromPageFinished: Boolean) {
                if (completed) return
                extractWebVpnBasePath(url)?.let { lastKnownBasePath = it }

                when {
                    isEnlinkSsoLoginUrl(url) -> {
                        stage = SilentLoginStage.SendingSso
                        evaluateScript(buildClickEnlinkSsoScript())
                    }

                    isUserLoginUrl(url) -> {
                        if (stage == SilentLoginStage.FillingCredentials &&
                            hasSubmittedCredentials &&
                            fromPageFinished
                        ) {
                            finish(
                                SilentWebVpnLoginResult.Failure(
                                    "统一身份认证登录失败，请检查学号密码或手动通过 WebVPN 登录"
                                )
                            )
                            return
                        }
                        stage = SilentLoginStage.FillingCredentials
                        hasSubmittedCredentials = true
                        evaluateScript(buildFillCredentialsScript(trimmedId, password))
                    }

                    isEnlinkAppListUrl(url) -> {
                        stage = SilentLoginStage.EnteringPortal
                        evaluateScript(buildClickPortalEntryScript())
                    }

                    isPortalUrl(url) -> {
                        stage = SilentLoginStage.EnteringJwglxt
                        evaluateScript(buildClickJwglxtEntryScript())
                    }

                    isJwglxtWebVpnUrl(url) -> {
                        if (!fromPageFinished) return
                        val basePath = extractWebVpnBasePath(url) ?: lastKnownBasePath
                        val cookies = readSilentWebVpnCookies(url, basePath)
                        if (basePath.isNullOrBlank() || cookies.isNullOrBlank()) {
                            finish(
                                SilentWebVpnLoginResult.Failure(
                                    "未能读取有效的 WebVPN 会话，请手动通过 WebVPN 登录"
                                )
                            )
                        } else {
                            finish(SilentWebVpnLoginResult.Success(baseUrl = basePath, cookies = cookies))
                        }
                    }

                    fromPageFinished -> {
                        stage = SilentLoginStage.EnteringJwglxt
                        evaluateScript(buildClickGenericSsoScript())
                    }
                }
            }

            cont.invokeOnCancellation {
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    completed = true
                    destroyWebViewOnMain()
                } else {
                    mainHandler.post {
                        completed = true
                        destroyWebViewOnMain()
                    }
                }
            }

            mainHandler.post {
                if (!cont.isActive || completed) return@post
                runCatching {
                    WebView(appContext).apply {
                        layoutParams = ViewGroup.LayoutParams(1, 1)
                        measure(
                            View.MeasureSpec.makeMeasureSpec(1, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(1, View.MeasureSpec.EXACTLY)
                        )
                        layout(0, 0, 1, 1)

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            javaScriptCanOpenWindowsAutomatically = true
                            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            userAgentString = SILENT_MOBILE_CHROME_USER_AGENT
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            setSupportZoom(true)
                            builtInZoomControls = true
                            displayZoomControls = false
                        }

                        val wv = this
                        CookieManager.getInstance().apply {
                            setAcceptCookie(true)
                            setAcceptThirdPartyCookies(wv, true)
                        }

                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean = false

                            override fun onPageStarted(
                                view: WebView?,
                                url: String?,
                                favicon: Bitmap?
                            ) {
                                if (!url.isNullOrBlank()) {
                                    lastNotifiedUrl = url
                                    extractWebVpnBasePath(url)?.let { lastKnownBasePath = it }
                                }
                            }

                            override fun doUpdateVisitedHistory(
                                view: WebView?,
                                url: String?,
                                isReload: Boolean
                            ) {
                                if (completed || url.isNullOrBlank() || url == lastNotifiedUrl) return
                                lastNotifiedUrl = url
                                extractWebVpnBasePath(url)?.let { lastKnownBasePath = it }
                                if (url.contains("#/") &&
                                    ((isEnlinkAppListUrl(url) && stage != SilentLoginStage.EnteringPortal) ||
                                        (isPortalUrl(url) && stage != SilentLoginStage.EnteringJwglxt))
                                ) {
                                    dispatchForUrl(url, fromPageFinished = false)
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) {
                                    dispatchForUrl(url, fromPageFinished = true)
                                }
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame != true || completed) return
                                val errorCode = error?.errorCode ?: return
                                if (errorCode == ERROR_HOST_LOOKUP ||
                                    errorCode == ERROR_CONNECT ||
                                    errorCode == ERROR_TIMEOUT ||
                                    errorCode == ERROR_FAILED_SSL_HANDSHAKE ||
                                    errorCode == ERROR_IO ||
                                    errorCode == ERROR_REDIRECT_LOOP
                                ) {
                                    val desc = error.description?.toString()?.takeIf { it.isNotBlank() }
                                    val msg = if (desc != null) {
                                        "后台登录网络异常：$desc"
                                    } else {
                                        "后台登录网络异常，请检查网络后重试"
                                    }
                                    finish(SilentWebVpnLoginResult.Failure(msg))
                                }
                            }

                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?
                            ): Boolean {
                                finish(
                                    SilentWebVpnLoginResult.Failure(
                                        "后台登录页面异常退出，请手动通过 WebVPN 登录"
                                    )
                                )
                                return true
                            }
                        }

                        webView = this
                        loadUrl(SILENT_WEBVPN_ENTRY_URL)
                    }
                }.onFailure {
                    finish(
                        SilentWebVpnLoginResult.Failure(
                            "无法启动后台 WebVPN 登录，请手动通过 WebVPN 登录"
                        )
                    )
                }
            }
        }
    }

    return result ?: SilentWebVpnLoginResult.Failure("后台静默登录超时，请手动通过 WebVPN 登录")
}

private fun readSilentWebVpnCookies(url: String, basePath: String?): String? {
    val cookieManager = CookieManager.getInstance()
    cookieManager.flush()
    val merged = linkedMapOf<String, String>()
    cookieManager.getCookie(SILENT_WEBVPN_ROOT_URL)?.let { raw ->
        merged.putAll(JwglxtClient.parseCookieHeader(raw))
    }
    if (!basePath.isNullOrBlank()) {
        val prefixedUrl = "$SILENT_WEBVPN_ROOT_URL${if (basePath.startsWith("/")) basePath else "/$basePath"}/"
        cookieManager.getCookie(prefixedUrl)?.let { raw ->
            merged.putAll(JwglxtClient.parseCookieHeader(raw))
        }
    }
    if (url.isNotBlank() && !url.equals(SILENT_WEBVPN_ROOT_URL, ignoreCase = true)) {
        cookieManager.getCookie(url)?.let { raw ->
            merged.putAll(JwglxtClient.parseCookieHeader(raw))
        }
    }
    if (merged.isEmpty()) return null
    return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
}
