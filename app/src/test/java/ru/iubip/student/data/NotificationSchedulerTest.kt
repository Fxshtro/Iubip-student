package ru.iubip.student.data

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.iubip.student.data.model.ClassPair
import ru.iubip.student.data.source.ScheduleTable
import ru.iubip.student.data.source.WeekSchedule
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class NotificationSchedulerTest {

    private val day = LocalDate.of(2026, 12, 4)
    private val soon = pair(1, LocalTime.of(10, 0), "Информационный язык")
    private val later = pair(2, LocalTime.of(12, 0), "Математика")
    private val past = pair(3, LocalTime.of(8, 0), "Физкультура")
    private val noTime = pair(4, LocalTime.MIN, "Без времени")

    private val table = ScheduleTable(
        group = "К3И1(9)",
        weeks = listOf(
            WeekSchedule(
                group = "К3И1(9)",
                start = day,
                days = listOf(
                    ru.iubip.student.data.model.Day(day, listOf(soon, later, past, noTime)),
                ),
            ),
        ),
    )

    @Test
    fun `планируются только будущие пары в пределах 24 часов и не 00-00`() {
        val now = LocalDateTime.of(day, LocalTime.of(9, 0))

        val reminders = NotificationScheduler.remindersFor(table, 10, now)

        assertEquals(listOf(soon, later), reminders.map { it.pair })
        assertEquals(LocalDateTime.of(day, LocalTime.of(9, 50)), reminders[0].triggerAt)
        assertEquals(LocalDateTime.of(day, LocalTime.of(11, 50)), reminders[1].triggerAt)
    }

    @Test
    fun `напоминание, которое уже в прошлом, не планируется`() {
        val now = LocalDateTime.of(day, LocalTime.of(9, 55))

        // Пара в 10:00 уже через 5 минут — напоминать бессмысленно;
        // пара в 12:00 ещё ждёт своего напоминания.
        assertEquals(
            listOf(later),
            NotificationScheduler.remindersFor(table, 10, now).map { it.pair },
        )
    }

    @Test
    fun `ID стабильный для даты и номера пары`() {
        assertEquals(
            NotificationScheduler.reminderId(day, soon),
            NotificationScheduler.reminderId(day, soon.copy(room = "Другая")),
        )
    }

    private fun pair(slot: Int, start: LocalTime, subject: String) = ClassPair(
        subject = subject,
        type = "лек.",
        teacher = "Преподаватель",
        room = "3-210",
        slot = slot,
        start = start,
        end = if (start == LocalTime.MIN) LocalTime.MIN else start.plusMinutes(90),
    )
}
