package com.xingheyuzhuan.shiguangschedule.ui.jwglxt

import kotlin.test.Test
import kotlin.test.assertEquals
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

        assertTrue(isWebVpnProxiedUrl("https://vpn.njupt.edu.cn:8443/http/webvpn1234/portal/index"))
        assertTrue(isWebVpnProxiedUrl("https://vpn.njupt.edu.cn:8443/https/webvpn85b2e3dcbef5577474e4a553381b9cce/mob/home"))
        assertFalse(isWebVpnProxiedUrl("https://vpn.njupt.edu.cn:8443/enlink/#/client/app"))
        assertFalse(isWebVpnProxiedUrl("https://i.njupt.edu.cn/portal/index"))

        assertTrue(isPortalUrl("https://i.njupt.edu.cn/portal/index"))
        assertTrue(isPortalUrl("https://i.njupt.edu.cn/app/home"))
        assertTrue(isPortalUrl("https://vpn.njupt.edu.cn:8443/http/webvpn1234/portal/index"))
        assertTrue(isPortalUrl("https://vpn.njupt.edu.cn:8443/http/webvpn1234/index.html"))
        assertTrue(isPortalUrl("https://vpn.njupt.edu.cn:8443/https/webvpn85b2e3dcbef5577474e4a553381b9cce/mob/home"))
        assertFalse(isPortalUrl("https://vpn.njupt.edu.cn:8443/https/webvpn85b2e3dcbef5577474e4a553381b9cce/user-login/mob/login"))
        assertFalse(isPortalUrl("https://vpn.njupt.edu.cn:8443/enlink/#/client/app"))
        assertFalse(isPortalUrl("https://vpn.njupt.edu.cn:8443/enlink/client/app"))
        assertFalse(isPortalUrl("https://vpn.njupt.edu.cn:8443/http/webvpn1234/xtgl/index_initMenu.html"))
        assertFalse(isPortalUrl("https://vpn.njupt.edu.cn:8443/https/webvpn85b2e3dcbef5577474e4a553381b9cce/xtgl/index_initMenu.html"))

        assertTrue(isJwglxtWebVpnUrl("https://vpn.njupt.edu.cn:8443/http/webvpn1234/xtgl/index_initMenu.html"))
        assertTrue(isJwglxtWebVpnUrl("https://vpn.njupt.edu.cn:8443/https/webvpn85b2e3dcbef5577474e4a553381b9cce/xtgl/index_initMenu.html"))
        assertTrue(isJwglxtWebVpnUrl("https://vpn.njupt.edu.cn:8443/http/webvpn1234/kwgl/kscx_cxXsksxxIndex.html"))
        assertTrue(isJwglxtWebVpnUrl("https://vpn.njupt.edu.cn:8443/https/webvpn1234/cjcx/cjcx_cxDgXscj.html"))
        assertTrue(isJwglxtWebVpnUrl("https://vpn.njupt.edu.cn:8443/http/webvpn1234/kbcx/xskbcx_cxXskbcxIndex.html"))
        assertFalse(isJwglxtWebVpnUrl("https://vpn.njupt.edu.cn:8443/https/webvpn85b2e3dcbef5577474e4a553381b9cce/mob/home"))
        assertFalse(isJwglxtWebVpnUrl("https://vpn.njupt.edu.cn:8443/https/webvpn85b2e3dcbef5577474e4a553381b9cce/mob/home?next=xtgl"))
        assertFalse(isJwglxtWebVpnUrl("https://vpn.njupt.edu.cn:8443/enlink/#/client/app"))

        assertEquals(
            "/https/webvpn…/mob/home",
            formatShortWebVpnPath("https://vpn.njupt.edu.cn:8443/https/webvpn85b2e3dcbef5577474e4a553381b9cce/mob/home")
        )
        assertEquals(
            "/http/webvpn…/portal/index",
            formatShortWebVpnPath("https://vpn.njupt.edu.cn:8443/http/webvpn1234/portal/index")
        )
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
        assertTrue(portalEntryScript.contains("""\/https?\/webvpn"""))

        val jwglxtEntryScript = scripts[3]
        assertTrue(jwglxtEntryScript.contains("div.img-name"))
        assertTrue(jwglxtEntryScript.contains("div.box"))
        assertTrue(jwglxtEntryScript.contains("div[class*=item]"))
        assertTrue(jwglxtEntryScript.contains("div[class*=app]"))
        assertTrue(jwglxtEntryScript.contains("div[class*=icon]"))
        assertTrue(jwglxtEntryScript.contains("本科教务"))
        assertTrue(jwglxtEntryScript.contains("教务系统"))
        assertTrue(jwglxtEntryScript.contains("aria-label"))
        assertTrue(jwglxtEntryScript.contains("data-name"))
        assertTrue(jwglxtEntryScript.contains("closest('a,button,[role=\"button\"],div.box,li')"))
        assertTrue(jwglxtEntryScript.contains("parentElement"))
        assertTrue(jwglxtEntryScript.contains("__sgPortalClickAt"))
    }

    @Test
    fun extractWebVpnBaseUrl_handlesHttpAndHttpsPrefixes() {
        assertEquals(
            "https://vpn.njupt.edu.cn:8443/https/webvpn85b2e3dcbef5577474e4a553381b9cce",
            extractWebVpnBaseUrl("https://vpn.njupt.edu.cn:8443/https/webvpn85b2e3dcbef5577474e4a553381b9cce/xtgl/index_initMenu.html")
        )
        assertEquals(
            "https://vpn.njupt.edu.cn:8443/http/webvpn1234",
            extractWebVpnBaseUrl("https://vpn.njupt.edu.cn:8443/http/webvpn1234/kwgl/kscx_cxXsksxxIndex.html?gnmkdm=N358105")
        )
        assertEquals(null, extractWebVpnBaseUrl("https://vpn.njupt.edu.cn:8443/enlink/#/client/app"))
        assertEquals(null, extractWebVpnBaseUrl(""))
    }

    @Test
    fun extractWebVpnBasePath_extractsRelativePrefixFromFullOrPathUrls() {
        assertEquals(
            "/https/webvpn85b2e3dcbef5577474e4a553381b9cce",
            extractWebVpnBasePath("https://vpn.njupt.edu.cn:8443/https/webvpn85b2e3dcbef5577474e4a553381b9cce/xtgl/index_initMenu.html")
        )
        assertEquals(
            "/http/webvpn1234",
            extractWebVpnBasePath("https://vpn.njupt.edu.cn:8443/http/webvpn1234/kwgl/kscx_cxXsksxxIndex.html?gnmkdm=N358105")
        )
        assertEquals(
            "/https/webvpn85b2",
            extractWebVpnBasePath("/https/webvpn85b2/cjcx/cjcx_cxDgXscj.html")
        )
        assertEquals(null, extractWebVpnBasePath("https://vpn.njupt.edu.cn:8443/enlink/#/client/app"))
        assertEquals(null, extractWebVpnBasePath(""))
    }

    @Test
    fun buildFetchExamAndGradeScript_generatesSingleLineAsyncBridgeScript() {
        val script = buildFetchExamAndGradeScript(
            examXnm = "2026",
            examXqm = "3",
            gradeSemesters = listOf("2026" to "3", "2025" to "12", "2025" to "3", "2024" to "12")
        )

        assertTrue(script.startsWith("(async function(){"))
        assertTrue(script.endsWith("})();"))
        assertFalse(script.contains('\n'))
        assertFalse(script.contains('\r'))
        assertTrue(script.contains("SGJwglxt.onMessage"))
        assertTrue(script.contains("/kwgl/kscx_cxXsksxxIndex.html?doType=query&gnmkdm=N358105"))
        assertTrue(script.contains("/cjcx/cjcx_cxDgXscj.html?doType=query&gnmkdm=N305005"))
        assertTrue(script.contains("X-Requested-With"))
        assertTrue(script.contains("XMLHttpRequest"))
        assertTrue(script.contains("204800"))
        assertTrue(script.contains("20000"))
        assertTrue(script.contains("type:'timeout'"))
        assertTrue(script.contains("type:'done'"))
        assertTrue(script.contains("2024"))
    }

    @Test
    fun webVpnBridgeMessage_parsesEnvelopesAndIgnoresBlankOrMalformed() {
        val examMsg = WebVpnBridgeMessage.parseOrNull(
            """{"type":"exam","xnm":"2026","xqm":"3","ok":true,"body":"{\"items\":[]}"}"""
        )
        assertEquals("exam", examMsg?.type)
        assertEquals("2026", examMsg?.xnm)
        assertEquals("3", examMsg?.xqm)
        assertTrue(examMsg?.ok == true)
        assertEquals("""{"items":[]}""", examMsg.body)

        val doneMsg = WebVpnBridgeMessage.parseOrNull("""{"type":"done"}""")
        assertEquals("done", doneMsg?.type)

        val timeoutMsg = WebVpnBridgeMessage.parseOrNull("""{"type":"timeout"}""")
        assertEquals("timeout", timeoutMsg?.type)

        assertEquals(null, WebVpnBridgeMessage.parseOrNull(""))
        assertEquals(null, WebVpnBridgeMessage.parseOrNull("not-json"))
    }
}
