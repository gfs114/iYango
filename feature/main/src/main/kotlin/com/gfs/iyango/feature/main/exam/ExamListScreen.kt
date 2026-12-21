@file:OptIn(ExperimentalMaterial3Api::class)

package com.gfs.iyango.feature.main.exam

import com.gfs.iyango.core.designsystem.component.GlassOverlayHeader
import com.gfs.iyango.core.designsystem.liquidglass.GlassMaterial
import com.gfs.iyango.core.designsystem.liquidglass.GlassSurface
import com.gfs.iyango.core.designsystem.liquidglass.LiquidAlertDialog
import com.gfs.iyango.core.designsystem.liquidglass.LiquidButton
import com.gfs.iyango.core.designsystem.liquidglass.LiquidFilterChip
import com.gfs.iyango.core.designsystem.liquidglass.LiquidModalBottomSheet
import com.gfs.iyango.core.designsystem.liquidglass.LiquidOutlinedButton
import com.gfs.iyango.core.designsystem.liquidglass.LiquidOutlinedTextField
import androidx.compose.material.icons.filled.Close
import com.gfs.iyango.core.designsystem.component.GlassScaffold
import com.gfs.iyango.core.designsystem.component.GlassTopBar
import com.gfs.iyango.core.designsystem.component.GlassTopBarIconButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gfs.iyango.core.designsystem.component.EmptyState
import com.gfs.iyango.core.designsystem.component.RefreshNoticeCapsule
import com.gfs.iyango.core.designsystem.theme.IYangoThemePreview
import com.gfs.iyango.core.designsystem.theme.LocalBrand
import com.gfs.iyango.core.designsystem.theme.tabular
import com.gfs.iyango.core.designsystem.tokens.BasaltRadii
import com.gfs.iyango.core.designsystem.tokens.BasaltTheme
import com.gfs.iyango.core.domain.ExamCountdown
import com.gfs.iyango.core.domain.ExamPhase
import com.gfs.iyango.core.model.Exam
import com.gfs.iyango.core.model.ExamSource
import com.gfs.iyango.core.model.ExamStatus
import com.gfs.iyango.core.model.ExamValidator
import com.gfs.iyango.feature.main.ai.AiRobotIcon
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 考试安排页（E01）：近期/全部/已结束三类列表 + 手动新增/编辑/删除。
 *
 * 学校考试导入在数据源核实前不启用；本页只管理本地考试与个人安排。
 */
@Composable
fun ExamListScreen(
    onBack: () -> Unit,
    onOpenAiImport: (() -> Unit)? = null,
    onOpenWebExamImport: (() -> Unit)? = null,
    viewModel: ExamListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val refreshNotice by viewModel.refreshNotice.collectAsStateWithLifecycle()
    val schoolQuery by viewModel.schoolQuery.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<Exam?>(null) }
    val pullState = rememberPullToRefreshState()

    LaunchedEffect(state.message) {
        if (state.message.isNotEmpty()) {
            snackbar.showSnackbar(state.message)
            viewModel.clearMessage()
        }
    }

    GlassScaffold(
        topBar = {
            GlassTopBar(
                title = "考试与作业",
                navigationIcon = {
                    GlassTopBarIconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (state.hasSchoolAccount || onOpenWebExamImport != null) {
                        GlassTopBarIconButton(
                            onClick = {
                                if (state.hasSchoolAccount) {
                                    viewModel.openSchoolQuery()
                                } else {
                                    onOpenWebExamImport?.invoke()
                                }
                            },
                        ) {
                            Icon(Icons.Filled.DateRange, contentDescription = "教务考试查询")
                        }
                    }
                    if (onOpenAiImport != null) {
                        GlassTopBarIconButton(onClick = onOpenAiImport) {
                            Icon(AiRobotIcon, contentDescription = "AI 拍图导入")
                        }
                    }
                    GlassTopBarIconButton(onClick = { editing = newExam(state.now.toLocalDate()) }) {
                        Icon(Icons.Filled.Add, contentDescription = "新增倒计时")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        overlay = { innerPadding ->
            RefreshNoticeCapsule(
                message = refreshNotice,
                onDismiss = viewModel::consumeRefreshNotice,
                topPadding = innerPadding.calculateTopPadding(),
            )
        },
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = viewModel::refresh,
            state = pullState,
            modifier = Modifier
                .fillMaxSize(),
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = refreshing,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = innerPadding.calculateTopPadding()),
                )
            },
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = innerPadding.calculateStartPadding(LocalLayoutDirection.current) + 16.dp,
                    top = innerPadding.calculateTopPadding(),
                    end = innerPadding.calculateEndPadding(LocalLayoutDirection.current) + 16.dp,
                    bottom = innerPadding.calculateBottomPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExamFilter.entries.forEach { filter ->
                                LiquidFilterChip(
                                    selected = state.filter == filter,
                                    onClick = { viewModel.setFilter(filter) },
                                    label = { Text(filter.label) },
                                )
                            }
                        }
                        if (state.availableCategories.size > 1 || state.categoryFilter.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                LiquidFilterChip(
                                    selected = state.categoryFilter.isEmpty(),
                                    onClick = { viewModel.setCategoryFilter("") },
                                    label = { Text("全部分类") },
                                )
                                state.availableCategories.forEach { cat ->
                                    LiquidFilterChip(
                                        selected = state.categoryFilter == cat,
                                        onClick = { viewModel.setCategoryFilter(cat) },
                                        label = { Text(cat) },
                                    )
                                }
                            }
                        }
                    }
                }
                if (state.exams.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Filled.Add,
                            title = if (state.filter == ExamFilter.ENDED) "暂无已结束日程" else "暂无考试或倒计时",
                            modifier = Modifier.fillParentMaxHeight(0.75f),
                        )
                    }
                } else {
                    items(items = state.exams, key = { it.id }) { exam ->
                        ExamCard(
                            exam = exam,
                            countdown = ExamCountdown.label(exam, state.now),
                            phase = ExamCountdown.phase(exam, state.now),
                            onClick = { editing = exam },
                        )
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }

    if (schoolQuery.open) {
        SchoolExamQuerySheet(
            state = schoolQuery,
            onSelectTerm = viewModel::selectSchoolQueryTerm,
            onSelectCategory = viewModel::selectSchoolQueryCategory,
            onRetry = viewModel::retrySchoolQuery,
            onSync = viewModel::syncSelectedSchoolTerm,
            onOpenWebImport = onOpenWebExamImport?.let { openWeb ->
                {
                    viewModel.dismissSchoolQuery()
                    openWeb()
                }
            },
            onDismiss = viewModel::dismissSchoolQuery,
        )
    }

    editing?.let { draft ->
        ExamEditorSheet(
            initial = draft,
            isNew = draft.id == 0L,
            onDismiss = { editing = null },
            onSave = {
                viewModel.save(it)
                editing = null
            },
            onDelete = if (draft.id > 0) {
                {
                    viewModel.delete(draft.id)
                    editing = null
                }
            } else {
                null
            },
        )
    }
}

/** 考试卡：Basalt Period 22dp 鹅卵石行 + Flight Deck 等宽精密倒计时胶囊。 */
@Composable
private fun ExamCard(
    exam: Exam,
    countdown: String,
    phase: ExamPhase,
    onClick: () -> Unit,
) {
    val brand = LocalBrand.current
    val basalt = BasaltTheme.colors
    val rowShape = RoundedCornerShape(BasaltRadii.row)
    val chipColor = when (phase) {
        ExamPhase.UPCOMING -> brand.onBrandSoft
        ExamPhase.IN_PROGRESS -> basalt.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val chipBackground = when (phase) {
        ExamPhase.UPCOMING -> brand.brandSoft
        ExamPhase.IN_PROGRESS -> basalt.errorContainer
        else -> basalt.chip
    }
    GlassSurface(
        material = GlassMaterial.CONTENT,
        shape = rowShape,
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = exam.subject,
                        style = MaterialTheme.typography.titleMedium,
                        color = basalt.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (exam.type.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = exam.type,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    text = examScheduleText(exam),
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val isExamLike = Exam.isExamLikeCategory(exam.type)
                if (isExamLike || exam.location.isNotBlank() || exam.seat.isNotBlank()) {
                    Text(
                        text = buildString {
                            if (isExamLike) {
                                append("地点：")
                                append(exam.location.ifBlank { "待定" })
                                append(" 座位：")
                                append(exam.seat.ifBlank { "待定" })
                            } else {
                                if (exam.location.isNotBlank()) append(exam.location)
                                if (exam.seat.isNotBlank()) {
                                    if (isNotEmpty()) append(" ")
                                    append("座位：").append(exam.seat)
                                }
                            }
                        },
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (exam.source == ExamSource.SCHOOL) {
                    Text(
                        text = "学校考试",
                        style = MaterialTheme.typography.labelSmall,
                        color = brand.onBrandSoft,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Surface(shape = RoundedCornerShape(BasaltRadii.full), color = chipBackground) {
                Text(
                    text = countdown,
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    fontWeight = FontWeight.SemiBold,
                    color = chipColor,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

/** 新建考试默认值：只填今天日期，时刻与地点保持待定。 */
private fun newExam(today: LocalDate) = Exam(
    source = ExamSource.MANUAL,
    date = today.toString(),
    status = ExamStatus.SCHEDULED,
)

private enum class DateTarget { START, END }

private enum class TimeTarget { START, END }

@Composable
private fun SchoolExamQuerySheet(
    state: SchoolExamQueryUiState,
    onSelectTerm: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onRetry: () -> Unit,
    onSync: () -> Unit,
    onOpenWebImport: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    LiquidModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassOverlayHeader(
                title = "教务考试查询",
                actions = {
                    GlassTopBarIconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "关闭")
                    }
                },
            )

            if (state.terms.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.terms.take(10).forEach { term ->
                        LiquidFilterChip(
                            selected = state.selectedTerm == term.value,
                            onClick = { onSelectTerm(term.value) },
                            label = { Text(term.label) },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.categories.forEach { cat ->
                    LiquidFilterChip(
                        selected = state.selectedCategory == cat.value,
                        onClick = { onSelectCategory(cat.value) },
                        label = { Text(cat.label) },
                    )
                }
            }

            if (state.serverNotice.isNotBlank()) {
                Text(
                    text = state.serverNotice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            state.error?.let { err ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    LiquidOutlinedButton(
                        onClick = onRetry,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    ) { Text("重试") }
                }
            }

            when {
                state.loadingOptions || state.querying -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                }
                state.queried && state.results.isEmpty() -> {
                    Text(
                        text = "本条件暂无考试安排",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
                state.results.isNotEmpty() -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(
                            items = state.results,
                            key = { it.sourceExamId.ifBlank { "${it.subject}|${it.date}|${it.startTime}" } },
                        ) { exam ->
                            GlassSurface(
                                material = GlassMaterial.CONTENT,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = exam.subject,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = examScheduleText(exam),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (exam.location.isNotBlank() || exam.seat.isNotBlank()) {
                                        Text(
                                            text = buildString {
                                                if (exam.location.isNotBlank()) append(exam.location)
                                                if (exam.seat.isNotBlank()) {
                                                    if (isNotEmpty()) append(" ")
                                                    append("座位 ").append(exam.seat)
                                                }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (exam.note.isNotBlank()) {
                                        Text(
                                            text = exam.note,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (onOpenWebImport != null) {
                    LiquidOutlinedButton(
                        onClick = onOpenWebImport,
                        enabled = !state.syncing,
                        modifier = Modifier.weight(1f).height(46.dp),
                    ) { Text("网页导入") }
                }
                LiquidButton(
                    onClick = onSync,
                    enabled = state.selectedTerm.isNotBlank() && !state.loadingOptions && !state.syncing,
                    modifier = Modifier.weight(1.3f).height(46.dp),
                ) { Text(if (state.syncing) "同步中…" else "同步到考试列表") }
            }
        }
    }
}

/** 新建/编辑考试底部 Sheet。 */
@Composable
private fun ExamEditorSheet(
    initial: Exam,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (Exam) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var draft by remember(initial) { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    var dateTarget by remember { mutableStateOf<DateTarget?>(null) }
    var timeTarget by remember { mutableStateOf<TimeTarget?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    val isExamLike = Exam.isExamLikeCategory(draft.type)
    LiquidModalBottomSheet(onDismissRequest = onDismiss) {
        Column {
            GlassOverlayHeader(
                title = when {
                    isNew && isExamLike -> "新建考试"
                    isNew -> "新建倒计时"
                    isExamLike -> "编辑考试"
                    else -> "编辑倒计时"
                },
                actions = {
                    GlassTopBarIconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "关闭")
                    }
                },
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Exam.COUNTDOWN_CATEGORY_PRESETS.forEach { preset ->
                        LiquidFilterChip(
                            selected = draft.type == preset,
                            onClick = { draft = draft.copy(type = preset) },
                            label = { Text(preset) },
                        )
                    }
                }
                LiquidOutlinedTextField(
                    value = draft.subject,
                    onValueChange = { draft = draft.copy(subject = it.take(40)) },
                    label = { Text(if (isExamLike) "科目或事项 *" else "事项名称 *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LiquidOutlinedTextField(
                    value = draft.type,
                    onValueChange = { draft = draft.copy(type = it.take(20)) },
                    label = { Text("分类") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiquidOutlinedButton(
                        onClick = { dateTarget = DateTarget.START },
                        modifier = Modifier.weight(1f),
                    ) { Text("日期：${draft.date.ifBlank { "未设置" }}") }
                    LiquidOutlinedButton(
                        onClick = { dateTarget = DateTarget.END },
                        modifier = Modifier.weight(1f),
                    ) { Text("结束：${draft.endDate.ifBlank { "同日" }}") }
                }
                if (draft.endDate.isNotBlank()) {
                    TextButton(onClick = { draft = draft.copy(endDate = "") }) { Text("清除跨日结束日期") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiquidOutlinedButton(
                        onClick = { timeTarget = TimeTarget.START },
                        modifier = Modifier.weight(1f),
                    ) { Text("开始：${draft.startTime.ifBlank { "待定" }}") }
                    LiquidOutlinedButton(
                        onClick = { timeTarget = TimeTarget.END },
                        modifier = Modifier.weight(1f),
                    ) { Text("结束：${draft.endTime.ifBlank { "待定" }}") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { draft = draft.copy(startTime = "") }) { Text("开始待定") }
                    TextButton(onClick = { draft = draft.copy(endTime = "") }) { Text("结束待定") }
                }
                LiquidOutlinedTextField(
                    value = draft.location,
                    onValueChange = { draft = draft.copy(location = it.take(40)) },
                    label = { Text("地点") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (isExamLike || draft.seat.isNotBlank()) {
                    LiquidOutlinedTextField(
                        value = draft.seat,
                        onValueChange = { draft = draft.copy(seat = it.take(20)) },
                        label = { Text("座位号") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                LiquidOutlinedTextField(
                    value = draft.note,
                    onValueChange = { draft = draft.copy(note = it.take(300)) },
                    label = { Text("备注") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                LiquidButton(
                    onClick = {
                        val problem = ExamValidator.validate(draft)
                        if (problem != null) {
                            error = problem
                        } else {
                            onSave(draft.copy(updatedAt = System.currentTimeMillis()))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) { Text("保存") }
                if (onDelete != null) {
                    TextButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    dateTarget?.let { target ->
        val current = when (target) {
            DateTarget.START -> draft.date
            DateTarget.END -> draft.endDate
        }
        val state = rememberDatePickerState(
            initialSelectedDateMillis = current.toDateMillisOrNull(),
        )
        DatePickerDialog(
            onDismissRequest = { dateTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        val picked = Instant.ofEpochMilli(millis)
                            .atZone(ZoneId.of("UTC")).toLocalDate().toString()
                        draft = when (target) {
                            DateTarget.START -> draft.copy(date = picked)
                            DateTarget.END -> draft.copy(endDate = picked)
                        }
                    }
                    dateTarget = null
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { dateTarget = null }) { Text("取消") }
            },
        ) { DatePicker(state = state) }
    }

    timeTarget?.let { target ->
        val current = when (target) {
            TimeTarget.START -> draft.startTime
            TimeTarget.END -> draft.endTime
        }
        val parts = current.split(":")
        val state = rememberTimePickerState(
            initialHour = parts.getOrNull(0)?.toIntOrNull() ?: 9,
            initialMinute = parts.getOrNull(1)?.toIntOrNull() ?: 0,
            is24Hour = true,
        )
        LiquidAlertDialog(
            onDismissRequest = { timeTarget = null },
            title = { Text(if (target == TimeTarget.START) "开始时间" else "结束时间", style = MaterialTheme.typography.titleLarge) },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    val text = "%02d:%02d".format(state.hour, state.minute)
                    draft = when (target) {
                        TimeTarget.START -> draft.copy(startTime = text)
                        TimeTarget.END -> draft.copy(endTime = text)
                    }
                    timeTarget = null
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { timeTarget = null }) { Text("取消") }
            },
        )
    }

    if (confirmDelete && onDelete != null) {
        LiquidAlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除「${draft.subject}」？", style = MaterialTheme.typography.titleLarge) },
            text = { Text("删除后不可恢复，学校同步记录不受影响。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            },
        )
    }
}

/** 卡片上的日期与时刻摘要。 */
private fun examScheduleText(exam: Exam): String {
    val span = if (exam.endDate.isNotBlank() && exam.endDate != exam.date) {
        "${exam.date} ~ ${exam.endDate}"
    } else {
        exam.date.ifBlank { "日期待定" }
    }
    val times = when {
        exam.startTime.isNotBlank() && exam.endTime.isNotBlank() -> "${exam.startTime}-${exam.endTime}"
        exam.startTime.isNotBlank() -> "${exam.startTime} 开始"
        Exam.isExamLikeCategory(exam.type) -> "时间待定"
        else -> ""
    }
    return listOf(span, times).filter { it.isNotBlank() }.joinToString(" ")
}

private fun String.toDateMillisOrNull(): Long? = runCatching {
    LocalDate.parse(this).atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
}.getOrNull()

/** 亮色预览。 */
@Preview(name = "考试安排 - 亮色", showBackground = true)
@Composable
private fun ExamListLightPreview() {
    IYangoThemePreview(darkTheme = false) {
        Surface {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ExamCard(
                    exam = Exam(
                        id = 1,
                        subject = "大学英语四级",
                        type = "等级考试",
                        date = LocalDate.now().plusDays(12).toString(),
                        startTime = "09:00",
                        endTime = "11:20",
                        location = "教学楼 A301",
                        seat = "A-12",
                    ),
                    countdown = "12 天后",
                    phase = ExamPhase.UPCOMING,
                    onClick = {},
                )
                ExamCard(
                    exam = Exam(
                        id = 2,
                        subject = "高等数学",
                        type = "期末考试",
                        date = LocalDate.now().minusDays(2).toString(),
                    ),
                    countdown = "已结束",
                    phase = ExamPhase.ENDED,
                    onClick = {},
                )
            }
        }
    }
}

/** 暗色预览。 */
@Preview(name = "考试安排 - 暗色", showBackground = true)
@Composable
private fun ExamListDarkPreview() {
    IYangoThemePreview(darkTheme = true) {
        Surface {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ExamCard(
                    exam = Exam(
                        id = 3,
                        subject = "数据结构",
                        type = "期末考试",
                        date = LocalDate.now().toString(),
                        startTime = "14:00",
                        endTime = "16:00",
                        location = "B204",
                    ),
                    countdown = "进行中",
                    phase = ExamPhase.IN_PROGRESS,
                    onClick = {},
                )
            }
        }
    }
}
