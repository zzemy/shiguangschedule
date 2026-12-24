package top.zzemy.youke.ui.jwglxt

/**
 * iOS 端暂不支持基于 WebView 的后台静默 WebVPN 登录。
 */
actual suspend fun performSilentWebVpnLogin(
    studentId: String,
    password: String
): SilentWebVpnLoginResult = SilentWebVpnLoginResult.Failure("当前平台暂不支持后台静默登录")
