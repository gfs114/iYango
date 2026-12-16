package com.gfs.iyango.core.domain

import com.gfs.iyango.core.model.Exam

/** 教务考试查询可选学期。 */
data class SchoolExamTermOption(
    val value: String,
    val label: String,
    val selected: Boolean = false,
)

/** 教务考试查询可选类别（空串 = 全部，1 = 补考，3 = 期末）。 */
data class SchoolExamCategoryOption(
    val value: String,
    val label: String,
)

/** 教务考试查询入口元数据（来自 `/jsxsd/xsks/xsksap_query`）。 */
data class SchoolExamQueryOptions(
    val terms: List<SchoolExamTermOption>,
    val defaultTerm: String,
    val categories: List<SchoolExamCategoryOption>,
)

/** 单次教务考试查询结果（只读展示，不自动覆写本地）。 */
data class SchoolExamQueryResult(
    val semester: String,
    val categoryCode: String,
    val exams: List<Exam>,
    val totalCount: Int,
    val serverNotice: String = "",
    val warnings: List<String> = emptyList(),
)

/** 教务考试同步落库结果。 */
data class SchoolExamSyncSummary(
    val semester: String,
    val count: Int,
    val serverNotice: String = "",
    val warnings: List<String> = emptyList(),
)

/** 教务直连考试查询与同步端口（使用既有活跃教务会话与自动续期）。 */
interface SchoolExamPort {

    /** 拉取可选学年学期与考试类别列表。 */
    suspend fun loadQueryOptions(): Result<SchoolExamQueryOptions>

    /** 按指定学期与类别查询考试列表（只读，不改动本地数据库）。 */
    suspend fun queryExams(
        termValue: String,
        categoryCode: String = "",
    ): Result<SchoolExamQueryResult>

    /**
     * 同步指定学期的全部考试（`xqlb=""`）到本地数据库：
     * 仅替换同 `(connectionId, semester)` 的 `SCHOOL` 记录，手动日程不受影响。
     */
    suspend fun syncSemesterExams(termValue: String): Result<SchoolExamSyncSummary>

    /** 同步学校入口页默认当前学期的全部考试（供下拉刷新 / 后台协调器使用）。 */
    suspend fun syncDefaultSemester(): Result<SchoolExamSyncSummary>
}

/** 免登录官方网页无痕提取考试的解析结果。 */
sealed interface WebExamExtractResult {
    data class Ready(
        val status: String,
        val semester: String,
        val categoryCode: String,
        val exams: List<Exam>,
        val serverNotice: String = "",
        val warnings: List<String> = emptyList(),
    ) : WebExamExtractResult

    data class NavigationState(
        val status: String,
        val source: String = "",
    ) : WebExamExtractResult

    data class Failed(
        val message: String,
        val issues: List<String> = emptyList(),
    ) : WebExamExtractResult
}

/** 免登录官方网页无痕考试提取端口（绝不读取或保存 Cookie 与教务账号）。 */
interface WebExamImportPort {

    /** 解码并校验 `ygu-current-exams.js` 返回的同步 JSON 载荷。 */
    fun parseWebExamPayload(rawJsResult: String): WebExamExtractResult

    /**
     * 将勾选的考试以 `ExamSource.MANUAL` 写入本地考试库：
     * 按 `sourceExamId` 或 `(subject, date, startTime)` 自动去重更新，避免重复导入产生重复条目。
     * @return 实际写入/更新条数。
     */
    suspend fun importSelectedManualExams(exams: List<Exam>): Int
}

/** 无痕网页考试自动协同动作。 */
sealed interface YguWebExamAction {
    data object Wait : YguWebExamAction
    data object Login : YguWebExamAction
    data class Navigate(val url: String) : YguWebExamAction
    data class Ready(val result: WebExamExtractResult.Ready) : YguWebExamAction
    data object Manual : YguWebExamAction
}

/**
 * 阳光学院官方网页无痕考试提取协同状态机：
 * - `login`：静默等待用户在官方网页登录；
 * - `home`：自动跳转到 `/jsxsd/xsks/xsksap_query`（最多 3 跳且 URL 去重）；
 * - `ready`（含至少 1 条考试）：触发一次自动进预览，标记 `completed = true` 防重复触发；
 * - `empty` / `loading`：保留网页供用户切换学期或等待表格渲染完成后再点「读取当前考试」。
 */
class YguWebExamCoordinator {

    private val visitedDestinations = LinkedHashSet<String>()
    private var completed: Boolean = false

    fun reset() {
        visitedDestinations.clear()
        completed = false
    }

    fun decide(result: WebExamExtractResult): YguWebExamAction {
        if (completed) return YguWebExamAction.Wait
        return when (result) {
            is WebExamExtractResult.NavigationState -> when (result.status) {
                "login" -> YguWebExamAction.Login
                "home" -> {
                    val target = YguWebConfig.EXAM_QUERY
                    if (
                        visitedDestinations.size < YguWebConfig.MAX_AUTO_NAVIGATIONS &&
                        visitedDestinations.add(target)
                    ) {
                        YguWebExamAction.Navigate(target)
                    } else {
                        YguWebExamAction.Manual
                    }
                }
                "loading" -> YguWebExamAction.Wait
                else -> YguWebExamAction.Manual
            }
            is WebExamExtractResult.Ready -> {
                if (result.exams.isNotEmpty()) {
                    completed = true
                    YguWebExamAction.Ready(result)
                } else {
                    YguWebExamAction.Manual
                }
            }
            is WebExamExtractResult.Failed -> YguWebExamAction.Manual
        }
    }
}
