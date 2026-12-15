package com.gfs.iyango.core.domain

/** 设备 NFC 硬件与系统开关状态。 */
enum class NfcAvailability {
    AVAILABLE,
    DISABLED,
    UNSUPPORTED,
}

/** 碰一碰直达的白名单功能目标（严格对齐 `LaunchIntents.ROUTES`）。 */
enum class NfcQuickTarget(
    val route: String,
    val label: String,
) {
    TODAY("today", "今日课程"),
    SCHEDULE("schedule", "周课表"),
    CLASSROOM("classroom", "教室查询"),
    AI_ASSISTANT("aiassistant", "AI 助理"),
    EXAMS("exams", "考试与作业"),
}

/** NFC 贴纸待写入载荷。 */
sealed interface NfcWritePayload {
    /** 写入 `iyango://open/<route>` URI，约 26 字节，适配所有常见 NTAG213+ 贴纸。 */
    data class OpenTarget(val target: NfcQuickTarget) : NfcWritePayload

    /** 写入 `application/vnd.iyango.schedule` MIME 课表分享口令（适用于 NTAG215/216 等大容量贴纸）。 */
    data class ShareScheduleToken(
        val token: String,
        val timetableName: String,
    ) : NfcWritePayload
}

/** NFC 写卡结果。 */
sealed interface NfcWriteResult {
    data object Success : NfcWriteResult
    data class TooLarge(val requiredBytes: Int, val maxBytes: Int) : NfcWriteResult
    data object ReadOnly : NfcWriteResult
    data object Cancelled : NfcWriteResult
    data class Failed(val message: String) : NfcWriteResult
}

/** 纯 Kotlin NFC 载荷工具，供领域校验、UI 字节展示与单元测试共用。 */
object NfcTagPayloads {
    const val SCHEDULE_MIME_TYPE: String = "application/vnd.iyango.schedule"

    fun buildOpenUri(target: NfcQuickTarget): String = "iyango://open/${target.route}"

    /** 估算 NDEF 消息总字节数（含记录头开销），用于在写卡前向用户展示所需容量。 */
    fun estimateNdefBytes(payload: NfcWritePayload): Int = when (payload) {
        is NfcWritePayload.OpenTarget -> {
            // URI Record：3~4 字节头 + 1 字节协议前缀码 + UTF-8 URI 字节
            val uriBytes = buildOpenUri(payload.target).encodeToByteArray().size
            uriBytes + 5
        }

        is NfcWritePayload.ShareScheduleToken -> {
            val mimeBytes = SCHEDULE_MIME_TYPE.encodeToByteArray().size
            val bodyBytes = payload.token.encodeToByteArray().size
            val headerBytes = if (bodyBytes < 256) 3 else 6
            headerBytes + mimeBytes + bodyBytes
        }
    }
}

/** NFC 贴纸读写领域端口。 */
interface NfcTagPort {
    fun availability(): NfcAvailability = NfcAvailability.UNSUPPORTED

    /** 进入前台读卡模式等待贴纸靠近并写入；挂起直至写入完成或协程取消。 */
    suspend fun writeTag(payload: NfcWritePayload): NfcWriteResult =
        NfcWriteResult.Failed("当前设备不支持 NFC")

    fun cancelPendingWrite() = Unit
}
