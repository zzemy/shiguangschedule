package com.xingheyuzhuan.shiguangschedule.data.api.exam

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/**
 * Android 端 xlsx（ZIP）条目读取实现，基于 [ZipInputStream]。
 */
actual object XlsxArchive {
    actual fun readEntries(bytes: ByteArray, names: List<String>): Map<String, String> {
        if (bytes.isEmpty() || names.isEmpty()) return emptyMap()

        val targetNames = names.map { it.trimStart('/') }.toSet()
        val result = linkedMapOf<String, String>()

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (result.size < targetNames.size) {
                val entry = zis.nextEntry ?: break
                val normalizedName = entry.name.trimStart('/')
                if (!entry.isDirectory && normalizedName in targetNames) {
                    result[normalizedName] = zis.readBytes().toString(Charsets.UTF_8)
                }
                zis.closeEntry()
            }
        }
        return result
    }
}
