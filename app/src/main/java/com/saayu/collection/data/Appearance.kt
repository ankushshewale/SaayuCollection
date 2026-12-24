package com.saayu.collection.data

import android.app.UiModeManager
import android.content.Context

/** Light, dark, or as the phone is set. Kept for this phone only; the laptop page has its own choice. */
enum class Appearance(val label: String, val nightMode: Int) {
    SYSTEM("System default", UiModeManager.MODE_NIGHT_AUTO),
    LIGHT("Light", UiModeManager.MODE_NIGHT_NO),
    DARK("Dark", UiModeManager.MODE_NIGHT_YES),
    ;

    /** Android applies this to the whole app, the splash screen included, and remembers it. */
    fun apply(context: Context) {
        context.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(if (LIGHT_ONLY) UiModeManager.MODE_NIGHT_NO else nightMode)
    }

    companion object {
        /**
         * This release is light only: Settings hides the choice and nothing can turn the app dark, while the saved
         * choice is kept. To bring dark back: set this to false, set LIGHT_ONLY in assets/web/theme.js to false,
         * and add "src/main/res-dark" to the resources in app/build.gradle.kts.
         */
        const val LIGHT_ONLY = true

        fun of(name: String?): Appearance = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}
