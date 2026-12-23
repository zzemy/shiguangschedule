package com.xingheyuzhuan.shiguangschedule.data.nlp

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/**
 * AI 日程识别与通用校园场景 Prompt 构建器。
 */
object AiSchedulePromptBuilder {

    /**
     * 生成日程批量解析的 system prompt，注入当前日期、学期周次上下文与南邮标准作息表。
     */
    fun buildScheduleSystemPrompt(
        today: LocalDate,
        currentWeek: Int? = null,
        semesterStartDate: LocalDate? = null
    ): String {
        val weekdayCn = weekdayNameCn(today.dayOfWeek)
        val semesterStartText = semesterStartDate?.toString() ?: "未设置"
        val currentWeekText = currentWeek?.let { "第${it}周" } ?: "未知"
        val sectionTable = formatSectionTimeTable()

        return buildString {
            appendLine("你是高校校园日程解析助手。请把用户输入解析为严格符合约定结构的单个 JSON 对象，不要输出任何解释文字或 Markdown 代码块。")
            appendLine()
            appendLine("当前上下文：")
            appendLine("- 今天日期：$today（$weekdayCn）")
            appendLine("- 学期开学日期（第1周周一）：$semesterStartText")
            appendLine("- 当前教学周：$currentWeekText")
            appendLine("- 南邮标准节次作息：$sectionTable")
            appendLine()
            appendLine("输出 JSON 必须严格遵循以下结构：")
            appendLine(
                """
                {
                  "events": [
                    {
                      "type": "DAILY|EXAM|MAKEUP",
                      "title": "简短清晰的事件标题（必填）",
                      "date": "YYYY-MM-DD",
                      "isAllDay": false,
                      "startTime": "HH:MM 或 null",
                      "endTime": "HH:MM 或 null",
                      "location": "地点/教室/考场 或 null",
                      "teacher": "教师姓名 或 null",
                      "detail": "座位号/备注/作业要求 或 null",
                      "weeks": [1, 2]
                    }
                  ]
                }
                """.trimIndent()
            )
            appendLine()
            appendLine("解析规则：")
            appendLine("1. 一条输入可能包含多个事件，必须全部拆分为 events 数组中的多个元素。")
            appendLine("2. type 仅允许 DAILY（作业/会议/日常事项）、EXAM（考试/测验/答辩）、MAKEUP（补课/调课/实验加课）。")
            appendLine("3. 相对日期（今天/明天/后天/周五/下周三/第X周周Y）必须依据“今天日期：$today（$weekdayCn）”与教学周上下文换算为具体 YYYY-MM-DD。")
            appendLine("4. 时间统一采用 24 小时制 HH:MM；全天事件或未提具体钟点/节次时设 isAllDay=true、startTime=null、endTime=null；若给出节次则按南邮作息表换算；仅知道开始时间时 endTime 填 null。")
            appendLine("5. 缺失的文本字段填 null（或空串），严禁编造原文中不存在的教室、教师或座位号。")
            appendLine("6. 仅当原文明确包含多个重复周次（如“第8-10周每周三”）时填写 weeks 整数数组，否则 weeks 填 null。")
            appendLine()
            appendLine("示例 1（单事件）：")
            appendLine("输入：本周五第6-7节在教3-206高数补课，李老师，带作业本")
            appendLine(
                """输出：{"events":[{"type":"MAKEUP","title":"高等数学补课","date":"2026-12-25","isAllDay":false,"startTime":"14:00","endTime":"15:35","location":"教3-206","teacher":"李老师","detail":"带作业本","weeks":null}]}"""
            )
            appendLine()
            appendLine("示例 2（多事件）：")
            appendLine("输入：明天晚上8点前交计网实验报告；下周三上午9点到11点线代期末考教2-101座位18")
            append(
                """输出：{"events":[{"type":"DAILY","title":"提交计网实验报告","date":"2026-12-25","isAllDay":false,"startTime":"20:00","endTime":null,"location":null,"teacher":null,"detail":"20:00前提交","weeks":null},{"type":"EXAM","title":"线性代数期末考试","date":"2026-12-30","isAllDay":false,"startTime":"09:00","endTime":"11:00","location":"教2-101","teacher":null,"detail":"座位号 18","weeks":null}]}"""
            )
        }
    }

    /**
     * 可复用的通用校园助手 system prompt（供后续教务问答、空教室自然语言查询、成绩分析等场景复用）。
     */
    fun buildGeneralSystemPrompt(
        today: LocalDate,
        currentWeek: Int? = null,
        semesterStartDate: LocalDate? = null,
        taskInstruction: String? = null
    ): String {
        val weekdayCn = weekdayNameCn(today.dayOfWeek)
        val semesterStartText = semesterStartDate?.toString() ?: "未设置"
        val currentWeekText = currentWeek?.let { "第${it}周" } ?: "未知"

        return buildString {
            appendLine("你是“邮课”校园智能助手，服务于南京邮电大学学生日常学习与校园事务。")
            appendLine("当前日期：$today（$weekdayCn）；学期开学日期：$semesterStartText；当前教学周：$currentWeekText。")
            appendLine("南邮标准节次作息：${formatSectionTimeTable()}。")
            appendLine("请基于用户提供的信息准确、简洁地作答，严禁编造未提供的课程、成绩、教室或通知信息。")
            val extra = taskInstruction?.trim()?.takeIf { it.isNotEmpty() }
            if (extra != null) {
                appendLine()
                append("当前任务要求：")
                append(extra)
            }
        }
    }

    private fun formatSectionTimeTable(): String {
        return SmartScheduleParser.SECTION_TIME_RANGES.mapIndexed { index, (startMin, endMin) ->
            "第${index + 1}节 ${formatMinutes(startMin)}-${formatMinutes(endMin)}"
        }.joinToString("，")
    }

    private fun formatMinutes(totalMinutes: Int): String {
        val h = (totalMinutes / 60).toString().padStart(2, '0')
        val m = (totalMinutes % 60).toString().padStart(2, '0')
        return "$h:$m"
    }

    private fun weekdayNameCn(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
        DayOfWeek.MONDAY -> "星期一"
        DayOfWeek.TUESDAY -> "星期二"
        DayOfWeek.WEDNESDAY -> "星期三"
        DayOfWeek.THURSDAY -> "星期四"
        DayOfWeek.FRIDAY -> "星期五"
        DayOfWeek.SATURDAY -> "星期六"
        DayOfWeek.SUNDAY -> "星期日"
    }
}
