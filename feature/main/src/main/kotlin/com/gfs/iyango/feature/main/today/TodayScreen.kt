package com.gfs.iyango.feature.main.today

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gfs.iyango.core.designsystem.component.EmptyState
import com.gfs.iyango.core.designsystem.component.GlassTopBar
import com.gfs.iyango.core.designsystem.component.GlassScaffold
import com.gfs.iyango.core.designsystem.component.GlassTopBarIconButton
import com.gfs.iyango.core.designsystem.component.ErrorState
import com.gfs.iyango.core.designsystem.component.LoadingState
import com.gfs.iyango.core.designsystem.component.RefreshNoticeCapsule
import com.gfs.iyango.core.designsystem.component.SectionHeader
import com.gfs.iyango.core.designsystem.component.StatusBadge
import com.gfs.iyango.core.designsystem.liquidglass.GlassMaterial
import com.gfs.iyango.core.designsystem.liquidglass.GlassSurface
import com.gfs.iyango.core.designsystem.liquidglass.GlassTier
import com.gfs.iyango.core.designsystem.liquidglass.LiquidButton
import com.gfs.iyango.core.designsystem.liquidglass.LiquidFilterChip
import com.gfs.iyango.core.designsystem.liquidglass.LiquidModalBottomSheet
import com.gfs.iyango.core.designsystem.liquidglass.LocalGlassBackdrop
import com.gfs.iyango.core.designsystem.liquidglass.LocalGlassHasWallpaper
import com.gfs.iyango.core.designsystem.liquidglass.isGlassLightTheme
import com.gfs.iyango.core.designsystem.liquidglass.rememberGlassTier
import com.gfs.iyango.core.designsystem.motion.AppMotion
import com.gfs.iyango.core.designsystem.motion.LocalMotionEnabled
import com.gfs.iyango.core.designsystem.motion.motionPress
import com.gfs.iyango.core.designsystem.motion.motionReveal
import com.gfs.iyango.core.designsystem.theme.CourseSwatch
import com.gfs.iyango.core.designsystem.theme.IYangoThemePreview
import com.gfs.iyango.core.designsystem.theme.LocalBrand
import com.gfs.iyango.core.designsystem.theme.tabular
import com.gfs.iyango.core.designsystem.tokens.BasaltRadii
import com.gfs.iyango.core.designsystem.tokens.BasaltSpacing
import com.gfs.iyango.core.designsystem.tokens.BasaltTheme
import com.gfs.iyango.core.model.HomeModule
import com.gfs.iyango.core.model.HomePreferences
import com.gfs.iyango.core.model.HomeShortcut
import com.gfs.iyango.core.domain.AiAssistantShareBus
import com.gfs.iyango.core.domain.AiAssistantSharePayload
import com.gfs.iyango.core.domain.BuildingTransferDetector
import com.gfs.iyango.core.domain.BuildingTransferWarning
import com.gfs.iyango.core.domain.CampusBriefingGenerator
import com.gfs.iyango.core.domain.CampusBriefingScope
import com.gfs.iyango.core.domain.CourseOccurrence
import com.gfs.iyango.core.domain.OutdoorWeatherAlert
import com.gfs.iyango.core.domain.OutdoorWeatherSeverity
import com.gfs.iyango.core.domain.PartnerScheduleCalculator
import com.gfs.iyango.core.domain.PartnerSlotStatus
import com.gfs.iyango.core.domain.PartnerTodaySummary
import com.gfs.iyango.core.domain.TodayCourseTiming
import kotlinx.coroutines.flow.StateFlow
import androidx.lifecycle.repeatOnLifecycle
import com.gfs.iyango.core.model.Course
import com.gfs.iyango.core.model.SchoolConnectionStatus
import com.gfs.iyango.feature.main.ai.AiRobotIcon
import com.gfs.iyango.feature.main.coursedetail.CourseDetailDialog
import com.gfs.iyango.feature.main.coursedetail.CourseDetailSource
import com.gfs.iyango.feature.main.coursedetail.CourseDetailSources
import com.gfs.iyango.feature.main.coursedetail.LocalCourseDetailSources
import com.gfs.iyango.feature.main.coursedetail.courseDetailViewport
import com.gfs.iyango.core.designsystem.liquidglass.glassContentFillColor
import com.gfs.iyango.feature.main.coursedetail.rememberCourseDetailSource
import com.gfs.iyango.feature.main.isDarkTheme
import java.time.LocalDate

/**
 * 今日页（契约 §2）：资料卡 → 今日课程 → 快捷入口 → 月历卡 → 明日安排。
 *
 * @param bottomPadding 液态玻璃 Dock 占位高度：作为列表尾部 contentPadding，
 *   让内容滚动时穿过 Dock 下方被玻璃折射。
 * @param onOpenSchedule 快捷入口外跳课表 Tab。
 * @param onOpenGrades 快捷入口外跳成绩 Tab。
 * @param onOpenImportExport 导入导出入口（W9 导航）。
 * @param onOpenSemesterManage 学期管理入口。
 * @param onOpenSchool 教务账号入口。
 * @param onAddCourse 新建课程入口。
 * @param onEditCourse 课程编辑入口（参数为课程 id）。
 * @param onCopyCourse 课程复制入口（参数为来源课程 id）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    bottomPadding: Dp = 96.dp,
    onOpenSchedule: () -> Unit = {},
    onOpenGrades: () -> Unit = {},
    onOpenImportExport: () -> Unit = {},
    onOpenSemesterManage: () -> Unit = {},
    onOpenCourseManage: () -> Unit = {},
    onOpenExams: () -> Unit = {},
    onOpenSchool: () -> Unit = {},
    onAddCourse: () -> Unit = {},
    onEditCourse: (Long) -> Unit = {},
    onCopyCourse: (Long) -> Unit = {},
    onOpenHomeSettings: () -> Unit = {},
    onOpenClassroom: () -> Unit = {},
    onOpenTimetableManage: () -> Unit = {},
    onOpenSettingsBackup: () -> Unit = {},
    onOpenCreditProgress: () -> Unit = {},
    onOpenAiAssistant: () -> Unit = {},
    onOpenCompare: () -> Unit = {},
    onOpenGlobalSearch: () -> Unit = {},
    viewModel: TodayViewModel = hiltViewModel(),
    homePreferences: HomePreferences? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle(minActiveState = androidx.lifecycle.Lifecycle.State.STARTED)
    val detailRequest by viewModel.detailRequest.collectAsStateWithLifecycle(minActiveState = androidx.lifecycle.Lifecycle.State.STARTED)
    val sources = remember { CourseDetailSources() }
    var detailSource by remember { mutableStateOf<CourseDetailSource?>(null) }
    var showBriefingSheet by remember { mutableStateOf(false) }
    val detailDays by viewModel.detailDays.collectAsStateWithLifecycle(minActiveState = androidx.lifecycle.Lifecycle.State.STARTED)
    val displaySettings by viewModel.displaySettings.collectAsStateWithLifecycle(minActiveState = androidx.lifecycle.Lifecycle.State.STARTED)
    val message by viewModel.message.collectAsStateWithLifecycle(minActiveState = androidx.lifecycle.Lifecycle.State.STARTED)
    // Disposal must use the visibility captured when this receiver was registered.
    // A rememberUpdatedState delegate would read the next tab's visibility during cleanup.
    val tabActive = com.gfs.iyango.feature.main.LocalMainTabActive.current

    val home = homePreferences ?: viewModel.preferences.collectAsStateWithLifecycle().value
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()
    val visible = tabActive && lifecycleState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
    val context = LocalContext.current
    val secondsVisible = home.isVisible(HomeModule.TODAY)
    val boundaryVisible = HomeModule.entries.any { it != HomeModule.SHORTCUTS && home.isVisible(it) }
    val readyForTiming = state is TodayUiState.Ready
    LaunchedEffect(lifecycleOwner, tabActive) {
        if (tabActive) lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            viewModel.resumeLocalObservation()
            kotlinx.coroutines.awaitCancellation()
        }
    }
    LaunchedEffect(lifecycleOwner, tabActive, secondsVisible, boundaryVisible, readyForTiming) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            viewModel.refreshNow(java.time.ZoneId.systemDefault())
            viewModel.setTimingActive(tabActive && boundaryVisible && readyForTiming, seconds = secondsVisible)
            try { kotlinx.coroutines.awaitCancellation() } finally { viewModel.setTimingActive(false) }
        }
    }
    DisposableEffect(context, tabActive, viewModel) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
                viewModel.refreshNow(java.time.ZoneId.systemDefault())
            }
        }
        if (tabActive) {
            val filter = android.content.IntentFilter().apply {
                addAction(android.content.Intent.ACTION_TIME_CHANGED)
                addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED)
                addAction(android.content.Intent.ACTION_DATE_CHANGED)
            }
            context.registerReceiver(receiver, filter)
        }
        onDispose { if (tabActive) context.unregisterReceiver(receiver) }
    }

    LaunchedEffect(message, tabActive) {
        if (!message.isNullOrEmpty() && !tabActive) {
            viewModel.consumeMessage()
        }
    }

    TodayPageLayout(
        state = state,
        onProfileClick = onOpenSchool,
        onOpenHomeSettings = onOpenHomeSettings,
        onOpenAiAssistant = onOpenAiAssistant,
        onOpenGlobalSearch = onOpenGlobalSearch,
        overlay = { innerPadding ->
        RefreshNoticeCapsule(
            message = if (tabActive) message else null,
            onDismiss = viewModel::consumeMessage,
            topPadding = innerPadding.calculateTopPadding(),
        )
    }) { innerPadding ->
        Box(Modifier.fillMaxSize().motionReveal(state::class)) {
            when (val current = state) {
                TodayUiState.FirstLoading -> Box(Modifier.fillMaxSize().padding(innerPadding)) {
                    if (visible) LoadingState() else Text("正在加载")
                }
                TodayUiState.NoTimetable -> Column(Modifier.fillMaxSize().padding(innerPadding)) {
                    EmptyState(
                        icon = Icons.Filled.DateRange,
                        title = "还没有课表",
                    )
                    com.gfs.iyango.core.designsystem.liquidglass.LiquidButton(
                        onClick = onOpenSemesterManage,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text("去创建学期")
                    }
                }
                is TodayUiState.Error -> Box(Modifier.fillMaxSize().padding(innerPadding)) {
                    ErrorState(
                        title = "加载失败",
                        detail = current.message,
                        onRetry = viewModel::retryLocalLoad,
                    )
                }
                is TodayUiState.Ready -> {
                    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle(minActiveState = androidx.lifecycle.Lifecycle.State.STARTED)
                    val pullState = rememberPullToRefreshState()
                    PullToRefreshBox(
                        isRefreshing = refreshing,
                        onRefresh = viewModel::refresh,
                        state = pullState,
                        modifier = Modifier.fillMaxSize(),
                        indicator = {
                            PullToRefreshDefaults.Indicator(
                                state = pullState,
                                isRefreshing = refreshing,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = innerPadding.calculateTopPadding()),
                            )
                        },
                    ) {
                        androidx.compose.runtime.CompositionLocalProvider(LocalCourseDetailSources provides sources) {
                            TodayReadyContent(
                                state = current,
                                bottomPadding = bottomPadding,
                                topPadding = innerPadding.calculateTopPadding(),
                                paletteLight = displaySettings.paletteLight,
                                paletteDark = displaySettings.paletteDark,
                                onCourseClick = { row ->
                                    detailSource = sources.takeClicked()
                                    viewModel.openDetail(row)
                                },
                                onQuickTile = { id ->
                                    when (id) {
                                        HomeShortcut.GRADES.id -> onOpenGrades()
                                        HomeShortcut.IMPORT_EXPORT.id -> onOpenImportExport()
                                        HomeShortcut.COURSES.id -> onOpenCourseManage()
                                        HomeShortcut.SEMESTER.id -> onOpenSemesterManage()
                                        HomeShortcut.SCHEDULE.id -> onOpenSchedule()
                                        HomeShortcut.EXAMS.id -> onOpenExams()
                                        HomeShortcut.CLASSROOM.id -> onOpenClassroom()
                                        HomeShortcut.TIMETABLES.id -> onOpenTimetableManage()
                                        HomeShortcut.SCHOOL.id -> onOpenSchool()
                                        HomeShortcut.SETTINGS_BACKUP.id -> onOpenSettingsBackup()
                                        HomeShortcut.CREDIT_PROGRESS.id -> onOpenCreditProgress()
                                        HomeShortcut.AI_ASSISTANT.id -> onOpenAiAssistant()
                                    }
                                },
                                home = home,
                                timing = viewModel.timing,
                                onOpenSchedule = onOpenSchedule,
                                onOpenExams = onOpenExams,
                                onOpenCompare = onOpenCompare,
                                onOpenBriefing = { showBriefingSheet = true },
                                onProfileClick = onOpenSchool,
                                onApplyMakeupWeekday = viewModel::applyMakeupWeekday,
                                onRestoreTemporaryDay = viewModel::restoreTemporaryDay,
                            )
                        }
                    }
                }
            }
        }
    }

    val detailRoot = state as? TodayUiState.Ready
    if (showBriefingSheet && detailRoot != null) {
        CampusBriefingBottomSheet(
            state = detailRoot,
            onDismiss = { showBriefingSheet = false },
            onAskAi = { promptText ->
                showBriefingSheet = false
                AiAssistantShareBus.offer(AiAssistantSharePayload(text = promptText))
                onOpenAiAssistant()
            },
        )
    }
    TodayDetailResetEffect(
        timetableId = detailRoot?.timetable?.id,
        semester = detailRoot?.semester,
        onReset = viewModel::closeDetail,
    )

    detailRequest?.let { occurrences ->
        val ready = state as? TodayUiState.Ready
        if (ready != null) {
            val tabActive = com.gfs.iyango.feature.main.LocalMainTabActive.current
            var adjustTarget by remember(occurrences, detailRoot?.timetable?.id, detailRoot?.semester, tabActive) { mutableStateOf<TodayAdjustTarget?>(null) }
            val entryContext = todayDetailContext(detailDays.firstOrNull { it.date == occurrences.firstOrNull()?.date }, ready, occurrences.first().course)
            if (adjustTarget == null) CourseDetailDialog(
                source = detailSource,
                courses = occurrences.map { it.course },
                timeSlots = entryContext.timeSlots,
                displayedWeek = entryContext.week,
                paletteLight = displaySettings.paletteLight,
                paletteDark = displaySettings.paletteDark,
                occurrenceEntries = occurrences,
                onAdjust = {},
                onDelete = { _, _ -> },
                onRestoreOccurrence = { occurrence ->
                    val day = detailDays.firstOrNull { it.date == occurrence.date }
                    day?.timetable?.let { viewModel.restoreTemporaryDay(it.id, day.date) }
                },
                onEdit = { course -> onEditCourse(course.id) },
                onCopy = { course -> viewModel.closeDetail(); onCopyCourse(course.id) },
                onDeleteEntry = { course, scope, occurrence ->
                    viewModel.deleteCourse(
                        course,
                        scope,
                        occurrence?.let { entry -> detailDays.firstOrNull { it.date == entry.date } }?.let { day -> com.gfs.iyango.core.domain.CourseRules.weekOfDate(day.semester, day.date) } ?: ready.detailWeek,
                        occurrence?.anchorDate?.toString().orEmpty(),
                    )
                },
                onAdjustEntry = { course, occurrence ->
                    detailSource = null
                    adjustTarget = TodayAdjustTarget(
                        course = course,
                        sourceDate = occurrence?.anchorDate?.toString().orEmpty(),
                        occurrenceId = occurrence?.occurrenceId,
                    )
                },
                onDismiss = viewModel::closeDetail,
            )
            adjustTarget?.takeIf { tabActive }?.let { target ->
                val targetDay = detailDays.firstOrNull { day -> day.occurrences.any { it.occurrenceId == target.occurrenceId } }
                val targetContext = todayDetailContext(targetDay, ready, target.course)
                val targetSemester = targetContext.semester
                val targetWeek = targetContext.week
                com.gfs.iyango.feature.main.coursedetail.ScheduleAdjustmentDialog(
                    course = target.course,
                    displayedWeek = targetWeek,
                    semester = targetSemester,
                    totalWeeks = targetSemester?.totalWeeks ?: 20,
                    sectionCount = targetContext.sectionCount,
                    sourceOccurrenceId = target.occurrenceId,
                    queryTargetDay = viewModel::targetDay,
                    timeSlots = targetContext.timeSlots,
                    onApply = { targetWeek, day, startSection, endSection, temporary, confirmedDay ->
                        viewModel.applyAdjustment(
                            target.course,
                            targetWeek,
                            day,
                            startSection,
                            endSection,
                            target.sourceDate,
                            temporary,
                        confirmedDay,
                        )
                        adjustTarget = null
                    },
                    onDismiss = { adjustTarget = null },
                )
            }
        }
    }
}

@Composable
private fun TodayDetailResetEffect(
    timetableId: Long?,
    semester: com.gfs.iyango.core.model.Semester?,
    onReset: () -> Unit,
) {
    val tabActive = com.gfs.iyango.feature.main.LocalMainTabActive.current
    val currentOnReset by androidx.compose.runtime.rememberUpdatedState(onReset)
    LaunchedEffect(tabActive, timetableId, semester) { currentOnReset() }
}

/** Fixed chrome for every state; the initial inset scrolls away with ready content. */
@Composable
internal fun TodayPageLayout(
    state: TodayUiState,
    onProfileClick: () -> Unit,
    onOpenHomeSettings: () -> Unit = {},
    onOpenAiAssistant: () -> Unit = {},
    onOpenGlobalSearch: () -> Unit = {},
    overlay: @Composable (PaddingValues) -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    GlassScaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        // Root tabs already receive a Dock footprint including navigation-bar insets.
        // GlassTopBar owns the status-bar inset; do not apply either system inset twice.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { GlassTopBar(
            title = "今日",
            actions = {
                GlassTopBarIconButton(onClick = onOpenGlobalSearch) {
                    Icon(Icons.Filled.Search, contentDescription = "全局搜索")
                }
                GlassTopBarIconButton(onClick = onOpenAiAssistant) {
                    Icon(AiRobotIcon, contentDescription = "AI 助理")
                }
                GlassTopBarIconButton(onClick = onOpenHomeSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "首页设置")
                }
                GlassTopBarIconButton(onClick = onProfileClick) {
                    Icon(Icons.Filled.Person, contentDescription = "教务账号")
                }
            },
        ) },
        overlay = overlay,
        content = content,
    )
}

/** 就绪态内容。 */
@Composable
internal fun TodayReadyContent(
    state: TodayUiState.Ready,
    bottomPadding: Dp,
    topPadding: Dp,
    paletteLight: List<String>,
    paletteDark: List<String>,
    onCourseClick: (OccurrenceRow) -> Unit,
    onQuickTile: (String) -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenExams: () -> Unit,
    onProfileClick: () -> Unit,
    home: HomePreferences = HomePreferences(),
    timing: StateFlow<TodayCourseTiming>? = null,
    animateLayoutChanges: Boolean = false,
    onApplyMakeupWeekday: (LocalDate, Int) -> Unit = { _, _ -> },
    onRestoreTemporaryDay: (Long, LocalDate) -> Unit = { _, _ -> },
    onOpenCompare: () -> Unit = {},
    onOpenBriefing: () -> Unit = {},
) {
    val animateItems = animateLayoutChanges && LocalMotionEnabled.current
    val visibleModules = remember(home) {
        home.sanitized().moduleOrder.filter { it !in home.hiddenModules && it != HomeModule.EXAMS.id }
    }
    val list = rememberLazyListState()
    val previousOrder = remember { arrayOf(visibleModules) }
    SideEffect {
        if (!animateLayoutChanges && previousOrder[0] != visibleModules) {
            // Key anchoring would keep the old first module on screen after saving,
            // even when it has moved far down the list.
            list.requestScrollToItem(0)
        }
        previousOrder[0] = visibleModules
    }
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().courseDetailViewport(topPadding, bottomPadding),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp,
            end = 16.dp,
            // Keep the first card below the header, while allowing it to scroll behind it.
            top = topPadding + 8.dp,
            bottom = bottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        visibleModules.forEach { id ->
            // 各首页模块结构差异大，contentType 必须按模块区分，否则整列同类型会被错误复用。
            item(key = id, contentType = id) {
                val placement = if (animateItems) Modifier.animateItem(
                    fadeInSpec = tween(AppMotion.Content),
                    placementSpec = tween(AppMotion.Reorder),
                    fadeOutSpec = tween(AppMotion.Content),
                ) else Modifier
                Column(placement, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (id != HomeModule.PROFILE.id) {
                        SectionHeader(
                            title = homeModuleTitle(id),
                            trailing = if (id == HomeModule.TODAY.id) {
                                {
                                    val basalt = BasaltTheme.colors
                                    val briefingShape = RoundedCornerShape(BasaltRadii.full)
                                    GlassSurface(
                                        material = GlassMaterial.CONTROL,
                                        shape = briefingShape,
                                        modifier = Modifier
                                            .clip(briefingShape)
                                            .clickable(onClick = onOpenBriefing),
                                    ) {
                                        Text(
                                            text = "今日简报",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = basalt.ink,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                        )
                    }
                    when (id) {
                        HomeModule.PROFILE.id -> ProfileCard(state, onProfileClick)
                        HomeModule.TODAY.id -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            TodayCoursesSection(
                                state = state,
                                paletteLight = paletteLight,
                                paletteDark = paletteDark,
                                onCourseClick = onCourseClick,
                                onOpenSchedule = onOpenSchedule,
                                timing = timing,
                                onApplyMakeupWeekday = onApplyMakeupWeekday,
                                onRestoreTemporaryDay = onRestoreTemporaryDay,
                            )
                            state.partnerSummary?.let { partner ->
                                PartnerTodayCard(summary = partner, onClick = onOpenCompare)
                            }
                        }
                        HomeModule.SHORTCUTS.id -> QuickTiles(
                            home.quickActions.filter { it != HomeShortcut.EXAMS.id },
                            onQuickTile,
                        )
                        HomeModule.CALENDAR.id -> MonthCalendarCard(state, paletteLight, paletteDark)
                        HomeModule.TOMORROW.id -> TomorrowSection(state, paletteLight, paletteDark, onCourseClick)
                        HomeModule.EXAMS.id -> UpcomingExamsSection(state.upcomingExams, onOpenExams)
                    }
                }
            }
        }
        if (visibleModules.isEmpty()) item {
            Text("首页模块已全部隐藏", modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

    }
}

/** 近期考试摘要（E01）：无数据时保留可点击入口，引导进入考试安排页。 */
@Composable
private fun UpcomingExamsSection(exams: List<UpcomingExam>, onClick: () -> Unit) {
    val brand = LocalBrand.current
    val cardShape = RoundedCornerShape(BasaltRadii.card)
    val rowShape = RoundedCornerShape(BasaltRadii.row)
    if (exams.isEmpty()) {
        GlassSurface(
            material = GlassMaterial.CONTENT,
            shape = cardShape,
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .clickable(onClick = onClick),
        ) {
            Text(
                text = "近期没有考试安排",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(BasaltSpacing.cardPadding),
            )
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(BasaltSpacing.rowGap)) {
        exams.forEach { item ->
            GlassSurface(
                material = GlassMaterial.CONTENT,
                shape = rowShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(rowShape)
                    .clickable(onClick = onClick),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = item.exam.subject,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = buildString {
                                append(item.exam.date)
                                if (item.exam.startTime.isNotBlank()) {
                                    append(" ")
                                    append(item.exam.startTime)
                                } else {
                                    append(" 时间待定")
                                }
                                if (item.exam.location.isNotBlank()) {
                                    append(" ")
                                    append(item.exam.location)
                                }
                            },
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(shape = RoundedCornerShape(BasaltRadii.full), color = brand.brandSoft) {
                        Text(
                            text = item.countdown,
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = brand.onBrandSoft,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 资料卡（§2.1）：Basalt Period 28dp 鹅卵石卡 + 44dp 玄武岩圆形徽标。 */
@Composable
private fun ProfileCard(state: TodayUiState.Ready, onClick: () -> Unit) {
    val basalt = BasaltTheme.colors
    val cardShape = RoundedCornerShape(BasaltRadii.card)
    val connection = state.connection?.takeUnless { it.status == SchoolConnectionStatus.LOGGED_OUT }
    val name = connection?.profile?.displayName?.takeIf { it.isNotBlank() }
        ?: connection?.maskedAccount?.takeIf { it.isNotBlank() } ?: "同学"
    GlassSurface(
        material = GlassMaterial.CONTENT,
        shape = cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(BasaltSpacing.cardPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "${greetingText(state.now.hour)}，$name",
                    style = MaterialTheme.typography.headlineSmall,
                    color = basalt.ink,
                )
                val holiday = state.todayHoliday
                if (holiday != null || state.isTemporaryDay) {
                    val (badgeBg, badgeInk) = when {
                        state.isTemporaryDay -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                        holiday?.isOffDay == true -> basalt.successContainer to basalt.onSuccessContainer
                        else -> basalt.warningContainer to basalt.onWarningContainer
                    }
                    val badgeLabel = when {
                        state.isTemporaryDay -> "调休补课中"
                        holiday?.isOffDay == true -> "假 ${holiday.name}"
                        holiday != null -> "调 ${holiday.name}"
                        else -> ""
                    }
                    Surface(
                        shape = RoundedCornerShape(BasaltRadii.full),
                        color = badgeBg,
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeInk,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(basalt.basalt),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "教务账号",
                    tint = basalt.onBasalt,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** 今日课程区（§2.3/§2.4）。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodayCoursesSection(
    state: TodayUiState.Ready,
    paletteLight: List<String> = emptyList(),
    paletteDark: List<String> = emptyList(),
    onCourseClick: (OccurrenceRow) -> Unit,
    onOpenSchedule: () -> Unit,
    timing: StateFlow<TodayCourseTiming>? = null,
    onApplyMakeupWeekday: (LocalDate, Int) -> Unit = { _, _ -> },
    onRestoreTemporaryDay: (Long, LocalDate) -> Unit = { _, _ -> },
    onOpenCompare: () -> Unit = {},
) {
    val basalt = BasaltTheme.colors
    val todayOccurrences = remember(state.todayRows) { state.todayRows.map { it.occurrence } }
    Column(verticalArrangement = Arrangement.spacedBy(BasaltSpacing.rowGap)) {
        val holiday = state.todayHoliday
        if (holiday != null && !holiday.isOffDay && !state.isTemporaryDay) {
            GlassSurface(
                material = GlassMaterial.CONTENT,
                shape = RoundedCornerShape(BasaltRadii.panel),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "${holiday.name}调休补课",
                        style = MaterialTheme.typography.labelLarge,
                        color = basalt.warning,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        (1..5).forEach { weekday ->
                            LiquidFilterChip(
                                selected = holiday.makeupWeekday == weekday,
                                onClick = { onApplyMakeupWeekday(state.today, weekday) },
                                label = { Text(com.gfs.iyango.core.model.DayLabels.shortLabel(weekday)) },
                            )
                        }
                    }
                }
            }
        } else if (state.isTemporaryDay) {
            GlassSurface(
                material = GlassMaterial.CONTENT,
                shape = RoundedCornerShape(BasaltRadii.row),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "当日已使用临时替换课表",
                        style = MaterialTheme.typography.labelMedium,
                        color = LocalBrand.current.onBrandSoft,
                    )
                    androidx.compose.material3.TextButton(
                        onClick = { onRestoreTemporaryDay(state.timetable.id, state.today) },
                    ) {
                        Text("恢复原课表")
                    }
                }
            }
        }
        if (timing == null) HomeTimingCard(state.timing, todayOccurrences) {
            val target = state.timing.current ?: state.timing.next
            if (target != null) onCourseClick(OccurrenceRow(target, TodayCourseTiming.status(target, state.timing.now))) else onOpenSchedule()
        }
        else HomeTimingCollector(timing, todayOccurrences, onCourseClick)
        state.todayRows.forEach { row ->
            CourseRow(row, paletteLight, paletteDark) { onCourseClick(row) }
        }
    }
}

@Composable
private fun HomeTimingCollector(
    timing: StateFlow<TodayCourseTiming>,
    dayOccurrences: List<CourseOccurrence>,
    onCourseClick: (OccurrenceRow) -> Unit,
) {
    val live = timing.collectAsStateWithLifecycle()
    // 只在「当前/下一节课本身」变化时刷新静态快照，秒级 now 变化交给叶子组件。
    // 键必须是整条课程数据（而不是 occurrenceId/date）：编辑当前课或下一节课的
    // 名称、教室、时间后 id 不变，只认 id 会让卡片一直显示旧内容。
    val snapshot = live.value
    val stable = remember(
        snapshot.current,
        snapshot.next,
        snapshot.overlappingCount,
        snapshot.unknownTimeCount,
    ) { snapshot }
    HomeTimingCard(stable = stable, liveState = live, dayOccurrences = dayOccurrences) {
        val target = live.value.current ?: live.value.next
        if (target != null) {
            onCourseClick(OccurrenceRow(target, TodayCourseTiming.status(target, live.value.now)))
        }
    }
}

@Composable
internal fun HomeTimingCard(
    timing: TodayCourseTiming,
    dayOccurrences: List<CourseOccurrence> = emptyList(),
    onClick: () -> Unit = {},
) {
    HomeTimingCard(stable = timing, liveState = rememberUpdatedState(timing), dayOccurrences = dayOccurrences, onClick = onClick)
}

/**
 * 首页核心聚焦卡：融合 Basalt Period 34dp 玄武岩主碑 + Horizon Sliver 渐细光弧
 * + Flight Deck 精密等宽倒计时仪表，作为首页唯一深色视觉锚点。
 */
@Composable
private fun HomeTimingCard(
    stable: TodayCourseTiming,
    liveState: State<TodayCourseTiming>,
    dayOccurrences: List<CourseOccurrence>,
    onClick: () -> Unit,
) {
    val basalt = BasaltTheme.colors
    val timing = stable
    val occurrence = timing.current ?: timing.next
    val inClass = timing.current != null
    val backdrop = LocalGlassBackdrop.current
    val hasWallpaper = LocalGlassHasWallpaper.current
    val glassTier = rememberGlassTier()
    val isGlassWallpaper = backdrop != null && hasWallpaper && glassTier != GlassTier.BASIC
    val lightGlass = isGlassLightTheme()
    val onDarkSurface = !isGlassWallpaper || !lightGlass
    val heroPrimaryInk = if (onDarkSurface) Color.White else basalt.ink
    val heroSecondaryInk = if (onDarkSurface) Color.White.copy(alpha = 0.80f) else basalt.text
    val heroTertiaryInk = if (onDarkSurface) Color.White.copy(alpha = 0.68f) else basalt.secondary
    val heroLabelInk = if (onDarkSurface) Color.White.copy(alpha = 0.72f) else basalt.secondary
    val ctaFill = if (isGlassWallpaper) basalt.basalt else basalt.ctaOnSlabFill
    val ctaInk = if (isGlassWallpaper) basalt.onBasalt else basalt.ctaOnSlabInk
    val transferWarning = remember(dayOccurrences, timing.current, timing.next) {
        BuildingTransferDetector.detectForTiming(dayOccurrences, timing)
    }
    val timeFormatter = remember { java.time.format.DateTimeFormatter.ofPattern("HH:mm") }
    val source = remember(occurrence?.occurrenceId, occurrence?.date) { MutableInteractionSource() }
    val indication = if (LocalMotionEnabled.current) LocalIndication.current else null
    val slabShape = RoundedCornerShape(BasaltRadii.slab)
    val titleStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
    val detailSource = rememberCourseDetailSource(
        occurrence?.course,
        occurrence?.occurrenceId,
        if (isGlassWallpaper) glassContentFillColor() else basalt.slabMid,
        heroPrimaryInk,
        titleStyle,
        BasaltRadii.slab,
    )
    val focus = Triple(occurrence?.occurrenceId, occurrence?.date, inClass)
    val slabBrush = remember(basalt.slabTop, basalt.slabMid, basalt.slabLow) {
        Brush.linearGradient(
            colors = listOf(basalt.slabTop, basalt.slabMid, basalt.slabLow),
            start = Offset(Float.POSITIVE_INFINITY, 0f),
            end = Offset(0f, Float.POSITIVE_INFINITY),
        )
    }

    val cardBody: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = BasaltSpacing.cardPadding, vertical = 22.dp)
                .motionReveal(focus),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Flight Deck 实时状态脉冲点
                    if (inClass) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(basalt.liveDot)
                                .border(1.5.dp, if (onDarkSurface) Color.White else basalt.pebble, CircleShape),
                        )
                    }
                    Text(
                        text = homeTimingTitle(timing),
                        style = MaterialTheme.typography.labelLarge,
                        color = heroLabelInk,
                        modifier = Modifier.semantics {
                            liveRegion = LiveRegionMode.Polite
                            contentDescription = listOfNotNull(homeTimingTitle(timing), occurrence?.course?.name).joinToString("，")
                        },
                    )
                }
                // Basalt Period 扁平双色几何徽章（纯白 + 暖灰 + 炭黑细线；浅色玻璃下自动反转保持高对比）
                BasaltTimingEmblem(
                    emblemGrey = if (onDarkSurface) basalt.emblemGrey else basalt.outline,
                    dialFill = if (onDarkSurface) Color.White else basalt.basalt,
                    detailInk = if (onDarkSurface) basalt.slabMid else basalt.onBasalt,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(BasaltRadii.row))
                    .clickable(
                        enabled = occurrence != null,
                        interactionSource = source,
                        indication = indication,
                        onClick = { detailSource.select(); onClick() },
                    )
                    .motionPress(source, enabled = occurrence != null),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (occurrence != null) {
                    Text(
                        text = occurrence.course.name,
                        modifier = detailSource.titleModifier,
                        style = titleStyle,
                        color = heroPrimaryInk,
                    )
                    val location = listOf(occurrence.course.classroom, occurrence.course.teacher)
                        .filter { it.isNotBlank() }
                        .joinToString("\n")
                    if (location.isNotEmpty()) {
                        Text(
                            text = location,
                            style = MaterialTheme.typography.bodyMedium,
                            color = heroSecondaryInk,
                        )
                    }
                    val start = TodayCourseTiming.startAt(occurrence)
                    val end = TodayCourseTiming.endAt(occurrence)
                    Text(
                        text = "${occurrence.date.monthValue}月${occurrence.date.dayOfMonth}日 ${start.format(timeFormatter)}-${end.format(timeFormatter)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = heroTertiaryInk,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (inClass) "距下课" else "距上课",
                                style = MaterialTheme.typography.labelMedium,
                                color = heroTertiaryInk,
                            )
                            // 只有秒级文本会随 tick 重组，卡片其余部分保持稳定。
                            HomeCountdownText(
                                liveState = liveState,
                                accentOnSlab = inClass,
                                onDarkSurface = onDarkSurface,
                            )
                        }
                        // Basalt Period 胶囊 CTA（深色玻璃/玄武岩主碑用纯白胶囊，浅色玻璃用玄武岩胶囊）
                        Surface(
                            shape = RoundedCornerShape(BasaltRadii.full),
                            color = ctaFill,
                            contentColor = ctaInk,
                        ) {
                            Text(
                                text = "查看详情",
                                style = MaterialTheme.typography.labelLarge,
                                color = ctaInk,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            )
                        }
                    }
                    if (inClass) key(occurrence.occurrenceId, occurrence.date, occurrence.startMinute, occurrence.endMinute) {
                        HomeCourseProgress(liveState, onDarkSurface = onDarkSurface)
                    }
                }
                if (timing.overlappingCount > 1) {
                    Text(
                        text = "同时有 ${timing.overlappingCount} 门课程进行中",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = heroSecondaryInk,
                    )
                }
                if (timing.unknownTimeCount > 0) {
                    Text(
                        text = "另有 ${timing.unknownTimeCount} 门课程时间待确认",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = heroSecondaryInk,
                    )
                }
                if (inClass && timing.next != null) {
                    val next = requireNotNull(timing.next)
                    Text(
                        text = "下一门：${next.course.name} ${next.date.monthValue}月${next.date.dayOfMonth}日 ${TodayCourseTiming.startAt(next).format(timeFormatter)}-${TodayCourseTiming.endAt(next).format(timeFormatter)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = heroTertiaryInk,
                    )
                }
                transferWarning?.let { warning ->
                    BuildingTransferPill(warning = warning, showGap = true, onDarkSlab = onDarkSurface)
                }
            }
        }
    }

    if (isGlassWallpaper) {
        // 开启自定义壁纸时回归液态玻璃管线，与资料卡、课程行保持统一通透折射质感
        GlassSurface(
            material = GlassMaterial.CONTENT,
            shape = slabShape,
            modifier = Modifier
                .fillMaxWidth()
                .then(detailSource.cardModifier),
        ) {
            cardBody()
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(detailSource.cardModifier)
                .shadow(
                    elevation = if (basalt.isDark) 0.dp else 10.dp,
                    shape = slabShape,
                    ambientColor = Color.Black.copy(alpha = 0.16f),
                    spotColor = Color.Black.copy(alpha = 0.18f),
                )
                .clip(slabShape)
                .background(slabBrush)
                .border(1.dp, basalt.slabRim, slabShape),
        ) {
            // Horizon Sliver 暖琥珀微光（仅无壁纸玄武岩主碑在右上角轻微晕开）
            if (occurrence != null) {
                val glowColor = if (inClass) basalt.horizonGlowWarm else basalt.horizonGlowCool
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(glowColor, Color.Transparent),
                            center = Offset(size.width * 0.86f, size.height * 0.12f),
                            radius = size.width * 0.65f,
                        ),
                        radius = size.width * 0.65f,
                        center = Offset(size.width * 0.86f, size.height * 0.12f),
                    )
                }
            }
            cardBody()
        }
    }
}

/** Basalt Period 扁平双色几何徽标（纯白 + 暖灰 + 炭黑细线，零渐变零外描边）。 */
@Composable
private fun BasaltTimingEmblem(
    emblemGrey: Color,
    dialFill: Color,
    detailInk: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(width = 36.dp, height = 32.dp)) {
        // 右侧竖向灰胶囊
        drawRoundRect(
            color = emblemGrey,
            topLeft = Offset(size.width * 0.48f, size.height * 0.06f),
            size = Size(size.width * 0.44f, size.height * 0.88f),
            cornerRadius = CornerRadius(size.width * 0.22f, size.width * 0.22f),
        )
        // 左侧圆形时盘
        val r = size.height * 0.36f
        val center = Offset(size.width * 0.36f, size.height * 0.56f)
        drawCircle(color = dialFill, radius = r, center = center)
        // 单条指针与圆心点
        drawLine(
            color = detailInk,
            start = center,
            end = Offset(center.x + r * 0.45f, center.y - r * 0.38f),
            strokeWidth = 2.2.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawCircle(color = detailInk, radius = 2.dp.toPx(), center = center)
    }
}

@Composable
private fun HomeCountdownText(
    liveState: State<TodayCourseTiming>,
    accentOnSlab: Boolean = false,
    onDarkSurface: Boolean = true,
) {
    val basalt = BasaltTheme.colors
    val textColor = when {
        accentOnSlab && onDarkSurface -> basalt.horizonCountdown
        accentOnSlab -> basalt.warning
        onDarkSurface -> Color.White
        else -> basalt.ink
    }
    // No live-region semantics: TalkBack reads this value on demand, never every second.
    Text(
        text = homeCountdownText(liveState.value),
        style = MaterialTheme.typography.displaySmall.tabular(),
        color = textColor,
    )
}

@Composable
private fun HomeCourseProgress(
    liveState: State<TodayCourseTiming>,
    onDarkSurface: Boolean = true,
) {
    val basalt = BasaltTheme.colors
    val timing = liveState.value
    val target = timing.progress.toFloat().coerceIn(0f, 1f)
    val progress = if (LocalMotionEnabled.current) {
        val animation = remember { Animatable(target) }
        var previousTick by remember { mutableStateOf(timing.now) }
        val elapsed = java.time.Duration.between(previousTick, timing.now)
        val consecutive = !elapsed.isNegative && elapsed <= java.time.Duration.ofSeconds(2)
        LaunchedEffect(timing.now, target) {
            previousTick = timing.now
            if (!consecutive) animation.snapTo(target)
            else if (animation.value != target) animation.animateTo(target, tween(AppMotion.Content))
        }
        animation.takeIf { consecutive }
    } else null
    val fraction = (progress?.value ?: target).coerceIn(0f, 1f)
    val trackColor = if (onDarkSurface) Color.White.copy(alpha = 0.16f) else basalt.ink.copy(alpha = 0.14f)
    val sliverColors = if (onDarkSurface) {
        listOf(basalt.sliverAmber, basalt.sliverWhite, basalt.sliverBlue)
    } else {
        listOf(basalt.warning, basalt.sliverAmber, basalt.info)
    }
    // Horizon Sliver 渐细暖琥珀→白→天蓝进度光轨（完整保留 ProgressBarRangeInfo 无障碍语义）
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .progressSemantics(fraction)
            .clip(RoundedCornerShape(BasaltRadii.full)),
    ) {
        drawRoundRect(
            color = trackColor,
            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
        )
        val fillWidth = (size.width * fraction).coerceAtLeast(if (fraction > 0f) size.height else 0f)
        if (fillWidth > 0f) {
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = sliverColors,
                    startX = 0f,
                    endX = fillWidth,
                ),
                size = Size(fillWidth, size.height),
                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
            )
        }
    }
}

/** courseRow（§2.4）：Basalt Pebble Row 22dp + Flight Deck 等宽时刻列 + 裁剪防方角水波纹。 */
@Composable
private fun CourseRow(
    row: OccurrenceRow,
    paletteLight: List<String> = emptyList(),
    paletteDark: List<String> = emptyList(),
    onClick: () -> Unit,
) {
    val dark = isDarkTheme()
    val rowShape = RoundedCornerShape(BasaltRadii.row)
    val source = rememberCourseDetailSource(
        row.occurrence.course, row.occurrence.occurrenceId, glassContentFillColor(),
        MaterialTheme.colorScheme.onSurface, MaterialTheme.typography.titleMedium, BasaltRadii.row,
    )
    val swatch = CourseSwatch.forCourse(
        row.occurrence.course.color,
        row.occurrence.course.id,
        dark,
        paletteLight,
        paletteDark,
    )
    GlassSurface(
        material = GlassMaterial.CONTENT,
        shape = rowShape,
        modifier = Modifier
            .fillMaxWidth()
            .then(source.cardModifier)
            .clip(rowShape)
            .clickable { source.select(); onClick() },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 66.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.width(50.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = row.startText,
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = row.endText,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(
                Modifier
                    .size(width = 4.dp, height = 28.dp)
                    .clip(RoundedCornerShape(BasaltRadii.full))
                    .background(swatch.ink),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = row.occurrence.course.name,
                    modifier = source.titleModifier,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val detail = listOfNotNull(
                    row.occurrence.course.classroom.takeIf { it.isNotBlank() },
                    row.occurrence.course.teacher.takeIf { it.isNotBlank() },
                ).joinToString(" ")
                if (detail.isNotEmpty()) {
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                row.transferWarning?.let { warning ->
                    Spacer(Modifier.height(2.dp))
                    BuildingTransferPill(warning = warning)
                }
                row.outdoorWeather?.let { alert ->
                    Spacer(Modifier.height(2.dp))
                    OutdoorWeatherPill(alert = alert)
                }
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BuildingTransferPill(
    warning: BuildingTransferWarning,
    showGap: Boolean = false,
    onDarkSlab: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val basalt = BasaltTheme.colors
    val fill = if (onDarkSlab) basalt.sliverAmber.copy(alpha = 0.22f) else basalt.warningContainer
    val ink = if (onDarkSlab) Color(0xFFFCD34D) else basalt.onWarningContainer
    Surface(
        shape = RoundedCornerShape(BasaltRadii.full),
        color = fill,
        modifier = modifier,
    ) {
        Text(
            text = if (showGap) warning.detailLabel else warning.label,
            style = MaterialTheme.typography.labelSmall.tabular(),
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun OutdoorWeatherPill(
    alert: OutdoorWeatherAlert,
    modifier: Modifier = Modifier,
) {
    val basalt = BasaltTheme.colors
    val (fill, ink) = when (alert.severity) {
        OutdoorWeatherSeverity.WARNING -> basalt.errorContainer to basalt.onErrorContainer
        OutdoorWeatherSeverity.ADVISORY -> basalt.warningContainer to basalt.onWarningContainer
        OutdoorWeatherSeverity.NORMAL -> basalt.infoContainer to basalt.onInfoContainer
    }
    Surface(
        shape = RoundedCornerShape(BasaltRadii.full),
        color = fill,
        modifier = modifier,
    ) {
        Text(
            text = alert.badgeText,
            style = MaterialTheme.typography.labelSmall,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
}

private fun homeShortcutIcon(shortcut: HomeShortcut): ImageVector = when (shortcut) {
    HomeShortcut.AI_ASSISTANT -> AiRobotIcon
    HomeShortcut.SCHEDULE -> Icons.Filled.DateRange
    HomeShortcut.TIMETABLES -> Icons.AutoMirrored.Filled.List
    HomeShortcut.COURSES -> Icons.Filled.Edit
    HomeShortcut.EXAMS -> Icons.Filled.CheckCircle
    HomeShortcut.GRADES -> Icons.Filled.Star
    HomeShortcut.CREDIT_PROGRESS -> Icons.Filled.Build
    HomeShortcut.CLASSROOM -> Icons.Filled.Place
    HomeShortcut.SCHOOL -> Icons.Filled.Person
    HomeShortcut.SEMESTER -> Icons.Filled.DateRange
    HomeShortcut.IMPORT_EXPORT -> Icons.Filled.Refresh
    HomeShortcut.SETTINGS_BACKUP -> Icons.Filled.Settings
}

/** Adaptive columns retain empty cells so odd final items never stretch. */
@Composable
internal fun QuickTiles(ids: List<String>, onTile: (String) -> Unit) {
    val shortcuts = ids.mapNotNull { id -> HomeShortcut.entries.firstOrNull { it.id == id } }
    val basalt = BasaltTheme.colors
    val indication = if (LocalMotionEnabled.current) LocalIndication.current else null
    GlassSurface(
        material = GlassMaterial.CONTENT,
        shape = RoundedCornerShape(BasaltRadii.card),
        modifier = Modifier.fillMaxWidth(),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(14.dp)) {
            val columns = when { maxWidth >= 840.dp -> 4; maxWidth >= 560.dp -> 3; else -> 2 }
            Column(verticalArrangement = Arrangement.spacedBy(BasaltSpacing.rowGap)) {
                if (shortcuts.isEmpty()) {
                    Text(
                        "未设置快捷入口",
                        Modifier.padding(8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                shortcuts.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(BasaltSpacing.rowGap)) {
                        repeat(columns) { index ->
                            val shortcut = row.getOrNull(index)
                            if (shortcut == null) Spacer(Modifier.weight(1f)) else key(shortcut.id) {
                                val source = remember { MutableInteractionSource() }
                                val tileShape = RoundedCornerShape(BasaltRadii.dayBox)
                                Row(
                                    Modifier
                                        .weight(1f)
                                        .heightIn(min = 50.dp)
                                        .semantics(mergeDescendants = true) { role = Role.Button }
                                        .clip(tileShape)
                                        .background(basalt.chip)
                                        .clickable(interactionSource = source, indication = null) { onTile(shortcut.id) }
                                        .motionPress(source)
                                        .indication(source, indication)
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = homeShortcutIcon(shortcut),
                                        contentDescription = null,
                                        tint = basalt.ink,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = homeShortcutTitle(shortcut.id),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = basalt.ink,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 月历卡（§2.6）：Basalt Period 28dp 鹅卵石卡，今日以 1.5dp 描边圆角方框标示，日期等宽。 */
@Composable
private fun MonthCalendarCard(
    state: TodayUiState.Ready,
    paletteLight: List<String> = emptyList(),
    paletteDark: List<String> = emptyList(),
) {
    val basalt = BasaltTheme.colors
    val brand = LocalBrand.current
    val calendar = remember(state.month, state.today) { monthCalendar(state.month, state.today) }
    val dark = isDarkTheme()
    GlassSurface(
        material = GlassMaterial.CONTENT,
        shape = RoundedCornerShape(BasaltRadii.card),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(BasaltSpacing.cardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    monthTitleText(state.month),
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    fontWeight = FontWeight.Bold,
                    color = basalt.ink,
                )
                Spacer(Modifier.width(8.dp))
                Surface(shape = RoundedCornerShape(BasaltRadii.full), color = basalt.chip) {
                    Text(
                        text = if (state.week > 0) "第 ${state.week} 周" else "假期",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = basalt.text,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }
            Row(Modifier.fillMaxWidth()) {
                listOf("一", "二", "三", "四", "五", "六", "日").forEach { day ->
                    Text(
                        day,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            calendar.weeks.forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { date ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            if (date != null) {
                                val isToday = date == calendar.today
                                val hasCourse = date in state.busyDates
                                val dayShape = RoundedCornerShape(10.dp)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(dayShape)
                                            .then(
                                                if (isToday) {
                                                    Modifier.border(1.5.dp, basalt.ink, dayShape)
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            date.dayOfMonth.toString(),
                                            style = MaterialTheme.typography.labelMedium.tabular(),
                                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isToday) basalt.ink else basalt.secondary,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(4.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (hasCourse) {
                                                    CourseSwatch.forCourse(
                                                        null,
                                                        date.dayOfMonth.toLong(),
                                                        dark,
                                                        paletteLight,
                                                        paletteDark,
                                                    ).ink
                                                } else {
                                                    Color.Transparent
                                                },
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 明日安排（§2.7）。 */
@Composable
private fun TomorrowSection(
    state: TodayUiState.Ready,
    paletteLight: List<String> = emptyList(),
    paletteDark: List<String> = emptyList(),
    onCourseClick: (OccurrenceRow) -> Unit,
) {
    if (state.tomorrowRows.isEmpty()) {
        GlassSurface(
            material = GlassMaterial.CONTENT,
            shape = RoundedCornerShape(BasaltRadii.card),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(BasaltSpacing.cardPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "明天没有课，好好休息",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(BasaltSpacing.rowGap)) {
            state.tomorrowRows.forEach { row ->
                CourseRow(
                    row = row,
                    paletteLight = paletteLight,
                    paletteDark = paletteDark,
                    onClick = { onCourseClick(row) },
                )
            }
        }
    }
}

/** 亮色预览：月历卡 + 课程行静态样张。 */
@Preview(name = "今日 - 亮色", showBackground = true)
@Composable
private fun TodayLightPreview() {
    IYangoThemePreview(darkTheme = false) {
        Surface {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(title = "今日课程")
                CourseRow(
                    row = OccurrenceRow(
                        occurrence = com.gfs.iyango.core.domain.CourseOccurrence(
                            occurrenceId = "preview",
                            course = Course(id = 1, name = "数据结构", classroom = "A303", teacher = "李老师"),
                            date = LocalDate.of(2026, 10, 24),
                            startMinute = 10 * 60,
                            endMinute = 11 * 60 + 40,
                            isOverride = false,
                        ),
                        status = com.gfs.iyango.core.domain.CourseStatus.IN_PROGRESS,
                    ),
                    onClick = {},
                )
                MonthCalendarCard(
                    state = TodayUiState.Ready(
                        timetable = com.gfs.iyango.core.model.Timetable(id = 1, name = "我的课表"),
                        semester = null,
                        week = 7,
                        today = LocalDate.of(2026, 10, 24),
                        todayRows = emptyList(),
                        tomorrow = LocalDate.of(2026, 10, 25),
                        tomorrowRows = emptyList(),
                        busyDates = setOf(LocalDate.of(2026, 10, 26)),
                        month = java.time.YearMonth.of(2026, 10),
                        timeSlots = emptyList(),
                        detailCourses = emptyList(),
                    ),
                )
            }
        }
    }
}

/** 暗色预览。 */
@Preview(name = "今日 - 暗色", showBackground = true)
@Composable
private fun TodayDarkPreview() {
    IYangoThemePreview(darkTheme = true) {
        Surface {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(title = "明日安排")
                CourseRow(
                    row = OccurrenceRow(
                        occurrence = com.gfs.iyango.core.domain.CourseOccurrence(
                            occurrenceId = "preview",
                            course = Course(id = 2, name = "大学英语", classroom = "B201", teacher = "王老师"),
                            date = LocalDate.of(2026, 10, 25),
                            startMinute = 14 * 60,
                            endMinute = 15 * 60 + 40,
                            isOverride = false,
                        ),
                        status = com.gfs.iyango.core.domain.CourseStatus.NOT_STARTED,
                    ),
                    onClick = {},
                )
            }
        }
    }
}

/** 今日页单次调整目标：课程 + 该次发生的原始日期锚点。 */
private data class TodayAdjustTarget(
    val course: Course,
    val sourceDate: String,
    val occurrenceId: String? = null,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartnerTodayCard(
    summary: PartnerTodaySummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val basalt = BasaltTheme.colors
    val cardShape = RoundedCornerShape(BasaltRadii.card)
    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .clickable(onClick = onClick),
        shape = cardShape,
        material = GlassMaterial.CONTENT,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(BasaltSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "双人实时",
                    style = MaterialTheme.typography.titleMedium,
                    color = basalt.ink,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    summary.syncEndMinute?.let { min ->
                        StatusBadge(text = "${PartnerScheduleCalculator.formatMinute(min)} 同时下课")
                    }
                    summary.nextCommonFree?.let { free ->
                        StatusBadge(text = "共空 ${free.format()}")
                    }
                }
            }
            // 去除卡片套卡片：单层 28dp 鹅卵石卡内以 1dp 细竖线自然分隔两列。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PartnerSideTile(
                    label = "我",
                    status = summary.myStatus,
                    remainingCount = summary.myRemainingCount,
                    modifier = Modifier.weight(1f),
                )
                VerticalDivider(
                    modifier = Modifier.fillMaxHeight().padding(vertical = 2.dp),
                    thickness = 1.dp,
                    color = basalt.hairline,
                )
                PartnerSideTile(
                    label = summary.partnerName,
                    status = summary.partnerStatus,
                    remainingCount = summary.partnerRemainingCount,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PartnerSideTile(
    label: String,
    status: PartnerSlotStatus,
    remainingCount: Int,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrand.current
    Column(
        modifier = modifier.padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (remainingCount > 0) {
                Text(
                    text = "余${remainingCount}节",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        when (status) {
            is PartnerSlotStatus.InClass -> {
                Text(
                    text = "上课中 剩${status.minutesRemaining}分",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    fontWeight = FontWeight.SemiBold,
                    color = brand.onBrandSoft,
                    maxLines = 1,
                )
                Text(
                    text = status.occurrence.course.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildString {
                    val room = status.occurrence.course.classroom.trim()
                    if (room.isNotEmpty()) {
                        append(room)
                        append(' ')
                    }
                    append(PartnerScheduleCalculator.formatMinute(status.occurrence.startMinute ?: 0))
                    append('-')
                    append(PartnerScheduleCalculator.formatMinute(status.occurrence.endMinute ?: 0))
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            is PartnerSlotStatus.Upcoming -> {
                Text(
                    text = "${status.minutesUntil}分钟后",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    fontWeight = FontWeight.SemiBold,
                    color = brand.onBrandSoft,
                    maxLines = 1,
                )
                Text(
                    text = status.occurrence.course.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildString {
                    val room = status.occurrence.course.classroom.trim()
                    if (room.isNotEmpty()) {
                        append(room)
                        append(' ')
                    }
                    append(PartnerScheduleCalculator.formatMinute(status.occurrence.startMinute ?: 0))
                    append('-')
                    append(PartnerScheduleCalculator.formatMinute(status.occurrence.endMinute ?: 0))
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            PartnerSlotStatus.FinishedToday -> {
                Text(
                    text = "今日已完结",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            PartnerSlotStatus.FreeToday -> {
                Text(
                    text = "今日空闲",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun CampusBriefingBottomSheet(
    state: TodayUiState.Ready,
    onDismiss: () -> Unit,
    onAskAi: (String) -> Unit,
) {
    var scope by remember { mutableStateOf(CampusBriefingScope.TODAY) }
    val briefing = remember(state, scope) {
        val scopedDays = if (scope == CampusBriefingScope.TODAY) {
            state.effectiveDays.filter { it.date == state.today }
        } else {
            state.effectiveDays
        }
        CampusBriefingGenerator.generate(
            scope = scope,
            days = scopedDays,
            exams = state.allExams,
            outdoorWeatherByOccurrenceId = state.outdoorWeatherAlerts,
            now = state.now,
            partnerCommonFreeToday = listOfNotNull(state.partnerSummary?.nextCommonFree),
            partnerLabel = state.partnerSummary?.partnerName.orEmpty(),
        )
    }

    LiquidModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = briefing.scope.label,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CampusBriefingScope.entries.forEach { candidate ->
                    LiquidFilterChip(
                        selected = scope == candidate,
                        onClick = { scope = candidate },
                        label = { Text(candidate.label) },
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BriefingStatChip("课程 ${briefing.totalClasses} 节")
                if (briefing.earlyMorningCount > 0) {
                    BriefingStatChip("早八 ${briefing.earlyMorningCount} 天", urgent = true)
                }
                if (briefing.transferWarningCount > 0) {
                    BriefingStatChip("跨楼 ${briefing.transferWarningCount} 处", urgent = true)
                }
                if (briefing.outdoorAdverseCount > 0) {
                    BriefingStatChip("天气预警 ${briefing.outdoorAdverseCount} 节", urgent = true)
                }
                if (briefing.upcomingExamOrTaskCount > 0) {
                    BriefingStatChip("临近 DDL ${briefing.upcomingExamOrTaskCount} 项")
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                briefing.highlights.forEach { highlight ->
                    GlassSurface(
                        material = GlassMaterial.CONTENT,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = highlight.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (highlight.urgent) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                            if (highlight.detail.isNotBlank()) {
                                Text(
                                    text = highlight.detail,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            LiquidButton(
                onClick = { onAskAi(briefing.aiPromptText) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("交给 AI 规划")
            }
        }
    }
}

@Composable
private fun BriefingStatChip(
    text: String,
    urgent: Boolean = false,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (urgent) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
        },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (urgent) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onSecondaryContainer
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
