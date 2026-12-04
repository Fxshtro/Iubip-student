package ru.iubip.student.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import ru.iubip.student.MainActivity
import ru.iubip.student.R

/**
 * Получает точный alarm от [NotificationScheduler] и показывает уведомление.
 *
 * Канал создаётся и здесь (на случай, если приложение ещё не запускалось после
 * обновления), и при запуске процесса — см. [NotificationChannels].
 */
class ClassReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != NotificationScheduler.ACTION_CLASS_REMINDER) return
        NotificationChannels.ensure(context)

        val id = intent.getIntExtra(NotificationScheduler.EXTRA_NOTIFICATION_ID, 0)
        val subject = intent.getStringExtra(NotificationScheduler.EXTRA_SUBJECT).orEmpty()
        val room = intent.getStringExtra(NotificationScheduler.EXTRA_ROOM).orEmpty()
        val minutes = intent.getIntExtra(
            NotificationScheduler.EXTRA_REMIND_MINUTES,
            SettingsStore.DEFAULT_REMIND_BEFORE,
        )

        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, NotificationScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_phosphor_bell_regular)
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(
                context.getString(
                    R.string.notification_text,
                    minutes,
                    subject,
                    room.ifBlank { context.getString(R.string.notification_room_unknown) },
                ),
            )
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    context.getString(
                        R.string.notification_text,
                        minutes,
                        subject,
                        room.ifBlank { context.getString(R.string.notification_room_unknown) },
                    ),
                ),
            )
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .notify(id, notification)
    }
}

/** Создание канала уведомлений в одном месте. */
object NotificationChannels {
    fun ensure(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            NotificationScheduler.CHANNEL_ID,
            NotificationScheduler.CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = NotificationScheduler.CHANNEL_DESCRIPTION
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }
}
