// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.data.remote

import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest

class DavClientTest {

    /** Cliente HTTP falso: registra las peticiones y responde 200 sin tocar la red. */
    private class Recorder {
        val requests = mutableListOf<Request>()
        val client: OkHttpClient = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            requests += chain.request()
            Response.Builder()
                .request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("{\"installed\":true}".toResponseBody())
                .build()
        }).build()
    }

    private fun assertCrossOrigin(block: () -> Unit) {
        try {
            block()
            throw AssertionError("Se esperaba CrossOriginException")
        } catch (_: CrossOriginException) {
        }
    }

    @Test
    fun resolveKeepsSameOriginPaths() {
        assertEquals("https://cloud.example/dav/cal/x.ics", DavClient.resolve("https://cloud.example/dav/cal/", "/dav/cal/x.ics"))
        assertEquals("https://cloud.example/dav/cal/x.ics", DavClient.resolve("https://cloud.example/dav/cal/", "x.ics"))
        assertEquals("https://cloud.example/dav/", DavClient.resolve("https://cloud.example/dav/cal/", "https://cloud.example/dav/"))
    }

    @Test
    fun resolveRejectsOtherOrigins() {
        assertCrossOrigin { DavClient.resolve("https://cloud.example/dav/", "https://evil.example/x") }
        assertCrossOrigin { DavClient.resolve("https://cloud.example/dav/", "//evil.example/x") }
        assertCrossOrigin { DavClient.resolve("https://cloud.example/dav/", "http://cloud.example/dav/") }
        assertCrossOrigin { DavClient.resolve("https://cloud.example/dav/", "https://cloud.example:8443/dav/") }
    }

    @Test
    fun requestsToOtherOriginsAreNeverSent() = runBlocking {
        val recorder = Recorder()
        val client = DavClient("u", "secret", listOf("https://cloud.example/remote.php/dav/"), recorder.client)
        try {
            client.get("https://evil.example/x.ics")
            throw AssertionError("Se esperaba CrossOriginException")
        } catch (_: CrossOriginException) {
        }
        assertTrue(recorder.requests.isEmpty())
        client.get("https://cloud.example/remote.php/dav/calendars/u/x.ics")
        assertEquals(1, recorder.requests.size)
        assertTrue(recorder.requests.single().header("Authorization")!!.startsWith("Basic "))
    }

    @Test
    fun probeNeverSendsCredentials() = runBlocking {
        val recorder = Recorder()
        val client = DavClient("u", "secret", listOf("https://cloud.example"), recorder.client)
        client.probe("https://cloud.example/status.php")
        assertNull(recorder.requests.single().header("Authorization"))
    }

    @Test
    fun isAllowedComparesSchemeHostAndPort() {
        val client = DavClient("u", "p", listOf("https://Cloud.Example/dav/"))
        assertTrue(client.isAllowed("https://cloud.example/other/path".toHttpUrl()))
        assertFalse(client.isAllowed("http://cloud.example/dav/".toHttpUrl()))
        assertFalse(client.isAllowed("https://cloud.example:444/dav/".toHttpUrl()))
        assertFalse(client.isAllowed("https://cloud.example.evil/dav/".toHttpUrl()))
    }

    @Test
    fun childUrlRejectsDotSegments() {
        for (bad in listOf("..", ".", "")) {
            try {
                DavClient.childUrl("https://h/dav/files/u/", bad)
                throw AssertionError("Se esperaba IllegalArgumentException para «$bad»")
            } catch (_: IllegalArgumentException) {
            }
        }
        assertEquals("https://h/dav/files/u/Compra.md", DavClient.childUrl("https://h/dav/files/u/", "Compra.md"))
        // Un "/" dentro del nombre se codifica: nunca crea otro nivel de carpeta.
        assertEquals("https://h/dav/files/u/a%2Fb.ics", DavClient.childUrl("https://h/dav/files/u/", "a/b.ics"))
    }

    @Test
    fun knownDigestServersNeverReceiveBasic() = runBlocking {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.getHeader("Authorization")?.startsWith("Digest") == true) MockResponse().setResponseCode(200).setBody("ok")
                else MockResponse().setResponseCode(401).addHeader("WWW-Authenticate", "Digest realm=\"r\", nonce=\"n\", qop=\"auth\"")
        }
        server.start()
        try {
            val base = server.url("/dav/").toString()
            DavClient("u", "p", listOf(base)).get(base + "a.ics")
            server.takeRequest() // 1ª petición de la primera sesión (aún no se sabe que es Digest).
            server.takeRequest() // Respuesta al reto.
            // Una sesión nueva contra el mismo servidor ya no envía Basic.
            DavClient("u", "p", listOf(base)).get(base + "b.ics")
            val first = server.takeRequest()
            assertNull(first.getHeader("Authorization"))
            assertTrue(server.takeRequest().getHeader("Authorization")!!.startsWith("Digest"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun oversizedResponsesAreRejected() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody(okio.Buffer().write(ByteArray(64 * 1024) { 'a'.code.toByte() })))
        server.start()
        try {
            val body = server.url("/x.md").toString()
            val client = OkHttpClient()
            client.newCall(Request.Builder().url(body).build()).execute().use { r ->
                try {
                    r.body.readLimited(maxBytes = 1024)
                    throw AssertionError("Se esperaba ResponseTooLargeException")
                } catch (_: ResponseTooLargeException) {
                }
            }
        } finally {
            server.shutdown()
        }
        assertEquals("hola", "hola".toResponseBody().readLimited(maxBytes = 4))
    }

    @Test
    fun errorMessagesDoNotContainServerOrUser() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(500))
        server.enqueue(MockResponse().setResponseCode(412))
        server.start()
        try {
            val url = server.url("/remote.php/dav/calendars/ana/compra/x.ics").toString()
            val client = DavClient("ana", "p", listOf(url))
            for (call in listOf<suspend () -> Unit>({ client.get(url) }, { client.put(url, "x", calendar = true, ifMatch = "e") })) {
                try {
                    call()
                    throw AssertionError("Se esperaba DavException")
                } catch (e: DavException) {
                    val text = e.message.orEmpty() + " " + com.ferlagod.mistareas.util.SafeLog.summary(e)
                    assertFalse(text, text.contains(server.hostName) || text.contains("ana") || text.contains("compra"))
                }
            }
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun conditionalDeleteSendsIfMatchAndReports412() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(412))
        server.start()
        try {
            val url = server.url("/dav/Compra.md").toString()
            try {
                DavClient("u", "p", listOf(url)).delete(url, ifMatch = "abc")
                throw AssertionError("Se esperaba DavPreconditionException")
            } catch (_: DavPreconditionException) {
            }
            val request = server.takeRequest()
            assertEquals("DELETE", request.method)
            assertEquals("\"abc\"", request.getHeader("If-Match"))
        } finally {
            server.shutdown()
        }
    }
}
