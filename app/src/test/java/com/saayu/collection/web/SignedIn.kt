package com.saayu.collection.web

/** A browser at [remote] that showed a QR code, had it approved on the phone and collected its session. */
fun WebAuth.paired(remote: String = "192.168.1.8"): String {
    val pairing = startPairing(remote, "test")!!
    check(approve(pairing.code))
    return (check(pairing.id, pairing.poll) as WebAuth.Check.Approved).token
}

/** Sends [r] as a paired browser over an encrypted connection. */
suspend fun WebApp.signedIn(r: HttpRequest): HttpResponse {
    // Each test request pairs afresh, so lift the limit on how often an address may ask.
    auth.endAll()
    val token = auth.paired(r.remote)
    val headers = r.headers + ("cookie" to "${WebAuth.COOKIE}=$token")
    return handle(HttpRequest(r.method, r.path, r.query, headers, r.body, r.remote, secure = true))
}
