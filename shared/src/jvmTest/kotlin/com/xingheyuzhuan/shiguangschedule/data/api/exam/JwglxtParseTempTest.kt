package com.xingheyuzhuan.shiguangschedule.data.api.exam

import kotlinx.coroutines.runBlocking
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import javax.crypto.Cipher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

class JwglxtParseTempTest {

    @Test
    fun parseExamsJson_mapsTwoItemsWithBothKssjFormats() {
        val mockJson = """
            {
              "totalResult": 2,
              "items": [
                {
                  "kcmc": "高等数学A(上)",
                  "kssj": "2026-12-16(13:30-15:20)",
                  "cdmc": "仙林教2-101",
                  "jsxx": "20230005/韩磊",
                  "ksmc": "2026-2027-1期末考试",
                  "kch": "B120010",
                  "cdxqmc": "仙林"
                },
                {
                  "kcmc": "大学英语(一)",
                  "kssj": "2026-12-20 8:30-10:20",
                  "cdmc": "仙林教3-205",
                  "jsxx": "20130067/龙翔",
                  "kch": "B050020"
                }
              ]
            }
        """.trimIndent()

        val client = JwglxtClient()
        val items = client.parseExamsJson(mockJson)

        assertEquals(2, items.size)

        val first = items[0]
        assertEquals("高等数学A(上)", first.courseName)
        assertEquals("2026-12-16", first.date)
        assertEquals("13:30", first.startTime)
        assertEquals("15:20", first.endTime)
        assertEquals("仙林教2-101", first.location)
        assertEquals("韩磊", first.teacher)
        assertEquals("2026-2027-1期末考试", first.note)
        assertEquals("仙林", first.campus)
        assertEquals("B120010", first.courseCode)
        assertEquals("jwglxt", first.sourceKind)
        assertEquals(ExamMatchState.Matched, first.matchState)

        val second = items[1]
        assertEquals("大学英语(一)", second.courseName)
        assertEquals("2026-12-20", second.date)
        assertEquals("08:30", second.startTime)
        assertEquals("10:20", second.endTime)
        assertEquals("仙林教3-205", second.location)
        assertEquals("龙翔", second.teacher)
        assertNull(second.note)
        assertEquals("B050020", second.courseCode)
        assertEquals("jwglxt", second.sourceKind)
        assertEquals(ExamMatchState.Matched, second.matchState)
    }

    @Test
    fun parseExamsJson_supportsFallbackFieldNames() {
        val mockJson = """
            {
              "rows": [
                {
                  "kc": "数据结构",
                  "ksrq": "2027-01-05（09:00-11:00）",
                  "ksdd": "教4-302",
                  "rkjs": "王教授",
                  "kczwh": "05",
                  "kcdm": "B080030"
                }
              ]
            }
        """.trimIndent()

        val client = JwglxtClient()
        val items = client.parseExamsJson(mockJson)

        assertEquals(1, items.size)
        assertEquals("数据结构", items[0].courseName)
        assertEquals("2027-01-05", items[0].date)
        assertEquals("09:00", items[0].startTime)
        assertEquals("11:00", items[0].endTime)
        assertEquals("教4-302", items[0].location)
        assertEquals("王教授", items[0].teacher)
        assertEquals("座位号 05", items[0].note)
        assertEquals("B080030", items[0].courseCode)
        assertEquals("jwglxt", items[0].sourceKind)
        assertEquals(ExamMatchState.Matched, items[0].matchState)
    }

    @Test
    fun calculateSemesterParams_handlesAllMonths() {
        val client = JwglxtClient()
        assertEquals("2026" to "3", client.calculateSemesterParams(2026, 9))
        assertEquals("2026" to "3", client.calculateSemesterParams(2026, 12))
        assertEquals("2026" to "3", client.calculateSemesterParams(2027, 1))
        assertEquals("2026" to "12", client.calculateSemesterParams(2027, 2))
        assertEquals("2026" to "12", client.calculateSemesterParams(2027, 8))
    }

    @Test
    fun rsaEncryptPassword_roundTripsWithGeneratedKeyPair() {
        val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(1024) }.generateKeyPair()
        val pub = keyPair.public as RSAPublicKey
        // 去掉 BigInteger.toByteArray() 可能的前导符号 0 字节以模拟服务端无符号编码
        val modulusBytes = pub.modulus.toByteArray().let { bytes ->
            if (bytes.size > 1 && bytes[0] == 0.toByte()) bytes.copyOfRange(1, bytes.size) else bytes
        }
        val exponentBytes = pub.publicExponent.toByteArray()
        val encoder = Base64.getEncoder()

        val encryptedBase64 = rsaEncryptPassword(
            password = "TestPassword123!",
            modulusBase64 = encoder.encodeToString(modulusBytes),
            exponentBase64 = encoder.encodeToString(exponentBytes)
        )

        val decryptCipher = Cipher.getInstance("RSA/ECB/PKCS1Padding").apply {
            init(Cipher.DECRYPT_MODE, keyPair.private)
        }
        val decrypted = decryptCipher.doFinal(Base64.getDecoder().decode(encryptedBase64)).toString(Charsets.UTF_8)
        assertEquals("TestPassword123!", decrypted)
    }

    @Test
    fun fetchPersonalExams_whenNotLoggedIn_throwsExamSyncException() = runBlocking {
        val client = JwglxtClient()
        assertFalse(client.isLoggedIn())
        val ex = assertFailsWith<ExamSyncException> {
            client.fetchPersonalExams()
        }
        assertEquals("请先登录教务系统", ex.message)
    }

    @Test
    fun fetchGradesForSemesters_continuesOnSingleSemesterFailureAndRecordsDiagnostics() = runBlocking {
        val client = JwglxtClient()
        val semesters = listOf(
            "2025" to "12",
            "2024" to "3",
            "2024" to "12"
        )
        val (grades, results) = client.fetchGradesForSemesters(
            semesters = semesters,
            isSessionStillValid = { true }
        ) { xnm, xqm ->
            when (xnm to xqm) {
                "2025" to "12" -> listOf(
                    GradeItem(
                        courseName = "编译原理",
                        credit = 3.5f,
                        gpa = 4.0f,
                        academicYear = "2025-2026",
                        semester = "2",
                        semesterKey = "2025-2026-2"
                    )
                )
                "2024" to "3" -> throw ExamSyncException("网络超时")
                "2024" to "12" -> listOf(
                    GradeItem(
                        courseName = "线性代数",
                        credit = 2.5f,
                        gpa = 3.5f,
                        academicYear = "2024-2025",
                        semester = "2",
                        semesterKey = "2024-2025-2"
                    )
                )
                else -> emptyList()
            }
        }

        assertEquals(listOf("编译原理", "线性代数"), grades.map { it.courseName })
        assertEquals(3, results.size)
        assertEquals(
            GradeSemesterResult(xnm = "2025", xqm = "12", label = "2025-2026 第2学期", count = 1, error = null),
            results[0]
        )
        assertEquals(
            GradeSemesterResult(xnm = "2024", xqm = "3", label = "2024-2025 第1学期", count = 0, error = "网络超时"),
            results[1]
        )
        assertEquals(
            GradeSemesterResult(xnm = "2024", xqm = "12", label = "2024-2025 第2学期", count = 1, error = null),
            results[2]
        )
    }

    @Test
    fun fetchGradesForSemesters_abortsWhenSessionBecomesInvalid() = runBlocking {
        val client = JwglxtClient()
        var sessionValid = true
        var calls = 0

        val ex = assertFailsWith<ExamSyncException> {
            client.fetchGradesForSemesters(
                semesters = listOf("2025" to "12", "2025" to "3"),
                isSessionStillValid = { sessionValid }
            ) { _, _ ->
                calls++
                sessionValid = false
                throw ExamSyncException("教务系统会话已过期，请重新登录")
            }
        }

        assertEquals("教务系统会话已过期，请重新登录", ex.message)
        assertEquals(1, calls)
    }
}
