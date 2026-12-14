package com.xingheyuzhuan.shiguangschedule.ui.jwglxt

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive

/**
 * WebVPN 一键自动登录状态机阶段。
 */
internal sealed interface AutoLoginStage {
    data object Idle : AutoLoginStage
    data object SendingSso : AutoLoginStage
    data object FillingCredentials : AutoLoginStage
    data object EnteringPortal : AutoLoginStage
    data object EnteringJwglxt : AutoLoginStage
    data object Done : AutoLoginStage
    data class Failed(val message: String) : AutoLoginStage

    val isRunning: Boolean
        get() = this == SendingSso ||
            this == FillingCredentials ||
            this == EnteringPortal ||
            this == EnteringJwglxt

    companion object {
        val Saver: Saver<AutoLoginStage, Any> = listSaver(
            save = { stage ->
                when (stage) {
                    Idle -> listOf("Idle")
                    SendingSso -> listOf("SendingSso")
                    FillingCredentials -> listOf("FillingCredentials")
                    EnteringPortal -> listOf("EnteringPortal")
                    EnteringJwglxt -> listOf("EnteringJwglxt")
                    Done -> listOf("Done")
                    is Failed -> listOf("Failed", stage.message)
                }
            },
            restore = { saved ->
                when (saved.firstOrNull()) {
                    "SendingSso" -> SendingSso
                    "FillingCredentials" -> FillingCredentials
                    "EnteringPortal" -> EnteringPortal
                    "EnteringJwglxt" -> EnteringJwglxt
                    "Done" -> Done
                    "Failed" -> Failed(saved.getOrNull(1).orEmpty().ifBlank { DEFAULT_AUTO_LOGIN_FAILURE_MESSAGE })
                    else -> Idle
                }
            }
        )
    }
}

internal const val DEFAULT_AUTO_LOGIN_FAILURE_MESSAGE = "自动登录未完成，请在下方页面手动操作"

/**
 * 判断是否为 WebVPN 统一入口登录页（enlink/sso/login）。
 */
internal fun isEnlinkSsoLoginUrl(url: String): Boolean =
    url.contains("enlink/sso/login", ignoreCase = true)

/**
 * 判断是否为统一身份认证门户账号密码登录页（user-login）。
 */
internal fun isUserLoginUrl(url: String): Boolean =
    url.contains("user-login", ignoreCase = true)

/**
 * 判断是否为 WebVPN enlink 应用列表页（enlink/.../client/app），用于在其中点击「门户」卡片。
 */
internal fun isEnlinkAppListUrl(url: String): Boolean =
    url.contains("enlink", ignoreCase = true) &&
        url.contains("/client/app", ignoreCase = true)

/**
 * 判断是否为智慧校园门户页，用于在其中查找「本科教务系统」入口。
 */
internal fun isPortalUrl(url: String): Boolean {
    if (url.isBlank()) return false
    if (isEnlinkSsoLoginUrl(url) || isUserLoginUrl(url) || isEnlinkAppListUrl(url)) return false
    if (isJwglxtWebVpnUrl(url)) return false
    return isWebVpnProxiedUrl(url) ||
        url.contains("portal", ignoreCase = true) ||
        url.contains("i.njupt.edu.cn", ignoreCase = true)
}

/**
 * 将任意字符串安全编码为单行 JS 字符串字面量。
 */
internal fun encodeJsStringLiteral(value: String): String {
    return Json.encodeToString(JsonPrimitive(value))
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029")
}

/**
 * 构建 enlink 登录页点击「sso登录」按钮的单行 IIFE 脚本。
 */
internal fun buildClickEnlinkSsoScript(): String {
    val body = """
        var btn=document.querySelector('button.commonBtn.sso,button[onclick*="ssoLoginHandle"]');
        if(__sgVisible(btn)){btn.click();return true;}
        var btns=document.querySelectorAll('button,a,input[type="button"],input[type="submit"],[role="button"]');
        for(var i=0;i<btns.length;i++){
            var b=btns[i];
            if(!__sgVisible(b))continue;
            var t=(b.innerText||b.textContent||b.value||'').trim();
            if(/sso\s*登录/i.test(t)){b.click();return true;}
        }
    """.trimIndent()
    return wrapPollingIife(body)
}

/**
 * 构建统一身份认证页自动填写学号密码并点击「登录」的单行 IIFE 脚本。
 */
internal fun buildFillCredentialsScript(studentId: String, password: String): String {
    val uLiteral = encodeJsStringLiteral(studentId)
    val pLiteral = encodeJsStringLiteral(password)
    val body = """
        function __sgPick(selectors){
            for(var i=0;i<selectors.length;i++){
                var list=document.querySelectorAll(selectors[i]);
                for(var j=0;j<list.length;j++){
                    if(__sgVisible(list[j]))return list[j];
                }
            }
            return null;
        }
        var u=__sgPick(['input[name="username"]','input.van-field__control[type="text"]','input[placeholder*="学工号"]','input[type="text"]']);
        var p=__sgPick(['input[name="password"]','input.van-field__control[type="password"]','input[placeholder*="密码"]','input[type="password"]']);
        if(!u||!p)return false;
        var btns=document.querySelectorAll('button,input[type="submit"],input[type="button"],a[role="button"],div.van-button,div[class*="van-button"],div[class*="btn"]');
        var loginBtn=null;
        for(var i=0;i<btns.length;i++){
            var b=btns[i];
            if(!__sgVisible(b))continue;
            var t=(b.innerText||b.textContent||b.value||'').replace(/\s+/g,' ').trim();
            if(/^登\s*录$/.test(t)){loginBtn=b;break;}
        }
        if(!loginBtn)return false;
        var desc=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value');
        var setter=desc&&desc.set;
        function __sgFill(el,val){
            if(setter){setter.call(el,val);}else{el.value=val;}
            el.dispatchEvent(new Event('input',{bubbles:true}));
            el.dispatchEvent(new Event('change',{bubbles:true}));
            el.dispatchEvent(new Event('blur',{bubbles:true}));
        }
        __sgFill(u,$uLiteral);
        __sgFill(p,$pLiteral);
        setTimeout(function(){loginBtn.click();},120);
        return true;
    """.trimIndent()
    return wrapPollingIife(body)
}

/**
 * 构建在 enlink 应用列表页点击「门户」卡片进入智慧校园门户的单行 IIFE 脚本。
 */
internal fun buildClickPortalEntryScript(): String {
    val body = """
        var href=location.href||'';
        if(/portal|\/https?\/webvpn/i.test(href)){return true;}
        var now=Date.now();
        if(window.__sgPortalClicked&&now-window.__sgPortalClicked<1500&&window.__sgPortalClickedHref===href){return true;}
        var docs=__sgDocs();
        for(var d=0;d<docs.length;d++){
            var doc=docs[d];
            var all=doc.querySelectorAll('div.img-name,div.box,li,div[class*=item]');
            var hits=[];
            for(var j=0;j<all.length;j++){
                var el=all[j];
                if(!__sgVisible(el))continue;
                var txt=(el.innerText||el.textContent||'').replace(/\s+/g,'');
                if(txt==='门户'||txt.indexOf('智慧校园')!==-1){hits.push(el);}
            }
            for(var k=hits.length-1;k>=0;k--){
                var cand=hits[k];
                var hasInner=false;
                for(var m=0;m<hits.length;m++){
                    if(hits[m]!==cand&&cand.contains(hits[m])){hasInner=true;break;}
                }
                if(!hasInner){
                    var target=(cand.closest&&cand.closest('div.box'))||cand.parentElement||cand;
                    window.__sgPortalClicked=Date.now();
                    window.__sgPortalClickedHref=href;
                    target.click();
                    return true;
                }
            }
        }
    """.trimIndent()
    return wrapPollingIife(body)
}

/**
 * 构建在智慧校园门户（含同源 iframe 与移动版门户）中查找并点击「本科教务系统」入口的单行 IIFE 脚本。
 */
internal fun buildClickJwglxtEntryScript(): String {
    val body = """
        var now=Date.now();
        if(window.__sgPortalClickAt&&now-window.__sgPortalClickAt<1500&&window.__sgPortalClickHref===location.href){return true;}
        var docs=__sgDocs();
        for(var d=0;d<docs.length;d++){
            var doc=docs[d];
            var titled=doc.querySelectorAll('a[title*="本科教务"],a[title*="教务"]');
            for(var i=0;i<titled.length;i++){
                if(__sgVisible(titled[i])){
                    window.__sgPortalClickAt=Date.now();
                    window.__sgPortalClickHref=location.href;
                    titled[i].click();
                    return true;
                }
            }
            var all=doc.querySelectorAll('a,button,[role="button"],div.img-name,div.box,li,div[class*=item],div[class*=app],div[class*=icon],div,span,p');
            var hits=[];
            for(var j=0;j<all.length;j++){
                var el=all[j];
                if(!__sgVisible(el))continue;
                var txt=((el.innerText||el.textContent||'')+' '+(el.getAttribute('title')||'')+' '+(el.getAttribute('aria-label')||'')+' '+(el.getAttribute('data-name')||'')).replace(/\s+/g,'');
                if(txt.indexOf('本科教务')!==-1||txt.indexOf('教务系统')!==-1){hits.push(el);}
            }
            for(var k=hits.length-1;k>=0;k--){
                var cand=hits[k];
                var hasInner=false;
                for(var m=0;m<hits.length;m++){
                    if(hits[m]!==cand&&cand.contains(hits[m])){hasInner=true;break;}
                }
                if(!hasInner){
                    var target=(cand.closest&&cand.closest('a,button,[role="button"],div.box,li'))||((cand.matches&&cand.matches('div[class*=item],div[class*=app],div[class*=icon]'))?cand:(cand.parentElement||cand));
                    window.__sgPortalClickAt=Date.now();
                    window.__sgPortalClickHref=location.href;
                    target.click();
                    return true;
                }
            }
        }
    """.trimIndent()
    return wrapPollingIife(body)
}

/**
 * 构建通用 SSO 登录确认页点击 SSO 按钮的单行 IIFE 脚本。
 */
internal fun buildClickGenericSsoScript(): String {
    val body = """
        var docs=__sgDocs();
        for(var d=0;d<docs.length;d++){
            var doc=docs[d];
            var preferred=doc.querySelector('button.commonBtn.sso,button[onclick*="ssoLoginHandle"]');
            if(__sgVisible(preferred)){preferred.click();return true;}
            var btns=doc.querySelectorAll('button,a,input[type="button"],input[type="submit"],[role="button"]');
            var fallback=null;
            for(var i=0;i<btns.length;i++){
                var b=btns[i];
                if(!__sgVisible(b))continue;
                var t=(b.innerText||b.textContent||b.value||'').trim();
                if(/sso\s*登录/i.test(t)){b.click();return true;}
                if(!fallback&&/sso/i.test(t)){fallback=b;}
            }
            if(fallback){fallback.click();return true;}
        }
    """.trimIndent()
    return wrapPollingIife(body)
}

/**
 * 将操作体包装为「立即执行 + 每 400ms 轮询最多 25 次」的单行 IIFE，
 * 避免多行脚本注入异常，并在找不到目标元素时静默退出。
 */
private fun wrapPollingIife(bodyJs: String): String {
    val singleLineBody = bodyJs
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString("")
    return "(function(){" +
        "if(window.__sgAutoLoginTimer){clearInterval(window.__sgAutoLoginTimer);window.__sgAutoLoginTimer=null;}" +
        "function __sgVisible(el){if(!el)return false;try{var s=getComputedStyle(el);if(s.display==='none'||s.visibility==='hidden'||parseFloat(s.opacity)===0)return false;}catch(e){}return el.getClientRects().length>0||el.offsetParent!==null;}" +
        "function __sgDocs(){var ds=[document];for(var i=0;i<ds.length;i++){try{var fs=ds[i].querySelectorAll('iframe,frame');for(var j=0;j<fs.length;j++){try{var cd=fs[j].contentDocument;if(cd&&ds.indexOf(cd)===-1)ds.push(cd);}catch(e){}}}catch(e){}}return ds;}" +
        "var __sgTries=0;" +
        "function __sgStep(){__sgTries++;try{$singleLineBody}catch(e){}return false;}" +
        "if(__sgStep())return;" +
        "window.__sgAutoLoginTimer=setInterval(function(){if(__sgStep()||__sgTries>=25){clearInterval(window.__sgAutoLoginTimer);window.__sgAutoLoginTimer=null;}},400);" +
        "})();"
}
