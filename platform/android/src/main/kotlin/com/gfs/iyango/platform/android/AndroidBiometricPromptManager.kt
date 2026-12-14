package com.gfs.iyango.platform.android

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.gfs.iyango.core.domain.BiometricAuthResult
import com.gfs.iyango.core.domain.BiometricAvailability
import com.gfs.iyango.core.domain.BiometricPromptPort
import dagger.hilt.android.qualifiers.ApplicationContext
import java.lang.ref.WeakReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * 系统原生生物识别 / 设备锁屏验证桥接（基于 `androidx.biometric.BiometricPrompt`）。
 *
 * 全程交由 Android 系统认证界面与 TEE/Keystore 校验，不自建密码库、不接触任何生物特征数据。
 */
@Singleton
class AndroidBiometricPromptManager @Inject constructor(
    @ApplicationContext private val context: Context,
) : BiometricPromptPort {

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var currentActivityRef: WeakReference<FragmentActivity>? = null

    fun onActivityResumed(activity: Activity) {
        if (activity is FragmentActivity) {
            currentActivityRef = WeakReference(activity)
        }
    }

    fun onActivityPaused(activity: Activity) {
        if (currentActivityRef?.get() === activity) {
            currentActivityRef = null
        }
    }

    override fun availability(): BiometricAvailability {
        val manager = BiometricManager.from(context)
        return when (manager.canAuthenticate(ALLOWED_AUTHENTICATORS)) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailability.NOT_ENROLLED
            else -> BiometricAvailability.UNAVAILABLE
        }
    }

    override suspend fun authenticate(
        title: String,
        subtitle: String,
    ): BiometricAuthResult {
        if (availability() != BiometricAvailability.AVAILABLE) {
            return BiometricAuthResult.Failed("当前设备未启用锁屏或生物识别")
        }
        val activity = currentActivityRef?.get()
            ?.takeIf { !it.isFinishing && !it.isDestroyed }
            ?: return BiometricAuthResult.Failed("请回到应用前台后重试")

        return suspendCancellableCoroutine { cont ->
            mainHandler.post {
                if (!cont.isActive) return@post
                if (activity.isFinishing || activity.isDestroyed) {
                    if (cont.isActive) cont.resume(BiometricAuthResult.Cancelled)
                    return@post
                }
                val executor = ContextCompat.getMainExecutor(activity)
                val prompt = BiometricPrompt(
                    activity,
                    executor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                            if (cont.isActive) cont.resume(BiometricAuthResult.Succeeded)
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                            if (!cont.isActive) return
                            val result = when (errorCode) {
                                BiometricPrompt.ERROR_USER_CANCELED,
                                BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                                BiometricPrompt.ERROR_CANCELED,
                                -> BiometricAuthResult.Cancelled
                                else -> BiometricAuthResult.Failed(
                                    errString.toString().ifBlank { "身份验证未通过" },
                                )
                            }
                            cont.resume(result)
                        }
                    },
                )
                val infoBuilder = BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title)
                    .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
                if (subtitle.isNotBlank()) {
                    infoBuilder.setSubtitle(subtitle)
                }
                val promptInfo = runCatching { infoBuilder.build() }.getOrElse { error ->
                    if (cont.isActive) {
                        cont.resume(BiometricAuthResult.Failed(error.message ?: "无法拉起系统验证"))
                    }
                    return@post
                }
                cont.invokeOnCancellation {
                    mainHandler.post { runCatching { prompt.cancelAuthentication() } }
                }
                runCatching {
                    prompt.authenticate(promptInfo)
                }.onFailure { error ->
                    if (cont.isActive) {
                        cont.resume(BiometricAuthResult.Failed(error.message ?: "无法拉起系统验证"))
                    }
                }
            }
        }
    }

    companion object {
        private const val ALLOWED_AUTHENTICATORS =
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
    }
}
