package com.gfs.iyango.feature.main.privacy

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gfs.iyango.core.designsystem.component.GlassScaffold
import com.gfs.iyango.core.designsystem.component.GlassTopBar
import com.gfs.iyango.core.designsystem.component.GlassTopBarIconButton
import com.gfs.iyango.core.designsystem.component.RefreshNoticeCapsule
import com.gfs.iyango.core.designsystem.component.SectionHeader
import com.gfs.iyango.core.designsystem.liquidglass.GlassMaterial
import com.gfs.iyango.core.designsystem.liquidglass.GlassSurface
import com.gfs.iyango.core.designsystem.liquidglass.LiquidToggle

@Composable
fun PrivacyScreen(
    onBack: () -> Unit,
    viewModel: PrivacyViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshAvailability()
    }

    GlassScaffold(
        topBar = {
            GlassTopBar(
                title = "隐私与安全",
                navigationIcon = {
                    GlassTopBarIconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        overlay = { innerPadding ->
            RefreshNoticeCapsule(
                message = state.notice,
                onDismiss = viewModel::consumeNotice,
                topPadding = innerPadding.calculateTopPadding(),
            )
        },
        containerColor = Color.Transparent,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            SectionHeader(title = "系统生物识别锁")
            GlassSurface(
                shape = RoundedCornerShape(18.dp),
                material = GlassMaterial.CONTENT,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    PrivacySwitchRow(
                        title = "锁定成绩与学分进度",
                        checked = state.biometricLockGrades,
                        enabled = !state.busy && (state.canUseBiometric || state.biometricLockGrades),
                        showDivider = true,
                        onCheckedChange = viewModel::setBiometricLockGrades,
                    )
                    PrivacySwitchRow(
                        title = "锁定账号与密钥设置",
                        checked = state.biometricLockCredentials,
                        enabled = !state.busy && (state.canUseBiometric || state.biometricLockCredentials),
                        showDivider = false,
                        onCheckedChange = viewModel::setBiometricLockCredentials,
                    )
                }
            }

            SectionHeader(title = "窗口防窥")
            GlassSurface(
                shape = RoundedCornerShape(18.dp),
                material = GlassMaterial.CONTENT,
                modifier = Modifier.fillMaxWidth(),
            ) {
                PrivacySwitchRow(
                    title = "敏感页防截屏与多任务隐藏",
                    checked = state.preventSensitiveScreenshots,
                    enabled = !state.busy,
                    showDivider = false,
                    onCheckedChange = viewModel::setPreventSensitiveScreenshots,
                )
            }

            if (Build.VERSION.SDK_INT >= 36) {
                SectionHeader(title = "系统 AI 助手")
                GlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    material = GlassMaterial.CONTENT,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val blockedByLock = state.biometricLockGrades
                    PrivacySwitchRow(
                        title = "允许读取本地已缓存成绩",
                        checked = state.allowAppFunctionsGrades && !blockedByLock,
                        enabled = !state.busy && !blockedByLock,
                        showDivider = false,
                        onCheckedChange = viewModel::setAllowAppFunctionsGrades,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PrivacySwitchRow(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    showDivider: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f),
            )
            LiquidToggle(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
            )
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            )
        }
    }
}
