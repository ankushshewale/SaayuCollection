package com.saayu.collection.ui

import android.content.Context
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.saayu.collection.ui.brand.CardType
import com.saayu.collection.ui.sarees.wrapToWidth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MarathiWrapTest {
    private val type = CardType(ApplicationProvider.getApplicationContext<Context>())

    /** A word too long for a line is cut between whole letters: never before a matra, never after a virama or joiner. */
    @Test fun aLongMarathiWordIsNeverCutInsideALetter() {
        val words = listOf("सोनचाफा", "क्षत्रियश्रीज्ञानेश्वरीसौंदर्यसंग्रह", "श्रीमंतपैठणीजांभळासोनेरीकाठ", "र्‍यात्र्यंबकेश्वर")
        val paint = Paint().apply { typeface = type.regular; textSize = 40f }
        words.forEach { word ->
            (30..400).forEach { width ->
                val parts = wrapToWidth(word, paint, width.toFloat())
                assertEquals(word, parts.joinToString(""))
                parts.forEachIndexed { i, part ->
                    val mark = Character.getType(part.first()).let { it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() }
                    assertTrue("width $width, '$part' starts with a mark in $parts", !mark && part.first() != '\u200D')
                    if (i < parts.lastIndex) assertTrue("width $width, '$part' is cut inside a conjunct in $parts", part.last() != '\u094D' && part.last() != '\u200D')
                }
            }
        }
    }
}
