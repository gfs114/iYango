package com.gfs.iyango.data.repository

import com.gfs.iyango.core.domain.ExamRepositoryPort
import com.gfs.iyango.core.domain.SchoolCredentialStore
import com.gfs.iyango.core.domain.SchoolExamPort
import com.gfs.iyango.core.domain.SchoolExamQueryOptions
import com.gfs.iyango.core.domain.SchoolExamQueryResult
import com.gfs.iyango.core.domain.SchoolExamSyncSummary
import com.gfs.iyango.core.domain.SessionExpiredException
import com.gfs.iyango.core.domain.WebExamExtractResult
import com.gfs.iyango.core.domain.WebExamImportPort
import com.gfs.iyango.core.model.Exam
import com.gfs.iyango.core.model.ExamSource
import com.gfs.iyango.core.model.ExamValidator
import com.gfs.iyango.core.model.SchoolConnectionStatus
import com.gfs.iyango.data.db.IYangoDatabase
import com.gfs.iyango.data.db.SchoolConnectionEntity
import com.gfs.iyango.data.school.ygu.YguExamClient
import com.gfs.iyango.data.school.ygu.YguExamClientStatus
import com.gfs.iyango.data.school.ygu.YguExamParser
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * [SchoolExamPort] 与 [WebExamImportPort] 的 YGU + Room 实现：
 *
 * - 已登录教务路径复用 [SchoolSessionRequest]（会话过期时自动按记住密码静默续期一次），
 *   同步落库走 [ExamRepositoryPort.replaceSchoolExams]，仅替换同 `(connectionId, semester)` 的
 *   `SCHOOL` 记录，绝不触碰用户手动/AI 导入记录；
 * - 免登录官方网页无痕路径不依赖教务账号与 Cookie，仅按 `sourceExamId` 或 `(subject, date, startTime)`
 *   去重更新为 `ExamSource.MANUAL`。
 */
@Singleton
class RoomSchoolExamRepository @Inject constructor(
    private val db: IYangoDatabase,
    private val credentialStore: SchoolCredentialStore,
    private val authRepository: RoomSchoolAuthRepository,
    private val examRepository: ExamRepositoryPort,
    private val clock: Clock,
) : SchoolExamPort, WebExamImportPort {

    internal var createClient: () -> YguExamClient = {
        YguExamClient(clockMillis = clock::millis)
    }

    override suspend fun loadQueryOptions(): Result<SchoolExamQueryOptions> = withContext(Dispatchers.IO) {
        val connection = resolveActiveConnection()
            ?: return@withContext Result.failure(SessionExpiredException("请先登录阳光学院教务系统"))
        val session = SchoolSessionRequest.open(db, credentialStore, authRepository, connection)
            ?: return@withContext Result.failure(SessionExpiredException("登录状态已失效，请重新登录"))

        var outcome = createClient().fetchMetadata(session.credential.cookieHeader)
        if (outcome.status == YguExamClientStatus.LOGIN) {
            val renewed = session.renew()
            if (renewed != null) {
                outcome = createClient().fetchMetadata(renewed.cookieHeader)
            }
        }
        if (outcome.status == YguExamClientStatus.LOGIN) {
            session.expire()
            return@withContext Result.failure(SessionExpiredException(outcome.message.ifBlank { "登录状态已失效，请重新登录" }))
        }
        if (outcome.status != YguExamClientStatus.OK || outcome.options == null) {
            return@withContext Result.failure(IllegalStateException(outcome.message.ifBlank { "未能获取教务考试学期" }))
        }
        if (!session.finish(outcome.cookieHeader)) {
            return@withContext Result.failure(SessionExpiredException("登录状态已失效，请重新登录"))
        }
        Result.success(outcome.options)
    }

    override suspend fun queryExams(
        termValue: String,
        categoryCode: String,
    ): Result<SchoolExamQueryResult> = withContext(Dispatchers.IO) {
        val safeTerm = termValue.trim()
        if (safeTerm.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("请先选择学年学期"))
        }
        val connection = resolveActiveConnection()
            ?: return@withContext Result.failure(SessionExpiredException("请先登录阳光学院教务系统"))
        val session = SchoolSessionRequest.open(db, credentialStore, authRepository, connection)
            ?: return@withContext Result.failure(SessionExpiredException("登录状态已失效，请重新登录"))

        var outcome = createClient().fetchExams(
            cookieHeader = session.credential.cookieHeader,
            termValue = safeTerm,
            categoryCode = categoryCode,
            connectionId = connection.id,
        )
        if (outcome.status == YguExamClientStatus.LOGIN) {
            val renewed = session.renew()
            if (renewed != null) {
                outcome = createClient().fetchExams(
                    cookieHeader = renewed.cookieHeader,
                    termValue = safeTerm,
                    categoryCode = categoryCode,
                    connectionId = connection.id,
                )
            }
        }
        if (outcome.status == YguExamClientStatus.LOGIN) {
            session.expire()
            return@withContext Result.failure(SessionExpiredException(outcome.message.ifBlank { "登录状态已失效，请重新登录" }))
        }
        if (outcome.status != YguExamClientStatus.OK) {
            return@withContext Result.failure(IllegalStateException(outcome.message.ifBlank { "查询考试安排失败，请稍后重试" }))
        }
        if (!session.finish(outcome.cookieHeader)) {
            return@withContext Result.failure(SessionExpiredException("登录状态已失效，请重新登录"))
        }
        Result.success(
            SchoolExamQueryResult(
                semester = safeTerm,
                categoryCode = categoryCode.trim(),
                exams = outcome.exams,
                totalCount = outcome.totalCount,
                serverNotice = outcome.serverNotice,
                warnings = outcome.warnings,
            ),
        )
    }

    override suspend fun syncSemesterExams(termValue: String): Result<SchoolExamSyncSummary> = withContext(Dispatchers.IO) {
        val safeTerm = termValue.trim()
        if (safeTerm.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("请先选择学年学期"))
        }
        val connection = resolveActiveConnection()
            ?: return@withContext Result.failure(SessionExpiredException("请先登录阳光学院教务系统"))
        val queryResult = queryExams(termValue = safeTerm, categoryCode = "").getOrElse { failure ->
            return@withContext Result.failure(failure)
        }
        examRepository.replaceSchoolExams(
            connectionId = connection.id,
            semester = safeTerm,
            exams = queryResult.exams,
        )
        Result.success(
            SchoolExamSyncSummary(
                semester = safeTerm,
                count = queryResult.exams.size,
                serverNotice = queryResult.serverNotice,
                warnings = queryResult.warnings,
            ),
        )
    }

    override suspend fun syncDefaultSemester(): Result<SchoolExamSyncSummary> = withContext(Dispatchers.IO) {
        val options = loadQueryOptions().getOrElse { failure ->
            return@withContext Result.failure(failure)
        }
        syncSemesterExams(options.defaultTerm)
    }

    override fun parseWebExamPayload(rawJsResult: String): WebExamExtractResult =
        YguExamParser.parseWebExamPayload(rawJsResult = rawJsResult, nowMillis = clock.millis())

    override suspend fun importSelectedManualExams(exams: List<Exam>): Int = withContext(Dispatchers.IO) {
        if (exams.isEmpty()) return@withContext 0
        val now = clock.millis()
        val existing = examRepository.observeAll().first()
        val bySourceId = HashMap<String, Exam>()
        val byNaturalKey = HashMap<String, Exam>()
        for (stored in existing) {
            if (stored.sourceExamId.isNotBlank()) {
                bySourceId[stored.sourceExamId] = stored
            }
            byNaturalKey[naturalKey(stored)] = stored
        }
        var written = 0
        for (item in exams) {
            val matched = item.sourceExamId.takeIf { it.isNotBlank() }?.let { bySourceId[it] }
                ?: byNaturalKey[naturalKey(item)]
            val normalized = item.copy(
                id = matched?.id ?: 0L,
                source = matched?.source ?: ExamSource.MANUAL,
                connectionId = if (matched?.source == ExamSource.SCHOOL) matched.connectionId else "",
                updatedAt = now,
            )
            if (ExamValidator.validate(normalized) == null) {
                val savedId = examRepository.save(normalized)
                val saved = normalized.copy(id = savedId)
                if (saved.sourceExamId.isNotBlank()) {
                    bySourceId[saved.sourceExamId] = saved
                }
                byNaturalKey[naturalKey(saved)] = saved
                written++
            }
        }
        written
    }

    private fun naturalKey(exam: Exam): String =
        "${exam.subject.trim()}|${exam.date.trim()}|${exam.startTime.trim()}"

    private suspend fun resolveActiveConnection(): SchoolConnectionEntity? =
        db.schoolConnectionDao().getActive()
            ?: db.schoolConnectionDao().getAll()
                .firstOrNull { it.status != SchoolConnectionStatus.LOGGED_OUT && it.rememberPassword }
}
