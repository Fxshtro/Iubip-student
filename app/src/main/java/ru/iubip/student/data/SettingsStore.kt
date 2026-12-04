package ru.iubip.student.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Режим темы приложения.
 *
 * Лежит здесь же, в слое данных: настройка хранится в [SettingsStore], а enum
 * используется и хранилищем, и UI (`IubipAppTheme`). Так не появляется цикл
 * `data → ui → data`.
 */
enum class ThemeMode {
    /** Следовать системной настройке (по умолчанию). */
    SYSTEM,

    /** Всегда светлая. */
    LIGHT,

    /** Всегда тёмная. */
    DARK,
}

/**
 * Пользовательские настройки приложения.
 *
 * Отдельные SharedPreferences `settings` — НЕ смешиваются с `schedule_cache`
 * (там только технический кеш публичного расписания). Храним четыре поля:
 * уведомления, время напоминания, обновление при запуске и тему.
 *
 * StateFlow дублирует значения в памяти: Compose подписывается через
 * `collectAsState()`, запись проходит через `set...`-методы.
 */
class SettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _flow = MutableStateFlow(read())
    val flow: StateFlow<Settings> = _flow.asStateFlow()

    /** Синхронное чтение актуальных настроек (для ViewModel и планировщика). */
    fun get(): Settings = _flow.value

    fun setNotificationsEnabled(enabled: Boolean) = update { copy(notificationsEnabled = enabled) }

    fun setRemindBeforeMinutes(minutes: Int) {
        require(minutes in ALLOWED_REMIND_MINUTES) { "Unsupported remind-before value: $minutes" }
        update { copy(remindBeforeMinutes = minutes) }
    }

    fun setRefreshOnStart(enabled: Boolean) = update { copy(refreshOnStart = enabled) }

    fun setThemeMode(mode: ThemeMode) = update { copy(themeMode = mode) }

    private fun update(transform: Settings.() -> Settings) {
        val next = _flow.value.transform()
        prefs.edit()
            .putBoolean(KEY_NOTIFICATIONS, next.notificationsEnabled)
            .putInt(KEY_REMIND_BEFORE, next.remindBeforeMinutes)
            .putBoolean(KEY_REFRESH_ON_START, next.refreshOnStart)
            .putString(KEY_THEME_MODE, next.themeMode.name)
            .apply()
        _flow.value = next
    }

    private fun read(): Settings {
        val minutes = prefs.getInt(KEY_REMIND_BEFORE, DEFAULT_REMIND_BEFORE)
        return Settings(
            notificationsEnabled = prefs.getBoolean(KEY_NOTIFICATIONS, true),
            remindBeforeMinutes = if (minutes in ALLOWED_REMIND_MINUTES) {
                minutes
            } else {
                DEFAULT_REMIND_BEFORE
            },
            refreshOnStart = prefs.getBoolean(KEY_REFRESH_ON_START, true),
            themeMode = runCatching { ThemeMode.valueOf(prefs.getString(KEY_THEME_MODE, null) ?: "") }
                .getOrDefault(ThemeMode.SYSTEM),
        )
    }

    /** Снимок настроек; неизменяемый, нельзя подменить «наполовину». */
    data class Settings(
        val notificationsEnabled: Boolean = true,
        val remindBeforeMinutes: Int = DEFAULT_REMIND_BEFORE,
        val refreshOnStart: Boolean = true,
        val themeMode: ThemeMode = ThemeMode.SYSTEM,
    )

    companion object {
        private const val PREFS_NAME = "settings"
        private const val KEY_NOTIFICATIONS = "notifications_enabled"
        private const val KEY_REMIND_BEFORE = "remind_before_minutes"
        private const val KEY_REFRESH_ON_START = "refresh_on_start"
        private const val KEY_THEME_MODE = "theme_mode"

        const val DEFAULT_REMIND_BEFORE = 10
        val ALLOWED_REMIND_MINUTES = listOf(5, 10, 15, 20)
    }
}
