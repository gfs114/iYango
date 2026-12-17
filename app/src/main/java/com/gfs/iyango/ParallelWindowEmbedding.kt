package com.gfs.iyango

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.window.embedding.ActivityFilter
import androidx.window.embedding.ActivityRule
import androidx.window.embedding.DividerAttributes
import androidx.window.embedding.EmbeddingAspectRatio
import androidx.window.embedding.EmbeddingRule
import androidx.window.embedding.RuleController
import androidx.window.embedding.SplitAttributes
import androidx.window.embedding.SplitController
import androidx.window.embedding.SplitPairFilter
import androidx.window.embedding.SplitPairRule
import androidx.window.embedding.SplitRule
import com.gfs.iyango.feature.main.SecondaryPageRoute

/**
 * 平板与折叠屏原生平行视界（Jetpack Activity Embedding）规则装配。
 *
 * - 利用现有双 Activity 架构（[MainActivity] + [SecondaryPageActivity]），在大屏窗口
 *   自动呈现左主右副分栏，并支持拖动分割线与三级页右侧压栈；
 * - 手机竖屏/横屏（`smallestWidth < 580dp` 或 `height < 500dp`）完全不触发分栏，
 *   保留手机端原生跨 Activity 预测返回体验；
 * - 一镜到底动画演示、长图海报导出与双人课表并排对比等宽屏专属页经 [ACTION_OPEN_EXPANDED]
 *   强制全屏展开，避免被半屏压扁；
 * - 规则按运行期 `context.packageName` 动态构造，确保 Release、Debug（`.debug`）
 *   与 Benchmark 包均精确匹配。
 */
internal object ParallelWindowEmbedding {

    private const val TAG = "ParallelWindowEmbedding"

    /** 沉浸演示 / 宽画布页：即使处于大屏分栏态也始终全屏展开；常规页保持 `intent.action == null`。 */
    const val ACTION_OPEN_EXPANDED = "com.gfs.iyango.action.OPEN_SECONDARY_EXPANDED"

    const val RULE_TAG_EXPAND = "iyango_always_expand"
    const val RULE_TAG_SPLIT = "iyango_main_secondary_split"

    internal const val MIN_WIDTH_DP = 600
    internal const val MIN_HEIGHT_DP = 500
    internal const val MIN_SMALLEST_WIDTH_DP = 580
    internal const val DEFAULT_SPLIT_RATIO = 0.45f
    internal const val DRAG_MIN_RATIO = 0.35f
    internal const val DRAG_MAX_RATIO = 0.65f

    private val EXPANDED_PLAIN_ROUTES: Set<String> = setOf(
        "whatsnew",
        "onboarding",
        "systementries/tile/next_class",
        "systementries/tile/ai_assistant",
        "semestersummary",
        "scheduleexport",
        "timetablecompare",
        "webimport",
        "webexamimport",
        "schoolweblogin",
    )

    /** 判定二级路由在大屏平行视界下是否必须全屏展开。 */
    fun isExpandedRoute(route: SecondaryPageRoute): Boolean = when (route) {
        is SecondaryPageRoute.Plain -> route.id in EXPANDED_PLAIN_ROUTES
        else -> false
    }

    /** 为全屏展开路由返回 [ACTION_OPEN_EXPANDED]；常规分栏路由返回 `null` 保持干净 Intent。 */
    fun intentActionFor(route: SecondaryPageRoute): String? =
        if (isExpandedRoute(route)) ACTION_OPEN_EXPANDED else null

    /** 构建全部 Embedding 规则集合（纯函数，便于单测验证 Release 与 Debug 包名）。 */
    fun buildRules(packageName: String): Set<EmbeddingRule> {
        val mainComponent = ComponentName(packageName, MainActivity::class.java.name)
        val secondaryComponent = ComponentName(packageName, SecondaryPageActivity::class.java.name)
        val magicPortalComponent = ComponentName(packageName, MagicPortalActivity::class.java.name)
        val widgetConfigComponent = ComponentName(packageName, WidgetConfigActivity::class.java.name)

        val expandFilters = setOf(
            ActivityFilter(secondaryComponent, ACTION_OPEN_EXPANDED),
            ActivityFilter(magicPortalComponent, null),
            ActivityFilter(widgetConfigComponent, null),
        )
        val expandRule = ActivityRule.Builder(expandFilters)
            .setTag(RULE_TAG_EXPAND)
            .setAlwaysExpand(true)
            .build()

        val splitFilters = setOf(
            SplitPairFilter(
                primaryActivityName = mainComponent,
                secondaryActivityName = secondaryComponent,
                secondaryActivityIntentAction = null,
            ),
        )
        val dividerAttributes = DividerAttributes.DraggableDividerAttributes.Builder()
            .setWidthDp(DividerAttributes.WIDTH_SYSTEM_DEFAULT)
            .setDragRange(DividerAttributes.DragRange.SplitRatioDragRange(DRAG_MIN_RATIO, DRAG_MAX_RATIO))
            .setDraggingToFullscreenAllowed(true)
            .build()
        val splitAttributes = SplitAttributes.Builder()
            .setSplitType(SplitAttributes.SplitType.ratio(DEFAULT_SPLIT_RATIO))
            .setLayoutDirection(SplitAttributes.LayoutDirection.LOCALE)
            .setDividerAttributes(dividerAttributes)
            .build()

        val splitRule = SplitPairRule.Builder(splitFilters)
            .setTag(RULE_TAG_SPLIT)
            .setMinWidthDp(MIN_WIDTH_DP)
            .setMinHeightDp(MIN_HEIGHT_DP)
            .setMinSmallestWidthDp(MIN_SMALLEST_WIDTH_DP)
            .setMaxAspectRatioInPortrait(SplitRule.SPLIT_MAX_ASPECT_RATIO_PORTRAIT_DEFAULT)
            .setMaxAspectRatioInLandscape(EmbeddingAspectRatio.ALWAYS_ALLOW)
            .setFinishPrimaryWithSecondary(SplitRule.FinishBehavior.NEVER)
            .setFinishSecondaryWithPrimary(SplitRule.FinishBehavior.ALWAYS)
            .setClearTop(true)
            .setDefaultSplitAttributes(splitAttributes)
            .build()

        return linkedSetOf(expandRule, splitRule)
    }

    /**
     * 在 `Application.onCreate` 阶段安装平行视界规则（早于首个 Activity 启动）。
     * 旧系统或不支持 Window Extensions 的设备上安全静默跳过。
     */
    fun install(context: Context): Boolean = runCatching {
        val status = SplitController.getInstance(context).splitSupportStatus
        if (status != SplitController.SplitSupportStatus.SPLIT_AVAILABLE) {
            return@runCatching false
        }
        RuleController.getInstance(context).setRules(buildRules(context.packageName))
        true
    }.onFailure { error ->
        Log.w(TAG, "初始化平行视界规则失败，已降级为普通全屏栈", error)
    }.getOrDefault(false)
}
