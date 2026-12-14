package com.xingheyuzhuan.shiguangschedule.data.api.exam

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import org.koin.core.annotation.Single

/**
 * 南邮教务处直连考试安排同步客户端。
 *
 * 直接抓取教务处通知公告页中的最新《考试安排表》文章及其 `.xlsx` 附件，
 * 在本地解压解析后按班级代码过滤（若附件不含班级列则保留全表交由课表匹配），作为唯一在线数据源。
 */
@Single
class NjuptJwcExamClient(
    private val httpClient: HttpClient = defaultHttpClient
) {

    /**
     * 教务处考试查询结果。
     *
     * @property exams 解析并去重排序后的考试列表
     * @property tableHasClassColumn 本次同步的所有附件中是否至少有一张包含班级列
     */
    data class ExamFetchResult(
        val exams: List<ExamImportItem>,
        val tableHasClassColumn: Boolean
    )

    private data class ParsedTableResult(
        val items: List<ExamImportItem>,
        val hasClassColumn: Boolean
    )

    companion object {
        private const val HOST = "https://jwc.njupt.edu.cn"
        private const val LIST_URL = "$HOST/1594/list.htm"
        private const val USER_AGENT = "Mozilla/5.0"

        private val ANCHOR_REGEX =
            Regex("""<a\b([^>]*)>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val HREF_REGEX =
            Regex("""\bhref\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        private val TITLE_ATTR_REGEX =
            Regex("""\btitle\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
        private val DATE_REGEX = Regex("""\d{4}-\d{2}-\d{2}""")
        private val HREF_DATE_REGEX = Regex("""/(\d{4})/(\d{2})(\d{2})/""")
        private val XLSX_LINK_REGEX =
            Regex("""\bhref\s*=\s*["']([^"']*?\.xlsx(?:\?[^"']*)?)["']""", RegexOption.IGNORE_CASE)
        private val EXAM_TIME_REGEX =
            Regex("""(\d{4}-\d{2}-\d{2})\s*[(\（]\s*(\d{1,2}:\d{2})\s*[-~—–]\s*(\d{1,2}:\d{2})\s*[)\）]""")
        private val WHITESPACE_REGEX = Regex("""\s+""")

        val defaultHttpClient by lazy {
            HttpClient {
                expectSuccess = true
            }
        }
    }

    /**
     * 按班级代码直连教务处查询考试安排。
     *
     * 当表格包含班级列且 [classCode] 非空时按班级过滤；当表格不含班级列或 [classCode] 为空时返回全表去重结果。
     *
     * @param classCode 班级代码（如 B241505），匹配时忽略大小写与空白字符；允许为空。
     * @throws ExamSyncException 网络异常或页面/附件结构异常时抛出。
     */
    suspend fun fetchExams(classCode: String = ""): List<ExamImportItem> =
        fetchExamsWithMeta(classCode).exams

    /**
     * 直连教务处查询考试安排，并返回表格是否包含班级列的元信息。
     *
     * @param classCode 班级代码（如 B241505），匹配时忽略大小写与空白字符；允许为空。
     * @throws ExamSyncException 网络异常或页面/附件结构异常时抛出。
     */
    suspend fun fetchExamsWithMeta(classCode: String = ""): ExamFetchResult = withContext(Dispatchers.IO) {
        val normalizedCode = normalizeCode(classCode)

        try {
            val listHtml = fetchText(LIST_URL)
            val articlePath = findLatestExamArticleHref(listHtml)
                ?: throw ExamSyncException("未在教务处通知中找到考试安排表")
            val articleUrl = resolveUrl(LIST_URL, articlePath)

            val articleHtml = fetchText(articleUrl)
            val xlsxUrls = extractXlsxUrls(articleHtml, articleUrl)
            if (xlsxUrls.isEmpty()) {
                throw ExamSyncException("教务处考试通知页面中未找到 Excel 附件")
            }

            val parsedItems = ArrayList<ExamImportItem>()
            var anyTableHasClassColumn = false
            for (xlsxUrl in xlsxUrls) {
                val bytes = fetchBytes(xlsxUrl)
                val entries = XlsxArchive.readEntries(
                    bytes = bytes,
                    names = listOf(JwcExamParser.ENTRY_SHARED_STRINGS, JwcExamParser.ENTRY_SHEET1)
                )
                val table = JwcExamParser.parse(entries)
                val tableResult = parseTableWithMeta(table, normalizedCode)
                if (tableResult.hasClassColumn) {
                    anyTableHasClassColumn = true
                }
                parsedItems += tableResult.items
            }

            // LinkedHashSet 去重（O(N)）后按日期、开始时间、课程名排序，兼容上千行全校表
            val sortedItems = parsedItems
                .distinct()
                .sortedWith(
                    compareBy<ExamImportItem> { it.date }
                        .thenBy { it.startTime ?: "99:99" }
                        .thenBy { it.courseName }
                )

            ExamFetchResult(
                exams = sortedItems,
                tableHasClassColumn = anyTableHasClassColumn
            )
        } catch (e: TimeoutCancellationException) {
            throw ExamSyncException(classifyFetchError(e), e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ExamSyncException) {
            throw e
        } catch (e: Exception) {
            throw ExamSyncException(classifyFetchError(e), e)
        }
    }

    /**
     * 将教务处请求或解析失败的异常归类为可展示给用户的简短原因。
     */
    private fun classifyFetchError(e: Throwable): String {
        val chain = buildList {
            var current: Throwable? = e
            var depth = 0
            while (current != null && depth < 10) {
                add(current)
                current = current.cause
                depth++
            }
        }

        for (t in chain) {
            if (t is ResponseException) {
                return "教务处返回 HTTP ${t.response.status.value}"
            }
        }
        for (t in chain) {
            when {
                isTimeoutError(t) -> return "教务处响应超时"
                isUnknownHostError(t) -> return "无法解析教务处域名"
                isSslError(t) -> return "HTTPS 握手失败"
            }
        }

        val className = e::class.simpleName ?: "Exception"
        val message = e.message?.replace(WHITESPACE_REGEX, " ")?.trim().orEmpty()
        return if (message.isNotEmpty()) {
            "$className: ${message.take(80)}"
        } else {
            className
        }
    }

    private fun isTimeoutError(t: Throwable): Boolean {
        if (t is HttpRequestTimeoutException ||
            t is SocketTimeoutException ||
            t is TimeoutCancellationException
        ) {
            return true
        }
        val simpleName = t::class.simpleName.orEmpty()
        return simpleName == "SocketTimeoutException" ||
            simpleName == "ConnectTimeoutException" ||
            simpleName == "HttpRequestTimeoutException" ||
            simpleName == "TimeoutCancellationException"
    }

    private fun isUnknownHostError(t: Throwable): Boolean {
        val simpleName = t::class.simpleName.orEmpty()
        return simpleName == "UnknownHostException"
    }

    private fun isSslError(t: Throwable): Boolean {
        val simpleName = t::class.simpleName.orEmpty()
        return (simpleName.contains("SSL") && simpleName.endsWith("Exception")) ||
            simpleName == "CertificateException" ||
            simpleName == "CertPathValidatorException"
    }

    private suspend fun fetchText(url: String): String =
        fetchBytes(url).decodeToString()

    private suspend fun fetchBytes(url: String): ByteArray =
        httpClient.get(url) {
            header(HttpHeaders.UserAgent, USER_AGENT)
        }.body()

    /**
     * 从通知列表页 HTML 中查找标题含「考试安排表」的 `<a>` 链接，并取日期最新的一条。
     */
    internal fun findLatestExamArticleHref(listHtml: String): String? {
        data class ArticleCandidate(val href: String, val date: String)

        val candidates = mutableListOf<ArticleCandidate>()
        ANCHOR_REGEX.findAll(listHtml).forEach { match ->
            val attrs = match.groupValues[1]
            val href = HREF_REGEX.find(attrs)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@forEach
            val rawText = JwcExamParser.unescapeXml(
                match.groupValues[2].replace(HTML_TAG_REGEX, " ")
            ).trim()
            val titleAttr = TITLE_ATTR_REGEX.find(attrs)?.groupValues?.get(1)?.let(JwcExamParser::unescapeXml).orEmpty()

            if (!rawText.contains("考试安排表") && !titleAttr.contains("考试安排表")) {
                return@forEach
            }

            val dateFromText = DATE_REGEX.findAll(rawText).lastOrNull()?.value
            val dateFromHref = HREF_DATE_REGEX.find(href)?.let { m ->
                "${m.groupValues[1]}-${m.groupValues[2]}-${m.groupValues[3]}"
            }
            val date = dateFromText ?: dateFromHref ?: ""
            candidates.add(ArticleCandidate(href = href, date = date))
        }

        return candidates.maxByOrNull { it.date }?.href
    }

    /**
     * 提取文章页中所有 `.xlsx` 附件链接并转为绝对 URL。
     */
    internal fun extractXlsxUrls(articleHtml: String, articleUrl: String): List<String> {
        return XLSX_LINK_REGEX.findAll(articleHtml)
            .map { match -> resolveUrl(articleUrl, JwcExamParser.unescapeXml(match.groupValues[1].trim())) }
            .distinct()
            .toList()
    }

    /**
     * 按表头映射提取考试条目；若表格含班级列且 [normalizedClassCode] 非空则按班级过滤，
     * 若表格不含班级列或 [normalizedClassCode] 为空则不过滤并返回该表全部有效行。
     *
     * 教务处各表表头不统一：班级列可能是「班级名称」或「教学班组成」（新格式中可能不存在），
     * 教室列可能是「教室名称」或「考试教室」，这里都做兼容。
     */
    internal fun parseTableForClass(
        rows: List<List<String>>,
        normalizedClassCode: String
    ): List<ExamImportItem> = parseTableWithMeta(rows, normalizedClassCode).items

    private fun parseTableWithMeta(
        rows: List<List<String>>,
        normalizedClassCode: String
    ): ParsedTableResult {
        val headerIndex = rows.indexOfFirst { row ->
            val headers = row.map(::normalizeHeader).toSet()
            "课程名称" in headers && "考试时间" in headers
        }
        if (headerIndex < 0) return ParsedTableResult(emptyList(), hasClassColumn = false)

        val headerRow = rows[headerIndex]
        val colMap = mutableMapOf<String, Int>()
        headerRow.forEachIndexed { index, raw ->
            val key = normalizeHeader(raw)
            if (key.isNotEmpty() && key !in colMap) {
                colMap[key] = index
            }
        }

        val campusCol = colMap["校区"]
        val courseCodeCol = colMap["课程代码"]
        val courseCol = colMap["课程名称"] ?: return ParsedTableResult(emptyList(), hasClassColumn = false)
        val collegeCol = colMap["开课学院"]
        val classCol = colMap["班级名称"] ?: colMap["教学班组成"]
        val hasClassColumn = classCol != null
        val studentsCol = colMap["人数"]
        val studentCollegesCol = colMap["学生学院"] ?: colMap["学生所在学院"]
        val teacherCol = colMap["任课教师"]
        val timeCol = colMap["考试时间"] ?: return ParsedTableResult(emptyList(), hasClassColumn = hasClassColumn)
        val locationCol = colMap["考试教室"] ?: colMap["教室名称"]
        val sourceKind = when {
            "教学班组成" in colMap -> "teaching"
            "学生所在学院" in colMap -> "school"
            else -> "college"
        }

        val shouldFilterByClass = classCol != null && normalizedClassCode.isNotEmpty()
        val initialCapacity = if (shouldFilterByClass) {
            16
        } else {
            (rows.size - headerIndex - 1).coerceAtLeast(0)
        }
        val results = ArrayList<ExamImportItem>(initialCapacity)

        for (rowIdx in (headerIndex + 1) until rows.size) {
            val row = rows[rowIdx]
            val classTokens = if (classCol != null) {
                val classRaw = row.getOrNull(classCol).orEmpty()
                classRaw.split(',', '，', '、')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            } else {
                emptyList()
            }
            if (shouldFilterByClass) {
                val classMatched = classTokens.any { token -> matchesClassCode(token, normalizedClassCode) }
                if (!classMatched) continue
            }

            val courseName = row.getOrNull(courseCol)?.trim().orEmpty()
            if (courseName.isEmpty()) continue

            val parsedTime = parseExamTime(row.getOrNull(timeCol).orEmpty()) ?: continue

            results.add(
                ExamImportItem(
                    courseName = courseName,
                    date = parsedTime.date,
                    startTime = parsedTime.startTime,
                    endTime = parsedTime.endTime,
                    location = locationCol?.let { row.getOrNull(it)?.trim()?.takeIf(String::isNotEmpty) },
                    teacher = teacherCol?.let { formatTeacher(row.getOrNull(it)) },
                    campus = campusCol?.let { row.getOrNull(it)?.trim()?.takeIf(String::isNotEmpty) },
                    courseCode = courseCodeCol?.let { row.getOrNull(it)?.trim()?.takeIf(String::isNotEmpty) },
                    college = collegeCol?.let { row.getOrNull(it)?.trim()?.takeIf(String::isNotEmpty) },
                    students = studentsCol?.let { row.getOrNull(it)?.trim()?.toIntOrNull() },
                    studentColleges = studentCollegesCol?.let { row.getOrNull(it)?.trim()?.takeIf(String::isNotEmpty) },
                    classCodes = classTokens,
                    sourceKind = sourceKind,
                    matchState = ExamMatchState.Unknown
                )
            )
        }
        return ParsedTableResult(items = results, hasClassColumn = hasClassColumn)
    }

    private fun resolveUrl(baseUrl: String, href: String): String {
        val trimmed = href.trim()
        return when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "$HOST$trimmed"
            else -> "${baseUrl.substringBeforeLast('/')}/$trimmed"
        }
    }

    private fun normalizeHeader(value: String): String =
        value.filterNot { it.isWhitespace() }

    private fun normalizeCode(value: String): String =
        value.filterNot { it.isWhitespace() }.uppercase()

    /**
     * 匹配精确班级代码或带方向/重修后缀的分组标记（如 `B230603(CW)`）。
     */
    private fun matchesClassCode(token: String, normalizedCode: String): Boolean {
        val normalizedToken = normalizeCode(token)
        return normalizedToken == normalizedCode || normalizedToken.startsWith("$normalizedCode(")
    }

    /**
     * 解析 `2027-01-05(10:25-12:15)` 形式的考试时间。
     */
    private fun parseExamTime(raw: String): ParsedExamTime? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        val match = EXAM_TIME_REGEX.find(trimmed)
        if (match != null) {
            return ParsedExamTime(
                date = match.groupValues[1],
                startTime = padHour(match.groupValues[2]),
                endTime = padHour(match.groupValues[3])
            )
        }

        val dateOnly = DATE_REGEX.find(trimmed)?.value ?: return null
        return ParsedExamTime(date = dateOnly, startTime = null, endTime = null)
    }

    private fun padHour(hhmm: String): String {
        val colon = hhmm.indexOf(':')
        if (colon == 1) return "0$hhmm"
        return hhmm
    }

    /**
     * 教务处表格教师列格式为 `工号/姓名,工号/姓名`，提取姓名并用 `" / "` 连接。
     */
    private fun formatTeacher(raw: String?): String? {
        val names = raw
            ?.split(',', '，', '、')
            ?.map { it.substringAfter('/', it).trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        return names.takeIf { it.isNotEmpty() }?.joinToString(" / ")
    }

    private data class ParsedExamTime(
        val date: String,
        val startTime: String?,
        val endTime: String?
    )
}
