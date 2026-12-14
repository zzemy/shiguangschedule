package com.xingheyuzhuan.shiguangschedule.data.api.exam

import com.sun.net.httpserver.HttpServer
import com.xingheyuzhuan.shiguangschedule.data.repository.WebVpnSession
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class JwglxtWebVpnClientTest {

    @Test
    fun buildWebVpnUrl_combinesOriginBasePathAndRelativePath() {
        assertEquals(
            "https://vpn.njupt.edu.cn:8443/https/webvpn85b2abc/cjcx/cjcx_cxDgXscj.html?doType=query&gnmkdm=N305005",
            JwglxtClient.buildWebVpnUrl(
                baseUrl = "/https/webvpn85b2abc",
                relativePath = "/cjcx/cjcx_cxDgXscj.html?doType=query&gnmkdm=N305005"
            )
        )
    }

    @Test
    fun webVpnMode_sendsCookieAndThrowsOn901HtmlRedirectOrNonJson(): Unit = runBlocking {
        val lastRequestPath = AtomicReference<String>("")
        val lastCookieHeader = AtomicReference<String>("")
        val mode = AtomicInteger(0)

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val query = exchange.requestURI.rawQuery?.let { "?$it" }.orEmpty()
            lastRequestPath.set(exchange.requestURI.rawPath + query)
            lastCookieHeader.set(exchange.requestHeaders.getFirst("Cookie").orEmpty())
            exchange.requestBody.use { it.readBytes() }

            when (mode.get()) {
                0 -> {
                    val body = """{"items":[{"kcmc":"数据结构","xf":"4.0","jd":"4.2","cj":"92","xnm":"2025","xqm":"12"}]}"""
                        .toByteArray(Charsets.UTF_8)
                    exchange.responseHeaders.add("Content-Type", "application/json;charset=UTF-8")
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
                1 -> {
                    val body = "901".toByteArray(Charsets.UTF_8)
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
                2 -> {
                    val body = "<html><body><form action=\"login_slogin.html\"></form></body></html>"
                        .toByteArray(Charsets.UTF_8)
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
                3 -> {
                    val body = "not json response".toByteArray(Charsets.UTF_8)
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
                else -> {
                    exchange.responseHeaders.add("Location", "/enlink/sso/login")
                    exchange.sendResponseHeaders(302, -1)
                }
            }
        }
        server.start()

        val httpClient = HttpClient {
            expectSuccess = false
            followRedirects = false
            install(HttpTimeout) {
                requestTimeoutMillis = 5_000
                connectTimeoutMillis = 5_000
                socketTimeoutMillis = 5_000
            }
        }

        try {
            val port = server.address.port
            val session = WebVpnSession(
                baseUrl = "http://127.0.0.1:$port/https/webvpn85b2abc",
                cookie = "twfid=secret123; JSESSIONID=abc",
                savedAt = System.currentTimeMillis()
            )
            val client = JwglxtClient(httpClient = httpClient, webVpnSession = session)

            // 0: 正常 JSON 响应
            mode.set(0)
            val grades = client.fetchGrades(xnm = "2025", xqm = "12")
            assertEquals(1, grades.size)
            assertEquals("数据结构", grades[0].courseName)
            assertEquals(
                "/https/webvpn85b2abc/cjcx/cjcx_cxDgXscj.html?doType=query&gnmkdm=N305005",
                lastRequestPath.get()
            )
            assertEquals("twfid=secret123; JSESSIONID=abc", lastCookieHeader.get())

            // 1: 901 响应
            mode.set(1)
            assertFailsWith<WebVpnSessionExpiredException> {
                client.fetchGrades(xnm = "2025", xqm = "12")
            }

            // 2: 跳登录页 HTML
            mode.set(2)
            assertFailsWith<WebVpnSessionExpiredException> {
                client.fetchPersonalExams(webVpnSession = session)
            }

            // 3: 非 JSON 响应
            mode.set(3)
            assertFailsWith<WebVpnSessionExpiredException> {
                client.fetchSchedule(xnm = "2025", xqm = "12", webVpnSession = session)
            }

            // 4: HTTP 302 重定向
            mode.set(4)
            assertFailsWith<WebVpnSessionExpiredException> {
                client.fetchPersonalExams(webVpnSession = session)
            }
        } finally {
            httpClient.close()
            server.stop(0)
        }
    }
}
