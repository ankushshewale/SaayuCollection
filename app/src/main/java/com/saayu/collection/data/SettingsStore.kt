package com.saayu.collection.data

import android.content.Context
import com.saayu.collection.domain.LogoChoice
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

    private val _ownerMobile = MutableStateFlow(prefs.getString(KEY_OWNER_MOBILE, "").orEmpty())
    /** Saayu's own mobile number, added to messages for wholesalers so they can call her. */
    val ownerMobile: StateFlow<String> = _ownerMobile.asStateFlow()

    fun setOwnerMobile(number: String) {
        prefs.edit().putString(KEY_OWNER_MOBILE, number).apply()
        _ownerMobile.value = number
    }

    /**
     * How the logo looked last time, never whether it was on or which pictures. The look (full or peacock,
     * background) is shared; place and size are kept for each [kind] of picture.
     */
    fun logoStyle(kind: String): LogoChoice {
        val look = LogoChoice.fromJson(prefs.getString("logoStyle", null))
        val at = LogoChoice.fromJson(prefs.getString("logoPlace_$kind", null))
        return LogoChoice(form = look.form, background = look.background, place = at.place, below = at.below)
    }

    fun rememberLogo(kind: String, choice: LogoChoice) {
        prefs.edit()
            .putString("logoStyle", LogoChoice(form = choice.form, background = choice.background).toJson())
            .putString("logoPlace_$kind", LogoChoice(place = choice.place, below = choice.below).toJson())
            .apply()
    }

    private val _appearance = MutableStateFlow(Appearance.of(prefs.getString(KEY_APPEARANCE, null)))
    val appearance: StateFlow<Appearance> = _appearance.asStateFlow()

    fun setAppearance(choice: Appearance) {
        prefs.edit().putString(KEY_APPEARANCE, choice.name).apply()
        _appearance.value = choice
    }

    private val _backupVideos = MutableStateFlow(prefs.getBoolean(KEY_BACKUP_VIDEOS, false))
    /** When on, backups also include saree videos (they can make the file very large). Off by default. */
    val backupIncludeVideos: StateFlow<Boolean> = _backupVideos.asStateFlow()

    fun setBackupIncludeVideos(on: Boolean) {
        prefs.edit().putBoolean(KEY_BACKUP_VIDEOS, on).apply()
        _backupVideos.value = on
    }

    private val _lastBackup = MutableStateFlow(prefs.getLong(KEY_LAST_BACKUP, 0L))
    /** When the last backup was written, or 0 if never. */
    val lastBackupAt: StateFlow<Long> = _lastBackup.asStateFlow()

    fun setLastBackup(time: Long) {
        prefs.edit().putLong(KEY_LAST_BACKUP, time).apply()
        _lastBackup.value = time
    }

    private val _reminderDays = MutableStateFlow(prefs.getInt(KEY_REMINDER_DAYS, com.saayu.collection.domain.BackupReminder.DEFAULT_DAYS))
    /** Days without a backup before a reminder; 0 is Off. */
    val backupReminderDays: StateFlow<Int> = _reminderDays.asStateFlow()

    fun setBackupReminderDays(days: Int) {
        prefs.edit().putInt(KEY_REMINDER_DAYS, days).apply()
        _reminderDays.value = days
    }

    private val _reminderSnoozed = MutableStateFlow(prefs.getLong("backup_reminder_snoozed", 0L))
    /** "Tomorrow" on the Home card. Stays on this phone. */
    val reminderSnoozedUntil: StateFlow<Long> = _reminderSnoozed.asStateFlow()

    fun snoozeBackupReminder(until: Long) {
        prefs.edit().putLong("backup_reminder_snoozed", until).apply()
        _reminderSnoozed.value = until
    }

    var reminderNotifiedAt: Long
        get() = prefs.getLong("backup_reminder_notified", 0L)
        set(value) = prefs.edit().putLong("backup_reminder_notified", value).apply()

    private val _history = MutableStateFlow(BackupRecord.listFromJson(prefs.getString(KEY_BACKUPS, "[]").orEmpty()))
    /** The last backups written by this app, newest first. Kept here, not in the database, so a restore does not undo it. */
    val backupHistory: StateFlow<List<BackupRecord>> = _history.asStateFlow()

    fun setBackups(list: List<BackupRecord>) {
        prefs.edit().putString(KEY_BACKUPS, BackupRecord.listToJson(list)).apply()
        _history.value = list
    }

    /** The folder the person chose for backups; blank when none. It never travels in a backup. */
    private val _backupFolder = MutableStateFlow(prefs.getString("backup_folder", "").orEmpty())
    val backupFolder: StateFlow<String> = _backupFolder.asStateFlow()
    fun setBackupFolder(uri: String) {
        prefs.edit().putString("backup_folder", uri).apply()
        _backupFolder.value = uri
    }

    /** When the laptop last received a whole backup. The phone cannot verify that copy, so it counts for nothing else. */
    private val _laptopDownload = MutableStateFlow(prefs.getLong("last_laptop_download", 0L))
    val lastLaptopDownload: StateFlow<Long> = _laptopDownload.asStateFlow()
    fun setLaptopDownload(time: Long) {
        prefs.edit().putLong("last_laptop_download", time).apply()
        _laptopDownload.value = time
    }

    /** Ids of orders already notified as delayed. */
    var alertedOrderIds: Set<Long>
        get() = prefs.getStringSet(KEY_ALERTED, emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()
        set(value) = prefs.edit().putStringSet(KEY_ALERTED, value.map { it.toString() }.toSet()).apply()

    /** True once the notification permission has been asked for. */
    var askedNotificationPermission: Boolean
        get() = prefs.getBoolean(KEY_ASKED_NOTIF, false)
        set(value) = prefs.edit().putBoolean(KEY_ASKED_NOTIF, value).apply()

    /** The details chosen for a kind of shared card (for example "order_customer"), or [default] if never chosen. */
    /** Columns of the color photo grids: 2 or 3, as last chosen. */
    var colorColumns: Int
        get() = prefs.getInt("color_columns", 3)
        set(value) = prefs.edit().putInt("color_columns", value).apply()

    /** Send the wholesaler one card for several sarees instead of one each. Off until chosen. */
    var groupWholesalerCards: Boolean
        get() = prefs.getBoolean("group_wholesaler_cards", false)
        set(value) = prefs.edit().putBoolean("group_wholesaler_cards", value).apply()

    fun cardFields(key: String, default: com.saayu.collection.domain.CardFields): com.saayu.collection.domain.CardFields =
        if (prefs.contains("card_fields2_$key")) com.saayu.collection.domain.CardFields.fromBits(prefs.getInt("card_fields2_$key", 0)) else default

    fun setCardFields(key: String, fields: com.saayu.collection.domain.CardFields) {
        prefs.edit().putInt("card_fields2_$key", fields.toBits()).apply()
    }

    /** The message ticks of the composer, remembered per kind of message and audience. */
    fun messageTicks(kind: com.saayu.collection.domain.share.ComposeKind, audience: com.saayu.collection.domain.share.Audience): Map<String, Boolean> {
        val key = "share_msg_${kind.memoryKey}_${audience.key}"
        if (prefs.contains(key)) return com.saayu.collection.domain.share.TickMemory.decode(prefs.getString(key, null))
        return com.saayu.collection.domain.share.RememberedTicks.messageSeed(kind, legacyCardFields(kind))
    }

    fun setMessageTicks(kind: com.saayu.collection.domain.share.ComposeKind, audience: com.saayu.collection.domain.share.Audience, values: Map<String, Boolean>) {
        prefs.edit().putString("share_msg_${kind.memoryKey}_${audience.key}", com.saayu.collection.domain.share.TickMemory.encode(values)).apply()
    }

    /** The image labels of the composer, kept apart from the message ticks. */
    fun imageTicks(kind: com.saayu.collection.domain.share.ComposeKind, audience: com.saayu.collection.domain.share.Audience): com.saayu.collection.domain.CardFields {
        val key = "share_img_${kind.memoryKey}_${audience.key}"
        if (prefs.contains(key)) return com.saayu.collection.domain.CardFields.fromBits(prefs.getInt(key, 0))
        return legacyCardFields(kind) ?: com.saayu.collection.domain.share.RememberedTicks.imageDefault(kind)
    }

    fun setImageTicks(kind: com.saayu.collection.domain.share.ComposeKind, audience: com.saayu.collection.domain.share.Audience, fields: com.saayu.collection.domain.CardFields) {
        prefs.edit().putInt("share_img_${kind.memoryKey}_${audience.key}", fields.toBits()).apply()
    }

    private fun legacyCardFields(kind: com.saayu.collection.domain.share.ComposeKind): com.saayu.collection.domain.CardFields? {
        val old = com.saayu.collection.domain.share.RememberedTicks.legacyCardKey(kind) ?: return null
        return if (prefs.contains("card_fields2_$old")) com.saayu.collection.domain.CardFields.fromBits(prefs.getInt("card_fields2_$old", 0)) else null
    }

    private companion object {
        const val KEY_APPEARANCE = "appearance"
        const val KEY_ALERTED = "alerted_order_ids"
        const val KEY_OWNER_MOBILE = "owner_mobile"
        const val KEY_ASKED_NOTIF = "asked_notification_permission"

        const val KEY_BACKUP_VIDEOS = "backup_include_videos"
        const val KEY_LAST_BACKUP = "last_backup"
        const val KEY_BACKUPS = "backup_history"

        const val KEY_CURRENT = "current_wholesaler"
        const val KEY_REMINDER_DAYS = "backup_reminder_days"
    }
}
