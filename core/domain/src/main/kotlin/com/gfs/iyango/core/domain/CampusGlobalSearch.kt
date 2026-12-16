package com.gfs.iyango.core.domain

import com.gfs.iyango.core.model.Course
import com.gfs.iyango.core.model.Exam
import com.gfs.iyango.core.model.GradeRecord
import com.gfs.iyango.core.model.Timetable
import java.util.Locale

/** 全局搜索分类。 */
enum class GlobalSearchCategory(val label: String) {
    ALL("全部"),
    COURSE("课程"),
    EXAM("考试作业"),
    GRADE("成绩"),
    DESTINATION("功能"),
}

/** 可搜索的内置功能页索引项。 */
data class SearchableDestination(
    val route: String,
    val title: String,
    val subtitle: String,
    val keywords: List<String>,
)

/** 单条全局搜索命中结果。 */
data class GlobalSearchResultItem(
    val id: String,
    val category: GlobalSearchCategory,
    val title: String,
    val subtitle: String,
    val badge: String = "",
    val route: String? = null,
    val openTab: Int? = null,
    val isLockedPlaceholder: Boolean = false,
    val score: Int = 0,
)

/** 纯领域端内全局搜索引擎（毫秒级本地匹配，严格遵循成绩隐私锁）。 */
object CampusGlobalSearch {

    val BuiltInDestinations: List<SearchableDestination> = listOf(
        SearchableDestination("aiassistant", "AI 助理", "查课表 算均绩 找空教室 调课", listOf("ai", "智能", "助手", "对话", "简报")),
        SearchableDestination("classroom", "教室查询", "查询空闲教室与使用情况", listOf("空教室", "自习", "教室", "教学楼")),
        SearchableDestination("exams", "考试与作业", "考试安排 作业 DDL 与倒计时", listOf("考试", "作业", "ddl", "实验", "倒计时", "四六级")),
        SearchableDestination("courses", "课程管理", "查看与编辑课程安排", listOf("课程", "调课", "加课", "删课")),
        SearchableDestination("timetable", "我的课表", "多课表切换与管理", listOf("课表", "切换", "双人")),
        SearchableDestination("timetablecompare", "合表找空", "双人课表对照与共同空闲", listOf("双人", "情侣", "合表", "共同空闲", "空课")),
        SearchableDestination("semester", "学期管理", "开学日期、教学周与作息时间", listOf("学期", "开学", "周次", "作息", "时间表")),
        SearchableDestination("semestersummary", "学期数据卡片", "统计总课时、早八与 GPA 海报", listOf("总结", "海报", "早八", "统计")),
        SearchableDestination("creditprogress", "学分进度", "培养方案与毕业学分统计", listOf("学分", "培养方案", "毕业", "必修", "选修")),
        SearchableDestination("school", "教务账号", "登录教务系统与同步数据", listOf("教务", "登录", "账号", "学号", "同步")),
        SearchableDestination("schoolsync", "同步教务课表", "从教务系统拉取最新课表", listOf("同步", "刷新", "教务课表")),
        SearchableDestination("synchistory", "同步记录", "查看历史教务同步与变化", listOf("同步记录", "历史", "变更")),
        SearchableDestination("reminder", "提醒与日历", "课前提醒、自动静音、天气预警与系统日历", listOf("提醒", "闹钟", "静音", "勿扰", "日历", "天气", "户外课", "体育")),
        SearchableDestination("privacy", "隐私与安全", "生物识别锁、防截屏与系统助手授权", listOf("隐私", "指纹", "人脸", "生物识别", "锁", "防截屏", "安全")),
        SearchableDestination("systementries", "小组件与快捷磁贴", "一键固定桌面小组件与下拉磁贴", listOf("小组件", "桌面", "磁贴", "快捷", "widget", "屏保", "充电屏保", "桌搭")),
        SearchableDestination("nfctag", "NFC 贴纸", "写卡碰一碰直达课表、空教室或分享课表", listOf("nfc", "贴纸", "碰一碰", "写卡")),
        SearchableDestination("appicon", "应用图标", "切换晴空蓝、午夜黑、翡翠绿或落日橙图标", listOf("图标", "桌面图标", "换图标", "icon")),
        SearchableDestination("homesettings", "首页设置", "自定义今日页模块顺序与快捷入口", listOf("首页", "今日", "模块", "排序")),
        SearchableDestination("display?perTimetable=false", "课表显示", "课表字号、网格与显示内容", listOf("课表显示", "网格", "字号", "时间轴")),
        SearchableDestination("wallpaper", "壁纸与背景", "静态、动态壁纸、系统动态课表壁纸与日出日落切换", listOf("壁纸", "背景", "视频", "动态", "动态壁纸", "锁屏壁纸", "必应")),
        SearchableDestination("font", "字体与可读性", "自定义字体、字号缩放与灰字增强", listOf("字体", "缩放", "清晰")),
        SearchableDestination("mine/appearance", "外观与布局", "主题色、底部栏样式、深浅色与动画", listOf("外观", "主题", "底部栏", "导航栏", "底栏样式", "原生底栏", "深色", "浅色")),
        SearchableDestination("liquidglass", "液态玻璃", "调整导航栏、卡片与底栏液态玻璃效果", listOf("玻璃", "透明", "模糊", "底栏")),
        SearchableDestination("importexport", "导入导出", "文件导入、口令二维码分享与图片导出", listOf("导入", "导出", "二维码", "口令", "ics", "csv")),
        SearchableDestination("webimport", "官方网页导入", "无痕打开阳光学院教务网页解析课表，不保存账号会话", listOf("网页导入", "官方网页", "免登录", "解析课表", "教务网页", "webview")),
        SearchableDestination("webexamimport", "网页考试导入", "无痕打开阳光学院教务考试安排页解析考试时间与考场", listOf("网页考试", "考试查询", "考场", "座位号", "期末考试", "补考")),
        SearchableDestination("aiimport", "AI 拍图导入", "拍图或粘贴文本导入课表、考试与作业", listOf("拍图", "识表", "ai导入", "作业导入", "考试导入")),
        SearchableDestination("aiconfig", "AI 接口配置", "配置 OpenAI / Anthropic / DeepSeek 接口", listOf("api", "key", "模型", "接口", "deepseek")),
        SearchableDestination("settingsbackup", "设置备份与重置", "本地导出备份与 WebDAV 云同步", listOf("备份", "webdav", "恢复", "云同步", "重置")),
        SearchableDestination("scheduleexport", "导出课表图片", "生成高清课表长图保存到相册或打印课表", listOf("导出图片", "课表图", "相册", "打印", "pdf")),
        SearchableDestination("appupdate", "版本更新", "检查新版、切换下载镜像与更新日志", listOf("更新", "版本", "升级", "下载")),
        SearchableDestination("onboarding", "功能引导", "新用户一镜到底上手演示与快捷登录", listOf("引导", "新手", "教程", "上手", "演示", "介绍")),
        SearchableDestination("about", "关于与反馈", "应用信息、运行日志与问题反馈", listOf("关于", "日志", "反馈", "开发者")),
    )

    fun search(
        query: String,
        category: GlobalSearchCategory = GlobalSearchCategory.ALL,
        courses: List<Course>,
        timetablesById: Map<Long, Timetable>,
        exams: List<Exam>,
        grades: List<GradeRecord>,
        gradesLocked: Boolean,
        destinations: List<SearchableDestination> = BuiltInDestinations,
    ): List<GlobalSearchResultItem> {
        val needle = query.trim().lowercase(Locale.ROOT)
        if (needle.isEmpty()) return emptyList()

        val hits = mutableListOf<GlobalSearchResultItem>()

        if (category == GlobalSearchCategory.ALL || category == GlobalSearchCategory.COURSE) {
            courses.forEach { course ->
                val tableName = timetablesById[course.timetableId]?.name.orEmpty()
                val score = maxOf(
                    matchScore(course.name, needle, boost = 30),
                    matchScore(course.abbreviation, needle, boost = 20),
                    matchScore(course.teacher, needle, boost = 15),
                    matchScore(course.classroom, needle, boost = 15),
                    matchScore(course.remark, needle, boost = 5),
                )
                if (score > 0) {
                    val slotDesc = "${weekdayLabel(course.dayOfWeek)} 第${course.startSection}-${course.endSection}节"
                    val subtitleParts = listOfNotNull(
                        course.classroom.takeIf { it.isNotBlank() },
                        course.teacher.takeIf { it.isNotBlank() },
                        slotDesc,
                    )
                    hits += GlobalSearchResultItem(
                        id = "course:${course.id}",
                        category = GlobalSearchCategory.COURSE,
                        title = course.name,
                        subtitle = subtitleParts.joinToString("\n"),
                        badge = tableName,
                        route = "editor?courseId=${course.id}",
                        score = score,
                    )
                }
            }
        }

        if (category == GlobalSearchCategory.ALL || category == GlobalSearchCategory.EXAM) {
            exams.forEach { exam ->
                val score = maxOf(
                    matchScore(exam.subject, needle, boost = 28),
                    matchScore(exam.type, needle, boost = 18),
                    matchScore(exam.location, needle, boost = 12),
                    matchScore(exam.note, needle, boost = 6),
                    matchScore(exam.date, needle, boost = 4),
                )
                if (score > 0) {
                    val timePart = listOfNotNull(
                        exam.date.takeIf { it.isNotBlank() },
                        exam.startTime.takeIf { it.isNotBlank() },
                    ).joinToString(" ")
                    val subtitleParts = listOfNotNull(
                        timePart.takeIf { it.isNotBlank() },
                        exam.location.takeIf { it.isNotBlank() },
                    )
                    hits += GlobalSearchResultItem(
                        id = "exam:${exam.id}",
                        category = GlobalSearchCategory.EXAM,
                        title = exam.subject,
                        subtitle = subtitleParts.joinToString("\n"),
                        badge = exam.type.ifBlank { "考试" },
                        route = "exams",
                        score = score,
                    )
                }
            }
        }

        if (category == GlobalSearchCategory.ALL || category == GlobalSearchCategory.GRADE) {
            if (gradesLocked) {
                val gradeRelatedQuery = needle in setOf("成绩", "分数", "绩点", "gpa", "学分") ||
                    grades.any { matchScore(it.courseName, needle, 10) > 0 || matchScore(it.semester, needle, 5) > 0 }
                if (gradeRelatedQuery) {
                    hits += GlobalSearchResultItem(
                        id = "grade:locked",
                        category = GlobalSearchCategory.GRADE,
                        title = "成绩已由系统隐私锁保护",
                        subtitle = "",
                        badge = "已锁定",
                        openTab = 2,
                        isLockedPlaceholder = true,
                        score = 40,
                    )
                }
            } else {
                grades.forEach { record ->
                    val score = maxOf(
                        matchScore(record.courseName, needle, boost = 24),
                        matchScore(record.semester, needle, boost = 10),
                        matchScore(record.scoreText, needle, boost = 8),
                    )
                    if (score > 0) {
                        val subtitle = listOfNotNull(
                            record.semester.takeIf { it.isNotBlank() },
                            if (record.credit > 0) "${record.credit} 学分" else null,
                        ).joinToString("  ")
                        hits += GlobalSearchResultItem(
                            id = "grade:${record.stableKey}",
                            category = GlobalSearchCategory.GRADE,
                            title = record.courseName,
                            subtitle = subtitle,
                            badge = record.scoreText.ifBlank { "--" },
                            openTab = 2,
                            score = score,
                        )
                    }
                }
            }
        }

        if (category == GlobalSearchCategory.ALL || category == GlobalSearchCategory.DESTINATION) {
            destinations.forEach { dest ->
                val keywordBest = dest.keywords.maxOfOrNull { matchScore(it, needle, boost = 14) } ?: 0
                val score = maxOf(
                    matchScore(dest.title, needle, boost = 32),
                    keywordBest,
                    matchScore(dest.subtitle, needle, boost = 8),
                )
                if (score > 0) {
                    hits += GlobalSearchResultItem(
                        id = "dest:${dest.route}",
                        category = GlobalSearchCategory.DESTINATION,
                        title = dest.title,
                        subtitle = "",
                        badge = "功能",
                        route = dest.route,
                        score = score,
                    )
                }
            }
        }

        return hits.sortedWith(
            compareByDescending<GlobalSearchResultItem> { it.score }
                .thenBy { it.category.ordinal }
                .thenBy { it.title },
        ).take(MAX_RESULTS)
    }

    private fun matchScore(field: String, needle: String, boost: Int): Int {
        val text = field.trim().lowercase(Locale.ROOT)
        if (text.isEmpty()) return 0
        return when {
            text == needle -> 100 + boost
            text.startsWith(needle) -> 70 + boost
            text.contains(needle) -> 40 + boost
            else -> 0
        }
    }

    private fun weekdayLabel(dayOfWeek: Int): String = when (dayOfWeek) {
        1 -> "周一"
        2 -> "周二"
        3 -> "周三"
        4 -> "周四"
        5 -> "周五"
        6 -> "周六"
        7 -> "周日"
        else -> "周$dayOfWeek"
    }

    private const val MAX_RESULTS = 60
}
