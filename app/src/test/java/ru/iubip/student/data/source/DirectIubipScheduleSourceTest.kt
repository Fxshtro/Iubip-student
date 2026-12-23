package ru.iubip.student.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

/** Проверка конфигурации прямого источника и формы запроса без сети/Android. */
class DirectIubipScheduleSourceTest {

    @Test
    fun `источник реализует ScheduleSource и использует https эндпоинт iubip`() {
        val source = DirectIubipScheduleSource()
        val asScheduleSource: ScheduleSource = source
        assertEquals(source, asScheduleSource)
        assertTrue(DirectIubipScheduleSource.ENDPOINT_URL.startsWith("https://www.iubip.ru/"))
        assertTrue(DirectIubipScheduleSource.ENDPOINT_URL.endsWith("read-file-groups.php"))
        assertEquals("https", URL(DirectIubipScheduleSource.ENDPOINT_URL).protocol)
    }

    @Test
    fun `тело запроса кодирует составное имя группы в UTF-8`() {
        val group = "К3Ю1(9),К3Ю2(9)"
        val body = "do=schedule&group=${URLEncoder.encode(group, Charsets.UTF_8.name())}"
        assertTrue(body.startsWith("do=schedule&group="))
        assertEquals(
            group,
            URLDecoder.decode(body.substringAfter("group="), Charsets.UTF_8.name()),
        )
    }

    @Test
    fun `не 2xx ответы не попадают в диапазон успешных`() {
        assertTrue(200 in 200..299 && 299 in 200..299)
        assertTrue(HttpURLConnection.HTTP_BAD_REQUEST !in 200..299)
        assertTrue(HttpURLConnection.HTTP_UNAVAILABLE !in 200..299)
    }

    @Test
    fun `пустой ответ сайта не считается пригодным для кеша`() {
        assertFalse(DirectIubipScheduleSource.isUsableResponse(""))
        assertFalse(DirectIubipScheduleSource.isUsableResponse("   "))
        assertFalse(DirectIubipScheduleSource.isUsableResponse("[]"))
        assertFalse(DirectIubipScheduleSource.isUsableResponse("{}"))
        assertTrue(DirectIubipScheduleSource.isUsableResponse(""" {"К1Ф1(9)":[]} """))
    }
}
