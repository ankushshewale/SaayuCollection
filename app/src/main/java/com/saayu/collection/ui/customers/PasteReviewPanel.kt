package com.saayu.collection.ui.customers

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.domain.CustomerPaste
import com.saayu.collection.domain.PasteReview
import com.saayu.collection.domain.PastedCustomer
import com.saayu.collection.ui.theme.Blush
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.PlumDark

/**
 * What a paste left to decide: notes, one button for each suggestion, and the message itself.
 * [current] is what the form holds now; a tapped suggestion goes back through [apply].
 */
@Composable
fun PasteReviewPanel(review: PasteReview?, current: PastedCustomer, apply: (PastedCustomer) -> Unit, onChange: (PasteReview) -> Unit) {
    if (review == null) return
    Column(
        Modifier.fillMaxWidth().background(Blush, RoundedCornerShape(12.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Filled empty fields from the pasted message. Please check them.", color = PlumDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        review.notes.forEach { Text(it, color = PlumDark, fontSize = 13.sp) }
        review.chips.forEach { chip ->
            OutlinedButton(
                onClick = {
                    val (after, back) = CustomerPaste.use(current, chip)
                    apply(after)
                    onChange(review.copy(chips = review.chips - chip + listOfNotNull(back)))
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(chip.label, fontSize = 13.sp) }
        }
        Text("Pasted message", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(review.source, color = Muted, fontSize = 12.sp)
    }
}
