package ru.iubip.student.ui.screens.schedule

import ru.iubip.student.data.model.ClassPair
import java.time.LocalDate
import java.time.LocalTime

/**
 * Визуальный статус пары — только для сегодняшнего дня.
 *
 * Для остальных дат все пары обычные ([UPCOMING]): календарь показывает
 * расписание, а не «сейчас». Пары с отсутствующим временем (00:00) тоже обычные.
 */
enum class PairStatus {
    /** Пара уже закончилась: `end < now`. */
    PAST,

    /** Пара идёт сейчас: `start <= now <= end`. */
    ONGOING,

    /** Пара в будущем или день не сегодня — как в исходной вёрстке. */
    UPCOMING,
}

/** Чистый расчёт статуса одной пары (инъекция `now` для тестов). */
fun pairStatus(
    pair: ClassPair,
    selectedDate: LocalDate?,
    nowDate: LocalDate = LocalDate.now(),
    nowTime: LocalTime = LocalTime.now(),
): PairStatus {
    if (selectedDate == null || selectedDate != nowDate) return PairStatus.UPCOMING
    if (pair.start == LocalTime.MIN || pair.end == LocalTime.MIN) return PairStatus.UPCOMING
    return when {
        nowTime > pair.end -> PairStatus.PAST
        nowTime >= pair.start -> PairStatus.ONGOING
        else -> PairStatus.UPCOMING
    }
}
