package com.xingheyuzhuan.shiguangschedule.data.api.exam

/**
 * 教务处 xlsx 考试安排表解析器。
 *
 * 基于正则解析解压后的 `xl/sharedStrings.xml` 与 `xl/worksheets/sheet1.xml`，
 * 还原为二维字符串表格供业务层按表头映射提取考试记录。
 */
object JwcExamParser {

    const val ENTRY_SHARED_STRINGS = "xl/sharedStrings.xml"
    const val ENTRY_SHEET1 = "xl/worksheets/sheet1.xml"

    private val SI_REGEX = Regex("""<si\b[^>]*>(.*?)</si>""", RegexOption.DOT_MATCHES_ALL)
    private val RPH_REGEX = Regex("""<rPh\b[^>]*>.*?</rPh>""", RegexOption.DOT_MATCHES_ALL)
    private val T_REGEX = Regex("""<t(?:\s[^>]*)?>(.*?)</t>""", RegexOption.DOT_MATCHES_ALL)
    private val ROW_REGEX = Regex("""<row\b[^>]*>(.*?)</row>""", RegexOption.DOT_MATCHES_ALL)
    private val CELL_REGEX = Regex("""<c\b([^>]*?)(?:/>|>(.*?)</c>)""", RegexOption.DOT_MATCHES_ALL)
    private val CELL_REF_REGEX = Regex("""\br\s*=\s*["']([A-Za-z]+)\d+["']""")
    private val CELL_TYPE_REGEX = Regex("""\bt\s*=\s*["']([^"']+)["']""")
    private val INLINE_STR_REGEX = Regex("""<is\b[^>]*>(.*?)</is>""", RegexOption.DOT_MATCHES_ALL)
    private val VALUE_REGEX = Regex("""<v(?:\s[^>]*)?>(.*?)</v>""", RegexOption.DOT_MATCHES_ALL)
    private val XML_ENTITY_REGEX = Regex("""&(amp|lt|gt|quot|apos|#\d+|#x[0-9a-fA-F]+);""")

    /**
     * 解析 xlsx XML 条目为二维表格。
     *
     * @param entries 包含 `xl/sharedStrings.xml` 与 `xl/worksheets/sheet1.xml` 的映射
     * @return 按行与列号对齐后的二维字符串列表；缺失工作表时返回空列表
     */
    fun parse(entries: Map<String, String>): List<List<String>> {
        val sheetXml = entries[ENTRY_SHEET1] ?: return emptyList()
        val sharedStrings = entries[ENTRY_SHARED_STRINGS]?.let(::parseSharedStrings).orEmpty()

        val rows = ArrayList<List<String>>()
        ROW_REGEX.findAll(sheetXml).forEach { rowMatch ->
            val rowBody = rowMatch.groupValues[1]
            val rowCells = ArrayList<String>()

            CELL_REGEX.findAll(rowBody).forEach { cellMatch ->
                val attrs = cellMatch.groupValues[1]
                val body = cellMatch.groupValues[2]

                val colLetters = CELL_REF_REGEX.find(attrs)?.groupValues?.get(1)
                val colIndex = colLetters?.let(::columnLettersToIndex) ?: rowCells.size
                val cellType = CELL_TYPE_REGEX.find(attrs)?.groupValues?.get(1)

                val cellValue = extractCellValue(cellType, body, sharedStrings)
                while (rowCells.size <= colIndex) {
                    rowCells.add("")
                }
                rowCells[colIndex] = cellValue
            }

            if (rowCells.any { it.isNotBlank() }) {
                rows.add(rowCells)
            }
        }
        return rows
    }

    private fun parseSharedStrings(xml: String): List<String> {
        val result = ArrayList<String>()
        SI_REGEX.findAll(xml).forEach { siMatch ->
            val siBody = RPH_REGEX.replace(siMatch.groupValues[1], "")
            val text = buildString {
                T_REGEX.findAll(siBody).forEach { tMatch ->
                    append(unescapeXml(tMatch.groupValues[1]))
                }
            }
            result.add(text)
        }
        return result
    }

    private fun extractCellValue(
        cellType: String?,
        body: String,
        sharedStrings: List<String>
    ): String {
        if (body.isEmpty()) return ""

        return when (cellType) {
            "inlineStr" -> {
                val inlineBody = INLINE_STR_REGEX.find(body)?.groupValues?.get(1) ?: body
                buildString {
                    T_REGEX.findAll(inlineBody).forEach { tMatch ->
                        append(unescapeXml(tMatch.groupValues[1]))
                    }
                }
            }

            "s" -> {
                val indexText = VALUE_REGEX.find(body)?.groupValues?.get(1)?.trim() ?: return ""
                val index = indexText.toIntOrNull() ?: return ""
                sharedStrings.getOrElse(index) { "" }
            }

            else -> {
                val rawValue = VALUE_REGEX.find(body)?.groupValues?.get(1) ?: return ""
                unescapeXml(rawValue)
            }
        }
    }

    /**
     * 将 Excel 列字母（如 `A`、`Z`、`AA`）转换为从 0 开始的列索引。
     */
    private fun columnLettersToIndex(letters: String): Int {
        var index = 0
        for (ch in letters.uppercase()) {
            if (ch in 'A'..'Z') {
                index = index * 26 + (ch - 'A' + 1)
            }
        }
        return (index - 1).coerceAtLeast(0)
    }

    /**
     * 反转义标准 XML 实体及十进制/十六进制数字字符引用。
     */
    internal fun unescapeXml(text: String): String {
        if ('&' !in text) return text
        return XML_ENTITY_REGEX.replace(text) { match ->
            when (val token = match.groupValues[1]) {
                "amp" -> "&"
                "lt" -> "<"
                "gt" -> ">"
                "quot" -> "\""
                "apos" -> "'"
                else -> {
                    val codePoint = if (token.startsWith("#x", ignoreCase = true)) {
                        token.substring(2).toIntOrNull(16)
                    } else if (token.startsWith("#")) {
                        token.substring(1).toIntOrNull(10)
                    } else {
                        null
                    }
                    if (codePoint != null && codePoint in 0..0xFFFF) {
                        codePoint.toChar().toString()
                    } else {
                        match.value
                    }
                }
            }
        }
    }
}
