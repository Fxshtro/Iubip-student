package ru.iubip.student.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import ru.iubip.student.data.model.ClassPair
import ru.iubip.student.data.source.ScheduleTable
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Планирование напоминаний о парах через системный [AlarmManager].
 *
 * Выбран `SCHEDULE_EXACT_ALARM` + `setExactAndAllowWhileIdle`: приложение напоминает
 * о конкретной паре, время должно быть точным, а `/data/exact-alarm-permission`
 * остаётся под контролем пользователя (в отличие от `USE_EXACT_ALARM`, который
 * подходит только будильникам/календарям и даёт разрешение автоматически).
 *
 * Планируются ТОЛЬКО пары ближайших 24 часов, которые ещё не начались. Пары с
 * `start == LocalTime.MIN` (00:00 — время не восстановлено из расписания) пропускаются.
 * ID уведомления/alarms стабильный: дата + номер пары + хэш предмета.
 */
class NotificationScheduler(private val context: Context) {

    private val alarmManager: AlarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private val scheduledIdsPrefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_SCHEDULED_IDS, Context.MODE_PRIVATE)

    /** Canonical notification channel id. */
    val channelId: String = CHANNEL_ID

    /**
     * Перепланирует напоминания на ближайшие 24 часа.
     *
     * @param table расписание, которое только что изменилось
     * @param remindBeforeMinutes за сколько минут напомнить
     * @param now текущий момент (инъекция для тестов)
     * @return сколько alarm'ов запланировано
     */
    fun schedule(
        table: ScheduleTable,
        remindBeforeMinutes: Int,
        now: LocalDateTime = LocalDateTime.now(),
    ): Int {
        val reminders = remindersFor(table, remindBeforeMinutes, now)
        // Отменяем только наши alarms: старый план мог включать пары,
        // которые больше не выложены или уже прошли.
        cancelAll()
        val activeIds = mutableSetOf<Int>()
        reminders.forEach { (id, triggerAt, pair, date) ->
            val intent = Intent(context, ClassReminderReceiver::class.java).apply {
                action = ACTION_CLASS_REMINDER
                putExtra(EXTRA_NOTIFICATION_ID, id)
                putExtra(EXTRA_SUBJECT, pair.subject)
                putExtra(EXTRA_ROOM, pair.room)
                putExtra(EXTRA_REMIND_MINUTES, remindBeforeMinutes)
                putExtra(EXTRA_DATE, date.toString())
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                id,
                intent,
                PENDING_INTENT_FLAGS,
            )
            val triggerMillis = triggerAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                    Log.w(TAG, "Exact alarms not granted; reminder for ${pair.subject} skipped")
                    return@forEach
                }
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerMillis,
                    pendingIntent,
                )
                activeIds += id
            } catch (securityException: SecurityException) {
                Log.w(TAG, "Cannot schedule exact alarm", securityException)
            }
        }
        scheduledIdsPrefs.edit()
            .clear()
            .putString(KEY_IDS, activeIds.joinToString(","))
            .apply()
        return reminders.size
    }

    /** Отменяет все запланированные напоминания (при выключении уведомлений). */
    fun cancelAll() {
        // Перебираем ТОЛЬко ID, которые мы действительно планировали: перебор
        // всего диапазона (2^21 PendingIntent'ов) блокирует главный поток → ANR.
        val ids = scheduledIdsPrefs.getString(KEY_IDS, null)
            ?.split(',')
            ?.mapNotNull { it.toIntOrNull() }
            .orEmpty()
        ids.forEach { id ->
            PendingIntent.getBroadcast(
                context,
                id,
                Intent(context, ClassReminderReceiver::class.java).apply {
                    action = ACTION_CLASS_REMINDER
                },
                PENDING_INTENT_FLAGS or PendingIntent.FLAG_NO_CREATE,
            )?.let(alarmManager::cancel)
        }
        scheduledIdsPrefs.edit().clear().apply()
    }

    companion object {
        const val CHANNEL_ID = "class_reminders"
        const val CHANNEL_NAME = "Напоминания о парах"
        const val CHANNEL_DESCRIPTION = "Напоминания о предстоящих парах"

        const val ACTION_CLASS_REMINDER = "ru.iubip.student.action.CLASS_REMINDER"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val EXTRA_SUBJECT = "subject"
        const val EXTRA_ROOM = "room"
        const val EXTRA_REMIND_MINUTES = "remind_minutes"
        const val EXTRA_DATE = "date"

        private const val TAG = "NotificationScheduler"
        private const val PREFS_SCHEDULED_IDS = "notification_schedule"
        private const val KEY_IDS = "scheduled_ids"
        private const val MAX_REMINDER_IDS = 1 shl 21
        private val PENDING_INTENT_FLAGS =
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        /**
         * Чистое вычисление напоминаний: (id, время срабатывания, пара, дата).
         * Вынесено из Android-зависимого кода, чтобы покрыть unit-тестами.
         */
        fun remindersFor(
            table: ScheduleTable,
            remindBeforeMinutes: Int,
            now: LocalDateTime = LocalDateTime.now(),
        ): List<Reminder> {
            require(remindBeforeMinutes in SettingsStore.ALLOWED_REMIND_MINUTES)
            val windowEnd = now.plusHours(24)
            val result = mutableListOf<Reminder>()
            table.weeks.forEach { week ->
                week.days.forEach { day ->
                    day.pairs.forEach { pair ->
                        if (pair.start == LocalTime.MIN) return@forEach
                        val start = LocalDateTime.of(day.date, pair.start)
                        if (!start.isAfter(now) || start.isAfter(windowEnd)) return@forEach
                        val triggerAt = start.minusMinutes(remindBeforeMinutes.toLong())
                        // Если напоминание уже в прошлом (пара через 3 минуты при за 10) —
                        // ставить его бессмысленно.
                        if (!triggerAt.isAfter(now)) return@forEach
                        result += Reminder(
                            id = reminderId(day.date, pair),
                            triggerAt = triggerAt,
                            pair = pair,
                            date = day.date,
                        )
                    }
                }
            }
            return result.sortedBy { it.triggerAt }
        }

        /** Стабильный ID: дата + номер пары + хэш предмета (без коллизий при смене порядка). */
        fun reminderId(date: LocalDate, pair: ClassPair): Int {
            val raw = "${date.toEpochDay()}:${pair.slot}:${pair.subject}"
            return (raw.hashCode() and Int.MAX_VALUE) % MAX_REMINDER_IDS
        }

        data class Reminder(
            val id: Int,
            val triggerAt: LocalDateTime,
            val pair: ClassPair,
            val date: LocalDate,
        )
    }
}
