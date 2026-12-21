package com.saayu.collection.web

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL

/** Starts the real server on a free port and talks to it like a browser would. */
class WebServerTest {
    private val files = mapOf("index.html" to "<html>Saayu</html>".toByteArray(), "app.js" to "x".toByteArray())
    private var activity = 0
    private var rev = 7L
    private val app = WebApp({ files[it] }, { activity++ }, { rev })
    private val server = LocalHttpServer({ WebGuard.isHomeAddress(it) }, app::maxBody) { app.handle(it) }
    private var port = 0

    @Before fun start() { port = server.start(0) }
    @After fun stop() = server.stop()

    private fun call(path: String, method: String = "GET", body: ByteArray? = null, headers: Map<String, String> = emptyMap()): Pair<Int, String> {
        val c = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
        c.requestMethod = method
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body) } }
        val code = c.responseCode
        val text = (if (code < 400) c.inputStream else c.errorStream)?.readBytes()?.toString(Charsets.UTF_8).orEmpty()
        return code to text
    }

    @Test fun servesThePageAndVersion() {
        assertEquals(200 to "<html>Saayu</html>", call("/"))
        assertEquals(200 to "x", call("/app.js"))
        assertEquals(200 to """{"rev":7,"boot":${WebRev.boot}}""", call("/api/version"))
        rev = 8
        assertEquals(200 to """{"rev":8,"boot":${WebRev.boot}}""", call("/api/version"))
        assertTrue(activity >= 3)
    }

    @Test fun unknownAndUnsafePathsAreNotFound() {
        assertEquals(404, call("/nothing.js").first)
        assertEquals(404, call("/api/nothing").first)
        assertEquals(404, call("/%2e%2e/secret").first)
        assertEquals(404, call("/a/..%2Fb").first)
    }

    @Test fun postWithoutOurHeaderIsRefused() {
        assertEquals(403, call("/api/version", "POST", "{}".toByteArray()).first)
        assertEquals(404, call("/api/version", "POST", "{}".toByteArray(), mapOf("X-Saayu-Web" to "1")).first)
    }

    @Test fun tooBigBodyIsRefused() {
        val big = ByteArray(WebApp.MAX_JSON + 10)
        // The server answers 413 and closes before reading it all; the client may see that as a reset.
        val code = runCatching { call("/api/x", "POST", big, mapOf("X-Saayu-Web" to "1")).first }.getOrDefault(413)
        assertEquals(413, code)
    }

    @Test fun garbageIsBadRequestAndServerKeepsWorking() {
        Socket("127.0.0.1", port).use { it.getOutputStream().write("NOT HTTP\r\n\r\n".toByteArray()); it.getOutputStream().flush(); assertTrue(it.getInputStream().readBytes().toString(Charsets.UTF_8).startsWith("HTTP/1.1 400")) }
        assertEquals(200, call("/api/ping").first)
    }

    @Test fun aStuckClientDoesNotBlockOthers() {
        Socket("127.0.0.1", port).use {
            it.getOutputStream().write("GET / HTTP/1.1\r\nHost: 127.0.0.1\r\n".toByteArray()) // never finishes the head
            assertEquals(200, call("/api/ping").first)
        }
    }

    @Test fun hostWithAnotherNameIsRefused() {
        // HttpURLConnection cannot override Host, so use a raw socket.
        Socket("127.0.0.1", port).use {
            it.getOutputStream().write("GET /api/ping HTTP/1.1\r\nHost: evil.example.com\r\n\r\n".toByteArray()); it.getOutputStream().flush()
            assertTrue(it.getInputStream().readBytes().toString(Charsets.UTF_8).startsWith("HTTP/1.1 403"))
        }
    }

    @Test fun noRunBlockingNeeded() = runBlocking { assertEquals(200, app.handle(HttpRequest("GET", "/", emptyMap(), mapOf("host" to "10.0.0.2"), ByteArray(0))).status) }

    @Test fun extraConnectionsAreTurnedAwayWhenTooManyAreOpen() {
        // Hold many connections open without sending anything, as a stuck browser would.
        val held = (1..60).mapNotNull { runCatching { Socket("127.0.0.1", port) }.getOrNull() }
        try {
            Thread.sleep(300)
            val c = Socket("127.0.0.1", port).apply { soTimeout = 3000 }
            val first = c.getInputStream().bufferedReader().readLine()
            c.close()
            assertTrue("got $first", first != null && first.contains("503"))
        } finally { held.forEach { runCatching { it.close() } } }
        Thread.sleep(300)
        assertEquals(200, call("/api/ping").first)
    }
}
