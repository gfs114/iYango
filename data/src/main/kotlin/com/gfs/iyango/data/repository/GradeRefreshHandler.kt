package com.gfs.iyango.data.repository

import androidx.room.withTransaction
import com.gfs.iyango.core.domain.CreditProgressPort
import com.gfs.iyango.core.domain.GradeChangeDetector
import com.gfs.iyango.core.domain.GradeChangeNotificationPayload
import com.gfs.iyango.core.model.GradeRecord
import com.gfs.iyango.core.domain.GradeQueryPort
import com.gfs.iyango.core.domain.GradeQueryResult
import com.gfs.iyango.core.domain.GradeRepositoryPort
import com.gfs.iyango.core.domain.NoopCreditProgressPort
import com.gfs.iyango.core.domain.RefreshHandler
import com.gfs.iyango.core.domain.RefreshResource
import com.gfs.iyango.core.domain.SessionExpiredException
import com.gfs.iyango.data.db.IYangoDatabase
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * F05 成绩刷新：只用已确认的查询范围（`queryFingerprint` 即缓存分区键，
 * `*` 表示全部学期）重新查询并写入 E03 缓存；没有确认条件时协调器会跳过，
 * 不发无界查询。
 */
@Singleton
class GradeRefreshHandler @Inject constructor(
    private val db: IYangoDatabase,
    private val query: GradeQueryPort,
    private val repository: GradeRepositoryPort,
    private val creditProgressRepository: CreditProgressPort = NoopCreditProgressPort,
    private val notificationBridge: GradeRefreshNotificationBridge,
) : RefreshHandler {

    override val resource: RefreshResource = RefreshResource.GRADES

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val curriculumSyncRunning = AtomicBoolean(false)

    override fun accepts(queryFingerprint: String): Boolean = queryFingerprint.isNotEmpty()

    override suspend fun refresh(queryFingerprint: String) {
        val allConnections = db.schoolConnectionDao().getAll()
        val connection = db.schoolConnectionDao().getActive()
            ?: allConnections
                .firstOrNull { it.status != com.gfs.iyango.core.model.SchoolConnectionStatus.LOGGED_OUT && it.rememberPassword }
            ?: if (allConnections.any { it.status != com.gfs.iyango.core.model.SchoolConnectionStatus.LOGGED_OUT }) {
                throw SessionExpiredException("登录已过期，请重新登录")
            } else {
                return
            }
        val accountKey = connection.accountSubject.ifEmpty { connection.id }
        val partition = queryFingerprint
        val semester = partition.takeUnless { it == GradeRepositoryPort.ALL_SEMESTERS }.orEmpty()
        val result = try {
            query.query(connection.id, semester)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            throw IllegalStateException("成绩刷新失败，本机缓存已保留")
        }
        when (result) {
            is GradeQueryResult.Success -> {
                check(result.complete) { "成绩未完整读取，本机缓存已保留" }
                db.withTransaction {
                    val notice = if (notificationBridge.isChecking(accountKey, partition)) {
                        detectNotification(accountKey, partition, result.records)
                    } else {
                        null
                    }
                    repository.saveCompleteResultWithCoverage(
                        accountKey = accountKey,
                        semester = partition,
                        records = result.records,
                        queryFingerprint = semester,
                        parserVersion = PARSER_VERSION,
                        coverageMetadata = result.coverageMetadata,
                    )
                    if (notice != null) notificationBridge.enqueue(notice)
                }
                if (partition == GradeRepositoryPort.ALL_SEMESTERS) {
                    creditProgressRepository.verifyRestoredRulesAgainstGrades(
                        accountKey = accountKey,
                        records = result.records,
                    )
                    if (curriculumSyncRunning.compareAndSet(false, true)) {
                        backgroundScope.launch {
                            try {
                                creditProgressRepository.syncCurriculumProgress(connection.id)
                            } catch (_: Exception) {
                                // Keep grade refresh fast & resilient if curriculum page is temporarily unavailable.
                            } finally {
                                curriculumSyncRunning.set(false)
                            }
                        }
                    }
                }
            }
            is GradeQueryResult.SessionExpired -> throw SessionExpiredException(result.message)
            is GradeQueryResult.Failed -> throw IllegalStateException(result.message)
        }
    }

    private suspend fun detectNotification(
        accountKey: String,
        partition: String,
        records: List<GradeRecord>,
    ): GradeChangeNotificationPayload? {
        val snapshots = db.gradeSnapshotDao()
        val sourcePartition = when {
            snapshots.get(accountKey, partition) != null -> partition
            partition != GradeRepositoryPort.ALL_SEMESTERS &&
                snapshots.get(accountKey, GradeRepositoryPort.ALL_SEMESTERS) != null -> GradeRepositoryPort.ALL_SEMESTERS
            else -> return null
        }
        val previous = db.gradeRecordDao().getAll(accountKey, sourcePartition).map { it.toModel() }
        val comparable = if (sourcePartition == partition) previous else {
            previous.filter { GradeChangeDetector.resolveRealSemester(it) == partition }
        }
        return GradeChangeDetector.detect(accountKey, partition, true, comparable, records, emptySet())
    }

    private companion object {
        const val PARSER_VERSION = 1
    }
}
