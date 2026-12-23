package com.xingheyuzhuan.shiguangschedule.tool

/**
 * 网络策略检查器，用于判断当前是否处于未计费（Wi-Fi / 以太网）网络环境。
 */
expect class NetworkPolicyChecker() {
    fun isUnmeteredOrWifi(): Boolean
}
