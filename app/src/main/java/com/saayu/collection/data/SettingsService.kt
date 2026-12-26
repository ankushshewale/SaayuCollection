package com.saayu.collection.data

import com.saayu.collection.domain.share.MessageKind
import com.saayu.collection.domain.share.MessageSamples
import com.saayu.collection.domain.share.Templates
import com.saayu.collection.domain.CustomerMessage

data class SettingsView(
    val terms: String, val template: String, val ownerMobile: String, val includeVideos: Boolean,
    val lastBackup: Long, val photos: Int, val bytes: Long, val backups: List<BackupRecord>,
    val lastLaptopDownload: Long = 0,
)

/** The texts and options in Settings, shared by the phone and the laptop view. */
class SettingsService(
    private val db: AppDatabase,
    private val settings: SettingsStore,
    private val photos: PhotoStore,
    private val videos: VideoStore,
) {
    suspend fun view(): SettingsView {
        val all = db.sareePhotoDao().getAll()
        val photoBytes = all.sumOf { photos.file(it.filePath).let { f -> if (f.exists()) f.length() else 0L } }
        val videoBytes = videos.file(VideoStore.DIR).listFiles()?.sumOf { it.length() } ?: 0L
        return SettingsView(
            terms(), template(), settings.ownerMobile.value, settings.backupIncludeVideos.value,
            settings.lastBackupAt.value, all.size, photoBytes + videoBytes + (photos.file(ParcelStore.DIR).listFiles()?.sumOf { it.length() } ?: 0L), settings.backupHistory.value, settings.lastLaptopDownload.value,
        )
    }

    suspend fun terms(): String = db.appTextDao().get(AppText.TERMS)?.value.orEmpty()
    suspend fun saveTerms(text: String) = db.appTextDao().put(AppText(AppText.TERMS, text.trim()))

    suspend fun template(): String = CustomerMessage.normalize(db.appTextDao().get(AppText.TEMPLATE)?.value)
    /** Saves the customer price message; returns why it was not saved, or null. */
    suspend fun saveTemplate(text: String): String? {
        Templates.problem(text, CustomerMessage.placeholders)?.let { return it }
        db.appTextDao().put(AppText(AppText.TEMPLATE, text))
        return null
    }

    /** The words of a message as they are now, and whether they were changed. */
    suspend fun message(kind: MessageKind): Pair<String, Boolean> =
        db.appTextDao().get(kind.key)?.value?.takeIf { it.isNotBlank() }?.let { it to true } ?: (kind.default to false)

    /** Saves changed words; returns why they were not saved, or null. The app's own words are never stored. */
    suspend fun saveMessage(kind: MessageKind, text: String): String? {
        if (text.trim() == kind.default.trim()) { resetMessage(kind); return null }
        Templates.problem(kind, text)?.let { return it }
        db.appTextDao().put(AppText(kind.key, text))
        return null
    }

    /** Back to the app's message. An empty entry reads as unchanged. */
    suspend fun resetMessage(kind: MessageKind) {
        if (db.appTextDao().get(kind.key) != null) db.appTextDao().put(AppText(kind.key, ""))
    }

    suspend fun previewMessage(kind: MessageKind, text: String): String = MessageSamples.preview(
        kind, text, db.appTextDao().get(AppText.TERMS)?.value.orEmpty(),
        com.saayu.collection.domain.CustomerMessage.normalize(db.appTextDao().get(AppText.TEMPLATE)?.value),
    )

    fun setOwnerMobile(v: String) = settings.setOwnerMobile(v.filter { it.isDigit() || it == '+' || it == ' ' }.take(16))
    fun setIncludeVideos(on: Boolean) = settings.setBackupIncludeVideos(on)
    fun laptopDownloaded(time: Long) = settings.setLaptopDownload(time)
    val reminderDays: Int get() = settings.backupReminderDays.value
    fun setReminderDays(days: Int) {
        if (days in com.saayu.collection.domain.BackupReminder.CHOICES) settings.setBackupReminderDays(days)
    }
}
