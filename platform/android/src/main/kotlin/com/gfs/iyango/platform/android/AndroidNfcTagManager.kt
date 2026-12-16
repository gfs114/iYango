package com.gfs.iyango.platform.android

import android.app.Activity
import android.content.Context
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import com.gfs.iyango.core.domain.NfcAvailability
import com.gfs.iyango.core.domain.NfcTagPayloads
import com.gfs.iyango.core.domain.NfcTagPort
import com.gfs.iyango.core.domain.NfcWritePayload
import com.gfs.iyango.core.domain.NfcWriteResult
import dagger.hilt.android.qualifiers.ApplicationContext
import java.lang.ref.WeakReference
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * 基于 `NfcAdapter.enableReaderMode` 的原生 NFC 贴纸写入桥接。
 *
 * - 支持写入标准 URI（`iyango://open/<target>`）与课表分享 MIME（`application/vnd.iyango.schedule`）；
 * - 写入前校验 `ndef.isWritable` 与 `ndef.maxSize`，超容直接返回 [NfcWriteResult.TooLarge] 避免损坏卡片；
 * - 协程取消、页面退后台或写入完成后立即 `disableReaderMode`。
 */
@Singleton
class AndroidNfcTagManager @Inject constructor(
    @ApplicationContext private val context: Context,
) : NfcTagPort {

    private val resumedActivities = ResumedActivityStack<Activity>()

    @Volatile
    private var activeReaderActivityRef: WeakReference<Activity>? = null

    @Volatile
    private var activeCancel: (() -> Unit)? = null

    fun onActivityResumed(activity: Activity) {
        resumedActivities.onResumed(activity)
    }

    fun onActivityPaused(activity: Activity) {
        resumedActivities.onPaused(activity)
        if (activeReaderActivityRef?.get() === activity) {
            runCatching { NfcAdapter.getDefaultAdapter(context)?.disableReaderMode(activity) }
            activeReaderActivityRef = null
        }
    }

    override fun availability(): NfcAvailability {
        val adapter = NfcAdapter.getDefaultAdapter(context) ?: return NfcAvailability.UNSUPPORTED
        return if (adapter.isEnabled) NfcAvailability.AVAILABLE else NfcAvailability.DISABLED
    }

    override fun cancelPendingWrite() {
        activeCancel?.invoke()
    }

    override suspend fun writeTag(payload: NfcWritePayload): NfcWriteResult {
        val adapter = NfcAdapter.getDefaultAdapter(context)
            ?: return NfcWriteResult.Failed("当前设备不支持 NFC")
        if (!adapter.isEnabled) {
            return NfcWriteResult.Failed("请先在系统设置中开启 NFC")
        }
        val activity = resumedActivities.current()
            ?: return NfcWriteResult.Failed("请保持应用在前台后重试")

        val message = buildNdefMessage(payload)

        return suspendCancellableCoroutine { cont ->
            fun disableReader() {
                runCatching { adapter.disableReaderMode(activity) }
                if (activeReaderActivityRef?.get() === activity) {
                    activeReaderActivityRef = null
                }
                activeCancel = null
            }

            fun finish(result: NfcWriteResult) {
                disableReader()
                if (cont.isActive) {
                    cont.resume(result)
                }
            }

            activeCancel = { finish(NfcWriteResult.Cancelled) }
            cont.invokeOnCancellation { disableReader() }

            val callback = NfcAdapter.ReaderCallback { tag ->
                val result = writeNdefToTag(tag, message)
                finish(result)
            }

            val flags = NfcAdapter.FLAG_READER_NFC_A or
                NfcAdapter.FLAG_READER_NFC_B or
                NfcAdapter.FLAG_READER_NFC_F or
                NfcAdapter.FLAG_READER_NFC_V or
                NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS

            val enabled = runCatching {
                adapter.enableReaderMode(activity, callback, flags, null)
                activeReaderActivityRef = WeakReference(activity)
                true
            }.getOrDefault(false)

            if (!enabled) {
                finish(NfcWriteResult.Failed("无法启动 NFC 写卡模式"))
            }
        }
    }

    private fun buildNdefMessage(payload: NfcWritePayload): NdefMessage {
        val record = when (payload) {
            is NfcWritePayload.OpenTarget -> {
                NdefRecord.createUri(NfcTagPayloads.buildOpenUri(payload.target))
            }

            is NfcWritePayload.ShareScheduleToken -> {
                NdefRecord.createMime(
                    NfcTagPayloads.SCHEDULE_MIME_TYPE,
                    payload.token.toByteArray(StandardCharsets.UTF_8),
                )
            }
        }
        return NdefMessage(arrayOf(record))
    }

    private fun writeNdefToTag(tag: Tag, message: NdefMessage): NfcWriteResult {
        val requiredBytes = message.toByteArray().size
        val ndef = Ndef.get(tag)
        if (ndef != null) {
            return runCatching {
                ndef.connect()
                try {
                    if (!ndef.isWritable) {
                        return@runCatching NfcWriteResult.ReadOnly
                    }
                    val maxSize = ndef.maxSize
                    if (maxSize > 0 && requiredBytes > maxSize) {
                        return@runCatching NfcWriteResult.TooLarge(requiredBytes, maxSize)
                    }
                    ndef.writeNdefMessage(message)
                    NfcWriteResult.Success
                } finally {
                    runCatching { ndef.close() }
                }
            }.getOrElse { error ->
                NfcWriteResult.Failed(error.message ?: "写入贴纸失败，请贴稳后重试")
            }
        }

        val formatable = NdefFormatable.get(tag)
            ?: return NfcWriteResult.Failed("该贴纸不支持 NDEF 格式")
        return runCatching {
            formatable.connect()
            try {
                formatable.format(message)
                NfcWriteResult.Success
            } finally {
                runCatching { formatable.close() }
            }
        }.getOrElse { error ->
            NfcWriteResult.Failed(error.message ?: "格式化并写入贴纸失败")
        }
    }
}
