package com.gfs.iyango.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gfs.iyango.core.designsystem.theme.IYangoThemePreview
import com.gfs.iyango.core.designsystem.tokens.BasaltTheme
import com.gfs.iyango.core.designsystem.tokens.Dimens

/**
 * Basalt Period 细线分区标题（DESIGN.md §4 Section Head）：
 * 使用 [MaterialTheme.typography.titleLarge] 完整继承自定义字体族与全局字号缩放，
 * 底部配 1dp [BasaltTheme.colors.outline] 细线分隔，不再使用装饰色竖条。
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val basalt = BasaltTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = basalt.ink,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            trailing?.invoke()
        }
        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(
            thickness = 1.dp,
            color = basalt.outline.copy(alpha = 0.72f),
        )
    }
}

@Preview(name = "SectionHeader - 亮色", showBackground = true)
@Composable
private fun SectionHeaderLightPreview() {
    IYangoThemePreview(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Dimens.spacingL),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingM),
            ) {
                SectionHeader(title = "今日课程")
                SectionHeader(
                    title = "快捷入口",
                    trailing = {
                        TextButton(onClick = {}) { Text(text = "全部") }
                    },
                )
            }
        }
    }
}

@Preview(name = "SectionHeader - 暗色", showBackground = true)
@Composable
private fun SectionHeaderDarkPreview() {
    IYangoThemePreview(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            SectionHeader(
                title = "明日安排",
                modifier = Modifier.padding(Dimens.spacingL),
            )
        }
    }
}
