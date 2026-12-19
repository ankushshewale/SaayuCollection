package com.saayu.collection

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.saayu.collection.ui.nav.AppNav
import com.saayu.collection.ui.theme.SaayuTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SaayuTheme {
                AppNav()
            }
        }
    }
}
