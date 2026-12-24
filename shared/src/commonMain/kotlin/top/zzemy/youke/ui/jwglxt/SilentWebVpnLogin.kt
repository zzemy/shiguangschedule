package top.zzemy.youke.ui.jwglxt

/**
 * 后台静默 WebVPN 登录结果。
 */
sealed interface SilentWebVpnLoginResult {
    data class Success(val baseUrl: String, val cookies: String) : SilentWebVpnLoginResult
    data class Failure(val message: String) : SilentWebVpnLoginResult
}

/**
 * 在后台无界面完成 WebVPN 自动登录，成功后返回 WebVPN 前缀与可用 Cookie 头。
 */
expect suspend fun performSilentWebVpnLogin(
    studentId: String,
    password: String
): SilentWebVpnLoginResult
