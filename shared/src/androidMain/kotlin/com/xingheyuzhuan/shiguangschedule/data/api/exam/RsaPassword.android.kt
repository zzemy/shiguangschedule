package com.xingheyuzhuan.shiguangschedule.data.api.exam

import android.util.Base64
import java.math.BigInteger
import java.security.KeyFactory
import java.security.spec.RSAPublicKeySpec
import javax.crypto.Cipher

/**
 * Android 端 RSA PKCS#1 v1.5 密码加密实现。
 */
actual fun rsaEncryptPassword(
    password: String,
    modulusBase64: String,
    exponentBase64: String
): String {
    // 模数与指数须按无符号正整数解析，避免首位为 1 时被当成负数
    val modulus = BigInteger(1, Base64.decode(modulusBase64.trim(), Base64.DEFAULT))
    val exponent = BigInteger(1, Base64.decode(exponentBase64.trim(), Base64.DEFAULT))
    val keySpec = RSAPublicKeySpec(modulus, exponent)
    val publicKey = KeyFactory.getInstance("RSA").generatePublic(keySpec)

    val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
    cipher.init(Cipher.ENCRYPT_MODE, publicKey)
    val encrypted = cipher.doFinal(password.toByteArray(Charsets.UTF_8))
    return Base64.encodeToString(encrypted, Base64.NO_WRAP)
}
