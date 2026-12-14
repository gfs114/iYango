package com.gfs.iyango.data.repository

import android.content.Context
import androidx.annotation.VisibleForTesting
import com.gfs.iyango.core.domain.CachedClassroomSnapshot
import com.gfs.iyango.core.domain.ClassroomRepositoryPort
import com.gfs.iyango.core.domain.SchoolCredentialStore
import com.gfs.iyango.core.model.ClassroomBuilding
import com.gfs.iyango.core.model.ClassroomCell
import com.gfs.iyango.core.model.ClassroomCellState
import com.gfs.iyango.core.model.ClassroomDetail
import com.gfs.iyango.core.model.ClassroomDetailRequest
import com.gfs.iyango.core.model.ClassroomMetadata
import com.gfs.iyango.core.model.ClassroomPeriodGroup
import com.gfs.iyango.core.model.ClassroomQuery
import com.gfs.iyango.core.model.ClassroomResult
import com.gfs.iyango.core.model.ClassroomRoom
import com.gfs.iyango.data.db.IYangoDatabase
import com.gfs.iyango.data.school.ygu.YguClassroomClient
import com.gfs.iyango.data.school.ygu.YguClassroomClientStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Clock
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * [ClassroomRepositoryPort] 的阳光学院实现。
 *
 * - metadata 每次进入页面重新读取；教学楼按「连接 + 校区」在内存中缓存，
 *   切校区不会复用另一校区的旧列表；
 * - 查询/详情互不共享请求键；详情由调用方按连接、学期/周、星期、教室和
 *   原始节次组生成键，仓库返回的结果也带同一键，供界面丢弃迟到响应；
 * - 每次请求后把续期 Cookie 写回 Keystore；登录失效时清空 Cookie、
 *   标记连接过期，并丢弃该连接的教学楼缓存。
 */
@Singleton
class RoomClassroomRepository internal constructor(
    private val db: IYangoDatabase,
    private val credentialStore: SchoolCredentialStore,
    private val clock: Clock,
    private val authRepository: RoomSchoolAuthRepository,
    private val cacheStorage: ClassroomCacheStorage?,
) : ClassroomRepositoryPort {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        db: IYangoDatabase,
        credentialStore: SchoolCredentialStore,
        clock: Clock,
        authRepository: RoomSchoolAuthRepository,
    ) : this(
        db = db,
        credentialStore = credentialStore,
        clock = clock,
        authRepository = authRepository,
        cacheStorage = ClassroomCacheStorage(File(context.noBackupFilesDir, CACHE_DIR_NAME)),
    )

    private val buildingCache = ConcurrentHashMap<String, CachedBuildings>()

    override suspend fun metadata(connectionId: String): Result<ClassroomMetadata> {
        val session = access(connectionId)
            ?: return Result.failure(IllegalStateException(MESSAGE_LOGIN))
        var credential = session.credential
        var client = YguClassroomClient()
        var load = client.fetchMetadata(credential.cookieHeader)
        if (load.status == YguClassroomClientStatus.LOGIN) {
            val relogged = session.renew()
            if (relogged != null) {
                credential = relogged
                client = YguClassroomClient()
                load = client.fetchMetadata(credential.cookieHeader)
            }
        }
        if (load.status != YguClassroomClientStatus.LOGIN && !session.finish(load.cookieHeader)) {
            return Result.failure(IllegalStateException(MESSAGE_LOGIN))
        }
        return when (load.status) {
            YguClassroomClientStatus.OK -> Result.success(load.metadata)
            YguClassroomClientStatus.LOGIN -> {
                session.expire()
                Result.failure(IllegalStateException(load.message.ifEmpty { MESSAGE_LOGIN }))
            }
            else -> Result.failure(
                IllegalStateException(load.message.ifEmpty { MESSAGE_METADATA_UNAVAILABLE }),
            )
        }
    }

    override suspend fun buildings(
        connectionId: String,
        campusCode: String,
    ): Result<List<ClassroomBuilding>> {
        val key = "$connectionId|$campusCode"
        val cached = buildingCache[key]
        if (cached != null && clock.millis() - cached.at < BUILDING_CACHE_MS) {
            return Result.success(cached.buildings)
        }
        val session = access(connectionId)
            ?: return Result.failure(IllegalStateException(MESSAGE_LOGIN))
        var credential = session.credential
        var client = YguClassroomClient()
        var load = client.fetchBuildings(credential.cookieHeader, campusCode)
        if (load.status == YguClassroomClientStatus.LOGIN) {
            val relogged = session.renew()
            if (relogged != null) {
                credential = relogged
                client = YguClassroomClient()
                load = client.fetchBuildings(credential.cookieHeader, campusCode)
            }
        }
        if (load.status != YguClassroomClientStatus.LOGIN && !session.finish(load.cookieHeader)) {
            return Result.failure(IllegalStateException(MESSAGE_LOGIN))
        }
        return when (load.status) {
            YguClassroomClientStatus.OK -> {
                buildingCache[key] = CachedBuildings(load.buildings, clock.millis())
                Result.success(load.buildings)
            }
            YguClassroomClientStatus.LOGIN -> {
                clearBuildings(connectionId)
                session.expire()
                Result.failure(IllegalStateException(load.message.ifEmpty { MESSAGE_LOGIN }))
            }
            else -> Result.failure(
                IllegalStateException(load.message.ifEmpty { MESSAGE_BUILDINGS_UNAVAILABLE }),
            )
        }
    }

    override suspend fun query(
        connectionId: String,
        query: ClassroomQuery,
    ): Result<ClassroomResult> {
        queryProblem(query)?.let { return Result.failure(IllegalArgumentException(it)) }
        val session = access(connectionId)
            ?: return Result.failure(IllegalStateException(MESSAGE_LOGIN))
        var credential = session.credential
        var client = YguClassroomClient()
        var load = client.query(credential.cookieHeader, query)
        if (load.status == YguClassroomClientStatus.LOGIN) {
            val relogged = session.renew()
            if (relogged != null) {
                credential = relogged
                client = YguClassroomClient()
                load = client.query(credential.cookieHeader, query)
            }
        }
        if (load.status != YguClassroomClientStatus.LOGIN && !session.finish(load.cookieHeader)) {
            return Result.failure(IllegalStateException(MESSAGE_LOGIN))
        }
        return when (load.status) {
            YguClassroomClientStatus.OK, YguClassroomClientStatus.EMPTY -> {
                val result = load.result
                if (result == null) {
                    Result.failure(IllegalStateException(MESSAGE_QUERY_UNAVAILABLE))
                } else {
                    val snapshot = CachedClassroomSnapshot(
                        connectionId = connectionId,
                        fetchedAtMillis = result.fetchedAt.takeIf { it > 0L } ?: clock.millis(),
                        query = query,
                        result = result,
                    )
                    cacheStorage?.write(snapshot)
                    Result.success(result)
                }
            }
            YguClassroomClientStatus.LOGIN -> {
                clearBuildings(connectionId)
                session.expire()
                Result.failure(IllegalStateException(load.message.ifEmpty { MESSAGE_LOGIN }))
            }
            else -> Result.failure(
                IllegalStateException(load.message.ifEmpty { MESSAGE_QUERY_UNAVAILABLE }),
            )
        }
    }

    override suspend fun detail(
        connectionId: String,
        request: ClassroomDetailRequest,
    ): Result<ClassroomDetail> {
        detailProblem(request)?.let { return Result.failure(IllegalArgumentException(it)) }
        val session = access(connectionId)
            ?: return Result.failure(IllegalStateException(MESSAGE_LOGIN))
        var credential = session.credential
        var client = YguClassroomClient()
        var load = client.fetchCourseDetail(credential.cookieHeader, request)
        if (load.status == YguClassroomClientStatus.LOGIN) {
            val relogged = session.renew()
            if (relogged != null) {
                credential = relogged
                client = YguClassroomClient()
                load = client.fetchCourseDetail(credential.cookieHeader, request)
            }
        }
        if (load.status != YguClassroomClientStatus.LOGIN && !session.finish(load.cookieHeader)) {
            return Result.failure(IllegalStateException(MESSAGE_LOGIN))
        }
        return when (load.status) {
            YguClassroomClientStatus.OK, YguClassroomClientStatus.EMPTY -> Result.success(
                ClassroomDetail(key = request.key(connectionId), courses = load.courses),
            )
            YguClassroomClientStatus.LOGIN -> {
                clearBuildings(connectionId)
                session.expire()
                Result.failure(IllegalStateException(load.message.ifEmpty { MESSAGE_LOGIN }))
            }
            else -> Result.failure(
                IllegalStateException(load.message.ifEmpty { MESSAGE_DETAIL_UNAVAILABLE }),
            )
        }
    }

    override suspend fun latestCachedResult(): CachedClassroomSnapshot? =
        cacheStorage?.read()

    private suspend fun access(connectionId: String): SchoolSessionRequest? {
        val connection = db.schoolConnectionDao().getById(connectionId) ?: return null
        return SchoolSessionRequest.open(db, credentialStore, authRepository, connection)
    }

    private fun queryProblem(query: ClassroomQuery): String? = when {
        query.termValue.isBlank() -> "请选择学期"
        query.timeModeId.isBlank() -> "请选择时间模式"
        query.week !in 1..60 -> "请选择周次"
        query.dayOfWeek !in 1..7 -> "请选择星期"
        query.allSectionCodes.isEmpty() -> "学校未提供节次选项，请稍后重试"
        query.allSectionCodes.size > MAX_GROUPS -> "节次选项异常，请重新加载"
        query.allSectionCodes.any { it.isBlank() || it.length > 32 } -> "节次选项异常，请重新加载"
        else -> null
    }

    private fun detailProblem(request: ClassroomDetailRequest): String? = when {
        request.termValue.isBlank() -> "请重新选择学期后再试"
        request.timeModeId.isBlank() -> "请重新选择时间模式后再试"
        request.week !in 1..60 || request.dayOfWeek !in 1..7 -> "请重新选择周次和星期后再试"
        request.rawSectionCode.isBlank() -> "节次信息缺失，请重新查询"
        request.roomId.isBlank() -> "教室标识缺失，暂不能查看详情"
        request.allSectionCodes.isEmpty() -> "学校未提供节次选项，请稍后重试"
        else -> null
    }

    private fun clearBuildings(connectionId: String) {
        val prefix = "$connectionId|"
        buildingCache.keys.removeAll { it.startsWith(prefix) }
    }

    private data class CachedBuildings(
        val buildings: List<ClassroomBuilding>,
        val at: Long,
    )

    private companion object {
        const val BUILDING_CACHE_MS = 10 * 60 * 1000L
        const val MAX_GROUPS = 24
        const val CACHE_DIR_NAME = "classroom-cache"
        const val MESSAGE_LOGIN = "登录状态已失效，请重新登录"
        const val MESSAGE_METADATA_UNAVAILABLE = "教室查询条件加载失败，请稍后重试"
        const val MESSAGE_BUILDINGS_UNAVAILABLE = "教学楼列表加载失败，请重试或选择全部教学楼"
        const val MESSAGE_QUERY_UNAVAILABLE = "教室查询暂不可用，请稍后重试"
        const val MESSAGE_DETAIL_UNAVAILABLE = "课程详情加载失败，请重试"
    }
}

/** 轻量离线空教室缓存落盘器（原子写 `latest.json`，零网络读取）。 */
@VisibleForTesting
internal class ClassroomCacheStorage(
    private val dir: File,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun write(snapshot: CachedClassroomSnapshot) = withContext(Dispatchers.IO) {
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            val tmp = File(dir, "latest.json.tmp")
            val target = File(dir, "latest.json")
            val payload = json.encodeToString(CachedClassroomSnapshotDto.serializer(), snapshot.toDto())
            tmp.writeText(payload, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(payload, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    suspend fun read(): CachedClassroomSnapshot? = withContext(Dispatchers.IO) {
        runCatching {
            val target = File(dir, "latest.json")
            if (!target.isFile || target.length() !in 1L..MAX_CACHE_BYTES) return@runCatching null
            val raw = target.readText(Charsets.UTF_8)
            json.decodeFromString(CachedClassroomSnapshotDto.serializer(), raw).toModel()
        }.getOrNull()
    }

    @Serializable
    private data class QueryDto(
        val termValue: String = "",
        val timeModeId: String = "",
        val campusCode: String = "",
        val buildingCode: String = "",
        val roomType: String = "",
        val week: Int = 0,
        val dayOfWeek: Int = 0,
        val sectionCode: String = "",
        val allSectionCodes: List<String> = emptyList(),
    )

    @Serializable
    private data class PeriodGroupDto(
        val rawCode: String = "",
        val label: String = "",
        val startTime: String = "",
        val endTime: String = "",
        val sourceStartTime: String = "",
        val sourceEndTime: String = "",
    )

    @Serializable
    private data class CellDto(
        val dayOfWeek: Int = 0,
        val groupIndex: Int = -1,
        val state: String = ClassroomCellState.NOT_QUERIED.name,
    )

    @Serializable
    private data class RoomDto(
        val name: String = "",
        val identifier: String = "",
        val seatInfo: String = "",
        val roomType: String = "",
        val cells: List<CellDto> = emptyList(),
    )

    @Serializable
    private data class CachedClassroomSnapshotDto(
        val connectionId: String = "",
        val fetchedAtMillis: Long = 0L,
        val query: QueryDto = QueryDto(),
        val periodGroups: List<PeriodGroupDto> = emptyList(),
        val rooms: List<RoomDto> = emptyList(),
    ) {
        fun toModel(): CachedClassroomSnapshot {
            val mappedQuery = ClassroomQuery(
                termValue = query.termValue,
                timeModeId = query.timeModeId,
                campusCode = query.campusCode,
                buildingCode = query.buildingCode,
                roomType = query.roomType,
                week = query.week,
                dayOfWeek = query.dayOfWeek,
                sectionCode = query.sectionCode,
                allSectionCodes = query.allSectionCodes,
            )
            return CachedClassroomSnapshot(
                connectionId = connectionId,
                fetchedAtMillis = fetchedAtMillis,
                query = mappedQuery,
                result = ClassroomResult(
                    query = mappedQuery,
                    fetchedAt = fetchedAtMillis,
                    periodGroups = periodGroups.map {
                        ClassroomPeriodGroup(
                            rawCode = it.rawCode,
                            label = it.label,
                            startTime = it.startTime,
                            endTime = it.endTime,
                            sourceStartTime = it.sourceStartTime,
                            sourceEndTime = it.sourceEndTime,
                        )
                    },
                    rooms = rooms.map { room ->
                        ClassroomRoom(
                            name = room.name,
                            identifier = room.identifier,
                            seatInfo = room.seatInfo,
                            roomType = room.roomType,
                            cells = room.cells.map { cell ->
                                ClassroomCell(
                                    dayOfWeek = cell.dayOfWeek,
                                    groupIndex = cell.groupIndex,
                                    state = runCatching { ClassroomCellState.valueOf(cell.state) }
                                        .getOrDefault(ClassroomCellState.UNKNOWN),
                                )
                            },
                        )
                    },
                    stale = false,
                ),
            )
        }
    }

    private fun CachedClassroomSnapshot.toDto(): CachedClassroomSnapshotDto = CachedClassroomSnapshotDto(
        connectionId = connectionId,
        fetchedAtMillis = fetchedAtMillis,
        query = QueryDto(
            termValue = query.termValue,
            timeModeId = query.timeModeId,
            campusCode = query.campusCode,
            buildingCode = query.buildingCode,
            roomType = query.roomType,
            week = query.week,
            dayOfWeek = query.dayOfWeek,
            sectionCode = query.sectionCode,
            allSectionCodes = query.allSectionCodes,
        ),
        periodGroups = result.periodGroups.map {
            PeriodGroupDto(
                rawCode = it.rawCode,
                label = it.label,
                startTime = it.startTime,
                endTime = it.endTime,
                sourceStartTime = it.sourceStartTime,
                sourceEndTime = it.sourceEndTime,
            )
        },
        rooms = result.rooms.map { room ->
            RoomDto(
                name = room.name,
                identifier = room.identifier,
                seatInfo = room.seatInfo,
                roomType = room.roomType,
                cells = room.cells.map { cell ->
                    CellDto(
                        dayOfWeek = cell.dayOfWeek,
                        groupIndex = cell.groupIndex,
                        state = cell.state.name,
                    )
                },
            )
        },
    )

    companion object {
        private const val MAX_CACHE_BYTES = 4L * 1024 * 1024
    }
}
