package com.gfs.iyango.platform.android

import android.app.Activity
import java.lang.ref.WeakReference

/**
 * 支持多窗口 / 平行视界（Multi-Resume）的前台 Activity 弱引用栈。
 *
 * 在 Activity Embedding 分栏场景下，主 Activity 与副 Activity 会同时处于 `RESUMED`；
 * 关闭副 Activity 时仅副 Activity 触发 `onPause`，主 Activity 不会再次触发 `onResume`。
 * 若只保存单个引用，关闭副页后引用会被清空为 `null`，导致后续在主页面触发
 * BiometricPrompt / PrintManager / NFC 写卡误报「不在前台」。
 * 本栈按最近 `onResume` 顺序维护全部活跃实例，副页暂停时自动回落至仍在台的另一实例。
 */
internal class ResumedActivityStack<T : Activity> {

    private val lock = Any()
    private val refs = ArrayList<WeakReference<T>>()

    fun onResumed(activity: T) {
        synchronized(lock) {
            pruneAndRemoveLocked(activity)
            refs.add(WeakReference(activity))
        }
    }

    fun onPaused(activity: Activity) {
        synchronized(lock) {
            pruneAndRemoveLocked(activity)
        }
    }

    fun current(): T? {
        synchronized(lock) {
            val iterator = refs.listIterator(refs.size)
            while (iterator.hasPrevious()) {
                val candidate = iterator.previous().get()
                if (candidate == null || candidate.isFinishing || candidate.isDestroyed) {
                    iterator.remove()
                } else {
                    return candidate
                }
            }
            return null
        }
    }

    private fun pruneAndRemoveLocked(target: Activity) {
        val iterator = refs.iterator()
        while (iterator.hasNext()) {
            val candidate = iterator.next().get()
            if (candidate == null || candidate === target || candidate.isFinishing || candidate.isDestroyed) {
                iterator.remove()
            }
        }
    }
}
