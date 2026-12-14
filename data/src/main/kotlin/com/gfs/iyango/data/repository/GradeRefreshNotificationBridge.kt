package com.gfs.iyango.data.repository

import com.gfs.iyango.core.domain.GradeChangeDetector
import com.gfs.iyango.core.domain.GradeChangeItem
import com.gfs.iyango.core.domain.GradeChangeKind
import com.gfs.iyango.core.domain.GradeChangeNotificationPayload
import com.gfs.iyango.core.domain.GradeGpaDeltaSummary
import com.gfs.iyango.core.model.GradeRecord
import com.gfs.iyango.data.db.IYangoDatabase
import com.gfs.iyango.data.db.PendingGradeNotificationEntity
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 将监控期间发现的成绩变化与快照一并提交。确认通知发出后才移除待发送记录。 */
@Singleton
class GradeRefreshNotificationBridge @Inject constructor(db: IYangoDatabase) {
    private val dao = db.pendingGradeNotificationDao()
    private val checks = ConcurrentHashMap.newKeySet<Pair<String, String>>()

    suspend fun <T> duringCheck(accountKey: String, partition: String, block: suspend () -> T): T {
        val key = accountKey to partition
        checks.add(key)
        try {
            return block()
        } finally {
            checks.remove(key)
        }
    }

    fun isChecking(accountKey: String, partition: String): Boolean = (accountKey to partition) in checks

    suspend fun enqueue(payload: GradeChangeNotificationPayload) {
        val stored = StoredNotice(
            partition = payload.partition,
            items = payload.items.map { item ->
                StoredItem(
                    stableKey = item.record.stableKey,
                    semester = item.record.semester,
                    name = item.record.courseName,
                    score = item.record.scoreText,
                    kind = item.kind,
                    previousScore = item.previousScoreText,
                    dedupeKey = item.dedupeKey,
                )
            },
            gpa = payload.gpaSummary?.let {
                StoredGpa(it.semester, it.beforeTermGpa, it.afterTermGpa, it.deltaTermGpa, it.afterCumulativeGpa)
            },
        )
        dao.insert(PendingGradeNotificationEntity(payload.accountKey, Json.encodeToString(stored)))
    }

    suspend fun pending(accountKey: String, notifiedKeys: Set<String>): Pending? {
        val rows = dao.getPending(accountKey)
        val last = rows.lastOrNull() ?: return null
        val notices = rows.map { Json.decodeFromString<StoredNotice>(it.payloadJson) }
        val items = notices.flatMap { it.items }
            .associateBy { it.stableKey }.values
            .filter { it.dedupeKey !in notifiedKeys }
            .map { item ->
                GradeChangeItem(
                    record = GradeRecord(
                        schoolRecordId = item.stableKey,
                        semester = item.semester,
                        courseName = item.name,
                        scoreText = item.score,
                    ),
                    kind = item.kind,
                    previousScoreText = item.previousScore,
                    dedupeKey = item.dedupeKey,
                )
            }
        val latest = notices.last()
        val payload = if (items.isEmpty()) null else {
            GradeChangeDetector.notificationPayload(
                accountKey, latest.partition, items,
                latest.gpa?.let {
                    GradeGpaDeltaSummary(it.semester, it.beforeTerm, it.afterTerm, it.delta, it.cumulative)
                },
            )
        }
        return Pending(last.id, payload)
    }

    suspend fun acknowledge(accountKey: String, throughId: Long) = dao.acknowledge(accountKey, throughId)

    data class Pending(val throughId: Long, val payload: GradeChangeNotificationPayload?)

    @Serializable
    private data class StoredNotice(val partition: String, val items: List<StoredItem>, val gpa: StoredGpa?)

    @Serializable
    private data class StoredItem(
        val stableKey: String,
        val semester: String,
        val name: String,
        val score: String,
        val kind: GradeChangeKind,
        val previousScore: String,
        val dedupeKey: String,
    )

    @Serializable
    private data class StoredGpa(
        val semester: String,
        val beforeTerm: Double?,
        val afterTerm: Double?,
        val delta: Double?,
        val cumulative: Double?,
    )
}
