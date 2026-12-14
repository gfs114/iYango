package com.gfs.iyango.platform.android

import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.VisibleForTesting
import com.gfs.iyango.core.domain.QuickTileKind
import com.gfs.iyango.core.domain.QuickTilePinResult
import com.gfs.iyango.core.domain.SystemEntryPinPort
import com.gfs.iyango.core.domain.WidgetPinKind
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** 应用内一键固定桌面小组件与系统快捷设置磁贴的 Android 平台实现。 */
@Singleton
class AndroidSystemEntryPinManager @Inject constructor(
    @ApplicationContext private val context: Context,
) : SystemEntryPinPort {

    override fun isWidgetPinSupported(): Boolean = runCatching {
        AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported
    }.getOrDefault(false)

    override fun requestPinWidget(kind: WidgetPinKind): Boolean {
        val manager = runCatching { AppWidgetManager.getInstance(context) }.getOrNull() ?: return false
        if (!runCatching { manager.isRequestPinAppWidgetSupported }.getOrDefault(false)) return false
        val provider = widgetComponent(context.packageName, kind)
        return runCatching {
            manager.requestPinAppWidget(provider, null, null)
        }.getOrDefault(false)
    }

    override fun isTilePinSupported(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    override suspend fun requestAddTile(kind: QuickTileKind): QuickTilePinResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return QuickTilePinResult.UNSUPPORTED
        }
        val statusBarManager = context.getSystemService(StatusBarManager::class.java)
            ?: return QuickTilePinResult.UNSUPPORTED
        val component = tileComponent(context.packageName, kind)
        val label = tileLabel(kind)
        val iconRes = tileIconRes(context, kind)
        val icon = Icon.createWithResource(context, iconRes)
        val executor: Executor = context.mainExecutor
        return suspendCancellableCoroutine { cont ->
            runCatching {
                statusBarManager.requestAddTileService(
                    component,
                    label,
                    icon,
                    executor,
                ) { resultCode ->
                    if (cont.isActive) {
                        cont.resume(mapTileResultCode(resultCode))
                    }
                }
            }.onFailure {
                if (cont.isActive) cont.resume(QuickTilePinResult.FAILED)
            }
        }
    }

    companion object {
        @VisibleForTesting
        internal fun widgetComponent(packageName: String, kind: WidgetPinKind): ComponentName {
            val className = when (kind) {
                WidgetPinKind.PREVIEW -> PreviewScheduleWidgetProvider::class.java.name
                WidgetPinKind.TODAY_SMALL -> TodaySmallScheduleWidgetProvider::class.java.name
                WidgetPinKind.TODAY_LARGE -> TodayLargeScheduleWidgetProvider::class.java.name
                WidgetPinKind.RULER -> RulerScheduleWidgetProvider::class.java.name
                WidgetPinKind.WEEK -> WeekScheduleWidgetProvider::class.java.name
                WidgetPinKind.NEXT_CLASS_PILL -> NextClassPillWidgetProvider::class.java.name
                WidgetPinKind.EXAM_COUNTDOWN -> ExamCountdownWidgetProvider::class.java.name
            }
            return ComponentName(packageName, className)
        }

        @VisibleForTesting
        internal fun tileComponent(packageName: String, kind: QuickTileKind): ComponentName {
            val className = when (kind) {
                QuickTileKind.NEXT_CLASS -> NextClassTileService::class.java.name
                QuickTileKind.AI_ASSISTANT -> AiAssistantTileService::class.java.name
            }
            return ComponentName(packageName, className)
        }

        internal fun tileLabel(kind: QuickTileKind): String = when (kind) {
            QuickTileKind.NEXT_CLASS -> "下节课"
            QuickTileKind.AI_ASSISTANT -> "AI 助理"
        }

        private fun tileIconRes(context: Context, kind: QuickTileKind): Int = when (kind) {
            QuickTileKind.NEXT_CLASS -> R.drawable.ic_stat_course
            QuickTileKind.AI_ASSISTANT -> {
                val aiId = context.resources.getIdentifier("ic_stat_ai", "drawable", context.packageName)
                if (aiId != 0) aiId else R.drawable.ic_stat_course
            }
        }

        @VisibleForTesting
        internal fun mapTileResultCode(code: Int): QuickTilePinResult = when (code) {
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> QuickTilePinResult.ADDED
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> QuickTilePinResult.ALREADY_ADDED
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> QuickTilePinResult.DISMISSED
            else -> QuickTilePinResult.FAILED
        }
    }
}
