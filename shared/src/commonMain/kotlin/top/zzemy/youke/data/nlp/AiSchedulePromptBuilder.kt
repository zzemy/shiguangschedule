package top.zzemy.youke.data.nlp

import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent
import top.zzemy.youke.data.db.main.TimeSlot
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number

/**
 * AI 日程识别与通用校园场景 Prompt 构建器。
 */
object AiSchedulePromptBuilder {

    /**
     * 生成日程与课程变更批量解析的 system prompt，注入当前日期、学期周次上下文、南邮标准作息表以及当前课表课程列表。
     */
    fun buildScheduleSystemPrompt(
        today: LocalDate,
        currentWeek: Int? = null,
        semesterStartDate: LocalDate? = null,
        courses: List<CourseWithWeeks> = emptyList(),
        upcomingExams: List<ScheduleEvent> = emptyList()
    ): String {
        val weekdayCn = weekdayNameCn(today.dayOfWeek)
        val semesterStartText = semesterStartDate?.toString() ?: "未设置"
        val currentWeekText = currentWeek?.let { week ->
            val parity = if (week % 2 == 1) "单周" else "双周"
            "第${week}周（$parity）"
        } ?: "未知（未配置开学日期或不在学期周次内）"
        val sectionTable = formatSectionTimeTable()
        val coursesText = formatCoursesContext(courses)
        val examsText = formatUpcomingExamsContext(upcomingExams)
        val dTomorrow = today.plusDays(1)
        val dThisFriday = today.plusDays(((5 - today.dayOfWeek.isoDayNumber) + 7) % 7)
        val daysUntilNextWeekMonday = 8 - today.dayOfWeek.isoDayNumber
        val dNextWednesday = today.plusDays(daysUntilNextWeekMonday + 2)
        val dWeek17Friday = AiScheduleEventConverter.resolveWeekDate(
            targetWeek = 17,
            targetWeekday = 5,
            today = today,
            semesterStartDate = semesterStartDate,
            currentWeek = currentWeek
        ) ?: dThisFriday.plusDays(7)
        val nextWeekNumText = currentWeek?.let { "第${it + 1}周" } ?: "下一周"
        val currentWeekExampleText = currentWeek?.let { "第${it}周" } ?: "当前周"

        return buildString {
            appendLine("你是高校校园日程与课表变更解析助手。请把用户输入解析为严格符合约定结构的单个 JSON 对象，不要输出任何解释文字或 Markdown 代码块。")
            appendLine()
            appendLine("当前上下文：")
            appendLine("- 今天日期：$today（$weekdayCn）")
            appendLine("- 学期开学日期（第1周周一）：$semesterStartText")
            appendLine("- 当前教学周：$currentWeekText")
            appendLine("- 南邮标准节次作息：$sectionTable")
            appendLine("- 当前课表课程列表（用于匹配调课/停课/补课/改教室/新增/删课）：")
            appendLine(coursesText)
            appendLine("- 当前已导入考试列表（用于匹配改考试/取消考试）：")
            appendLine(examsText)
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
                  ],
                  "courseChanges": [
                    {
                      "action": "RESCHEDULE|CANCEL|ADD|CHANGE_LOCATION|ADD_COURSE|DELETE_COURSE|EXAM_CHANGE",
                      "courseName": "课程名称或考试名称（优先使用上方课表/考试列表中的准确名称）",
                      "fromWeek": 16,
                      "fromDay": 4,
                      "fromStartSection": 3,
                      "fromEndSection": 4,
                      "toWeek": 17,
                      "toDay": 5,
                      "toStartSection": 10,
                      "toEndSection": 11,
                      "weeks": [1, 2],
                      "weeksText": "1-16单周 或 null",
                      "customStartTime": "HH:MM 或 null",
                      "customEndTime": "HH:MM 或 null",
                      "location": "地点/教室/考场 或 null",
                      "teacher": "教师姓名 或 null",
                      "reason": "变更原因或备注 或 null",
                      "examCancel": false,
                      "fromDate": "YYYY-MM-DD 或 null",
                      "fromStartTime": "HH:MM 或 null",
                      "fromEndTime": "HH:MM 或 null",
                      "fromLocation": "原考场 或 null",
                      "toDate": "YYYY-MM-DD 或 null",
                      "toStartTime": "HH:MM 或 null",
                      "toEndTime": "HH:MM 或 null",
                      "newTitle": "新考试标题 或 null"
                    }
                  ]
                }
                """.trimIndent()
            )
            appendLine()
            appendLine("解析规则：")
            appendLine("1. 一条输入可能同时包含多个事件或课程变更，必须分别放入 events 和 courseChanges 数组；若某类没有内容，对应数组返回 []，严禁编造。")
            appendLine("2. events.type 仅允许 DAILY（作业/会议/日常事项）、EXAM（考试/测验/答辩）、MAKEUP（补课/调课/实验加课）。")
            appendLine("3. 日期换算优先级（极其重要）：")
            appendLine("   - 若原文出现明确公历日期（如 `YYYY-MM-DD`、`12月30日`、`12.30`、`下周三（12月30日）`），必须直接以该明确日期为准填入 date，优先于周次或相对周换算；严禁用今天日期或当前教学周覆盖原文已写明的公历日期。")
            appendLine("   - 若无明确公历日期但明确写出教学周次（如“本周（16周）…调整到下周（17周）周五”），必须以写出的周次为准换算，绝不能用“今天/明天”去猜。")
            appendLine("   - 若只有相对日期（今天/明天/后天/本周五/下周三），必须依据“今天日期：$today（$weekdayCn）”与当前教学周正确换算（以下周周一为下周起点：例如今天是 $today（$weekdayCn，$currentWeekExampleText），则“下周三”是 $dNextWednesday（$nextWeekNumText），绝不是本周三或 $currentWeekExampleText 的周三）。")
            appendLine("4. 时间统一采用 24 小时制 HH:MM；全天事件或未提具体钟点/节次时设 isAllDay=true、startTime=null、endTime=null；若给出节次则按南邮作息表换算；仅知道开始时间时 endTime 填 null。")
            appendLine("5. 缺失的文本字段填 null（或空串），严禁编造原文中不存在的教室、教师或座位号。")
            appendLine("6. weeks 规则：只有“周期性重复/持续多周”的事项（如“第8-10周每周三”“连续3周”）才填写 weeks 整数数组；任何一次性考试（EXAM）、一次性补课（MAKEUP）或一次性日程（DAILY），weeks 必须填 null，严禁填入 [当前周]，也不要在 detail 备注里自行附加“第X周”。")
            appendLine("7. 没有任何日期、周次、星期或时间线索的作业/通知/提醒（如“请完成作业2”“与小组成员讨论大作业”）不要生成 events，绝不可以用今天日期填成全天日程。")
            appendLine("8. 节次时间必须严格按上面的南邮作息表换算，禁止凭印象估时间（例如下午10-11节是 18:30-20:10，3-4节是 09:50-11:25，上午3-4节=09:50-11:25）。")
            appendLine("9. 地点若写成“教4－415”等全角横线，统一规范为半角“教4-415”。")
            appendLine("10. courseChanges 规则：")
            appendLine("    - action 仅允许 RESCHEDULE（调课）、CANCEL（停某几周/单周停课）、ADD（单周补课/加课）、CHANGE_LOCATION（改教室）、ADD_COURSE（新增多周常规课程）、DELETE_COURSE（删除整门课程）、EXAM_CHANGE（修改或取消已导入考试）；周次/星期（1=周一..7=周日）/节次均用整数 int，未涉及填 null。")
            appendLine("    - RESCHEDULE：同时出现原时间与调整后时间时，“调整到/调到/改到/移至”之后的部分填 toWeek/toDay/toStartSection/toEndSection，之前的部分填 from*。")
            appendLine("    - CANCEL / CHANGE_LOCATION：把要停课或改教室的周次、星期、节次填入 fromWeek/fromDay/fromStartSection/fromEndSection，to* 填 null；CHANGE_LOCATION 把新教室填入 location。")
            appendLine("    - ADD：单周补课/临时加课，把周次、星期、节次填入 toWeek/toDay/toStartSection/toEndSection，from* 填 null。")
            appendLine("    - ADD_COURSE：新增常规多周课程（如“每周三3-4节加一门人工智能导论，1-16周，教2-101，龙显忠”）。把星期、节次填入 toDay/toStartSection/toEndSection（或 customStartTime/customEndTime），周次填入 weeks（整数数组如 [1,2,...,16]）或 weeksText（如 \"1-16单周\"），地点/教师填入 location/teacher；若原文未明确周次，weeks 与 weeksText 必须填 null，绝不可猜测。")
            appendLine("    - DELETE_COURSE：删除整门课程（所有周次，如“把计算机图形学从课表里删掉”），只需填 courseName，其他时间字段填 null；不要与单周停课 CANCEL 混淆。")
            appendLine("    - EXAM_CHANGE：仅当原文明确出现修改、调整、改期、移到、换到、延期、取消、删除或停考「已导入的本地考试」的动词意图时才输出 EXAM_CHANGE。若原文只是陈述一场考试的时间、地点、座位号、科目名等新考试信息（无修改/取消动词），绝不要因为包含“考试”字样就输出 EXAM_CHANGE，必须在 events 中输出 type=\"EXAM\" 的新建事件且 courseChanges 返回 []。明确修改/取消已导入考试时，courseName 填考试课程名；取消设 examCancel=true，修改设 examCancel=false，原线索填 fromDate/fromStartTime/fromLocation，新安排填 toDate/toStartTime/toEndTime/location/newTitle，且不要在 events 中重复生成 EXAM 事件。")
            appendLine("    - 当输入是针对课表课程的调课/停课/补课/改教室时，应写入 courseChanges；若能在课表中找到对应课程，不要在 events 中再重复生成同一调课的 MAKEUP 日程。")
            appendLine()
            appendLine("示例 1（单事件，无课程变更）：")
            appendLine("输入：本周五第6-7节在教3-206高数补课，李老师，带作业本")
            appendLine(
                """输出：{"events":[{"type":"MAKEUP","title":"高等数学补课","date":"$dThisFriday","isAllDay":false,"startTime":"13:45","endTime":"15:20","location":"教3-206","teacher":"李老师","detail":"带作业本","weeks":null}],"courseChanges":[]}"""
            )
            appendLine()
            appendLine("示例 2（多事件，无课程变更）：")
            appendLine("输入：明天晚上8点前交计网实验报告；下周三上午9点到11点线代期末考教2-101座位18")
            appendLine(
                """输出：{"events":[{"type":"DAILY","title":"提交计网实验报告","date":"$dTomorrow","isAllDay":false,"startTime":"20:00","endTime":null,"location":null,"teacher":null,"detail":"20:00前提交","weeks":null},{"type":"EXAM","title":"线性代数期末考试","date":"$dNextWednesday","isAllDay":false,"startTime":"09:00","endTime":"11:00","location":"教2-101","teacher":null,"detail":"座位号 18","weeks":null}],"courseChanges":[]}"""
            )
            appendLine()
            appendLine("示例 3（调课通知，纯周次换算 + 忽略无日期事项）：")
            appendLine("输入：本周（16周）周四上午3-4节的《计算机图形学》课调整到下周（17周）周五下午10-11节，上课地点不变（教4－415）；另外请完成作业2并讨论大作业")
            appendLine(
                """输出：{"events":[{"type":"MAKEUP","title":"计算机图形学调课","date":"$dWeek17Friday","isAllDay":false,"startTime":"18:30","endTime":"20:10","location":"教4-415","teacher":null,"detail":"原第16周周四3-4节调至第17周周五10-11节","weeks":null}],"courseChanges":[{"action":"RESCHEDULE","courseName":"计算机图形学","fromWeek":16,"fromDay":4,"fromStartSection":3,"fromEndSection":4,"toWeek":17,"toDay":5,"toStartSection":10,"toEndSection":11,"location":"教4-415","reason":null}]}"""
            )
            appendLine("（说明：若课表中已存在对应课程，客户端会优先以 courseChanges 应用到课表；原文没给日期线索的“完成作业2”“讨论大作业”不放进 events。）")
            appendLine()
            appendLine("示例 4（新考试信息，无修改/取消动词 → events EXAM，明确日期优先，weeks 必须为 null）：")
            appendLine("输入：12月30日12:00到13:15 地点：计算机学科楼204 座位号：50 C语言阶段考试")
            appendLine(
                """输出：{"events":[{"type":"EXAM","title":"C语言阶段考试","date":"2026-12-30","isAllDay":false,"startTime":"12:00","endTime":"13:15","location":"计算机学科楼204","teacher":null,"detail":"座位号：50","weeks":null}],"courseChanges":[]}"""
            )
            appendLine()
            val jan2Year = if (today.month.number == 12) today.year + 1 else today.year
            appendLine("示例 5（明确修改已有考试 → 输出 EXAM_CHANGE，events 为空）：")
            appendLine("输入：原定12月30日的计算机图形学考试改到1月2日上午9:00-11:00，地点教2-101")
            append(
                """输出：{"events":[],"courseChanges":[{"action":"EXAM_CHANGE","courseName":"计算机图形学","examCancel":false,"fromDate":"2026-12-30","fromStartTime":null,"fromEndTime":null,"fromLocation":null,"toDate":"$jan2Year-01-02","toStartTime":"09:00","toEndTime":"11:00","location":"教2-101","newTitle":null}]}"""
            )
        }
    }

    /**
     * 格式化当前课表课程摘要，供 AI 匹配课程名、教师、周次、星期、节次与地点。
     */
    internal fun formatCoursesContext(courses: List<CourseWithWeeks>): String {
        if (courses.isEmpty()) return "  （未提供当前课表课程）"
        return courses.joinToString("\n") { item ->
            val course = item.course
            val weekNumbers = item.weeks.map { it.weekNumber }.distinct().sorted()
            val weeksText = if (weekNumbers.isEmpty()) {
                "无周次"
            } else {
                AiScheduleEventConverter.formatWeeksSummary(weekNumbers)
            }
            val dayText = weekdayShortCn(course.day)
            val timeText = if (!course.isCustomTime && course.startSection != null && course.endSection != null) {
                "第${course.startSection}-${course.endSection}节"
            } else {
                "${course.customStartTime.orEmpty()}-${course.customEndTime.orEmpty()}".trim('-')
            }
            val teacherText = course.teacher.trim().takeIf { it.isNotEmpty() } ?: "未知教师"
            val locText = course.position.trim().takeIf { it.isNotEmpty() } ?: "未知地点"
            "  - ${course.name} | 教师:$teacherText | $dayText $timeText | $weeksText | 地点:$locText"
        }
    }

    /**
     * 生成“AI 助手”对话模式的 system prompt，注入当前日期/教学周、作息表、今日课程、未来约30天考试与当前课表上下文。
     * 严格排除任何学号、密码、Cookie 或 API Key 等敏感信息。
     */
    fun buildAssistantSystemPrompt(
        today: LocalDate,
        currentWeek: Int? = null,
        semesterStartDate: LocalDate? = null,
        courseTableName: String? = null,
        todayCourses: List<CourseWithWeeks> = emptyList(),
        upcomingExams: List<ScheduleEvent> = emptyList(),
        allCourses: List<CourseWithWeeks> = emptyList(),
        timeSlots: List<TimeSlot> = emptyList(),
        todayEvents: List<ScheduleEvent> = emptyList(),
        hasCourseTable: Boolean = true,
        isHoliday: Boolean = false,
        semesterTotalWeeks: Int? = null
    ): String {
        val weekdayCn = weekdayNameCn(today.dayOfWeek)
        val semesterStartText = semesterStartDate?.toString() ?: "未设置"
        val currentWeekText = when {
            currentWeek != null -> {
                val parity = if (currentWeek % 2 == 1) "单周" else "双周"
                val boundary = when {
                    currentWeek == 1 -> "，第1周"
                    semesterTotalWeeks != null && currentWeek == semesterTotalWeeks -> "，本学期最后一周（共${semesterTotalWeeks}周）"
                    semesterTotalWeeks != null -> "，共${semesterTotalWeeks}周"
                    else -> ""
                }
                "第${currentWeek}周（$parity$boundary）"
            }
            !hasCourseTable -> "未知（未选择课表）"
            semesterStartDate == null -> "未知（未设置开学日期）"
            today < semesterStartDate -> "未知（假期中，尚未开学）"
            semesterTotalWeeks != null -> "未知（当前日期已超出第1-${semesterTotalWeeks}周）"
            else -> "未知"
        }
        val tableNameText = if (!hasCourseTable) {
            "未配置课表"
        } else {
            courseTableName?.trim()?.takeIf { it.isNotEmpty() } ?: "当前课表"
        }
        val sectionTable = formatSectionTimeTable()
        val dedupEvents = deduplicateTodayEvents(todayCourses, todayEvents, timeSlots)
        val todayCoursesText = when {
            !hasCourseTable -> "  （当前尚未配置或选择课表，无法查询常规课程；如有补课/考试/日程请以今日事件列表为准）"
            isHoliday -> "  （今日为假期，常规课表课程停上；如今日有补课/考试/日程事件，仍以下方今日事件列表为准）"
            semesterStartDate == null || currentWeek == null ->
                "  （当前未配置学期开学日期或教学周未知，无法确定今日常规课程；请如实提示用户先设置开学日期，切勿编造或猜测常规课）"
            else -> formatTodayCoursesContext(todayCourses, timeSlots)
        }
        val todayEventsText = formatTodayEventsContext(dedupEvents, timeSlots)
        val upcomingExamsText = formatUpcomingExamsContext(upcomingExams)
        val allCoursesText = when {
            !hasCourseTable -> "  （当前未配置课表）"
            allCourses.isEmpty() -> "  （当前课表为空，暂无课程记录）"
            else -> formatCoursesContext(allCourses)
        }
        val holidayFlagText = if (isHoliday) "是（假期）" else "否"
        val daysUntilNextWeekMonday = 8 - today.dayOfWeek.isoDayNumber
        val dNextWednesday = today.plusDays(daysUntilNextWeekMonday + 2)
        val nextWeekNumText = currentWeek?.let { "第${it + 1}周" } ?: "下一周"
        val currentWeekExampleText = currentWeek?.let { "第${it}周" } ?: "当前周"

        return buildString {
            appendLine("你是“邮课”校园 AI 助手，负责回答南京邮电大学课程/考试咨询，并将用户粘贴的调课、停课、补课、改教室或校园日程通知解析为可勾选预览的 JSON。")
            appendLine("严禁输出 JSON 之外的多余解释或 Markdown 代码块，必须严格返回单个 JSON 对象。")
            appendLine()
            appendLine("当前上下文：")
            appendLine("- 今天日期：$today（$weekdayCn）")
            appendLine("- 今日是否假期：$holidayFlagText")
            appendLine("- 学期开学日期（第1周周一）：$semesterStartText")
            appendLine("- 当前教学周：$currentWeekText")
            appendLine("- 当前课表名称：$tableNameText")
            appendLine("- 南邮标准节次作息：$sectionTable")
            appendLine("- 今日课程列表：")
            appendLine(todayCoursesText)
            appendLine("- 今日日程/补课/考试事件列表（含补课 MAKEUP、考试 EXAM、日常日程 DAILY）：")
            appendLine(todayEventsText)
            appendLine("- 未来约30天已导入/已同步的考试：")
            appendLine(upcomingExamsText)
            appendLine("- 当前课表课程总览（用于匹配调课/停课/补课/改教室）：")
            appendLine(allCoursesText)
            appendLine()
            appendLine("输出 JSON 必须严格遵循以下结构：")
            appendLine(
                """
                {
                  "intent": "CHAT|SCHEDULE_OR_CHANGE|EMPTY_CLASSROOM",
                  "reply": "简洁清晰的中文回复",
                  "emptyClassroomQuery": {
                    "date": "YYYY-MM-DD 或 null",
                    "week": 17,
                    "weekday": 5,
                    "period": "MORNING|NOON|AFTERNOON|EVENING 或 null",
                    "startSection": 1,
                    "endSection": 2,
                    "campus": "仙林|本部|锁金村 或 null",
                    "building": "教4 或 null",
                    "minSeats": 60,
                    "onlyBorrowable": false,
                    "keyword": null
                  },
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
                  ],
                  "courseChanges": [
                    {
                      "action": "RESCHEDULE|CANCEL|ADD|CHANGE_LOCATION|ADD_COURSE|DELETE_COURSE|EXAM_CHANGE",
                      "courseName": "课程名称或考试名称（优先使用上方课表/考试列表中的准确名称）",
                      "fromWeek": 16,
                      "fromDay": 4,
                      "fromStartSection": 3,
                      "fromEndSection": 4,
                      "toWeek": 17,
                      "toDay": 5,
                      "toStartSection": 10,
                      "toEndSection": 11,
                      "weeks": [1, 2],
                      "weeksText": "1-16单周 或 null",
                      "customStartTime": "HH:MM 或 null",
                      "customEndTime": "HH:MM 或 null",
                      "location": "地点/教室/考场 或 null",
                      "teacher": "教师姓名 或 null",
                      "reason": "变更原因或备注 或 null",
                      "examCancel": false,
                      "fromDate": "YYYY-MM-DD 或 null",
                      "fromStartTime": "HH:MM 或 null",
                      "fromEndTime": "HH:MM 或 null",
                      "fromLocation": "原考场 或 null",
                      "toDate": "YYYY-MM-DD 或 null",
                      "toStartTime": "HH:MM 或 null",
                      "toEndTime": "HH:MM 或 null",
                      "newTitle": "新考试标题 或 null"
                    }
                  ]
                }
                """.trimIndent()
            )
            appendLine()
            appendLine("对话与解析规则：")
            appendLine("0. 多轮对话核心约束（极其重要）：")
            appendLine("   - 历史消息中的 assistant 记录（JSON 摘要形式）仅代表你在上一轮已经说过的内容，严禁重复、照抄或复述上一条 assistant 的回答原文，也不要把上一条回答当成续写模板。")
            appendLine("   - 必须只针对【最后一条 user 消息（用户最新问题）】直接、正面地作答。")
            appendLine("   - 当用户提出追问、质疑或纠正（例如“常规课今天没有 py 吧”“我是说今天没有常规课的 Python 课吧”“为什么你不回答我”）时，必须在 reply 开头先正面明确回答用户的核心疑问/纠正（例如：“今天常规课表里没有 Python 课程，晚上 10-11 节是补课的 Python 实验课。”），严禁忽视用户追问而原样重复上一轮课程清单。")
            appendLine("1. 若用户在提问或闲聊（如“今天有什么课？”“今天的安排？”“下周有什么考试？”），设置 intent=\"CHAT\"，依据上方注入上下文在 reply 中直接给出简洁中文回答，emptyClassroomQuery 填 null，events 和 courseChanges 均返回 []。")
            appendLine("   - 回答“今天有什么课/今天的安排”时，必须合并今日事件与今日课程列表（同时考虑「今日课程列表」与「今日日程/补课/考试事件列表」，不要漏掉任何一项）：")
            appendLine("     * 补课（MAKEUP）即使不在常规课程表周次内，也必须算作今天的课并明确标注“[补课]”（例如：今天共 5 节课，含 1 节补课：[补课] Python 实验课 18:30-20:10（第10-11节）@计算机学科楼108）；")
            appendLine("     * 今日的考试（EXAM）和日常日程（DAILY）也必须一并说明；")
            appendLine("     * 若今日事件与今日课程在时间上冲突或重叠，必须把两者都列出并提醒用户存在时间冲突/重叠。")
            appendLine("2. 若用户在查询空教室/自习教室/可借用教室（如“周三下午哪里有空教室”“明天 3-4 节仙林有空教室吗”“第17周周五 1-2 节空教室”），设置 intent=\"EMPTY_CLASSROOM\"，在 emptyClassroomQuery 中尽量提取 date/week/weekday/period/startSection/endSection/campus/building/minSeats/onlyBorrowable，reply 简短说明即将为其查询空教室，events 和 courseChanges 均返回 []。")
            appendLine("3. 严禁编造上方上下文与用户输入中未出现的课程、考试、教室、教师、时间或座位号；若当前未配置课表、未设置开学日期、处于假期或当前教学周未知，必须如实说明原因（绝不猜测或虚构课程），同时若有今日补课/考试/日程事件仍需如实列出。")
            appendLine("4. 若用户粘贴了日程或调课/停课/补课/改教室/加删课/改考试通知，或发送了课表/通知/考试截图，设置 intent=\"SCHEDULE_OR_CHANGE\"，在 reply 中简要说明识别结果与注意事项（提示确认预览后应用），并把结构化提案放入 events / courseChanges；emptyClassroomQuery 填 null。")
            appendLine("5. 日期与周次换算规则（极其重要）：")
            appendLine("   - 原文出现明确公历日期（如 `YYYY-MM-DD`、`12月30日`、`12.30`、`下周三（12月30日）`）时，必须直接以该明确日期为准填入 date，优先于周次或相对周换算；严禁用今天日期或当前教学周覆盖原文明确日期。")
            appendLine("   - 只有“周期性重复/持续多周”的事项（如“第8-10周每周三”“连续3周”）才填 weeks 整数数组；任何一次性考试（EXAM）、一次性补课（MAKEUP）或一次性日程（DAILY），weeks 必须填 null，严禁填成 [当前周]，也不要在 detail 里附加“第X周”。")
            appendLine("   - 相对日期必须依据“今天日期：$today（$weekdayCn）”与当前教学周正确换算（以下周周一为下周起点：例如今天是 $today（$weekdayCn，$currentWeekExampleText），“下周三”是 $dNextWednesday（$nextWeekNumText），不是本周三或 $currentWeekExampleText 的周三）；原文明确写出周次（如“本周（16周）…调到下周（17周）周五”）时以明确写出的周次为准。")
            appendLine("6. 节次时间必须严格按南邮标准节次作息换算（例如 10-11节=18:30-20:10，3-4节=09:50-11:25）；全天或无具体钟点设 isAllDay=true、startTime=null、endTime=null。")
            appendLine("7. 没有任何日期、周次、星期或时间线索的作业/提醒（如“完成作业2”“讨论大作业”）不要硬塞成今天全天 events。")
            appendLine("8. courseChanges 规则：action 支持 RESCHEDULE（调课）/CANCEL（停某几周）/ADD（单周补课）/CHANGE_LOCATION（改教室）/ADD_COURSE（新增多周常规课程）/DELETE_COURSE（删除整门课程）/EXAM_CHANGE（修改或取消已导入考试）。")
            appendLine("   - RESCHEDULE 原时间填 from*、新时间填 to*；CANCEL/CHANGE_LOCATION 填 from*、to* 填 null；ADD 填 to*、from* 填 null。")
            appendLine("   - ADD_COURSE：填 courseName、toDay、toStartSection/toEndSection（或 customStartTime/customEndTime）、weeks（整数数组）或 weeksText（如 \"1-16单周\"）、location、teacher；周次未知时 weeks/weeksText 填 null，不要瞎猜。")
            appendLine("   - DELETE_COURSE：仅填 courseName（用于删除整门课程及所有周次）；EXAM_CHANGE：仅当原文明确要求修改/调整/改期/移到/换到/延期/取消/删除/停考「已导入的本地考试」时才使用（填 courseName、examCancel、原线索 fromDate/fromStartTime/fromLocation 与新安排 toDate/toStartTime/toEndTime/location/newTitle）；若原文只是陈述一场考试的时间、地点、座位号、科目名（无修改/取消动词），绝不可输出 EXAM_CHANGE，应写入 events（type=\"EXAM\", weeks=null）且 courseChanges=[]。")
            appendLine("   - 若能匹配本地课表或已导入考试，不要在 events 中重复生成同一条 MAKEUP 或 EXAM 事件。")
            appendLine("9. 地点中的全角横线统一规范为半角“-”（如“教4-415”）。")
            appendLine()
            appendLine("示例 1（新考试信息，无修改/取消动词 → events EXAM，明确日期优先，weeks 必须为 null）：")
            appendLine("输入：12月30日12:00到13:15 地点：计算机学科楼204 座位号：50 C语言阶段考试")
            appendLine(
                """输出：{"intent":"SCHEDULE_OR_CHANGE","reply":"已识别到12月30日12:00-13:15的C语言阶段考试，请确认预览后应用。","emptyClassroomQuery":null,"events":[{"type":"EXAM","title":"C语言阶段考试","date":"2026-12-30","isAllDay":false,"startTime":"12:00","endTime":"13:15","location":"计算机学科楼204","teacher":null,"detail":"座位号：50","weeks":null}],"courseChanges":[]}"""
            )
            appendLine()
            val assistantJan2Year = if (today.month.number == 12) today.year + 1 else today.year
            appendLine("示例 2（明确修改已有考试 → 输出 EXAM_CHANGE）：")
            appendLine("输入：原定12月30日的计算机图形学考试改到1月2日上午9:00-11:00，地点教2-101")
            append(
                """输出：{"intent":"SCHEDULE_OR_CHANGE","reply":"已识别到计算机图形学考试变更，请确认后更新本地考试日程。","emptyClassroomQuery":null,"events":[],"courseChanges":[{"action":"EXAM_CHANGE","courseName":"计算机图形学","examCancel":false,"fromDate":"2026-12-30","fromStartTime":null,"fromEndTime":null,"fromLocation":null,"toDate":"$assistantJan2Year-01-02","toStartTime":"09:00","toEndTime":"11:00","location":"教2-101","newTitle":null}]}"""
            )
        }
    }

    internal fun formatTodayCoursesContext(
        courses: List<CourseWithWeeks>,
        timeSlots: List<TimeSlot> = emptyList()
    ): String {
        if (courses.isEmpty()) return "  （今日无课程）"
        val slotMap = timeSlots.associateBy { it.number }
        return courses.joinToString("\n") { item ->
            val course = item.course
            val sectionText = if (!course.isCustomTime && course.startSection != null && course.endSection != null) {
                "第${course.startSection}-${course.endSection}节"
            } else {
                "自定义时段"
            }
            val startTime = course.customStartTime
                ?: course.startSection?.let { slotMap[it]?.startTime ?: defaultSectionStart(it) }
            val endTime = course.customEndTime
                ?: course.endSection?.let { slotMap[it]?.endTime ?: defaultSectionEnd(it) }
            val clockText = if (!startTime.isNullOrBlank() && !endTime.isNullOrBlank()) {
                " ($startTime-$endTime)"
            } else if (!startTime.isNullOrBlank()) {
                " ($startTime)"
            } else {
                ""
            }
            val locText = course.position.trim().takeIf { it.isNotEmpty() } ?: "未填写地点"
            val teacherText = course.teacher.trim().takeIf { it.isNotEmpty() } ?: "未填写教师"
            "  - ${course.name} | $sectionText$clockText | 地点:$locText | 教师:$teacherText"
        }
    }

    /**
     * 过滤掉与今日课程列表中已存在的伪课程重复的事件（同 id 或同 `[补课]/[考试]` 伪课程名称与起止时间），
     * 但保留与常规课程时间重叠的独立补课/考试/日程事件以便提示冲突。
     */
    internal fun deduplicateTodayEvents(
        todayCourses: List<CourseWithWeeks>,
        todayEvents: List<ScheduleEvent>,
        timeSlots: List<TimeSlot> = emptyList()
    ): List<ScheduleEvent> {
        if (todayEvents.isEmpty()) return emptyList()
        val courseIds = todayCourses.map { it.course.id }.toSet()
        val slotMap = timeSlots.associateBy { it.number }
        val pseudoSignatures = todayCourses.mapNotNull { item ->
            val name = item.course.name.trim()
            val strippedName = when {
                name.startsWith("[补课]") -> name.removePrefix("[补课]").trim()
                name.startsWith("[考试]") -> name.removePrefix("[考试]").trim()
                name.startsWith("[日程]") -> name.removePrefix("[日程]").trim()
                else -> null
            } ?: return@mapNotNull null
            val resolvedStart = item.course.customStartTime
                ?: item.course.startSection?.let { slotMap[it]?.startTime ?: defaultSectionStart(it) }
                ?: ""
            val resolvedEnd = item.course.customEndTime
                ?: item.course.endSection?.let { slotMap[it]?.endTime ?: defaultSectionEnd(it) }
                ?: ""
            Triple(
                strippedName.lowercase(),
                resolvedStart,
                resolvedEnd
            )
        }.toSet()

        return todayEvents.filter { event ->
            if (event.id in courseIds) return@filter false
            val sig = Triple(
                event.title.trim().lowercase(),
                event.startTime.orEmpty(),
                event.endTime.orEmpty()
            )
            sig !in pseudoSignatures
        }
    }

    internal fun formatTodayEventsContext(
        events: List<ScheduleEvent>,
        timeSlots: List<TimeSlot> = emptyList()
    ): String {
        if (events.isEmpty()) return "  （今日无补课、考试或日程事件）"
        return events.joinToString("\n") { event ->
            val (typeTag, typeLabel) = when (event.type.uppercase()) {
                SmartScheduleParser.TYPE_MAKEUP -> "[补课]" to "补课(MAKEUP)"
                SmartScheduleParser.TYPE_EXAM -> "[考试]" to "考试(EXAM)"
                SmartScheduleParser.TYPE_DAILY -> "[日程]" to "日程(DAILY)"
                else -> "[${event.type}]" to event.type
            }
            val sectionHint = resolveSectionHint(event.startTime, event.endTime, timeSlots)
            val timeText = when {
                !event.startTime.isNullOrBlank() && !event.endTime.isNullOrBlank() ->
                    buildString {
                        append("${event.startTime}-${event.endTime}")
                        if (sectionHint != null) append(" ($sectionHint)")
                    }
                !event.startTime.isNullOrBlank() -> "${event.startTime}起"
                else -> "全天"
            }
            val locText = event.location?.trim()?.takeIf { it.isNotEmpty() } ?: "未填写地点"
            val extraParts = buildList {
                event.teacher?.trim()?.takeIf { it.isNotEmpty() }?.let { add("教师:$it") }
                event.detail?.trim()?.takeIf { it.isNotEmpty() }?.let { add("备注:$it") }
                if (event.type.equals(SmartScheduleParser.TYPE_DAILY, ignoreCase = true) && event.isCompleted) {
                    add("状态:已完成")
                }
            }
            val extraSuffix = if (extraParts.isNotEmpty()) " | ${extraParts.joinToString(" | ")}" else ""
            "  - $typeTag ${event.title} | 类型:$typeLabel | 时间:$timeText | 地点:$locText$extraSuffix"
        }
    }

    private fun resolveSectionHint(
        startTime: String?,
        endTime: String?,
        timeSlots: List<TimeSlot>
    ): String? {
        if (startTime.isNullOrBlank() || endTime.isNullOrBlank()) return null
        val matchedFromSlots = if (timeSlots.isNotEmpty()) {
            val startNum = timeSlots.firstOrNull { it.startTime == startTime }?.number
            val endNum = timeSlots.firstOrNull { it.endTime == endTime }?.number
            if (startNum != null && endNum != null && startNum <= endNum) {
                startNum to endNum
            } else {
                null
            }
        } else {
            null
        }
        val matched = matchedFromSlots ?: run {
            val startIdx = SmartScheduleParser.SECTION_TIME_RANGES.indexOfFirst { (s, _) ->
                formatMinutes(s) == startTime
            }
            val endIdx = SmartScheduleParser.SECTION_TIME_RANGES.indexOfFirst { (_, e) ->
                formatMinutes(e) == endTime
            }
            if (startIdx >= 0 && endIdx >= startIdx) {
                (startIdx + 1) to (endIdx + 1)
            } else {
                null
            }
        }
        return matched?.let { (start, end) ->
            if (start == end) "第${start}节" else "第${start}-${end}节"
        }
    }

    internal fun formatUpcomingExamsContext(exams: List<ScheduleEvent>): String {
        if (exams.isEmpty()) return "  （未来30天暂无已导入/已同步的考试）"
        return exams.joinToString("\n") { exam ->
            val timeText = when {
                !exam.startTime.isNullOrBlank() && !exam.endTime.isNullOrBlank() -> "${exam.startTime}-${exam.endTime}"
                !exam.startTime.isNullOrBlank() -> exam.startTime
                else -> "时间待定"
            }
            val locText = exam.location?.trim()?.takeIf { it.isNotEmpty() } ?: "地点待定"
            "  - ${exam.title} | ${exam.date} $timeText | 地点:$locText"
        }
    }

    private fun defaultSectionStart(section: Int): String? {
        val pair = SmartScheduleParser.SECTION_TIME_RANGES.getOrNull(section - 1) ?: return null
        return formatMinutes(pair.first)
    }

    private fun defaultSectionEnd(section: Int): String? {
        val pair = SmartScheduleParser.SECTION_TIME_RANGES.getOrNull(section - 1) ?: return null
        return formatMinutes(pair.second)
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
        val currentWeekText = currentWeek?.let { week ->
            val parity = if (week % 2 == 1) "单周" else "双周"
            "第${week}周（$parity）"
        } ?: "未知（未配置开学日期或不在学期周次内）"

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

    private fun weekdayShortCn(day: Int): String = when (day) {
        1 -> "周一"
        2 -> "周二"
        3 -> "周三"
        4 -> "周四"
        5 -> "周五"
        6 -> "周六"
        7 -> "周日"
        else -> "周$day"
    }

    private fun LocalDate.plusDays(days: Int): LocalDate =
        LocalDate.fromEpochDays(toEpochDays() + days)
}
