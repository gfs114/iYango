package com.gfs.iyango.feature.main.privacy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gfs.iyango.core.designsystem.component.GlassScaffold
import com.gfs.iyango.core.designsystem.component.GlassTopBar
import com.gfs.iyango.core.designsystem.component.GlassTopBarIconButton
import com.gfs.iyango.core.designsystem.liquidglass.GlassMaterial
import com.gfs.iyango.core.designsystem.liquidglass.GlassSurface
import com.gfs.iyango.core.designsystem.liquidglass.LiquidButton
import com.gfs.iyango.core.designsystem.motion.AppHaptic
import com.gfs.iyango.core.designsystem.motion.rememberAppHaptics
import com.gfs.iyango.core.designsystem.theme.LocalBrand
import com.gfs.iyango.core.domain.AppSettingsPort
import com.gfs.iyango.core.domain.BiometricAuthResult
import com.gfs.iyango.core.domain.BiometricAvailability
import com.gfs.iyango.core.domain.BiometricPromptPort
import com.gfs.iyango.core.domain.PrivacyLockScope
import com.gfs.iyango.core.domain.PrivacyLockSessionPort
import com.gfs.iyango.core.domain.runSuspendCatching
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class BiometricGateViewModel @Inject constructor(
    private val session: PrivacyLockSessionPort,
    private val biometricPrompt: BiometricPromptPort,
    private val appSettings: AppSettingsPort,
) : ViewModel() {

    val unlockedScopes: StateFlow<Set<PrivacyLockScope>> = session.unlockedScopes

    private val _authenticating = MutableStateFlow(false)
    val authenticating: StateFlow<Boolean> = _authenticating.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun requestUnlock(scope: PrivacyLockScope, title: String) {
        if (session.isUnlocked(scope) || _authenticating.value) return
        // 若用户在系统设置中移除了锁屏，自动降级放行并关闭对应锁，杜绝永久锁死。
        if (biometricPrompt.availability() != BiometricAvailability.AVAILABLE) {
            session.markUnlocked(scope)
            viewModelScope.launch {
                runSuspendCatching {
                    appSettings.transformAppPreferences { current ->
                        when (scope) {
                            PrivacyLockScope.GRADES -> current.copy(biometricLockGrades = false)
                            PrivacyLockScope.CREDENTIALS -> current.copy(biometricLockCredentials = false)
                        }
                    }
                }
            }
            return
        }
        viewModelScope.launch {
            _authenticating.value = true
            _errorMessage.value = null
            val result = biometricPrompt.authenticate(title = title)
            _authenticating.value = false
            when (result) {
                BiometricAuthResult.Succeeded -> session.markUnlocked(scope)
                BiometricAuthResult.Cancelled -> _errorMessage.value = null
                is BiometricAuthResult.Failed -> _errorMessage.value = result.message
            }
        }
    }
}

/**
 * 原生生物识别页面门禁：
 * - [locked] 且当前作用域未解锁时，**不组合 [content]**，杜绝敏感信息暴露在辅助功能树或渲染层；
 * - 仅当 [active] 为 `true` 时拉起原生认证弹窗（避免 Tab 后台预热误弹指纹）。
 */
@Composable
fun BiometricLockGate(
    scope: PrivacyLockScope,
    locked: Boolean,
    title: String,
    active: Boolean = true,
    onBack: (() -> Unit)? = null,
    viewModel: BiometricGateViewModel = hiltViewModel(),
    content: @Composable () -> Unit,
) {
    val unlockedScopes by viewModel.unlockedScopes.collectAsStateWithLifecycle()
    val authenticating by viewModel.authenticating.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val isUnlocked = !locked || scope in unlockedScopes

    if (isUnlocked) {
        content()
        return
    }

    var autoPrompted by remember(scope, active) { mutableStateOf(false) }
    val haptics = rememberAppHaptics()

    LaunchedEffect(active, locked, isUnlocked) {
        if (active && locked && !isUnlocked && !autoPrompted) {
            autoPrompted = true
            viewModel.requestUnlock(scope, title)
        }
    }

    GlassScaffold(
        topBar = {
            GlassTopBar(
                title = title,
                navigationIcon = {
                    if (onBack != null) {
                        GlassTopBarIconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    }
                },
            )
        },
        containerColor = Color.Transparent,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            GlassSurface(
                shape = RoundedCornerShape(24.dp),
                material = GlassMaterial.CONTENT,
                modifier = Modifier.widthIn(max = 360.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = LocalBrand.current.accent,
                        modifier = Modifier.size(36.dp),
                    )
                    Text(
                        text = "已启用系统隐私锁",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    if (!errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    LiquidButton(
                        onClick = {
                            haptics.perform(AppHaptic.CONFIRM)
                            viewModel.requestUnlock(scope, title)
                        },
                        enabled = !authenticating,
                    ) {
                        Text(if (authenticating) "验证中" else "验证解锁")
                    }
                }
            }
        }
    }
}
