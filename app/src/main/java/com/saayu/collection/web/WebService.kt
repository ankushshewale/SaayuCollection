package com.saayu.collection.web

import com.saayu.collection.data.LogoStamp
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.room.InvalidationTracker
import com.saayu.collection.R
import com.saayu.collection.MainActivity
import com.saayu.collection.SaayuApp
import com.saayu.collection.data.WebUploads
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.atomic.AtomicLong

/** What the Settings screen shows about the laptop view. */
sealed interface WebState {
    data object Off : WebState
    data class On(val port: Int) : WebState
    data class Failed(val reason: String) : WebState
}

/** Idle rule for the laptop view: it turns itself off after [LIMIT_MILLIS] without a request. */
object WebIdle {
    const val LIMIT_MILLIS = 4L * 60 * 60 * 1000
    fun expired(lastActivity: Long, now: Long) = now - lastActivity >= LIMIT_MILLIS
}

/**
 * Runs the laptop view's web server while it is switched on. It is a foreground service (with a
 * notification and a Stop button) so Android keeps it alive, and it holds a Wi-Fi lock so the phone's
 * Wi-Fi does not sleep. Switched on by hand only: it is off again after a restart.
 */
class WebService : Service() {
    private var server: LocalHttpServer? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var scope: CoroutineScope? = null
    private var observer: InvalidationTracker.Observer? = null
    private val lastActivity = AtomicLong(System.currentTimeMillis())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (server != null) return START_NOT_STICKY
        // Start in the foreground first (Android requires it within seconds), then bind the port.
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        val container = (application as SaayuApp).container
        val app = WebApp(
            assets = { name -> runCatching { assets.open("web/$name").use { it.readBytes() } }.getOrNull() },
            onActivity = { lastActivity.set(System.currentTimeMillis()) },
            handlers = listOf(
                SareesApi(container.sareeService, container.photos, container.wholesalers, WebUploads(applicationContext), container.videos, cacheDir, container.composeService, LogoStamp(applicationContext)),
                ComposeApi(container.composeService),
                InboxApi(container.inbox, container.database.inboxDao(), container.database.sareePhotoDao(), container.database.sareeDao()),
                CustomersApi(container.customerService),
                OrdersApi(container.orderService, container.photos, container.shipping, LogoStamp(applicationContext)),
                ShippingApi(container.shipping, container.database.shippingDao(), container.database.inboxDao(), LogoStamp(applicationContext)),
                WholesalersApi(container.wholesalerService) { id -> if (container.settings.currentWholesalerId.value == id) container.settings.setCurrentWholesaler(0L) },
                HomeApi(container.homeService),
                SettingsApi(container.settingsService, container.backup, cacheDir, container.restore, { com.saayu.collection.ui.settings.notifyRestoreWaiting(applicationContext) }) {
                    // Give the answer time to reach the page, then start the app again on the restored data.
                    CoroutineScope(Dispatchers.Default).launch { delay(1200); com.saayu.collection.ui.settings.restartApp(applicationContext) }
                },
            ),
            auth = auth,
            frozen = { container.restore.frozen },
        )
        // No certificate, no server: there is no unencrypted way in.
        val http = runCatching {
            val certs = phoneCerts(applicationContext)
            certs.identity(wifiAddress())
            LocalHttpServer(serverTls { certs.identity(wifiAddress()) }, { WebGuard.isHomeAddress(it) }, app::maxBody) { app.handle(it) }
        }.getOrElse {
            android.util.Log.w("WebService", "Secure connection failed: ${it.javaClass.simpleName}")
            _state.value = WebState.Failed("Could not set up the secure connection.")
            stopSelf()
            return START_NOT_STICKY
        }
        http.mayUpload = app::mayUpload
        auth.endAll()
        val port = PORTS.firstNotNullOfOrNull { p -> runCatching { http.start(p) }.getOrNull() }
        if (port == null) {
            _state.value = WebState.Failed("Could not open a port. Try again.")
            stopSelf()
            return START_NOT_STICKY
        }
        server = http
        lastActivity.set(System.currentTimeMillis())
        _state.value = WebState.On(port)
        CoroutineScope(Dispatchers.IO).launch { runCatching { container.sareeService.sweepUploads() } }
        wifiLock = applicationContext.getSystemService(WifiManager::class.java)
            ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "Saayu:laptop_view")
            ?.also { it.acquire() }
        val work = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scope = it }
        // Any change to the data tells the open page to reload what it shows.
        observer = object : InvalidationTracker.Observer(WebRev.TABLES) {
            override fun onInvalidated(tables: Set<String>) = WebRev.bump()
        }.also { container.database.invalidationTracker.addObserver(it) }
        work.launch {
            while (true) {
                delay(60_000)
                if (WebIdle.expired(lastActivity.get(), System.currentTimeMillis())) {
                    stopSelf()
                    break
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        server?.stop()
        server = null
        auth.endAll()
        observer?.let { (application as SaayuApp).container.database.invalidationTracker.removeObserver(it) }
        observer = null
        scope?.cancel()
        scope = null
        wifiLock?.takeIf { it.isHeld }?.release()
        wifiLock = null
        _state.value = WebState.Off
        super.onDestroy()
    }

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Laptop view", NotificationManager.IMPORTANCE_LOW))
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_saayu)
            .setContentTitle("Laptop view is on")
            .setContentText("A laptop needs your approval in Settings.")
            .setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this, 40, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .addAction(0, "Turn off", PendingIntent.getService(this, 41, Intent(this, WebService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE))
            .build()
    }

    companion object {
        /** The pairings and signed-in browsers; the Settings card approves and ends them. */
        val auth = WebAuth(now = { SystemClock.elapsedRealtime() })

        private var certs: PhoneCerts? = null
        @Synchronized fun phoneCerts(context: Context) = certs ?: PhoneCerts(context.applicationContext).also { certs = it }

        private const val CHANNEL = "laptop_view"
        private const val NOTIFICATION_ID = 40
        private const val ACTION_STOP = "com.saayu.collection.web.STOP"
        private val PORTS = (8080..8090).toList()

        private val _state = MutableStateFlow<WebState>(WebState.Off)
        val state: StateFlow<WebState> = _state.asStateFlow()

        fun start(context: Context) {
            _state.value = WebState.Off
            ContextCompat.startForegroundService(context, Intent(context, WebService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WebService::class.java))
        }

        /** The phone's Wi-Fi address (for example 192.168.1.23), or null when not on Wi-Fi. */
        fun wifiAddress(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
        }.getOrNull()
    }
}
