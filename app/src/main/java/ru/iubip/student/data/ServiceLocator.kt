package ru.iubip.student.data

import android.content.Context
import ru.iubip.student.data.source.DirectIubipScheduleSource
import ru.iubip.student.data.source.RawScheduleSource

/**
 * Простейший ручной DI-контейнер приложения.
 *
 * Без Hilt и лишних зависимостей: единственное место, где собирается граф объектов.
 */
object ServiceLocator {

    /**
     * Стартовая группа живого режима — реальная группа из каталога iubip.ru
     * (`do=groups`), для которой сайт отдаёт актуальное расписание.
     * Тестовая `К3И1(9)` остаётся только в локальном `res/raw` (RawScheduleSource.GROUP).
     */
    private const val DEFAULT_GROUP = "К2И1(11),К3И1(9)"

    @Volatile
    private var localRepository: ScheduleRepository? = null

    @Volatile
    private var remoteRepository: CachedScheduleRepository? = null

    @Volatile
    private var cacheStore: ScheduleCacheStore? = null

    @Volatile
    private var groupsRepository: GroupsRepository? = null

    @Volatile
    private var settingsStore: SettingsStore? = null

    @Volatile
    private var notificationScheduler: NotificationScheduler? = null

    /**
     * Переключатель источника расписания: `false` → локальные тестовые данные
     * [RawScheduleSource] из `res/raw`, `true` → живое расписание напрямую с iubip.ru
     * ([DirectIubipScheduleSource]) с локальным кешем — значение по умолчанию.
     * `false` оставляет локальные тестовые данные `res/raw` как запасной источник.
     * Флаг живёт только в памяти процесса: выбор группы НЕ сохраняется как настройка.
     */
    @Volatile
    var useRemote: Boolean = true

    /**
     * Группа по умолчанию на старте живого режима (напрямую с iubip.ru).
     * RemoteScheduleSource / RemoteGroupsRepository (шлюз) сохранены в проекте для
     * будущей серверной части, но в default-графе не используются.
     */
    const val START_GROUP: String = DEFAULT_GROUP

    fun cacheStore(context: Context): ScheduleCacheStore {
        return cacheStore ?: synchronized(this) {
            cacheStore ?: ScheduleCacheStore(context.applicationContext).also { cacheStore = it }
        }
    }

    /** Настройки — отдельные SharedPreferences `settings`, не кеш расписания. */
    fun settingsStore(context: Context): SettingsStore {
        return settingsStore ?: synchronized(this) {
            settingsStore ?: SettingsStore(context.applicationContext).also { settingsStore = it }
        }
    }

    /** Планировщик напоминаний (точные alarms + BroadcastReceiver). */
    fun notificationScheduler(context: Context): NotificationScheduler {
        return notificationScheduler ?: synchronized(this) {
            notificationScheduler ?: NotificationScheduler(context.applicationContext)
                .also { notificationScheduler = it }
        }
    }

    /**
     * Стартовая группа. По умолчанию — [START_GROUP] (реальная группа с сайта).
     * Если же в кеше есть сохранённое расписание другой группы, показываем его:
     * это НЕ сохранение пользовательского выбора как настройки, а восстановление
     * закэшированных данных, чтобы расписание работало без сети после перезапуска.
     */
    fun initialGroup(context: Context): String {
        val cachedGroup = cacheStore(context).lastCachedGroup()
        if (!cachedGroup.isNullOrBlank()) {
            useRemote = true
            return cachedGroup
        }
        return START_GROUP
    }

    /** Репозиторий расписания; создаётся лениво при первом обращении. */
    fun scheduleRepository(context: Context): ScheduleRepository {
        return if (useRemote) {
            cachedScheduleRepository(context)
        } else {
            localRepository ?: synchronized(this) {
                localRepository ?: DefaultScheduleRepository(
                    source = RawScheduleSource(context.applicationContext),
                ).also { localRepository = it }
            }
        }
    }

    /** Репозиторий с кешем и статусом актуальности (только при включённом remote). */
    fun cachedScheduleRepository(context: Context): CachedScheduleRepository {
        return remoteRepository ?: synchronized(this) {
            remoteRepository ?: CachedScheduleRepository(
                remote = DefaultScheduleRepository(
                    source = DirectIubipScheduleSource(cache = cacheStore(context)),
                ),
                cache = cacheStore(context),
            ).also { remoteRepository = it }
        }
    }

    /** Репозиторий списка групп напрямую с iubip.ru (`do=groups`). */
    fun groupsRepository(): GroupsRepository {
        return groupsRepository ?: synchronized(this) {
            groupsRepository ?: DirectGroupsRepository().also { groupsRepository = it }
        }
    }
}
