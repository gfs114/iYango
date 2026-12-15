package com.gfs.iyango.platform.android

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import com.gfs.iyango.core.model.WidgetLayout

/**
 * Android 15 (API 35+) 桌面小组件实时生成预览发布器与 Android 16 (API 36+) 锁屏小组件类别注册表。
 *
 * - 全部 7 款小组件均在 API 35+ 上以用户当前真实课表 / 考试数据生成实时 [RemoteViews] 预览；
 * - 4 款轻量小组件（下一节课胶囊、课程预览、今日课程、考试与倒计时）同时声明 `home_screen|keyguard`，
 *   支持 Android 16+ 锁屏/息屏枢纽模式。
 */
object WidgetPreviewPublisher {

    internal data class WidgetPreviewSpec(
        val providerClassName: String,
        val layout: WidgetLayout,
        val supportsKeyguard: Boolean,
        val previewMinWidthDp: Int,
    ) {
        fun widgetCategories(): Int = if (supportsKeyguard) {
            AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN or
                AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD
        } else {
            AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
        }

        fun previewOptions(): Bundle = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, previewMinWidthDp)
        }
    }

    internal val SPECS: List<WidgetPreviewSpec> = listOf(
        WidgetPreviewSpec(
            providerClassName = NextClassPillWidgetProvider::class.java.name,
            layout = WidgetLayout.NEXT_PILL_2X1,
            supportsKeyguard = true,
            previewMinWidthDp = 280,
        ),
        WidgetPreviewSpec(
            providerClassName = PreviewScheduleWidgetProvider::class.java.name,
            layout = WidgetLayout.PREVIEW_2X2,
            supportsKeyguard = true,
            previewMinWidthDp = 150,
        ),
        WidgetPreviewSpec(
            providerClassName = TodaySmallScheduleWidgetProvider::class.java.name,
            layout = WidgetLayout.TODAY_2X4,
            supportsKeyguard = true,
            previewMinWidthDp = 280,
        ),
        WidgetPreviewSpec(
            providerClassName = ExamCountdownWidgetProvider::class.java.name,
            layout = WidgetLayout.EXAM_COUNTDOWN_2X2,
            supportsKeyguard = true,
            previewMinWidthDp = 150,
        ),
        WidgetPreviewSpec(
            providerClassName = TodayLargeScheduleWidgetProvider::class.java.name,
            layout = WidgetLayout.TODAY_4X4,
            supportsKeyguard = false,
            previewMinWidthDp = 280,
        ),
        WidgetPreviewSpec(
            providerClassName = RulerScheduleWidgetProvider::class.java.name,
            layout = WidgetLayout.RULER_4X4,
            supportsKeyguard = false,
            previewMinWidthDp = 280,
        ),
        WidgetPreviewSpec(
            providerClassName = WeekScheduleWidgetProvider::class.java.name,
            layout = WidgetLayout.WEEK_4X4,
            supportsKeyguard = false,
            previewMinWidthDp = 280,
        ),
    )

    suspend fun publishAll(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        publishAllApi35(context)
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private suspend fun publishAllApi35(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        for (spec in SPECS) {
            runCatching {
                val preview = buildPreviewRemoteViews(context, spec)
                val component = ComponentName(context.packageName, spec.providerClassName)
                manager.setWidgetPreview(component, spec.widgetCategories(), preview)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun buildPreviewRemoteViews(
        context: Context,
        spec: WidgetPreviewSpec,
    ): RemoteViews {
        val views = ScheduleWidgets.build(
            context = context,
            widgetId = PREVIEW_WIDGET_ID,
            layout = spec.layout,
            options = spec.previewOptions(),
        )
        // 为列表类小组件填充内联 RemoteCollectionItems，使系统选择器在无 RemoteViewsService 绑定时也能展示真实课程行。
        when (spec.layout) {
            WidgetLayout.NEXT_PILL_2X1,
            WidgetLayout.EXAM_COUNTDOWN_2X2,
            -> Unit

            WidgetLayout.TODAY_4X4 -> {
                bindInlineModernList(context, views, "lv_today", columnOffset = 0)
                bindInlineModernList(context, views, "lv_next_day", columnOffset = 1)
            }

            WidgetLayout.PREVIEW_2X2,
            WidgetLayout.TODAY_2X4,
            WidgetLayout.RULER_4X4,
            WidgetLayout.WEEK_4X4,
            -> {
                bindInlineModernList(
                    context = context,
                    views = views,
                    listViewName = "lv_schedule",
                    columnOffset = 0,
                )
            }
        }
        return views
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun bindInlineModernList(
        context: Context,
        views: RemoteViews,
        listViewName: String,
        columnOffset: Int,
    ) {
        val listId = ScheduleWidgets.viewId(context, listViewName)
        if (listId == 0) return
        val intent = Intent().apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, PREVIEW_WIDGET_ID)
            data = Uri.parse("iyango-widget:$PREVIEW_WIDGET_ID,$columnOffset")
        }
        val factory = TodayModernFactory(context = context, intent = intent)
        factory.onDataSetChanged()
        val count = factory.count.coerceAtMost(MAX_PREVIEW_ROWS)
        val builder = RemoteViews.RemoteCollectionItems.Builder()
            .setHasStableIds(true)
            .setViewTypeCount(1)
        for (i in 0 until count) {
            builder.addItem(i.toLong(), factory.getViewAt(i))
        }
        views.setRemoteAdapter(listId, builder.build())
    }

    private const val PREVIEW_WIDGET_ID = AppWidgetManager.INVALID_APPWIDGET_ID
    private const val MAX_PREVIEW_ROWS = 6
}
