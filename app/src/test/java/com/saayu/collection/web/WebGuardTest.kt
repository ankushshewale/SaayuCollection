package com.saayu.collection.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebGuardTest {
    private fun req(method: String = "GET", path: String = "/api/ping", vararg h: Pair<String, String>) =
        HttpRequest(method, path, emptyMap(), mapOf("host" to "192.168.1.23:8080") + h.toMap(), ByteArray(0), "192.168.1.8")

    @Test fun homeAddressesAreAllowedOthersNot() {
        listOf("192.168.1.8", "10.0.0.4", "172.16.5.5", "172.31.255.1", "127.0.0.1", "169.254.1.1", "::1").forEach { assertTrue(it, WebGuard.isHomeAddress(it)) }
        listOf("8.8.8.8", "172.32.0.1", "172.15.0.1", "1.1.1.1", "evil.com", "999.1.1.1", "192.168.1", "").forEach { assertFalse(it, WebGuard.isHomeAddress(it)) }
    }

    @Test fun plainGetFromThePageIsAllowed() {
        assertNull(WebGuard.check(req()))
        assertNull(WebGuard.check(req(h = arrayOf("origin" to "http://192.168.1.23:8080", "sec-fetch-site" to "same-origin"))))
        assertNull(WebGuard.check(req(h = arrayOf("sec-fetch-site" to "none"))))
    }

    @Test fun aNameInHostIsRefusedAgainstDnsRebinding() {
        val r = HttpRequest("GET", "/api/ping", emptyMap(), mapOf("host" to "evil.example.com:8080"), ByteArray(0), "192.168.1.8")
        assertEquals(403, WebGuard.check(r)?.status)
        val none = HttpRequest("GET", "/", emptyMap(), emptyMap(), ByteArray(0), "192.168.1.8")
        assertEquals(403, WebGuard.check(none)?.status)
    }

    @Test fun localhostIsAllowedForAdbForward() {
        val r = HttpRequest("GET", "/", emptyMap(), mapOf("host" to "localhost:8080"), ByteArray(0), "127.0.0.1")
        assertNull(WebGuard.check(r))
    }

    @Test fun otherSitesAreRefused() {
        assertEquals(403, WebGuard.check(req(h = arrayOf("origin" to "https://evil.example.com")))?.status)
        assertEquals(403, WebGuard.check(req(h = arrayOf("origin" to "null")))?.status)
        assertEquals(403, WebGuard.check(req(h = arrayOf("sec-fetch-site" to "cross-site")))?.status)
        assertEquals(403, WebGuard.check(req(h = arrayOf("sec-fetch-site" to "same-site")))?.status)
    }

    @Test fun changesNeedOurHeaderAndPreflightIsRefused() {
        assertEquals(403, WebGuard.check(req("POST", "/api/x"))?.status)
        assertEquals(403, WebGuard.check(req("DELETE", "/api/x"))?.status)
        assertNull(WebGuard.check(req("POST", "/api/x", "x-saayu-web" to "1")))
        assertEquals(405, WebGuard.check(req("OPTIONS"))?.status)
        assertNotNull(WebGuard.check(req("POST", "/api/x", "x-saayu-web" to "0")))
    }
}
