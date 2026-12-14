package com.xingheyuzhuan.shiguangschedule.tool

/**
 * 桌面小组件主动刷新触发器（跨平台抽象）。
 * 用于在课表或考试等本地数据写入成功后立即通知桌面小组件刷新。
 */
expect object PlatformWidgetRefresher {
    fun refreshNextClassWidget()
}
