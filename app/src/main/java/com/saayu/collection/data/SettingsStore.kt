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

    private companion object {
        const val KEY_CURRENT = "current_wholesaler"
    }
}
