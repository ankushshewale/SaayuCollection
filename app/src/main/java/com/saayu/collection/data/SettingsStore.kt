package com.saayu.collection.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Small app settings. currentWholesalerId = 0 means "All wholesalers". */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _currentWholesalerId = MutableStateFlow(prefs.getLong(KEY_CURRENT, 0L))
    val currentWholesalerId: StateFlow<Long> = _currentWholesalerId.asStateFlow()

    fun setCurrentWholesaler(id: Long) {
        prefs.edit().putLong(KEY_CURRENT, id).apply()
        _currentWholesalerId.value = id
    }

    private val _autoClean = MutableStateFlow(prefs.getBoolean(KEY_AUTO_CLEAN, false))
    /** When on, photos of sarees sold out for 30 days are removed at app start. */
    val autoCleanSoldOut: StateFlow<Boolean> = _autoClean.asStateFlow()

    fun setAutoClean(on: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CLEAN, on).apply()
        _autoClean.value = on
    }

    private val _lastBackup = MutableStateFlow(prefs.getLong(KEY_LAST_BACKUP, 0L))
    /** When the last backup was written, or 0 if never. */
    val lastBackupAt: StateFlow<Long> = _lastBackup.asStateFlow()

    fun setLastBackup(time: Long) {
        prefs.edit().putLong(KEY_LAST_BACKUP, time).apply()
        _lastBackup.value = time
    }

    private companion object {
        const val KEY_LAST_BACKUP = "last_backup"

        const val KEY_CURRENT = "current_wholesaler"
        const val KEY_AUTO_CLEAN = "auto_clean_sold_out"
    }
}
