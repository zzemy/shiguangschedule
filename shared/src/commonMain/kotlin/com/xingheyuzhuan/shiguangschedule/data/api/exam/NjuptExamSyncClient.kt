package com.xingheyuzhuan.shiguangschedule.data.api.exam

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.core.annotation.Single

/**
 * 南邮 StuDev 班级在线考试数据接口异常。
 */
class ExamSyncException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * 南邮 StuDev 班级在线考试同步客户端。
 *
 * 数据域：`https://data.studev.cn`（旧域 `studev.hicancan.top` 已 301 跳转）。
 *
 * 数据链路：
 * 1. `GET {HOST}/campus-pointer-v5.json` 获取版本指针，返回 `base`（如 `/data/v5-r20261212231203562`）、
 *    `exams`（服务端学期，如 `2026-2027-1`）、`teaching` 等字段；旧的 `/pwa-release.json`
 *    已返回 SPA 的 HTML，不再可用；
 * 2. `GET {base}/exams/{exams}/index.json` 获取班级索引，形如
 *    `{"classes":[...],"sources":[...],"checked":...,"history":[...]}`；
 * 3. 按班级代码匹配 `classes` 中的条目后，读取 `GET {base}/exams/{exams}/classes/{entry}.json`，
 *    形如 `{"exams":[...],"changes":[...]}`，取其中的考试明细。
 *
 * 考试字段包括 `kind`、`subtype`、`classes`、`course{code,name}`、`teacher`、`campus`、
 * `location`、`room`、`date`、`start`、`end`、`students`、`note`、`source`、`id`；
 * 未使用的字段依赖 `ignoreUnknownKeys` 忽略。
 */
@Single
class NjuptExamSyncClient(
    private val httpClient: HttpClient = defaultHttpClient
) {

    companion object {
        private const val HOST = "https://data.studev.cn"

        val defaultHttpClient by lazy {
            HttpClient {
                expectSuccess = true
                install(ContentNegotiation) {
                    json(Json {
                        ignoreUnknownKeys = true
                        coerceInputValues = true
                    })
                }
            }
        }
    }

    /**
     * 按班级代码查询考试安排。
     *
     * @param classCode 班级代码（如 B241505），匹配时忽略大小写与空白字符。
     * @throws ExamSyncException 参数为空、网络异常、数据异常或未找到班级时抛出。
     */
    suspend fun fetchExams(classCode: String): List<ExamImportItem> = withContext(Dispatchers.IO) {
        val normalizedCode = normalizeCode(classCode)
        if (normalizedCode.isEmpty()) throw ExamSyncException("请输入班级代码")

        try {
            val release = httpClient.get("$HOST/campus-pointer-v5.json").body<ReleaseManifest>()
            val base = release.base.trim().trimEnd('/')
            val term = release.exams.trim()
            if (base.isEmpty() || term.isEmpty()) {
                throw ExamSyncException("考试服务数据异常，请稍后重试")
            }

            val index = httpClient
                .get("$HOST$base/exams/$term/index.json")
                .body<ExamsIndex>()

            val classEntry = index.classes.firstOrNull { entry ->
                entry.split(',').any { token -> matchesClassCode(token, normalizedCode) }
            } ?: throw ExamSyncException("未找到班级 $normalizedCode 的考试安排，请检查班级代码")

            val detail = httpClient
                .get("$HOST$base/exams/$term/classes/$classEntry.json")
                .body<ClassExamsResponse>()

            detail.exams
                .mapNotNull { it.toImportItem() }
                .sortedWith(compareBy<ExamImportItem> { it.date }.thenBy { it.startTime ?: "99:99" })
        } catch (e: CancellationException) {
            throw e
        } catch (e: ExamSyncException) {
            throw e
        } catch (e: Exception) {
            throw ExamSyncException("考试服务连接失败，请检查网络后重试", e)
        }
    }

    private fun normalizeCode(value: String): String =
        value.filterNot { it.isWhitespace() }.uppercase()

    /**
     * 支持精确匹配，以及带方向/校区后缀的分组标记，如 `B230601(GF)`。
     */
    private fun matchesClassCode(token: String, normalizedCode: String): Boolean {
        val normalizedToken = normalizeCode(token)
        return normalizedToken == normalizedCode || normalizedToken.startsWith("$normalizedCode(")
    }

    private fun RemoteExam.toImportItem(): ExamImportItem? {
        val courseName = course?.name?.trim().orEmpty()
        val dateValue = date.trim()
        if (courseName.isEmpty() || dateValue.isEmpty()) return null

        val roomName = location?.trim()?.takeIf { it.isNotEmpty() }
            ?: room?.trim()?.substringAfterLast('/')?.trim()?.takeIf { it.isNotEmpty() }

        return ExamImportItem(
            courseName = courseName,
            date = dateValue,
            startTime = start?.trim()?.takeIf { it.isNotEmpty() },
            endTime = end?.trim()?.takeIf { it.isNotEmpty() },
            location = roomName,
            teacher = formatTeacher(teacher),
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            campus = campus?.trim()?.takeIf { it.isNotEmpty() }
        )
    }

    /**
     * 服务端教师字段存在两种格式：
     * - 新格式用中文顿号分隔姓名，如 `李欣2、王永进`；
     * - 旧格式用半角逗号分隔 `工号/姓名`，如 `123456/张三,654321/李四`。
     * 展示时仅保留姓名，并用 ` / ` 连接。
     */
    private fun formatTeacher(raw: String?): String? {
        val names = raw
            ?.split('、', ',')
            ?.map { it.substringAfter('/', it).trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        return names.takeIf { it.isNotEmpty() }?.joinToString(" / ")
    }
}

@Serializable
private data class ReleaseManifest(
    val base: String = "",
    val exams: String = ""
)

@Serializable
private data class ExamsIndex(
    val classes: List<String> = emptyList()
)

@Serializable
private data class ClassExamsResponse(
    val exams: List<RemoteExam> = emptyList()
)

@Serializable
private data class RemoteExam(
    val course: RemoteCourse? = null,
    val teacher: String? = null,
    val campus: String? = null,
    val location: String? = null,
    val room: String? = null,
    val date: String = "",
    val start: String? = null,
    val end: String? = null,
    val note: String? = null
)

@Serializable
private data class RemoteCourse(
    val name: String = ""
)