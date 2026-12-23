package com.saayu.collection.data

import com.saayu.collection.domain.CustomerMessage

data class SettingsView(
    val terms: String, val template: String, val ownerMobile: String, val includeVideos: Boolean,
    val lastBackup: Long, val photos: Int, val bytes: Long, val backups: List<BackupRecord>,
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
            settings.lastBackupAt.value, all.size, photoBytes + videoBytes + (photos.file(ParcelStore.DIR).listFiles()?.sumOf { it.length() } ?: 0L), settings.backupHistory.value,
        )
    }

    suspend fun terms(): String = db.appTextDao().get(AppText.TERMS)?.value.orEmpty()
    suspend fun saveTerms(text: String) = db.appTextDao().put(AppText(AppText.TERMS, text.trim()))

    suspend fun template(): String = CustomerMessage.normalize(db.appTextDao().get(AppText.TEMPLATE)?.value)
    suspend fun saveTemplate(text: String) = db.appTextDao().put(AppText(AppText.TEMPLATE, text))

    fun setOwnerMobile(v: String) = settings.setOwnerMobile(v.filter { it.isDigit() || it == '+' || it == ' ' }.take(16))
    fun setIncludeVideos(on: Boolean) = settings.setBackupIncludeVideos(on)
    fun backedUp(time: Long) = settings.setLastBackup(time)
}
