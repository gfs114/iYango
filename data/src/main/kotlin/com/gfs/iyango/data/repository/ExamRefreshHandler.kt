package com.gfs.iyango.data.repository

import com.gfs.iyango.core.domain.RefreshHandler
import com.gfs.iyango.core.domain.RefreshResource
import com.gfs.iyango.core.domain.SchoolExamPort
import com.gfs.iyango.core.domain.SessionExpiredException
import com.gfs.iyango.core.model.SchoolConnectionStatus
import com.gfs.iyango.data.db.IYangoDatabase
import javax.inject.Inject
import javax.inject.Singleton

/**
 * F05 考试自动与下拉刷新处理器（[RefreshResource.EXAMS]）。
 *
 * - 未登录教务账号时静默跳过，完整保留用户本地手动/网页导入的考试；
 * - 已登录教务账号时自动拉取学校当前学期全部考试并经 `replaceSchoolExams` 原子更新。
 */
@Singleton
class ExamRefreshHandler @Inject constructor(
    private val db: IYangoDatabase,
    private val schoolExam: SchoolExamPort,
) : RefreshHandler {

    override val resource: RefreshResource = RefreshResource.EXAMS

    override suspend fun refresh(queryFingerprint: String) {
        val connection = db.schoolConnectionDao().getActive()
            ?: db.schoolConnectionDao().getAll()
                .firstOrNull { it.status != SchoolConnectionStatus.LOGGED_OUT && it.rememberPassword }
            ?: return
        if (connection.status == SchoolConnectionStatus.LOGGED_OUT) return
        schoolExam.syncDefaultSemester().getOrElse { failure ->
            if (failure is SessionExpiredException) throw failure
            throw IllegalStateException(failure.message?.ifBlank { "考试安排刷新失败" } ?: "考试安排刷新失败", failure)
        }
    }
}
