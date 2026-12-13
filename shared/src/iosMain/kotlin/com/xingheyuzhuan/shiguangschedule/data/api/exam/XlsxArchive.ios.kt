package com.xingheyuzhuan.shiguangschedule.data.api.exam

/**
 * iOS 端 xlsx（ZIP）条目读取占位实现。
 */
actual object XlsxArchive {
    actual fun readEntries(bytes: ByteArray, names: List<String>): Map<String, String> {
        throw UnsupportedOperationException("xlsx 解析暂不支持 iOS")
    }
}
