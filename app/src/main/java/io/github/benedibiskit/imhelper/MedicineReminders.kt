package io.github.benedibiskit.imhelper

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import java.time.Instant
import java.time.ZonedDateTime

internal class MedicineReminders(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)!!
    private val notifications = context.getSystemService(NotificationManager::class.java)!!

    fun available(): Boolean {
        notifications.createNotificationChannel(NotificationChannel(
            CHANNEL, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT
        ))
        return notifications.areNotificationsEnabled() &&
            notifications.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    private fun alarm(id: String, due: Long): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setData(Uri.Builder().scheme("imhelper").authority("daily").appendPath(id).build())
            .putExtra("due", due)
        return PendingIntent.getBroadcast(context, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun cancel(id: String) {
        alarms.cancel(alarm(id, 0))
        notifications.cancel(id, 1)
    }

    fun schedule(item: Medicine, now: ZonedDateTime = ZonedDateTime.now()) {
        val next = item.nextReminder(now) ?: return
        val due = next.toInstant().toEpochMilli()
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, alarm(item.id, due))
    }

    fun deliver(item: Medicine, due: Long) {
        val now = ZonedDateTime.now()
        val expected = Instant.ofEpochMilli(due).atZone(now.zone)
        if (!item.reminder || expected.toLocalDate() != now.toLocalDate() ||
            expected.toLocalTime().toString() != item.time || now.isBefore(expected)) return
        schedule(item, now)
        if (item.takenToday || item.remainingDays <= 0 || !available()) return
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .setAction(OPEN_MEDICINES)
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_medicine_clock)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.reminder_message))
            .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE))
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setAutoCancel(true)
            .setTimeoutAfter(60 * 60 * 1000L)
            .build()
        notifications.notify(item.id, 1, notification)
    }

    companion object {
        const val OPEN_MEDICINES = "io.github.benedibiskit.imhelper.MEDICINES"
        private const val CHANNEL = "daily_reminders"
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminders = MedicineReminders(context)
        val items = MedicineStore(context).getAll()
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                items.filter { it.reminder }.forEach {
                    reminders.cancel(it.id)
                    reminders.schedule(it)
                }
            }
            else -> {
                val item = items.find { it.id == intent.data?.lastPathSegment } ?: return
                reminders.deliver(item, intent.getLongExtra("due", 0))
            }
        }
    }
}
