package ru.iubip.student.ui.screens.schedule

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.iubip.student.data.model.ClassPair
import java.time.LocalDate
import java.time.LocalTime

class PairStatusTest {

    private val pair = ClassPair(
        subject = "Информационные технологии",
        type = "лек.",
        teacher = "Смирнова Е.А.",
        room = "1-305",
        slot = 1,
        start = LocalTime.of(8, 30),
        end = LocalTime.of(10, 5),
    )
    private val date = LocalDate.of(2026, 12, 4)

    @Test
    fun `прошедшая пара — end раньше now`() {
        assertEquals(
            PairStatus.PAST,
            pairStatus(pair, date, date, LocalTime.of(10, 6)),
        )
    }

    @Test
    fun `идущая пара — start меньше now меньше end, включая границы`() {
        assertEquals(PairStatus.ONGOING, pairStatus(pair, date, date, LocalTime.of(8, 30)))
        assertEquals(PairStatus.ONGOING, pairStatus(pair, date, date, LocalTime.of(10, 5)))
    }

    @Test
    fun `будущая пара — now раньше start`() {
        assertEquals(PairStatus.UPCOMING, pairStatus(pair, date, date, LocalTime.of(8, 29)))
    }

    @Test
    fun `для другого дня все пары обычные`() {
        assertEquals(
            PairStatus.UPCOMING,
            pairStatus(pair, date.plusDays(1), date, LocalTime.of(12, 0)),
        )
    }

    @Test
    fun `пара без времени — обычная`() {
        val noTime = pair.copy(start = LocalTime.MIN, end = LocalTime.MIN)
        assertEquals(PairStatus.UPCOMING, pairStatus(noTime, date, date, LocalTime.of(12, 0)))
    }
}
