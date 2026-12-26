package com.saayu.collection.web

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** QR pairing, the sessions, and that nothing is answered without them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WebLoginTest {
    private var time = 0L
    private val auth = WebAuth(now = { time }, wallClock = { 1_000L })
    private var reached = 0
    private var activity = 0
    private val app = WebApp({ if (it == "index.html") "page".toByteArray() else null }, { activity++ }, { 1L },
        listOf(ApiHandler { reached++; HttpResponse.json(200, """{"secret":true}""") }), auth)

    private val laptop = "192.168.1.8"

    private fun ask(method: String, path: String, token: String? = null, body: String = "", secure: Boolean = true, remote: String = laptop, cookies: String? = null) = runBlocking {
        val headers = buildMap {
            put("host", "192.168.1.5:8080")
            if (method != "GET") put("x-saayu-web", "1")
            if (token != null) put("cookie", "${WebAuth.COOKIE}=$token")
            if (cookies != null) put("cookie", cookies)
        }
        app.handle(HttpRequest(method, path, emptyMap(), headers, body.toByteArray(), remote, secure))
    }

    private fun signIn(remote: String = laptop) = auth.paired(remote)

    private val routes = listOf(
        "GET /api/home", "GET /api/sarees", "POST /api/sarees", "GET /api/sarees/1", "PUT /api/sarees/1", "DELETE /api/sarees/1", "POST /api/sarees/mark-sold",
        "GET /api/wholesalers", "POST /api/wholesalers", "GET /api/colors", "POST /api/parse", "POST /api/markup", "GET /api/photo-colors", "GET /api/status-zip",
        "POST /api/upload/photo", "POST /api/upload/discard", "POST /api/upload/video-part", "POST /api/upload/video-finish", "POST /api/upload/video-abort",
        "GET /photo", "GET /video", "GET /video-thumb",
        "GET /api/customers", "POST /api/customers", "GET /api/customers/1", "DELETE /api/customers/1", "POST /api/customer-parse",
        "GET /api/cart", "POST /api/cart/add", "POST /api/cart/clear", "PUT /api/cart/lines/1", "POST /api/checkout", "GET /api/orders", "GET /api/orders/1", "POST /api/orders/1/ship",
        "GET /api/inbox", "GET /api/inbox/1", "POST /api/inbox/1/add",
        "GET /api/settings", "PUT /api/settings", "PUT /api/settings/terms", "PUT /api/settings/template", "POST /api/settings/clean", "POST /api/template-preview",
        "POST /api/backup/prepare", "GET /api/backup/part", "DELETE /api/backup", "POST /api/restore/part", "POST /api/restore/apply",
        "GET /api/wholesalers/1/delete-check", "POST /api/wholesalers/1/delete-permanently", "POST /api/restore/inspect", "POST /api/restore/safety", "GET /api/restore/status", "POST /api/restore/confirm",
        "GET /api/version", "GET /api/ping", "POST /api/logout", "GET /api/anything-new",
    )

    @Test fun everyDataRouteNeedsASession() {
        for (route in routes) {
            val (method, path) = route.split(' ')
            assertEquals(route, 401, ask(method, path).status)
            assertEquals("$route with a made-up cookie", 401, ask(method, path, token = "0".repeat(48)).status)
        }
        assertEquals("no route was reached", 0, reached)
        assertEquals("refused calls do not keep the laptop view on", 0, activity)
    }

    @Test fun nothingCrossesTheNetworkWithoutEncryption() {
        val token = signIn()
        for (route in routes + "POST /api/pair/start" + "POST /api/pair/check") {
            val (method, path) = route.split(' ')
            assertEquals(route, 403, ask(method, path, token, secure = false).status)
        }
        val page = ask("GET", "/", secure = false)
        assertEquals(403, page.status)
        assertEquals(0, reached)
        // Not even from the phone itself.
        assertEquals(403, ask("GET", "/api/home", token, secure = false, remote = "127.0.0.1").status)
    }

    /** What the page does: ask for a QR; returns the pairing id, the QR's text and the cookie only that browser holds. */
    private fun startInPage(): Triple<String, String, String> {
        val started = ask("POST", "/api/pair/start")
        assertEquals(200, started.status)
        val body = org.json.JSONObject(String(started.body))
        val held = started.headers.getValue("Set-Cookie")
        assertTrue(held, held.contains("HttpOnly") && held.contains("SameSite=Strict") && held.contains("Path=/api/pair") && held.contains("; Secure"))
        assertFalse("the page never sees the browser's half", String(started.body).contains(held.substringAfter('=').substringBefore(';')))
        return Triple(body.getString("id"), body.getString("code"), held.substringBefore(';'))
    }

    private fun checkInPage(id: String, cookies: String?) = ask("POST", "/api/pair/check", body = """{"id":"$id"}""", cookies = cookies)

    private fun state(r: HttpResponse) = org.json.JSONObject(String(r.body)).getString("state")

    @Test fun scanAndApproveSignsInThatBrowserOnce() {
        val (id, code, held) = startInPage()
        assertEquals("waiting", state(checkInPage(id, held)))
        assertEquals("test browser name", "A browser", auth.nameBehind(code))
        assertTrue(auth.approve(code))
        val done = checkInPage(id, held)
        assertEquals("approved", state(done))
        val cookie = done.headers.getValue("Set-Cookie")
        assertTrue(cookie, cookie.contains("HttpOnly") && cookie.contains("SameSite=Strict") && cookie.contains("; Secure"))
        assertEquals(200, ask("GET", "/api/home", cookie.substringAfter('=').substringBefore(';')).status)
        // Replay: the same request again, the same QR again.
        assertEquals("gone", state(checkInPage(id, held)))
        assertFalse(auth.approve(code))
        assertNull(auth.nameBehind(code))
        assertEquals(1, auth.sessions().size)
    }

    @Test fun anotherBrowserCannotCollectAnApprovedPairing() {
        val (id, code, held) = startInPage()
        val (_, _, other) = startInPage()
        auth.approve(code)
        for (wrong in listOf(null, other, held.substringBefore('=') + "=" + "0".repeat(32))) {
            val r = checkInPage(id, wrong)
            assertEquals("gone", state(r))
            assertNull(r.headers["Set-Cookie"])
        }
        assertTrue(auth.sessions().isEmpty())
        assertEquals("the right browser still can", "approved", state(checkInPage(id, held)))
    }

    @Test fun aCodeExpiresUnscannedOrUncollected() {
        val (id, code, held) = startInPage()
        time += WebAuth.PAIR_MILLIS
        assertNull(auth.nameBehind(code))
        assertFalse(auth.approve(code))
        assertEquals("gone", state(checkInPage(id, held)))
        val (id2, code2, held2) = startInPage()
        assertTrue(auth.approve(code2))
        time += WebAuth.PAIR_MILLIS
        assertEquals("gone", state(checkInPage(id2, held2)))
        assertTrue(auth.sessions().isEmpty())
    }

    @Test fun onlyTheExactCodeIsAccepted() {
        val (id, code, _) = startInPage()
        for (bad in listOf("", "https://example.com", "mso-pair:$id:x", "${WebAuth.PREFIX}$id", "${WebAuth.PREFIX}$id:${"0".repeat(32)}", code + "0", code.dropLast(1))) {
            assertNull(bad, auth.nameBehind(bad))
            assertFalse(bad, auth.approve(bad))
        }
    }

    @Test fun cancelOnThePhoneDropsTheCode() {
        val (id, code, held) = startInPage()
        auth.refuse(code)
        assertFalse(auth.approve(code))
        assertEquals("gone", state(checkInPage(id, held)))
    }

    @Test fun codesCannotBeAskedForWithoutLimit() {
        val first = startInPage().second
        repeat(WebAuth.STARTS_PER_MINUTE - 1) { startInPage() }
        assertEquals(429, ask("POST", "/api/pair/start").status)
        assertNull("only a few wait at once", auth.nameBehind(first))
        assertEquals(200, ask("POST", "/api/pair/start", remote = "192.168.1.9").status)
        time += 60_000
        assertEquals(200, ask("POST", "/api/pair/start").status)
    }

    @Test fun oneAddressCannotPushOutAnotherLaptopsCode() {
        val mine = startInPage().second
        repeat(WebAuth.STARTS_PER_MINUTE) { ask("POST", "/api/pair/start", remote = "192.168.1.66") }
        assertTrue(auth.nameBehind(mine) != null)
    }

    @Test fun theReloadThePageDoesByItselfIsNotUse() {
        val token = signIn()
        time += WebAuth.IDLE_MILLIS - 1
        val reload = runBlocking {
            app.handle(HttpRequest("GET", "/api/home", emptyMap(), mapOf("host" to "192.168.1.5:8080", "cookie" to "${WebAuth.COOKIE}=$token", WebApp.IDLE_HEADER to "1"), ByteArray(0), laptop, true))
        }
        assertEquals(200, reload.status)
        assertEquals(0, activity)
        time += 1
        assertEquals(401, ask("GET", "/api/home", token).status)
    }

    @Test fun turningOffDropsWaitingCodes() {
        val (id, code, held) = startInPage()
        auth.endAll()
        assertFalse(auth.approve(code))
        assertEquals("gone", state(checkInPage(id, held)))
    }

    @Test fun anIdleSessionEndsAndThePagesOwnPollingDoesNotKeepItAlive() {
        val token = signIn()
        time += WebAuth.IDLE_MILLIS - 1
        assertEquals(200, ask("GET", "/api/version", token).status)
        time += 1
        assertEquals(401, ask("GET", "/api/version", token).status)
    }

    @Test fun aSessionEndsAfterEightHoursEvenIfUsed() {
        val token = signIn()
        while (time + WebAuth.IDLE_MILLIS / 2 < WebAuth.MAX_MILLIS) {
            time += WebAuth.IDLE_MILLIS / 2
            assertEquals(200, ask("GET", "/api/home", token).status)
        }
        time = WebAuth.MAX_MILLIS
        assertEquals(401, ask("GET", "/api/home", token).status)
    }

    @Test fun signOutEndSessionAndTurningOffAllSignOut() {
        val mine = signIn()
        val other = signIn()
        val out = ask("POST", "/api/logout", mine)
        assertEquals(200, out.status)
        assertTrue(out.headers.getValue("Set-Cookie").contains("Max-Age=0"))
        assertEquals(401, ask("GET", "/api/home", mine).status)
        assertTrue(auth.allows(other))
        auth.end(auth.sessions().single().id)
        assertFalse(auth.allows(other))
        val third = signIn()
        auth.endAll()
        assertFalse(auth.allows(third))
    }

    @Test fun onlyAFewBrowsersStaySignedIn() {
        val first = signIn()
        repeat(WebAuth.MAX_SESSIONS) { signIn() }
        assertFalse(auth.allows(first))
        assertEquals(WebAuth.MAX_SESSIONS, auth.sessions().size)
    }

    @Test fun onlyASignedInCallerMayUpload() {
        val token = signIn()
        assertFalse(app.mayUpload(emptyMap(), laptop))
        assertFalse(app.mayUpload(mapOf("cookie" to "${WebAuth.COOKIE}=" + "0".repeat(48)), laptop))
        assertTrue(app.mayUpload(mapOf("cookie" to "${WebAuth.COOKIE}=$token"), laptop))
    }
}
