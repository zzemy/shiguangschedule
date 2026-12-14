package com.xingheyuzhuan.shiguangschedule.data.api.exam

/**
 * 使用正方教务系统下发的 RSA 公钥对密码进行 PKCS#1 v1.5 加密并输出 Base64 字符串。
 *
 * @param password 明文密码
 * @param modulusBase64 Base64 编码的 RSA 模数（n）
 * @param exponentBase64 Base64 编码的 RSA 公钥指数（e，通常为 `"AQAB"`）
 * @return 加密后的 Base64 字符串
 */
expect fun rsaEncryptPassword(
    password: String,
    modulusBase64: String,
    exponentBase64: String
): String
