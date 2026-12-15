package com.gfs.iyango.platform.android

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.gfs.iyango.core.domain.AppIconPort
import com.gfs.iyango.core.domain.AppIconPreset
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 基于 `PackageManager.setComponentEnabledSetting` 的桌面图标动态切换器。
 *
 * 切换时先启用目标 `<activity-alias>` 再停用其余别名（均携带 `DONT_KILL_APP`），
 * 确保任意时刻系统桌面都有唯一有效的启动入口；`.MainActivity` 自身始终保持启用，
 * 避免影响分享、划词、深链和小组件跳转。
 */
@Singleton
class AndroidAppIconManager @Inject constructor(
    @ApplicationContext private val context: Context,
) : AppIconPort {

    override fun currentIcon(): AppIconPreset {
        val pm = context.packageManager
        val pkg = context.packageName
        for (preset in AppIconPreset.entries) {
            val state = runCatching {
                pm.getComponentEnabledSetting(componentName(pkg, preset))
            }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return preset
            }
        }
        return AppIconPreset.DEFAULT
    }

    override fun applyIcon(preset: AppIconPreset): Boolean {
        val pm = context.packageManager
        val pkg = context.packageName
        val plan = buildApplyPlan(pkg, preset)
        return runCatching {
            for ((component, enabledState) in plan) {
                pm.setComponentEnabledSetting(
                    component,
                    enabledState,
                    PackageManager.DONT_KILL_APP,
                )
            }
            true
        }.getOrDefault(false)
    }

    companion object {
        internal fun componentName(packageName: String, preset: AppIconPreset): ComponentName =
            ComponentName(packageName, preset.aliasClassName)

        /**
         * 生成原子顺序的启停计划：第一项恒为启用目标 alias，其余项依次停用，
         * 防止切换途中短暂不存在可用 LAUNCHER 入口。
         */
        internal fun buildApplyPlan(
            packageName: String,
            target: AppIconPreset,
        ): List<Pair<ComponentName, Int>> = buildList {
            add(componentName(packageName, target) to PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            AppIconPreset.entries
                .filter { it != target }
                .forEach { other ->
                    add(componentName(packageName, other) to PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
                }
        }
    }
}
