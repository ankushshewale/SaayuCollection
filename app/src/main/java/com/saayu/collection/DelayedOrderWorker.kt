package com.saayu.collection

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.saayu.collection.domain.DelayAlerts
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Checks for orders that have passed their expected delivery date and notifies once for each. */
class DelayedOrderWorker(private val context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): androidx.work.ListenableWorker.Result {
        val app = context.applicationContext as SaayuApp
        if (app.restoreBroken) return androidx.work.ListenableWorker.Result.success()
        val c = app.container
        remindBackup(c)
        val check = DelayAlerts.check(c.orders.getAll(), c.payments.getAll(), System.currentTimeMillis(), c.settings.alertedOrderIds)
        val canNotify = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (canNotify) {
            ensureChannel(context)
            for (order in check.toAlert) {
                val saree = c.sarees.get(order.sareeId)
                val customer = c.customers.get(order.customerId)
                val expected = order.expectedAt?.let { com.saayu.collection.domain.DisplayDate.day(it) } ?: "-"
                val open = PendingIntent.getActivity(
                    context, order.id.toInt(),
                    Intent(context, MainActivity::class.java).putExtra(EXTRA_ORDER_ID, order.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                val text = "Order #${order.id}: ${customer?.name.orEmpty()}, ${saree?.name.orEmpty()}${c.orderItems.getForOrder(order.id).size.let { if (it > 1) " +${it - 1} more" else "" }}. Expected by $expected. Ask the supplier or courier for an update."
                val n = NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat_saayu)
                    .setContentTitle("Delayed order")
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build()
                NotificationManagerCompat.from(context).notify(NOTIFICATION_BASE + order.id.toInt(), n)
            }
            c.settings.alertedOrderIds = check.keepAlerted
        } else {
            // Not allowed to notify: forget nothing new, so the alert still fires if permission is granted later.
            c.settings.alertedOrderIds = check.keepAlerted - check.toAlert.map { it.id }.toSet()
        }
        return androidx.work.ListenableWorker.Result.success()
    }

    /** A notification only: nothing is backed up or sent by itself. */
    private suspend fun remindBackup(c: AppContainer) {
        val now = System.currentTimeMillis()
        // A file that has gone or changed stops counting before the reminder is judged.
        runCatching { c.backupLibrary.refresh() }
        val last = c.settings.lastBackupAt.value
        val days = c.settings.backupReminderDays.value
        val hasData = c.sarees.getAll(0).isNotEmpty() || c.orders.getAll().isNotEmpty()
        if (!com.saayu.collection.domain.BackupReminder.notify(now, last, days, hasData, c.settings.reminderNotifiedAt, c.settings.reminderSnoozedUntil.value)) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("backup", "Backup reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 7000, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, "backup").setSmallIcon(R.drawable.ic_stat_saayu).setContentTitle("Back up your data")
            .setContentText(if (last == 0L) "No verified backup yet." else "Last backup ${com.saayu.collection.domain.BackupReminder.daysSince(now, last)} days ago.")
            .setContentIntent(open).setAutoCancel(true).build()
        NotificationManagerCompat.from(context).notify(7000, n)
        c.settings.reminderNotifiedAt = now
    }

    companion object {
        const val EXTRA_ORDER_ID = "orderId"
        private const val CHANNEL = "delayed_orders"
        private const val NOTIFICATION_BASE = 1000
        private const val WORK_NAME = "delayed-orders"

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "Delayed orders", NotificationManager.IMPORTANCE_HIGH))
            }
        }

        /** Checks every 6 hours. Safe to call on every app start. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<DelayedOrderWorker>(6, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /** Checks right now, for example when the app opens. */
        fun checkNow(context: Context) {
            WorkManager.getInstance(context).enqueue(androidx.work.OneTimeWorkRequestBuilder<DelayedOrderWorker>().build())
        }
    }
}
