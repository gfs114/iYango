package com.gfs.iyango.feature.main.exam

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gfs.iyango.core.domain.WebExamExtractResult
import com.gfs.iyango.core.domain.WebExamImportPort
import com.gfs.iyango.core.domain.YguWebExamAction
import com.gfs.iyango.core.domain.YguWebExamCoordinator
import com.gfs.iyango.core.model.Exam
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** 免登录官方网页无痕提取考试的界面阶段。 */
enum class WebExamPhase {
    BROWSING,
    EXTRACTING,
    PREVIEW,
    DONE,
}

/**
 * 阳光学院官方网页无痕考试提取 ViewModel。
 *
 * - 只接收同步只读脚本返回的白名单字段载荷，不读取也不保存 Cookie 与账号；
 * - 提取完成后提供勾选确认，经 [WebExamImportPort.importSelectedManualExams] 去重写入本地考试库。
 */
@HiltViewModel
class WebExamImportViewModel @Inject constructor(
    private val webExamPort: WebExamImportPort,
) : ViewModel() {

    private val coordinator = YguWebExamCoordinator()

    val phase = MutableStateFlow(WebExamPhase.BROWSING)
    val webSessionKey = MutableStateFlow(1)
    val statusMessage = MutableStateFlow<String?>(null)
    val error = MutableStateFlow<String?>(null)
    val warnings = MutableStateFlow<List<String>>(emptyList())
    val detectedSemester = MutableStateFlow("")
    val extractedExams = MutableStateFlow<List<Exam>>(emptyList())
    val selectedIds = MutableStateFlow<Set<String>>(emptySet())
    val doneMessage = MutableStateFlow<String?>(null)
    val busy = MutableStateFlow(false)

    /** 自动协同：网页加载完毕后识别登录页 / 教务首页 / 考试安排页状态。 */
    fun evaluateAutoPayload(rawJsResult: String): YguWebExamAction {
        if (phase.value != WebExamPhase.BROWSING) return YguWebExamAction.Wait
        val parsed = webExamPort.parseWebExamPayload(rawJsResult)
        val action = coordinator.decide(parsed)
        when (action) {
            is YguWebExamAction.Navigate -> {
                error.value = null
                statusMessage.value = "正在打开考试安排"
            }
            is YguWebExamAction.Ready -> {
                enterPreview(action.result)
            }
            YguWebExamAction.Login -> {
                statusMessage.value = null
            }
            else -> Unit
        }
        return action
    }

    /** 手动点击「读取当前考试」时解析同步脚本载荷。 */
    fun handleManualPayload(rawJsResult: String): YguWebExamAction {
        val parsed = webExamPort.parseWebExamPayload(rawJsResult)
        return when (parsed) {
            is WebExamExtractResult.NavigationState -> when (parsed.status) {
                "home" -> {
                    error.value = null
                    statusMessage.value = "正在打开考试安排"
                    phase.value = WebExamPhase.BROWSING
                    YguWebExamAction.Navigate(com.gfs.iyango.core.domain.YguWebConfig.EXAM_QUERY)
                }
                "login" -> {
                    onExtractionFailed("请先在官方页面完成登录")
                    YguWebExamAction.Login
                }
                "loading" -> {
                    onExtractionFailed("考试列表仍在加载，请稍候重试")
                    YguWebExamAction.Wait
                }
                else -> {
                    onExtractionFailed("当前页面不是考试安排页，请先进入考试安排查询")
                    YguWebExamAction.Manual
                }
            }
            is WebExamExtractResult.Ready -> {
                if (parsed.exams.isEmpty()) {
                    phase.value = WebExamPhase.BROWSING
                    statusMessage.value = null
                    error.value = if (parsed.semester.isNotBlank()) {
                        "${parsed.semester} 暂无考试安排"
                    } else {
                        "当前查询条件下暂无考试安排"
                    }
                    YguWebExamAction.Manual
                } else {
                    enterPreview(parsed)
                    YguWebExamAction.Ready(parsed)
                }
            }
            is WebExamExtractResult.Failed -> {
                onExtractionFailed(parsed.message)
                YguWebExamAction.Manual
            }
        }
    }

    private fun enterPreview(ready: WebExamExtractResult.Ready) {
        detectedSemester.value = ready.semester
        warnings.value = ready.warnings
        extractedExams.value = ready.exams
        selectedIds.value = ready.exams.mapTo(HashSet()) { examKey(it) }
        error.value = null
        statusMessage.value = null
        phase.value = WebExamPhase.PREVIEW
    }

    fun beginExtracting() {
        error.value = null
        statusMessage.value = "正在读取当前考试"
        phase.value = WebExamPhase.EXTRACTING
    }

    fun onNavigationStarted() {
        if (phase.value == WebExamPhase.EXTRACTING) {
            phase.value = WebExamPhase.BROWSING
            statusMessage.value = null
        }
    }

    fun onNavigationBlocked() {
        error.value = "已阻止离开阳光学院教务系统"
    }

    fun onWebLoadError(message: String) {
        if (phase.value == WebExamPhase.EXTRACTING) {
            phase.value = WebExamPhase.BROWSING
        }
        statusMessage.value = null
        error.value = message
    }

    fun onExtractionFailed(message: String) {
        phase.value = WebExamPhase.BROWSING
        statusMessage.value = null
        error.value = message
    }

    fun toggleExam(key: String) {
        selectedIds.value = selectedIds.value.let { current ->
            if (key in current) current - key else current + key
        }
    }

    fun selectAll() {
        selectedIds.value = extractedExams.value.mapTo(HashSet()) { examKey(it) }
    }

    fun clearSelection() {
        selectedIds.value = emptySet()
    }

    fun commitImport() {
        val chosen = extractedExams.value.filter { examKey(it) in selectedIds.value }
        if (chosen.isEmpty()) {
            error.value = "请至少选择一场考试"
            return
        }
        viewModelScope.launch {
            busy.value = true
            error.value = null
            runCatching {
                webExamPort.importSelectedManualExams(chosen)
            }.onSuccess { count ->
                doneMessage.value = "已导入 $count 场考试"
                extractedExams.value = emptyList()
                selectedIds.value = emptySet()
                phase.value = WebExamPhase.DONE
            }.onFailure { failure ->
                error.value = failure.message ?: "导入考试失败"
            }
            busy.value = false
        }
    }

    fun reopenBrowser() {
        coordinator.reset()
        extractedExams.value = emptyList()
        selectedIds.value = emptySet()
        warnings.value = emptyList()
        detectedSemester.value = ""
        doneMessage.value = null
        error.value = null
        statusMessage.value = null
        phase.value = WebExamPhase.BROWSING
        webSessionKey.value += 1
    }

    fun resetCoordinatorForReload() {
        coordinator.reset()
        error.value = null
        statusMessage.value = null
    }

    companion object {
        fun examKey(exam: Exam): String =
            exam.sourceExamId.ifBlank { "${exam.subject}|${exam.date}|${exam.startTime}" }
    }
}
