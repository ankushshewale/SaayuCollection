package com.saayu.collection.web

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** Starts the real server on a free port and talks to it like a browser would. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WebServerTest {
    private val tls = TestTls()
    private val trusting = tls.client()
    private val files = mapOf("index.html" to "<html>Saayu</html>".toByteArray(), "app.js" to "x".toByteArray())
    private var activity = 0
    private var rev = 7L
    private val app = WebApp({ files[it] }, { activity++ }, { rev })
    private val server = LocalHttpServer(tls.context, { WebGuard.isHomeAddress(it) }, app::maxBody) { app.handle(it) }
    private var port = 0

    private var cookie = ""

    @Before fun start() {
        port = server.start(0)
        cookie = "${WebAuth.COOKIE}=${app.auth.paired("127.0.0.1")}"
    }
    @After fun stop() = server.stop()

    /** A raw connection whose reads give up, so a silent server fails the test instead of hanging the run. */
    private fun client() = trusting.socketFactory.createSocket("127.0.0.1", port).apply { soTimeout = WAIT_MS }

    private val WAIT_MS = 20_000

    private fun call(path: String, method: String = "GET", body: ByteArray? = null, headers: Map<String, String> = emptyMap()): Pair<Int, String> {
        val c = URL("https://127.0.0.1:$port$path").openConnection().also { (it as HttpsURLConnection).sslSocketFactory = trusting.socketFactory } as HttpURLConnection
        c.connectTimeout = WAIT_MS
        c.readTimeout = WAIT_MS
        c.requestMethod = method
        c.setRequestProperty("Cookie", cookie)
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
        // The page's own version polling does not count as use.
        assertEquals(0, activity)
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

    /** A connection that sends nothing whole is cut off, however often it sends a little; so is one still open at "off". */
    @Test fun aStuckCallerIsCutOffAndStoppingEndsConnections() {
        fun endsWithin(socket: java.net.Socket): Boolean {
            socket.soTimeout = 5_000
            return try { socket.getInputStream().read() == -1 } catch (e: java.net.SocketTimeoutException) { false } catch (e: java.io.IOException) { true }
        }
        server.requestDeadlineMillis = 400
        java.net.Socket("127.0.0.1", port).use { assertTrue("cut off at the deadline", endsWithin(it)) }
        server.requestDeadlineMillis = 60_000
        java.net.Socket("127.0.0.1", port).use {
            Thread.sleep(200)
            server.stop()
            assertTrue("closed by stop", endsWithin(it))
        }
    }

    @Test fun garbageIsBadRequestAndServerKeepsWorking() {
        client().use { it.getOutputStream().write("NOT HTTP\r\n\r\n".toByteArray()); it.getOutputStream().flush(); assertTrue(it.getInputStream().readBytes().toString(Charsets.UTF_8).startsWith("HTTP/1.1 400")) }
        assertEquals(200, call("/api/ping").first)
    }

    @Test fun aStuckClientDoesNotBlockOthers() {
        client().use {
            it.getOutputStream().write("GET / HTTP/1.1\r\nHost: 127.0.0.1\r\n".toByteArray()) // never finishes the head
            assertEquals(200, call("/api/ping").first)
        }
    }

    @Test fun hostWithAnotherNameIsRefused() {
        // HttpURLConnection cannot override Host, so use a raw socket.
        client().use {
            it.getOutputStream().write("GET /api/ping HTTP/1.1\r\nHost: evil.example.com\r\n\r\n".toByteArray()); it.getOutputStream().flush()
            assertTrue(it.getInputStream().readBytes().toString(Charsets.UTF_8).startsWith("HTTP/1.1 403"))
        }
    }

    @Test fun noRunBlockingNeeded() = runBlocking { assertEquals(200, app.handle(HttpRequest("GET", "/", emptyMap(), mapOf("host" to "10.0.0.2"), ByteArray(0), "10.0.0.3", secure = true)).status) }

    @Test fun extraConnectionsAreTurnedAwayWhenTooManyAreOpen() {
        // Hold many connections open without sending anything, as a stuck browser would.
        val held = (1..60).mapNotNull { runCatching { client() }.getOrNull() }
        try {
            Thread.sleep(300)
            // The extra one is closed at once, without a handshake.
            val extra = runCatching {
                client().use { c ->
                    c.soTimeout = 3000
                    c.getOutputStream().write("GET /api/ping HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n".toByteArray())
                    c.getInputStream().bufferedReader().readLine()
                }
            }.getOrNull()
            assertEquals(null, extra)
        } finally { held.forEach { runCatching { it.close() } } }
        Thread.sleep(300)
        assertEquals(200, call("/api/ping").first)
    }

    /** The running server, set up as the phone sets it up, refuses a large body before reading it unless signed in. */
    @Test fun aLargeUploadNeedsASession() {
        server.mayUpload = app::mayUpload
        fun status(signedIn: Boolean): Int = client().use {
            val head = "POST /api/upload/photo HTTP/1.1\r\nHost: 127.0.0.1\r\nX-Saayu-Web: 1\r\n" +
                (if (signedIn) "Cookie: $cookie\r\n" else "") + "Content-Length: 5000\r\n\r\n"
            it.getOutputStream().write(head.toByteArray() + ByteArray(5000))
            it.getInputStream().bufferedReader().readLine().split(' ')[1].toInt()
        }
        assertEquals(401, status(signedIn = false))
        assertEquals(404, status(signedIn = true))
    }
}
