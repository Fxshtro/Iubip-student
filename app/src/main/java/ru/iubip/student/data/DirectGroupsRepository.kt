package ru.iubip.student.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import ru.iubip.student.data.source.DirectIubipScheduleSource
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Прямая загрузка списка академий и групп с сайта ИУБиП (без шлюза и без авторизации).
 *
 * `POST` на тот же эндпоинт с формой `do=groups` возвращает
 * `{ "<Академия>": { "<Группа>": 1, ... }, ... }`. Имена академий сохраняются,
 * имена групп триммятся, сортируются по русскому алфавиту и чистятся от пустых строк.
 *
 * Разбор вынесен в чистую функцию [parseAcademies], чтобы покрыть его unit-тестами
 * без Android и сети.
 */
class DirectGroupsRepository(
    private val json: Json = Json { ignoreUnknownKeys = true },
    private val endpointUrl: String = DirectIubipScheduleSource.ENDPOINT_URL,
) : GroupsRepository {

    override suspend fun academies(): Result<List<AcademyGroups>> = withContext(Dispatchers.IO) {
        runCatching {
            val connection = URL(endpointUrl).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                connection.outputStream.use { it.write("do=groups".toByteArray(Charsets.UTF_8)) }
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("iubip.ru вернул HTTP ${connection.responseCode}")
                }
                val raw = connection.inputStream.use { stream ->
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
                }
                parseAcademies(raw, json)
            } finally {
                connection.disconnect()
            }
        }
    }

    companion object {
        private const val TIMEOUT_MS = 15_000
        private val RUSSIAN_COLLATOR = java.text.Collator.getInstance(
            java.util.Locale.forLanguageTag("ru"),
        )

        /**
         * Чистый разбор JSON-ответа `do=groups` в модель [AcademyGroups].
         *
         * Сохраняет порядок академий из ответа, триммит имена, сортирует группы
         * по русскому алфавиту, отбрасывает пустые имена и академии без групп.
         * Некорректный JSON или пустой ответ → [IllegalArgumentException] /
         * [IllegalStateException].
         */
        fun parseAcademies(
            raw: String,
            json: Json = Json { ignoreUnknownKeys = true },
        ): List<AcademyGroups> {
            if (raw.isBlank()) throw IllegalStateException("iubip.ru вернул пустой ответ")
            val payload = json.decodeFromString<Map<String, Map<String, Int>>>(raw)
            return payload.mapNotNull { (academyName, groups) ->
                val name = academyName.trim()
                val sorted = groups.keys
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .sortedWith(RUSSIAN_COLLATOR)
                if (name.isEmpty() || sorted.isEmpty()) null else AcademyGroups(name, sorted)
            }
        }
    }
}
