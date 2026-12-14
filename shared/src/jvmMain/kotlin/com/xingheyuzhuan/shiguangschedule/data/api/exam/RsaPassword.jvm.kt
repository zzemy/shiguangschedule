package com.xingheyuzhuan.shiguangschedule.data.api.exam

import java.math.BigInteger
import java.security.KeyFactory
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import javax.crypto.Cipher

/**
 * JVM 端 RSA PKCS#1 v1.5 密码加密实现。
 */
actual fun rsaEncryptPassword(
    password: String,
    modulusBase64: String,
    exponentBase64: String
): String {
    // 模数与指数须按无符号正整数解析，避免首位为 1 时被当成负数
    val decoder = Base64.getMimeDecoder()
    val modulus = BigInteger(1, decoder.decode(modulusBase64.trim()))
    val exponent = BigInteger(1, decoder.decode(exponentBase64.trim()))
    val keySpec = RSAPublicKeySpec(modulus, exponent)
    val publicKey = KeyFactory.getInstance("RSA").generatePublic(keySpec)

    val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
    cipher.init(Cipher.ENCRYPT_MODE, publicKey)
    val encrypted = cipher.doFinal(password.toByteArray(Charsets.UTF_8))
    return Base64.getEncoder().encodeToString(encrypted)
}
