package top.zzemy.youke.tool

import org.koin.core.annotation.Single

@Single
actual class NetworkPolicyChecker actual constructor() {
    actual fun isUnmeteredOrWifi(): Boolean = true
}
