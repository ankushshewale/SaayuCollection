package com.saayu.collection

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.saayu.collection.ui.nav.AppNav
import com.saayu.collection.ui.theme.SaayuTheme

/** What another app (WhatsApp) shared to us: the message text plus photo and video links. */
data class SharedContent(val text: String, val photos: List<Uri>, val videos: List<Uri>)

class MainActivity : ComponentActivity() {
    /** Set when a delayed-order notification was tapped; AppNav opens that order. */
    private var openOrderId by mutableLongStateOf(0L)

    /** Set when something was shared to the app; AppNav opens a new saree with it. */
    private var shared by mutableStateOf<SharedContent?>(null)

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Whatever the answer, check right away so a granted permission shows alerts without waiting.
        DelayedOrderWorker.checkNow(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The clock, battery and navigation icons are dark in light mode and light in dark mode (the app's own choice).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        openOrderId = intent.getLongExtra(DelayedOrderWorker.EXTRA_ORDER_ID, 0L)
        // A rotation or process restart gives the same intent again; only read a share the first time.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) {
            shared = readShare(intent)
        }
        setContent {
            SaayuTheme {
                // Edge to edge turns off the system's own resizing, so lift everything above the keyboard here.
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
                    if ((application as SaayuApp).restoreBroken) com.saayu.collection.ui.settings.RestoreBrokenScreen() else {
                    AppNav(
                        openOrderId = openOrderId,
                        onOrderOpened = { openOrderId = 0L },
                        shared = shared,
                        onSharedHandled = { shared = null },
                    )
                    com.saayu.collection.ui.sarees.PostedPromptHost()
                    com.saayu.collection.ui.settings.RestoreReportDialog()
                    }
                }
            }
        }
        if ((application as SaayuApp).restoreBroken) return
        val settings = (application as SaayuApp).container.settings
        if (Build.VERSION.SDK_INT >= 33 && !settings.askedNotificationPermission &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            settings.askedNotificationPermission = true
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            DelayedOrderWorker.checkNow(this)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openOrderId = intent.getLongExtra(DelayedOrderWorker.EXTRA_ORDER_ID, 0L)
        readShare(intent)?.let { shared = it }
    }

    /** Reads a Share intent: the text (caption) and the photo and video links, split by type. */
    private fun readShare(intent: Intent): SharedContent? {
        val action = intent.action
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return null
        // Several messages can arrive as a list instead of one text.
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            ?: intent.getCharSequenceArrayListExtra(Intent.EXTRA_TEXT)?.joinToString("\n").orEmpty()
        val uris = if (action == Intent.ACTION_SEND) {
            listOfNotNull(intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
        } else {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        }
        if (text.isBlank() && uris.isEmpty()) return null
        val (videos, photos) = uris.partition {
            val type = intent.type.takeUnless { t -> t == null || t.endsWith("/*") } ?: contentResolver.getType(it).orEmpty()
            type.startsWith("video/")
        }
        return SharedContent(text, photos, videos)
    }
}
