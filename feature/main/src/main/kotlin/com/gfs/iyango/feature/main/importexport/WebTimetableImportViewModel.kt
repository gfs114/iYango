package com.gfs.iyango.feature.main.importexport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gfs.iyango.core.domain.ImportWriteMode
import com.gfs.iyango.core.domain.ScheduleImportOptions
import com.gfs.iyango.core.domain.ScheduleImportPreview
import com.gfs.iyango.core.domain.ScheduleImportReadResult
import com.gfs.iyango.core.domain.ScheduleImportTargetInfo
import com.gfs.iyango.core.domain.ScheduleTransferPort
import com.gfs.iyango.core.domain.SemesterWeekCalculator
import com.gfs.iyango.core.domain.TimetableRepositoryPort
import com.gfs.iyango.core.domain.WebTimetableImportPort
import com.gfs.iyango.core.domain.WebTimetableParseResult
import com.gfs.iyango.core.domain.YguWebSyncAction
import com.gfs.iyango.core.domain.YguWebSyncCoordinator
import com.gfs.iyango.core.domain.YguWebTimetableMetadata
import com.gfs.iyango.core.model.Timetable
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 官方网页无痕课表导入阶段。 */
enum class WebImportPhase {
    BROWSING,
    EXTRACTING,
    PREVIEW,
    DONE,
}

/**
 * 阳光学院官方网页无痕课表导入 ViewModel。
 *
 * - 只处理只读脚本返回的元数据与净化 HTML，绝不接触 Cookie、密码或教务账号表；
 * - 提取成功后经 [WebTimetableImportPort] 映射为标准交换文档并交由 [ScheduleTransferPort]
 *   进入统一预览/确认写库流程（新建/追加/替换 LOCAL 课表）。
 */
@HiltViewModel
class WebTimetableImportViewModel @Inject constructor(
    private val webParser: WebTimetableImportPort,
    private val transfer: ScheduleTransferPort,
    timetableRepository: TimetableRepositoryPort,
) : ViewModel() {

    private val coordinator = YguWebSyncCoordinator()
    private var lastExtractedPayload: String? = null
    private var lastExtractedTerm: String? = null

    val phase = MutableStateFlow(WebImportPhase.BROWSING)
    val webSessionKey = MutableStateFlow(1)
    val statusMessage = MutableStateFlow<String?>(null)
    val error = MutableStateFlow<String?>(null)
    val warnings = MutableStateFlow<List<String>>(emptyList())
    val detectedTerm = MutableStateFlow<String?>(null)
    val detectedCurrentWeek = MutableStateFlow(0)
    val selectedCampusCode = MutableStateFlow<String?>(null)
    val detectedCampus = MutableStateFlow<String?>(null)
    val isMixedCampus = MutableStateFlow(false)

    val preview = MutableStateFlow<ScheduleImportPreview?>(null)
    val mode = MutableStateFlow(ImportWriteMode.CREATE)
    val targetId = MutableStateFlow<Long?>(null)
    val targetInfo = MutableStateFlow<ScheduleImportTargetInfo?>(null)
    val selectedKeys = MutableStateFlow<Set<String>>(emptySet())
    val applySemester = MutableStateFlow(true)
    val semesterStartDate = MutableStateFlow("")
    val semesterTotalWeeks = MutableStateFlow(SemesterWeekCalculator.DEFAULT_TOTAL_WEEKS)
    val applyTimeSlots = MutableStateFlow(true)
    val applyDisplayConfig = MutableStateFlow(false)
    val confirmDuplicate = MutableStateFlow(false)
    val doneMessage = MutableStateFlow<String?>(null)
    val busy = MutableStateFlow(false)

    val localTimetables: StateFlow<List<Timetable>> = timetableRepository.observeAll()
        .catch { error.value = "读取课表失败：${it.message}" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 解码 `ygu-timetable-metadata.js` 返回值并交由自动协同状态机决策。 */
    fun evaluateAutoMetadata(rawJsResult: String): YguWebSyncAction {
        if (phase.value != WebImportPhase.BROWSING) return YguWebSyncAction.Wait
        val metadata = webParser.decodeMetadataPayload(rawJsResult)
        if (metadata.schoolTerm.isNotBlank()) {
            detectedTerm.value = metadata.schoolTerm
        }
        if (metadata.currentWeek in SemesterWeekCalculator.MIN_WEEKS..SemesterWeekCalculator.MAX_WEEKS) {
            detectedCurrentWeek.value = metadata.currentWeek
        }
        val action = coordinator.decide(metadata)
        when (action) {
            is YguWebSyncAction.Navigate -> {
                error.value = null
                statusMessage.value = if (metadata.status == "home") "正在打开课表" else "正在切换全部周次"
            }
            is YguWebSyncAction.Read -> {
                error.value = null
                statusMessage.value = "正在解析当前课表"
            }
            YguWebSyncAction.Login -> {
                statusMessage.value = null
            }
            else -> Unit
        }
        return action
    }

    /** 手动点击「读取当前课表」前解码页面元数据，决定先跳全周还是直接采集。 */
    fun decodeManualMetadata(rawJsResult: String): YguWebTimetableMetadata {
        val metadata = webParser.decodeMetadataPayload(rawJsResult)
        if (metadata.schoolTerm.isNotBlank()) {
            detectedTerm.value = metadata.schoolTerm
        }
        if (metadata.currentWeek in SemesterWeekCalculator.MIN_WEEKS..SemesterWeekCalculator.MAX_WEEKS) {
            detectedCurrentWeek.value = metadata.currentWeek
        }
        return metadata
    }

    fun beginExtracting(message: String = "正在解析当前课表") {
        error.value = null
        statusMessage.value = message
        phase.value = WebImportPhase.EXTRACTING
    }

    fun onNavigationStarted() {
        if (phase.value == WebImportPhase.EXTRACTING) {
            phase.value = WebImportPhase.BROWSING
            statusMessage.value = null
        }
    }

    fun onNavigationBlocked() {
        error.value = "已阻止离开阳光学院教务系统"
    }

    fun onWebLoadError(message: String) {
        if (phase.value == WebImportPhase.EXTRACTING) {
            phase.value = WebImportPhase.BROWSING
        }
        statusMessage.value = null
        error.value = message
    }

    fun onExtractionFailed(message: String) {
        phase.value = WebImportPhase.BROWSING
        statusMessage.value = null
        error.value = message
    }

    /** 接收 `ygu-current-timetable.js` 返回值，完成本地解析并切入标准预览态。 */
    fun onCurrentPageExtracted(rawJsResult: String, schoolTerm: String? = null) {
        val term = schoolTerm?.takeIf { it.isNotBlank() } ?: detectedTerm.value
        lastExtractedPayload = rawJsResult
        lastExtractedTerm = term
        parsePayloadIntoPreview(
            rawJsResult = rawJsResult,
            term = term,
            campusCode = null,
            preserveSelection = false,
        )
    }

    /** 在预览页切换南区（`S`）/ 北区（`N`）作息时间表，保留当前已勾选课程与写入模式。 */
    fun selectCampus(campusCode: String) {
        val normalized = campusCode.trim().uppercase()
        if (normalized != "S" && normalized != "N") return
        if (selectedCampusCode.value == normalized) return
        val payload = lastExtractedPayload ?: return
        parsePayloadIntoPreview(
            rawJsResult = payload,
            term = lastExtractedTerm,
            campusCode = normalized,
            preserveSelection = true,
        )
    }

    private fun parsePayloadIntoPreview(
        rawJsResult: String,
        term: String?,
        campusCode: String?,
        preserveSelection: Boolean,
    ) {
        viewModelScope.launch {
            busy.value = true
            error.value = null
            try {
                val weekHint = detectedCurrentWeek.value.takeIf { it > 0 }
                when (val parsed = webParser.parseCurrentPagePayload(rawJsResult, term, campusCode, weekHint)) {
                    is WebTimetableParseResult.Failed -> {
                        if (!preserveSelection) {
                            phase.value = WebImportPhase.BROWSING
                        }
                        statusMessage.value = null
                        error.value = parsed.message
                    }
                    is WebTimetableParseResult.Ready -> {
                        when (val readResult = transfer.read(parsed.scheduleJsonBytes)) {
                            is ScheduleImportReadResult.Failed -> {
                                if (!preserveSelection) {
                                    phase.value = WebImportPhase.BROWSING
                                }
                                statusMessage.value = null
                                error.value = readResult.message
                            }
                            is ScheduleImportReadResult.Ready -> {
                                val loaded = readResult.preview
                                val previousSelected = selectedKeys.value
                                warnings.value = parsed.warnings
                                detectedTerm.value = parsed.schoolTerm
                                selectedCampusCode.value = parsed.campusCode
                                detectedCampus.value = parsed.campusLabel
                                isMixedCampus.value = parsed.isMixedCampus
                                preview.value = loaded
                                val loadedKeys = loaded.items.mapTo(HashSet()) { it.rowKey }
                                selectedKeys.value = if (preserveSelection && previousSelected.isNotEmpty()) {
                                    previousSelected.intersect(loadedKeys).ifEmpty { loadedKeys }
                                } else {
                                    loadedKeys
                                }
                                if (!preserveSelection) {
                                    mode.value = ImportWriteMode.CREATE
                                    targetId.value = null
                                    targetInfo.value = null
                                    applySemester.value = true
                                    semesterStartDate.value = loaded.semesterStartDate
                                        ?: SemesterWeekCalculator.mondayOfWeek(LocalDate.now()).toString()
                                    semesterTotalWeeks.value = loaded.semesterTotalWeeks
                                    applyTimeSlots.value = loaded.timeSlotCount > 0
                                    applyDisplayConfig.value = false
                                } else if (mode.value != ImportWriteMode.APPEND) {
                                    applyTimeSlots.value = loaded.timeSlotCount > 0
                                }
                                confirmDuplicate.value = false
                                statusMessage.value = null
                                phase.value = WebImportPhase.PREVIEW
                            }
                        }
                    }
                }
            } catch (failure: Exception) {
                if (!preserveSelection) {
                    phase.value = WebImportPhase.BROWSING
                }
                statusMessage.value = null
                error.value = failure.message ?: "解析课表失败"
            } finally {
                busy.value = false
            }
        }
    }

    fun setMode(next: ImportWriteMode) {
        mode.value = next
        error.value = null
        if (next == ImportWriteMode.CREATE) {
            targetId.value = null
            targetInfo.value = null
            applySemester.value = preview.value?.semesterName != null
            applyTimeSlots.value = (preview.value?.timeSlotCount ?: 0) > 0
            return
        }
        val locals = localTimetables.value.filter { it.source == "LOCAL" }
        if (targetId.value == null || locals.none { it.id == targetId.value }) {
            targetId.value = locals.firstOrNull { it.isCurrent }?.id ?: locals.firstOrNull()?.id
        }
        refreshTargetInfo()
        if (next == ImportWriteMode.APPEND) {
            applySemester.value = false
            applyTimeSlots.value = false
        } else {
            applySemester.value = preview.value?.semesterName != null
            applyTimeSlots.value = (preview.value?.timeSlotCount ?: 0) > 0
        }
    }

    fun setTarget(timetableId: Long?) {
        targetId.value = timetableId
        refreshTargetInfo()
    }

    private fun refreshTargetInfo() {
        val id = targetId.value
        if (id == null) {
            targetInfo.value = null
            return
        }
        viewModelScope.launch {
            targetInfo.value = runCatching { transfer.inspectTarget(id) }.getOrNull()
        }
    }

    fun setSemesterStartDate(date: String) {
        semesterStartDate.value = date
        if (mode.value != ImportWriteMode.APPEND || targetInfo.value?.semesterName == null) {
            applySemester.value = true
        }
    }

    fun setCurrentWeek(week: Int) {
        semesterStartDate.value = SemesterWeekCalculator.startDateForCurrentWeek(week, LocalDate.now()).toString()
        if (mode.value != ImportWriteMode.APPEND || targetInfo.value?.semesterName == null) {
            applySemester.value = true
        }
    }

    fun toggleRow(rowKey: String) {
        selectedKeys.value = selectedKeys.value.let { current ->
            if (rowKey in current) current - rowKey else current + rowKey
        }
    }

    fun selectVisible(rowKeys: Collection<String>) {
        selectedKeys.value = selectedKeys.value + rowKeys
    }

    fun clearSelection() {
        selectedKeys.value = emptySet()
    }

    fun commit(force: Boolean = false) {
        val current = preview.value ?: return
        val frozenMode = mode.value
        val target = if (frozenMode == ImportWriteMode.CREATE) null else targetId.value
        if (frozenMode != ImportWriteMode.CREATE && target == null) {
            error.value = "请选择目标课表"
            return
        }
        viewModelScope.launch {
            if (current.duplicateExisting && !force) {
                confirmDuplicate.value = true
                return@launch
            }
            confirmDuplicate.value = false
            busy.value = true
            error.value = null
            val options = ScheduleImportOptions(
                mode = frozenMode,
                targetTimetableId = target,
                selectedRowKeys = selectedKeys.value,
                applySemester = applySemester.value,
                applyTimeSlots = applyTimeSlots.value,
                applyDisplayConfig = false,
                force = force,
                semesterStartDateOverride = semesterStartDate.value.takeIf { applySemester.value && it.isNotBlank() },
                semesterTotalWeeksOverride = semesterTotalWeeks.value.takeIf { applySemester.value },
            )
            runCatching {
                val result = transfer.commit(token = current.token, options = options)
                doneMessage.value = buildString {
                    append(
                        when {
                            result.replaced -> "已替换课表，写入课程 ${result.courseCount} 条"
                            result.appended -> "已追加 ${result.courseCount} 条课程"
                            else -> "已新建课表并导入 ${result.courseCount} 条课程"
                        },
                    )
                    result.issues.firstOrNull()?.let { append("；$it") }
                }
                preview.value = null
                selectedKeys.value = emptySet()
                lastExtractedPayload = null
                lastExtractedTerm = null
                phase.value = WebImportPhase.DONE
            }.onFailure {
                error.value = it.message ?: "导入失败"
            }
            busy.value = false
        }
    }

    fun confirmDuplicate() = commit(force = true)

    fun dismissDuplicate() {
        confirmDuplicate.value = false
    }

    /** 放弃当前预览或完成后重新开启全新无痕网页会话。 */
    fun reopenBrowser() {
        coordinator.reset()
        lastExtractedPayload = null
        lastExtractedTerm = null
        preview.value = null
        selectedKeys.value = emptySet()
        warnings.value = emptyList()
        detectedTerm.value = null
        detectedCurrentWeek.value = 0
        semesterStartDate.value = ""
        semesterTotalWeeks.value = SemesterWeekCalculator.DEFAULT_TOTAL_WEEKS
        selectedCampusCode.value = null
        detectedCampus.value = null
        isMixedCampus.value = false
        confirmDuplicate.value = false
        doneMessage.value = null
        error.value = null
        statusMessage.value = null
        phase.value = WebImportPhase.BROWSING
        webSessionKey.value += 1
    }

    fun resetCoordinatorForReload() {
        coordinator.reset()
        error.value = null
        statusMessage.value = null
    }
}
