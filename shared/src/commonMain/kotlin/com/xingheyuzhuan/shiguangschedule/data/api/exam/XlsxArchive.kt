package com.xingheyuzhuan.shiguangschedule.data.api.exam

/**
 * 跨平台 xlsx（ZIP）条目读取工具。
 *
 * 从 xlsx 二进制内容中按指定条目名称提取并按 UTF-8 解码为文本。
 */
expect object XlsxArchive {
    /**
     * 读取压缩包中指定的条目内容并按 UTF-8 解码为字符串。
     *
     * @param bytes xlsx 文件原始字节数组
     * @param names 需要提取的压缩包内路径列表（如 `"xl/sharedStrings.xml"`）
     * @return 命中的条目路径到 UTF-8 文本内容的映射
     */
    fun readEntries(bytes: ByteArray, names: List<String>): Map<String, String>
}
