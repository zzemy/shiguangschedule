package com.xingheyuzhuan.shiguangschedule.ui.jwglxt

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WebVpnAutoLoginTest {

    @Test
    fun urlMatchersIdentifyEachStageCorrectly() {
        assertTrue(isEnlinkSsoLoginUrl("https://vpn.njupt.edu.cn:8443/enlink/sso/login"))
        assertFalse(isPortalUrl("https://vpn.njupt.edu.cn:8443/enlink/sso/login"))

        val userLoginUrl = "https://i.njupt.edu.cn/user-login/user/login?service=https%3A%2F%2Fvpn.njupt.edu.cn"
        assertTrue(isUserLoginUrl(userLoginUrl))
        assertFalse(isPortalUrl(userLoginUrl))

        val mobileUserLoginUrl = "https://i.njupt.edu.cn/user-login/mob/login?service=https%3A%2F%2Fvpn.njupt.edu.cn"
        assertTrue(isUserLoginUrl(mobileUserLoginUrl))
        assertFalse(isPortalUrl(mobileUserLoginUrl))

        assertTrue(isEnlinkAppListUrl("https://vpn.njupt.edu.cn:8443/enlink/#/client/app"))
        assertTrue(isEnlinkAppListUrl("https://vpn.njupt.edu.cn:8443/enlink/client/app"))
        assertFalse(isEnlinkAppListUrl("https://vpn.njupt.edu.cn:8443/enlink/sso/login"))
        assertFalse(isEnlinkAppListUrl("https://i.njupt.edu.cn/portal/index"))

        assertTrue(isPortalUrl("https://i.njupt.edu.cn/portal/index"))
        assertTrue(isPortalUrl("https://i.njupt.edu.cn/app/home"))
        assertTrue(isPortalUrl("https://vpn.njupt.edu.cn:8443/http/webvpn1234/portal/index"))
        assertTrue(isPortalUrl("https://vpn.njupt.edu.cn:8443/http/webvpn1234/index.html"))
        assertFalse(isPortalUrl("https://vpn.njupt.edu.cn:8443/enlink/#/client/app"))
        assertFalse(isPortalUrl("https://vpn.njupt.edu.cn:8443/enlink/client/app"))
        assertFalse(isPortalUrl("https://vpn.njupt.edu.cn:8443/http/webvpn1234/xtgl/index_initMenu.html"))

        assertTrue(isJwglxtWebVpnUrl("https://vpn.njupt.edu.cn:8443/http/webvpn1234/xtgl/index_initMenu.html"))
        assertTrue(isJwglxtWebVpnUrl("https://vpn.njupt.edu.cn:8443/http/webvpn1234/kwgl/kscx_cxXsksxxIndex.html"))
        assertTrue(isJwglxtWebVpnUrl("https://vpn.njupt.edu.cn:8443/http/webvpn1234/cjcx/cjcx_cxDgXscj.html"))
        assertTrue(isJwglxtWebVpnUrl("https://vpn.njupt.edu.cn:8443/http/webvpn1234/kbcx/xskbcx_cxXskbcxIndex.html"))
        assertFalse(isJwglxtWebVpnUrl("https://vpn.njupt.edu.cn:8443/enlink/#/client/app"))
    }

    @Test
    fun generatedScriptsAreSingleLinePollingIifeWithEscapedCredentials() {
        val scripts = listOf(
            buildClickEnlinkSsoScript(),
            buildFillCredentialsScript("B22000101", "p@ss\\\"'w\nord\u2028!"),
            buildClickPortalEntryScript(),
            buildClickJwglxtEntryScript(),
            buildClickGenericSsoScript()
        )

        scripts.forEach { script ->
            assertTrue(script.startsWith("(function(){"))
            assertTrue(script.endsWith("})();"))
            assertFalse(script.contains('\n'))
            assertFalse(script.contains('\r'))
            assertTrue(script.contains("setInterval"))
            assertTrue(script.contains("clearInterval"))
        }

        val credScript = scripts[1]
        assertTrue(credScript.contains("HTMLInputElement.prototype"))
        assertTrue(credScript.contains("dispatchEvent"))
        assertTrue(credScript.contains("input[name=\"username\"]"))
        assertTrue(credScript.contains("input[name=\"password\"]"))
        assertTrue(credScript.contains("van-field__control"))
        assertTrue(credScript.contains("input[placeholder*=\"学工号\"]"))
        assertTrue(credScript.contains("input[placeholder*=\"密码\"]"))
        assertTrue(credScript.contains("div.van-button"))
        assertTrue(credScript.contains("new Event('blur',{bubbles:true})"))
        assertTrue(credScript.contains("120"))
        assertTrue(credScript.contains("B22000101"))
        assertFalse(credScript.contains("\u2028"))

        val portalEntryScript = scripts[2]
        assertTrue(portalEntryScript.contains("门户"))
        assertTrue(portalEntryScript.contains("智慧校园"))
        assertTrue(portalEntryScript.contains("img-name"))
        assertTrue(portalEntryScript.contains("div.box"))
        assertTrue(portalEntryScript.contains("__sgPortalClicked"))
        assertTrue(portalEntryScript.contains("closest('div.box')"))
        assertTrue(portalEntryScript.contains("parentElement"))
    }
}
