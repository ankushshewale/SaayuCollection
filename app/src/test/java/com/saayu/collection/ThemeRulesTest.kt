package com.saayu.collection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Cheap checks against the two easy ways to break dark mode. */
class ThemeRulesTest {
    @Test fun filledButtonsAreTheAppsOwn() {
        // Material's button takes the colour of burgundy words, which is pale in dark.
        val wrong = File("src/main/java").walk()
            .filter { it.extension == "kt" && it.name != "Button.kt" }
            .filter { f -> f.readText().let { "import androidx.compose.material3.Button\n" in it || "material3.Button(" in it } }
            .map { it.name }.toList()
        assertEquals(emptyList<String>(), wrong)
    }

    @Test fun laptopSurfacesUseTheThemeColours() {
        // The sign-in QR stays white in both; everything else must follow the theme.
        val white = File("src/main/assets/web/app.css").readLines()
            .filter { Regex("background(-color)?:\\s*#fff(fff)?\\b", RegexOption.IGNORE_CASE).containsMatchIn(it) }
            .filterNot { it.startsWith(".pairqr") }
        assertEquals(emptyList<String>(), white)
    }

    @Test fun laptopPageSetsTheThemeBeforeItDraws() {
        val page = File("src/main/assets/web/index.html").readText()
        assertTrue(page.indexOf("theme.js") in 0 until page.indexOf("</head>"))
    }
}
