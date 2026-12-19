package com.saayu.collection

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.saayu.collection.ui.nav.AppNav
import com.saayu.collection.ui.theme.SaayuTheme

class MainActivity : ComponentActivity() {
    /** Set when a delayed-order notification was tapped; AppNav opens that order. */
    private var openOrderId by mutableLongStateOf(0L)

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Whatever the answer, check right away so a granted permission shows alerts without waiting.
        DelayedOrderWorker.checkNow(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is always light, so keep the clock, battery and signal icons dark even when the phone is in dark mode.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        openOrderId = intent.getLongExtra(DelayedOrderWorker.EXTRA_ORDER_ID, 0L)
        setContent {
            SaayuTheme {
                // Edge to edge turns off the system's own resizing, so lift everything above the keyboard here.
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
                    AppNav(openOrderId = openOrderId, onOrderOpened = { openOrderId = 0L })
                }
            }
        }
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
    }
}
