package com.gfs.iyango.feature.main.exam

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gfs.iyango.core.domain.ExamCountdown
import com.gfs.iyango.core.domain.ExamPhase
import com.gfs.iyango.core.domain.ExamRepositoryPort
import com.gfs.iyango.core.domain.RefreshCoordinatorPort
import com.gfs.iyango.core.domain.RefreshOutcome
import com.gfs.iyango.core.domain.RefreshResource
import com.gfs.iyango.core.domain.SchoolAuthPort
import com.gfs.iyango.core.domain.SchoolExamCategoryOption
import com.gfs.iyango.core.domain.SchoolExamPort
import com.gfs.iyango.core.domain.SchoolExamQueryOptions
import com.gfs.iyango.core.domain.SchoolExamQueryResult
import com.gfs.iyango.core.domain.SchoolExamSyncSummary
import com.gfs.iyango.core.domain.SchoolExamTermOption
import com.gfs.iyango.core.model.Exam
import com.gfs.iyango.core.model.ExamStatus
import com.gfs.iyango.core.model.SchoolConnection
import com.gfs.iyango.core.model.SchoolConnectionStatus
import com.gfs.iyango.core.model.SchoolLoginResult
import com.gfs.iyango.core.model.SchoolProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 考试列表筛选。 */
enum class ExamFilter(val label: String) {
    UPCOMING("近期"),
    ALL("全部"),
    ENDED("已结束"),
}

/** 考试与倒计时列表状态（E01）。 */
data class ExamListUiState(
    val filter: ExamFilter = ExamFilter.UPCOMING,
    val categoryFilter: String = "",
    val availableCategories: List<String> = emptyList(),
    val exams: List<Exam> = emptyList(),
    val now: LocalDateTime = LocalDateTime.now(),
    val message: String = "",
    val hasSchoolAccount: Boolean = false,
)

/** 教务考试查询面板状态（已登录用户按学期与类别直连查询并一键同步）。 */
data class SchoolExamQueryUiState(
    val open: Boolean = false,
    val loadingOptions: Boolean = false,
    val querying: Boolean = false,
    val syncing: Boolean = false,
    val terms: List<SchoolExamTermOption> = emptyList(),
    val selectedTerm: String = "",
    val categories: List<SchoolExamCategoryOption> = listOf(
        SchoolExamCategoryOption("", "全部"),
        SchoolExamCategoryOption("3", "期末"),
        SchoolExamCategoryOption("1", "补考"),
    ),
    val selectedCategory: String = "",
    val results: List<Exam> = emptyList(),
    val queried: Boolean = false,
    val serverNotice: String = "",
    val error: String? = null,
)

private object NoopSchoolExamPort : SchoolExamPort {
    override suspend fun loadQueryOptions(): Result<SchoolExamQueryOptions> =
        Result.failure(IllegalStateException("教务考试查询不可用"))
    override suspend fun queryExams(termValue: String, categoryCode: String): Result<SchoolExamQueryResult> =
        Result.failure(IllegalStateException("教务考试查询不可用"))
    override suspend fun syncSemesterExams(termValue: String): Result<SchoolExamSyncSummary> =
        Result.failure(IllegalStateException("教务考试同步不可用"))
    override suspend fun syncDefaultSemester(): Result<SchoolExamSyncSummary> =
        Result.failure(IllegalStateException("教务考试同步不可用"))
}

private object NoopSchoolAuthPort : SchoolAuthPort {
    override fun observeConnections(): Flow<List<SchoolConnection>> = flowOf(emptyList())
    override fun observeActiveConnection(): Flow<SchoolConnection?> = flowOf(null)
    override suspend fun getConnection(connectionId: String): SchoolConnection? = null
    override suspend fun historyAccount(connectionId: String): String? = null
    override suspend fun login(account: String, password: String, rememberPassword: Boolean): SchoolLoginResult =
        error("unused")
    override suspend fun restoreSession(connectionId: String): SchoolLoginResult = error("unused")
    override suspend fun fetchProfile(connectionId: String): Result<SchoolProfile> = Result.failure(IllegalStateException())
    override suspend fun logout(connectionId: String, clearSavedPassword: Boolean) = Unit
    override suspend fun deleteConnection(connectionId: String) = Unit
    override suspend fun clearHistory(keepConnectionId: String) = Unit
}

/**
 * 考试与倒计时列表 ViewModel：
 * - 按近期/全部/已结束及分类过滤，30 秒重算倒计时；
 * - 下拉刷新走 F05 协调器（`RefreshResource.EXAMS` 自动同步教务当前学期考试）；
 * - 支持在教务查询面板中按任意学期与类别（全部 / 期末 / 补考）查询并一键同步入库。
 */
@HiltViewModel
class ExamListViewModel @Inject constructor(
    private val repository: ExamRepositoryPort,
    private val refreshCoordinator: RefreshCoordinatorPort,
    private val schoolExam: SchoolExamPort,
    schoolAuth: SchoolAuthPort,
    private val clock: Clock,
) : ViewModel() {

    /** 兼容既有 3 参数单测构造函数。 */
    constructor(
        repository: ExamRepositoryPort,
        refreshCoordinator: RefreshCoordinatorPort,
        clock: Clock,
    ) : this(
        repository = repository,
        refreshCoordinator = refreshCoordinator,
        schoolExam = NoopSchoolExamPort,
        schoolAuth = NoopSchoolAuthPort,
        clock = clock,
    )

    private val filter = MutableStateFlow(ExamFilter.UPCOMING)
    private val categoryFilter = MutableStateFlow("")
    private val message = MutableStateFlow("")
    private val manualRefreshing = MutableStateFlow(false)
    private val manualRefreshTick = MutableStateFlow(0L)

    /** 下拉刷新结果顶部胶囊提示。 */
    val refreshNotice = MutableStateFlow<String?>(null)

    private val _schoolQuery = MutableStateFlow(SchoolExamQueryUiState())
    val schoolQuery: StateFlow<SchoolExamQueryUiState> = _schoolQuery.asStateFlow()

    private val hasSchoolAccountFlow: Flow<Boolean> = schoolAuth.observeActiveConnection()
        .map { conn -> conn != null && conn.status != SchoolConnectionStatus.LOGGED_OUT }

    private val tick = combine(
        flow {
            while (true) {
                emit(Unit)
                delay(30_000)
            }
        },
        manualRefreshTick,
    ) { _, _ ->
        LocalDateTime.now(clock)
    }

    val state: StateFlow<ExamListUiState> = combine(
        repository.observeAll(),
        filter,
        categoryFilter,
        message,
        combine(tick, hasSchoolAccountFlow) { now, connected -> now to connected },
    ) { all, selected, selectedCategory, text, (now, connected) ->
        val categories = all.map { it.type.trim().ifBlank { "考试" } }.distinct()
        val resolvedCategory = selectedCategory.takeIf { it.isNotEmpty() && it in categories }.orEmpty()
        ExamListUiState(
            filter = selected,
            categoryFilter = resolvedCategory,
            availableCategories = categories,
            exams = arrange(all, selected, resolvedCategory, now),
            now = now,
            message = text,
            hasSchoolAccount = connected,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExamListUiState())

    val refreshing: StateFlow<Boolean> = manualRefreshing.asStateFlow()

    fun setFilter(value: ExamFilter) {
        filter.value = value
    }

    fun setCategoryFilter(category: String) {
        categoryFilter.value = category.trim()
    }

    fun clearMessage() {
        message.value = ""
    }

    fun consumeRefreshNotice() {
        refreshNotice.value = null
    }

    fun refresh() {
        if (manualRefreshing.value) return
        manualRefreshing.value = true
        refreshNotice.value = null
        manualRefreshTick.value += 1
        viewModelScope.launch {
            try {
                val result = refreshCoordinator.refresh(RefreshResource.EXAMS)
                refreshNotice.value = result.message.ifBlank {
                    if (result.outcome == RefreshOutcome.SUCCESS) "刷新成功"
                    else "刷新未完成，本地考试已保留"
                }
            } catch (cancelled: CancellationException) {
                currentCoroutineContext().ensureActive()
                refreshNotice.value = "刷新已取消，请重试"
            } catch (_: Exception) {
                refreshNotice.value = "刷新失败，本地考试已保留"
            } finally {
                manualRefreshing.value = false
            }
        }
    }

    /** 打开教务考试查询面板并加载学期列表与默认学期考试。 */
    fun openSchoolQuery() {
        val current = _schoolQuery.value
        _schoolQuery.value = current.copy(open = true, error = null)
        if (current.terms.isNotEmpty() && current.selectedTerm.isNotBlank()) {
            if (!current.queried) {
                runSchoolQuery(current.selectedTerm, current.selectedCategory)
            }
            return
        }
        viewModelScope.launch {
            _schoolQuery.value = _schoolQuery.value.copy(loadingOptions = true, error = null)
            schoolExam.loadQueryOptions()
                .onSuccess { options ->
                    val defaultTerm = options.defaultTerm
                    _schoolQuery.value = _schoolQuery.value.copy(
                        loadingOptions = false,
                        terms = options.terms,
                        selectedTerm = defaultTerm,
                        categories = options.categories,
                        selectedCategory = "",
                    )
                    if (defaultTerm.isNotBlank()) {
                        runSchoolQuery(defaultTerm, "")
                    }
                }
                .onFailure { failure ->
                    _schoolQuery.value = _schoolQuery.value.copy(
                        loadingOptions = false,
                        error = failure.message ?: "加载教务学期失败",
                    )
                }
        }
    }

    fun dismissSchoolQuery() {
        _schoolQuery.value = _schoolQuery.value.copy(open = false)
    }

    fun selectSchoolQueryTerm(termValue: String) {
        if (termValue == _schoolQuery.value.selectedTerm) return
        _schoolQuery.value = _schoolQuery.value.copy(selectedTerm = termValue, error = null)
        runSchoolQuery(termValue, _schoolQuery.value.selectedCategory)
    }

    fun selectSchoolQueryCategory(categoryCode: String) {
        if (categoryCode == _schoolQuery.value.selectedCategory) return
        _schoolQuery.value = _schoolQuery.value.copy(selectedCategory = categoryCode, error = null)
        val term = _schoolQuery.value.selectedTerm
        if (term.isNotBlank()) {
            runSchoolQuery(term, categoryCode)
        }
    }

    fun retrySchoolQuery() {
        val current = _schoolQuery.value
        if (current.terms.isEmpty()) {
            openSchoolQuery()
        } else if (current.selectedTerm.isNotBlank()) {
            runSchoolQuery(current.selectedTerm, current.selectedCategory)
        }
    }

    private fun runSchoolQuery(termValue: String, categoryCode: String) {
        viewModelScope.launch {
            _schoolQuery.value = _schoolQuery.value.copy(querying = true, error = null)
            schoolExam.queryExams(termValue = termValue, categoryCode = categoryCode)
                .onSuccess { result ->
                    if (_schoolQuery.value.selectedTerm == termValue &&
                        _schoolQuery.value.selectedCategory == categoryCode
                    ) {
                        _schoolQuery.value = _schoolQuery.value.copy(
                            querying = false,
                            results = result.exams,
                            queried = true,
                            serverNotice = result.serverNotice,
                            error = null,
                        )
                    }
                }
                .onFailure { failure ->
                    if (_schoolQuery.value.selectedTerm == termValue &&
                        _schoolQuery.value.selectedCategory == categoryCode
                    ) {
                        _schoolQuery.value = _schoolQuery.value.copy(
                            querying = false,
                            error = failure.message ?: "查询考试安排失败",
                        )
                    }
                }
        }
    }

    /** 将所选学期的全部教务考试原子同步到本地考试库。 */
    fun syncSelectedSchoolTerm() {
        val term = _schoolQuery.value.selectedTerm
        if (term.isBlank() || _schoolQuery.value.syncing) return
        viewModelScope.launch {
            _schoolQuery.value = _schoolQuery.value.copy(syncing = true, error = null)
            schoolExam.syncSemesterExams(term)
                .onSuccess { summary ->
                    _schoolQuery.value = _schoolQuery.value.copy(syncing = false, open = false)
                    message.value = if (summary.count > 0) {
                        "已同步 ${summary.semester} 共 ${summary.count} 场考试"
                    } else {
                        "${summary.semester} 暂无考试安排"
                    }
                }
                .onFailure { failure ->
                    _schoolQuery.value = _schoolQuery.value.copy(
                        syncing = false,
                        error = failure.message ?: "同步考试失败",
                    )
                }
        }
    }

    fun save(exam: Exam) {
        viewModelScope.launch {
            runCatching {
                val previous = repository.observeAll().first()
                repository.save(exam)
                previous
            }.onSuccess { previous ->
                val overlap = previous.firstOrNull { it.id != exam.id && overlaps(it, exam) }
                message.value = if (overlap != null) {
                    "已保存；与「${overlap.subject}」时间重叠，请留意"
                } else {
                    "已保存「${exam.subject}」"
                }
            }.onFailure { message.value = it.message ?: "保存失败" }
        }
    }

    /** 仅作提示：同一天且时刻区间相交（任一方缺时刻则同日即提示），不自动改排。 */
    private fun overlaps(left: Exam, right: Exam): Boolean {
        if (left.status == ExamStatus.CANCELLED) return false
        if (left.date != right.date) return false
        val leftStart = left.startTimeOrNull()
        val leftEnd = left.endTimeOrNull()
        val rightStart = right.startTimeOrNull()
        val rightEnd = right.endTimeOrNull()
        if (leftStart == null || leftEnd == null || rightStart == null || rightEnd == null) {
            return true
        }
        return leftStart < rightEnd && rightStart < leftEnd
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            runCatching { repository.delete(id) }
                .onSuccess { message.value = "已删除" }
                .onFailure { message.value = it.message ?: "删除失败" }
        }
    }

    private fun arrange(
        all: List<Exam>,
        selected: ExamFilter,
        category: String,
        now: LocalDateTime,
    ): List<Exam> {
        val scoped = if (category.isEmpty()) {
            all
        } else {
            all.filter { (it.type.trim().ifBlank { "考试" }) == category }
        }
        val upcoming = scoped
            .filter { ExamCountdown.phase(it, now) == ExamPhase.UPCOMING || ExamCountdown.phase(it, now) == ExamPhase.IN_PROGRESS }
            .sortedWith(compareBy({ it.date }, { it.startTime }))
        val ended = scoped
            .filter { it !in upcoming }
            .sortedByDescending { it.date }
        return when (selected) {
            ExamFilter.UPCOMING -> upcoming
            ExamFilter.ALL -> upcoming + ended
            ExamFilter.ENDED -> ended
        }
    }
}
