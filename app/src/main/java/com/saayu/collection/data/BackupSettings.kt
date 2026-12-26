package com.saayu.collection.data

import android.content.SharedPreferences
import org.json.JSONObject

/**
 * The choices that travel in a backup (`settings.json`). Everything not named here stays on this phone: the chosen
 * wholesaler, backup history and reminders already given, alerts, permissions and the laptop's own choices.
 */
object BackupSettings {
    private val exact = mapOf(
        "owner_mobile" to 's', "backup_include_videos" to 'b', "appearance" to 's', "color_columns" to 'i',
        "group_wholesaler_cards" to 'b', "logoStyle" to 's', "backup_reminder_days" to 'i',
    )
    private val prefixes = mapOf("logoPlace_" to 's', "card_fields2_" to 'i', "share_msg_" to 's', "share_img_" to 'i')

    private fun typeOf(key: String): Char? = exact[key] ?: prefixes.entries.firstOrNull { key.startsWith(it.key) }?.value

    fun export(prefs: SharedPreferences): String {
        val out = JSONObject()
        prefs.all.entries.sortedBy { it.key }.forEach { (key, value) -> if (typeOf(key) != null && value != null) out.put(key, value) }
        return out.toString()
    }

    /** The values in [text] that are known and of the right kind. Throws if it is not a settings file at all. */
    fun parse(text: String): Map<String, Any> {
        val o = JSONObject(text)
        return o.keys().asSequence().mapNotNull { key ->
            val value = o.get(key)
            val right = when (typeOf(key)) {
                's' -> value is String
                'i' -> value is Int
                'b' -> value is Boolean
                else -> false
            }
            if (right) key to value else null
        }.toMap()
    }

    /** Makes the travelling choices exactly [text]; everything else is left alone. Written at once, not later. */
    fun apply(prefs: SharedPreferences, text: String) {
        val values = parse(text)
        val edit = prefs.edit()
        prefs.all.keys.filter { typeOf(it) != null }.forEach { edit.remove(it) }
        values.forEach { (key, value) ->
            when (value) {
                is String -> edit.putString(key, value)
                is Int -> edit.putInt(key, value)
                is Boolean -> edit.putBoolean(key, value)
            }
        }
        check(edit.commit()) { "The settings could not be saved" }
    }
}
