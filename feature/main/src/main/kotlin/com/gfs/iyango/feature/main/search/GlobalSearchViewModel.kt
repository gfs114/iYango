package com.gfs.iyango.feature.main.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gfs.iyango.core.domain.AppSettingsPort
import com.gfs.iyango.core.domain.CampusGlobalSearch
import com.gfs.iyango.core.domain.ExamRepositoryPort
import com.gfs.iyango.core.domain.GlobalSearchCategory
import com.gfs.iyango.core.domain.GlobalSearchResultItem
import com.gfs.iyango.core.domain.GradeRepositoryPort
import com.gfs.iyango.core.domain.PrivacyLockScope
import com.gfs.iyango.core.domain.PrivacyLockSessionPort
import com.gfs.iyango.core.domain.ScheduleDataPort
import com.gfs.iyango.core.domain.SchoolAuthPort
import com.gfs.iyango.core.domain.SearchableDestination
import com.gfs.iyango.core.domain.TimetableRepositoryPort
import com.gfs.iyango.core.model.Course
import com.gfs.iyango.core.model.Exam
import com.gfs.iyango.core.model.GradeRecord
import com.gfs.iyango.core.model.Timetable
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** 全局搜索页状态。 */
data class GlobalSearchUiState(
    val query: String = "",
    val category: GlobalSearchCategory = GlobalSearchCategory.ALL,
    val results: List<GlobalSearchResultItem> = emptyList(),
    val gradesLocked: Boolean = false,
    val suggestedDestinations: List<SearchableDestination> = DEFAULT_SUGGESTIONS,
) {
    companion object {
        val DEFAULT_SUGGESTIONS: List<SearchableDestination> = CampusGlobalSearch.BuiltInDestinations
            .filter {
                it.route in setOf(
                    "aiassistant",
                    "exams",
                    "classroom",
                    "aiimport",
                    "reminder",
                    "privacy",
                    "systementries",
                    "timetablecompare",
                )
            }
    }
}

private data class SearchCorpus(
    val courses: List<Course>,
    val timetablesById: Map<Long, Timetable>,
    val exams: List<Exam>,
    val grades: List<GradeRecord>,
)

/**
 * 端内全局搜索 ViewModel：
 * - 汇总本地全部课表课程、考试/作业、离线成绩缓存与全部内置功能页；
 * - 成绩开启生物识别隐私锁且未解锁时，严格屏蔽真实分数并仅展示锁定引导项。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GlobalSearchViewModel @Inject constructor(
    timetableRepository: TimetableRepositoryPort,
    scheduleData: ScheduleDataPort,
    examRepository: ExamRepositoryPort,
    schoolAuth: SchoolAuthPort,
    gradeRepository: GradeRepositoryPort,
    appSettings: AppSettingsPort,
    lockSession: PrivacyLockSessionPort,
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val categoryFlow = MutableStateFlow(GlobalSearchCategory.ALL)

    private val timetablesAndCourses: Flow<Pair<Map<Long, Timetable>, List<Course>>> =
        timetableRepository.observeAll().flatMapLatest { tables ->
            val byId = tables.associateBy { it.id }
            if (tables.isEmpty()) {
                flowOf(byId to emptyList())
            } else {
                combine(tables.map { scheduleData.observeCourses(it.id) }) { lists ->
                    val merged = lists.asList()
                        .flatten()
                        .filter { it.overrideOfId == 0L && it.enabled }
                    byId to merged
                }
            }
        }

    private val localGrades: Flow<List<GradeRecord>> = schoolAuth.observeConnections()
        .map { connections ->
            connections.maxByOrNull { it.lastLoginAt }
        }
        .flatMapLatest { active ->
            if (active == null) {
                flowOf(emptyList())
            } else {
                val accountKey = active.accountSubject.ifEmpty { active.id }
                gradeRepository.observeRecords(accountKey, GradeRepositoryPort.ALL_SEMESTERS)
                    .flatMapLatest { allPartition ->
                        if (allPartition.isNotEmpty()) {
                            flowOf(allPartition)
                        } else {
                            gradeRepository.observeSemesters(accountKey).flatMapLatest { terms ->
                                if (terms.isEmpty()) {
                                    flowOf(emptyList())
                                } else {
                                    combine(terms.map { term -> gradeRepository.observeRecords(accountKey, term) }) { arr ->
                                        val seen = linkedMapOf<String, GradeRecord>()
                                        arr.forEach { list ->
                                            list.forEach { rec -> seen.putIfAbsent(rec.stableKey, rec) }
                                        }
                                        seen.values.toList()
                                    }
                                }
                            }
                        }
                    }
            }
        }

    private val corpusFlow: Flow<SearchCorpus> = combine(
        timetablesAndCourses,
        examRepository.observeAll(),
        localGrades,
    ) { (timetablesById, courses), exams, grades ->
        SearchCorpus(
            courses = courses,
            timetablesById = timetablesById,
            exams = exams,
            grades = grades,
        )
    }

    private val gradesLockedFlow: Flow<Boolean> = combine(
        appSettings.appPreferences.map { it.biometricLockGrades },
        lockSession.unlockedScopes,
    ) { lockEnabled, unlocked ->
        lockEnabled && PrivacyLockScope.GRADES !in unlocked
    }

    val uiState: StateFlow<GlobalSearchUiState> = combine(
        queryFlow,
        categoryFlow,
        corpusFlow,
        gradesLockedFlow,
    ) { query, category, corpus, gradesLocked ->
        val results = CampusGlobalSearch.search(
            query = query,
            category = category,
            courses = corpus.courses,
            timetablesById = corpus.timetablesById,
            exams = corpus.exams,
            grades = corpus.grades,
            gradesLocked = gradesLocked,
        )
        GlobalSearchUiState(
            query = query,
            category = category,
            results = results,
            gradesLocked = gradesLocked,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GlobalSearchUiState())

    fun updateQuery(value: String) {
        queryFlow.value = value
    }

    fun selectCategory(category: GlobalSearchCategory) {
        categoryFlow.value = category
    }
}
