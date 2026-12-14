package com.xingheyuzhuan.shiguangschedule.data.api.exam

/**
 * 南邮教务处考试同步异常。
 */
open class ExamSyncException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * WebVPN 会话已过期或失效异常（例如返回 901、跳回登录页或非 JSON 响应）。
 */
class WebVpnSessionExpiredException(
    message: String = "WebVPN 会话已过期，请重新登录",
    cause: Throwable? = null
) : ExamSyncException(message, cause)
