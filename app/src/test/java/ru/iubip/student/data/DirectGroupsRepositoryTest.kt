package ru.iubip.student.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.iubip.student.data.source.DirectIubipScheduleSource

/** Тесты разбора ответа `do=groups` прямого источника iubip.ru. */
class DirectGroupsRepositoryTest {

    @Test
    fun `parseAcademies разбирает две академии и сортирует группы`() {
        val raw = """
            {
              "Академия гуманитарных технологий": {
                "ПД301": 1, "ПД101": 1, "  ПД201  ": 1, "  ": 1
              },
              "Академия права и государственной службы": {
                "ЮД201": 1, "ЮД101": 1
              }
            }
        """.trimIndent()

        val academies = DirectGroupsRepository.parseAcademies(raw)

        assertEquals(2, academies.size)
        assertEquals(
            AcademyGroups(
                "Академия гуманитарных технологий",
                listOf("ПД101", "ПД201", "ПД301"),
            ),
            academies[0],
        )
        assertEquals(
            AcademyGroups("Академия права и государственной службы", listOf("ЮД101", "ЮД201")),
            academies[1],
        )
    }

    @Test
    fun `parseAcademies отбрасывает пустые академии и триммит имена`() {
        val raw = """
            {
              "  Академия управления  ": { "ИДК103": 1, "   ": 1 },
              "Пустая академия": {},
              "  ": { "ПД101": 1 }
            }
        """.trimIndent()

        assertEquals(
            listOf(AcademyGroups("Академия управления", listOf("ИДК103"))),
            DirectGroupsRepository.parseAcademies(raw),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parseAcademies падает на некорректном JSON`() {
        DirectGroupsRepository.parseAcademies("{ не JSON")
    }

    @Test(expected = IllegalStateException::class)
    fun `parseAcademies падает на пустом ответе`() {
        DirectGroupsRepository.parseAcademies("  ")
    }

    @Test
    fun `Repository использует публичный эндпоинт и json по умолчанию`() {
        val repository = DirectGroupsRepository(
            json = Json { ignoreUnknownKeys = true },
            endpointUrl = DirectIubipScheduleSource.ENDPOINT_URL,
        )
        val asGroupsRepository: GroupsRepository = repository
        assertEquals(repository, asGroupsRepository)
        assertTrue(DirectIubipScheduleSource.ENDPOINT_URL.startsWith("https://www.iubip.ru/"))
        assertTrue(DirectIubipScheduleSource.ENDPOINT_URL.endsWith("read-file-groups.php"))
    }
}
