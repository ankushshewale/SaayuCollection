package com.saayu.collection.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.ui.brand.BrandLockupVertical
import com.saayu.collection.ui.theme.Muted

@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    Box(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp)) {
        Column(
            Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BrandLockupVertical(width = 220.dp)
            Text(
                "Keep your sarees, prices, customers and orders in one place.",
                color = Muted,
                textAlign = TextAlign.Center,
            )
        }
        Button(
            onClick = onStart,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(52.dp),
        ) { Text("Get started", fontWeight = FontWeight.SemiBold) }
    }
}
