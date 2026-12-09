package com.hearthlist.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.util.Calendar

/**
 * Local-only maintenance reminders. Inexact idle-safe alarms avoid the special
 * exact-alarm access permission and remain compatible with Android 6+.
 */
object ReminderScheduler {
    private const val CHANNEL_ID = "maintenance_reminders"
    private const val ACTION_REMINDER = "com.hearthlist.app.MAINTENANCE_REMINDER"
    private const val EXTRA_TASK_ID = "task_id"

    fun sync(context: Context, rows: List<Map<String, String>>) {
        rows.forEach { schedule(context, it) }
    }

    fun schedule(context: Context, row: Map<String, String>) {
        val id = row["id"]?.toLongOrNull() ?: return
        // Remove any previous alarm before validating the current task state.
        // This prevents stale alarms surviving a resync of an overdue or invalid task.
        cancel(context, id)
        if (row["done"] == "1") {
            cancel(context, id)
            return
        }
        val due = nextDue(row["due_date"].orEmpty(), row["repeat"].orEmpty()) ?: return
        val intent = reminderIntent(context, id)
        val pending = PendingIntent.getBroadcast(
            context, id.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag()
        )
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due.timeInMillis, pending)
    }

    fun cancel(context: Context, id: Long) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = PendingIntent.getBroadcast(
            context, id.toInt(), reminderIntent(context, id),
            PendingIntent.FLAG_NO_CREATE or immutableFlag()
        ) ?: return
        alarm.cancel(pending)
        pending.cancel()
    }

    private fun reminderIntent(context: Context, id: Long) =
        Intent(context, MaintenanceReminderReceiver::class.java).apply {
            action = ACTION_REMINDER
            data = Uri.parse("hearthlist://maintenance/$id")
            putExtra(EXTRA_TASK_ID, id)
        }

    private fun immutableFlag() =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0

    private fun nextDue(value: String, repeat: String): Calendar? {
        val parsed = DateInput.parse(value) ?: return null
        val due = Calendar.getInstance().apply {
            time = parsed
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val now = Calendar.getInstance()
        if (repeat == "Daily" || repeat == "Weekly") {
            val step = if (repeat == "Daily") 1 else 7
            while (due.timeInMillis <= now.timeInMillis) due.add(Calendar.DAY_OF_YEAR, step)
        } else if (due.timeInMillis <= now.timeInMillis) {
            // A one-time task that is already overdue is not repeatedly surfaced.
            return null
        }
        return due
    }

    internal fun postReminder(context: Context, id: Long, title: String, dueDate: String, repeat: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val openApp = Intent(context, MainActivity::class.java)
        val contentIntent = PendingIntent.getActivity(
            context, id.toInt(), openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag()
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, CHANNEL_ID)
        } else {
            Notification.Builder(context)
        }
        val notification = builder
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(context.getString(R.string.reminder_due, dueDate))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()
        manager.notify(id.toInt(), notification)
    }

    internal fun taskId(intent: Intent): Long = intent.getLongExtra(EXTRA_TASK_ID, -1L)
}

class MaintenanceReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = ReminderScheduler.taskId(intent)
        if (id <= 0L) return
        val db = HouseholdDb(context)
        val task = db.rows("maintenance").firstOrNull { it["id"]?.toLongOrNull() == id } ?: return
        if (task["done"] == "1") return
        ReminderScheduler.postReminder(
            context, id, task["title"].orEmpty(),
            task["due_date"].orEmpty(), task["repeat"].orEmpty()
        )
        // Re-evaluating the original date advances daily/weekly tasks to the
        // next future occurrence; one-time tasks naturally stop after firing.
        ReminderScheduler.schedule(context, task)
    }
}

class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val db = HouseholdDb(context)
        ReminderScheduler.sync(context, db.rows("maintenance"))
    }
}
