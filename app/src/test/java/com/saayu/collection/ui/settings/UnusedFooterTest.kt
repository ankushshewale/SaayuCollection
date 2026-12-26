package com.saayu.collection.ui.settings

import android.content.ComponentName
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import com.saayu.collection.ui.theme.SaayuTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The Trash footer stays wholly above the navigation bar, its buttons apart and big enough to tap. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class UnusedFooterTest {
    private val compose = createComposeRule()

    /** The compose rule needs an activity to draw in; registered here so no app build has to declare one. */
    private val activity = object : ExternalResource() {
        override fun before() {
            val context = ApplicationProvider.getApplicationContext<android.content.Context>()
            shadowOf(context.packageManager).addActivityIfNotPresent(ComponentName(context, ComponentActivity::class.java))
        }
    }

    @get:Rule val rules: RuleChain = RuleChain.outerRule(activity).around(compose)

    /** Draws the footer where the screen puts it, over a three-button navigation bar, and returns its buttons. */
    private fun check(inTrash: Boolean, fontScale: Float): List<Rect> {
        lateinit var view: View
        var density = 1f
        compose.setContent {
            view = LocalView.current
            density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                SaayuTheme {
                    Scaffold(bottomBar = {
                        UnusedFooter(inTrash, listed = 3, picked = 3, pickedBytes = 261_000, busy = false, {}, {}, {}, {})
                    }) { Box(Modifier) }
                }
            }
        }
        val bar = (48 * density).toInt()
        compose.runOnUiThread {
            ViewCompat.dispatchApplyWindowInsets(
                view,
                WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bar))
                    .setVisible(WindowInsetsCompat.Type.navigationBars(), true).build(),
            )
        }
        compose.waitForIdle()
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val buttons = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(if (inTrash) 3 else 2, buttons.size)
        buttons.forEach {
            assertTrue("under the navigation bar: $it in $root", it.bottom <= root.bottom - bar)
            assertTrue("off the side: $it", it.left >= root.left && it.right <= root.right)
            assertTrue("too small to tap: $it", it.height >= 40 * density)
        }
        buttons.forEachIndexed { i, a -> buttons.drop(i + 1).forEach { b -> assertTrue("touching: $a $b", !a.inflate(density).overlaps(b)) } }
        return buttons
    }

    @Test @Config(qualifiers = "w320dp-h640dp")
    fun trashButtonsStackOnANarrowPhoneWithLargeText() {
        val (_, first, second) = check(inTrash = true, fontScale = 1.3f)
        assertTrue(second.top > first.bottom)
    }

    @Test @Config(qualifiers = "w411dp-h891dp")
    fun trashButtonsSitSideBySideWhenTheyFit() {
        val (_, first, second) = check(inTrash = true, fontScale = 1.0f)
        assertEquals(first.top, second.top, 1f)
    }

    @Test @Config(qualifiers = "w320dp-h640dp")
    fun moveToTrashStaysAboveTheNavigationBar() {
        check(inTrash = false, fontScale = 1.3f)
    }
}
