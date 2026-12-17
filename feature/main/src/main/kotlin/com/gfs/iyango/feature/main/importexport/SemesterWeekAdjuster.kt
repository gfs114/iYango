@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gfs.iyango.feature.main.importexport

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gfs.iyango.core.domain.SemesterWeekCalculator
import com.gfs.iyango.core.designsystem.liquidglass.LiquidAlertDialog
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 教学周定位与第 1 周开始日期双向调整控件（供全部导入预览页、教务同步页与学期管理页复用）。
 *
 * - 调整「当前周次」（步进或点选速选格）自动按本周周一反推第 1 周周一日期；
 * - 调整「第 1 周开始」日期自动重算并显示当前处于第几周。
 */
@Composable
internal fun SemesterWeekAdjuster(
    startDate: String,
    totalWeeks: Int,
    onStartDateChange: (String) -> Unit,
    onCurrentWeekChange: (Int) -> Unit,
    enabled: Boolean = true,
    autoDetectedWeek: Int = 0,
    today: LocalDate = LocalDate.now(),
    modifier: Modifier = Modifier,
) {
    val clampedTotal = totalWeeks.coerceIn(SemesterWeekCalculator.MIN_WEEKS, SemesterWeekCalculator.MAX_WEEKS)
    val parsedStart = remember(startDate, today) {
        runCatching { LocalDate.parse(startDate.trim()) }.getOrNull()
            ?: SemesterWeekCalculator.mondayOfWeek(today)
    }
    val rawWeek = remember(parsedStart, today) {
        SemesterWeekCalculator.rawWeekOfDate(parsedStart, today)
    }
    val activeWeek = rawWeek.takeIf { it in SemesterWeekCalculator.MIN_WEEKS..clampedTotal }
    val weekLabel = SemesterWeekCalculator.weekDisplayLabel(parsedStart, clampedTotal, today)

    var showWeekGrid by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "当前周次",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    if (autoDetectedWeek in SemesterWeekCalculator.MIN_WEEKS..clampedTotal &&
                        activeWeek == autoDetectedWeek
                    ) {
                        Text(
                            text = "已自动定位",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(
                        onClick = {
                            val next = when {
                                rawWeek < SemesterWeekCalculator.MIN_WEEKS -> SemesterWeekCalculator.MIN_WEEKS
                                rawWeek > clampedTotal -> clampedTotal
                                else -> (rawWeek - 1).coerceAtLeast(SemesterWeekCalculator.MIN_WEEKS)
                            }
                            onCurrentWeekChange(next)
                        },
                        enabled = enabled && activeWeek != SemesterWeekCalculator.MIN_WEEKS,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "减少当前周次",
                        )
                    }
                    TextButton(
                        onClick = { showWeekGrid = true },
                        enabled = enabled,
                    ) {
                        Text(
                            text = weekLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    IconButton(
                        onClick = {
                            val next = when {
                                rawWeek < SemesterWeekCalculator.MIN_WEEKS -> SemesterWeekCalculator.MIN_WEEKS
                                rawWeek > clampedTotal -> clampedTotal
                                else -> (rawWeek + 1).coerceAtMost(clampedTotal)
                            }
                            onCurrentWeekChange(next)
                        },
                        enabled = enabled && activeWeek != clampedTotal,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "增加当前周次",
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "第 1 周开始",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = { showDatePicker = true },
                    enabled = enabled,
                ) {
                    Icon(
                        imageVector = Icons.Filled.DateRange,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp).padding(end = 4.dp),
                    )
                    Text(
                        text = parsedStart.toString(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }

    if (showWeekGrid) {
        LiquidAlertDialog(
            onDismissRequest = { showWeekGrid = false },
            title = { Text("当前是第几周") },
            text = {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (week in SemesterWeekCalculator.MIN_WEEKS..clampedTotal) {
                        FilterChip(
                            selected = activeWeek == week,
                            onClick = {
                                onCurrentWeekChange(week)
                                showWeekGrid = false
                            },
                            label = { Text("第 $week 周") },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showWeekGrid = false }) { Text("关闭") }
            },
        )
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = parsedStart
                .atStartOfDay(ZoneId.of("UTC"))
                .toInstant()
                .toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis)
                                .atZone(ZoneId.of("UTC"))
                                .toLocalDate()
                            onStartDateChange(picked.toString())
                        }
                        showDatePicker = false
                    },
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}
