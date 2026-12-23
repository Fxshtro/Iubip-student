package ru.iubip.student.data.source

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.iubip.student.data.ScheduleCacheStore
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Прямой источник расписания с сайта ИУБиП (без шлюза и без авторизации).
 *
 * `POST https://www.iubip.ru/local/templates/univer/include/schedule/ajax/read-file-groups.php`
 * с формой `do=schedule&group=<имя группы>` возвращает JSON в формате, который
 * разбирает [JsonScheduleParser]. Работает для всех групп сайта, включая составные
 * имена вида `К3Ю1(9),К3Ю2(9)`. Cookie/логин не требуются, CORS не мешает:
 * это нативное Android-приложение, а не браузер.
 *
 * Успешный ответ сохраняется в [ScheduleCacheStore], чтобы
 * [ru.iubip.student.data.CachedScheduleRepository]
 * показывал расписание без сети. Без OkHttp и новых зависимостей — [HttpURLConnection].
 *
 * @param cache необязательный кеш сырого JSON ответа
 * @param endpointUrl переопределение URL для тестов
 */
class DirectIubipScheduleSource(
    private val cache: ScheduleCacheStore? = null,
    private val endpointUrl: String = ENDPOINT_URL,
) : ScheduleSource {

    override suspend fun load(group: String): String? = withContext(Dispatchers.IO) {
        val body = "do=schedule&group=${URLEncoder.encode(group, Charsets.UTF_8.name())}"
        val connection = URL(endpointUrl).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("iubip.ru вернул HTTP ${connection.responseCode}")
            }
            val raw = connection.inputStream.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            }
            // Сайт отвечает `[]`, когда расписания группы нет. Такой ответ НЕ успешный:
            // его нельзя писать в кеш, иначе «нет пар» закрепится на перезапуск.
            // Ключ группы в JSON может быть unicode-экранирован (\u041a...), поэтому
            // наличие конкретной группы проверяет JsonScheduleParser, а здесь отсекаем
            // только пустой/не-объектный ответ.
            if (!isUsableResponse(raw)) {
                throw IllegalStateException("Для группы $group расписание не найдено")
            }
            cache?.write(group, raw)
            raw
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        /** Публичный AJAX-эндпоинт расписания iubip.ru (без шлюза). */
        const val ENDPOINT_URL =
            "https://www.iubip.ru/local/templates/univer/include/schedule/ajax/read-file-groups.php"

        private const val TIMEOUT_MS = 15_000

        /**
         * Ответ пригоден для кеша и парсера: это JSON-объект с данными группы,
         * а не пустой `[]`/`{}` или пустая строка.
         */
        fun isUsableResponse(raw: String): Boolean {
            val trimmed = raw.trim()
            return trimmed.startsWith("{") && trimmed != "{}"
        }
    }
}
