package com.xingheyuzhuan.shiguangschedule.data.api.exam

/**
 * iOS 端 RSA 密码加密占位实现。
 */
actual fun rsaEncryptPassword(
    password: String,
    modulusBase64: String,
    exponentBase64: String
): String {
    throw UnsupportedOperationException("iOS 暂不支持教务系统登录")
}
