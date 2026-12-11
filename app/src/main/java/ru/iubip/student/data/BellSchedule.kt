package ru.iubip.student.data

import java.time.LocalTime

/**
 * Таблица звонков: номер пары → время начала и окончания.
 *
 * Единое место с расписанием звонков, больше нигде номера пар не переводятся во время.
 * Время взято из файла расписания института (официальная таблица звонков).
 */
object BellSchedule {

    /** Пара: номер, начало, окончание. */
    data class Bell(val slot: Int, val start: LocalTime, val end: LocalTime)

    /** Звонки на 8 пар в учебный день (по файлу расписания института). */
    val bells: List<Bell> = listOf(
        Bell(1, LocalTime.of(8, 20), LocalTime.of(9, 50)),
        Bell(2, LocalTime.of(10, 0), LocalTime.of(11, 30)),
        Bell(3, LocalTime.of(11, 40), LocalTime.of(13, 10)),
        Bell(4, LocalTime.of(13, 30), LocalTime.of(15, 0)),
        Bell(5, LocalTime.of(15, 10), LocalTime.of(16, 40)),
        Bell(6, LocalTime.of(17, 0), LocalTime.of(18, 30)),
        Bell(7, LocalTime.of(18, 40), LocalTime.of(20, 10)),
        Bell(8, LocalTime.of(20, 20), LocalTime.of(21, 50)),
    )

    /** Звонок по номеру пары или null, если номер вне таблицы. */
    fun bellFor(slot: Int): Bell? = bells.firstOrNull { it.slot == slot }
}
