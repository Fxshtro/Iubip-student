package ru.iubip.student.ui.screens.settings

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import ru.iubip.student.R
import ru.iubip.student.data.NotificationChannels
import ru.iubip.student.data.SettingsStore
import ru.iubip.student.data.ThemeMode
import ru.iubip.student.ui.components.ContentColumn
import ru.iubip.student.ui.components.IconCircleButton
import ru.iubip.student.ui.components.ScreenHeader
import ru.iubip.student.ui.icons.PhosphorIcons
import ru.iubip.student.ui.theme.IubipAppTheme
import ru.iubip.student.ui.theme.IubipShapes
import ru.iubip.student.ui.theme.IubipTheme

/**
 * Третий экран приложения — настройки.
 *
 * Никаких других переключателей и кнопки «Сбросить»: только уведомления,
 * обновление при запуске и тема. Разрешение POST_NOTIFICATIONS запрашивается
 * ТОЛЬКО в момент включения переключателя; при отказе он возвращается в выкл.
 *
 * @param settingsStore хранилище настроек (из [ru.iubip.student.data.ServiceLocator])
 * @param windowWidthSizeClass класс ширины окна (адаптивность)
 * @param onRequestReschedule вызывается при изменении времени напоминания
 */
@Composable
fun SettingsScreen(
    settingsStore: SettingsStore,
    windowWidthSizeClass: WindowWidthSizeClass,
    modifier: Modifier = Modifier,
    onRequestReschedule: () -> Unit = {},
) {
    val settings by settingsStore.flow.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            settingsStore.setNotificationsEnabled(true)
            NotificationChannels.ensure(context)
            onRequestReschedule()
        } else {
            settingsStore.setNotificationsEnabled(false)
            scope.launch {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.settings_notification_permission_denied),
                )
            }
        }
    }

    val onToggleNotifications: (Boolean) -> Unit = { enable ->
        if (!enable) {
            settingsStore.setNotificationsEnabled(false)
            onRequestReschedule()
        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.canPostNotifications()
        ) {
            settingsStore.setNotificationsEnabled(true)
            NotificationChannels.ensure(context)
            onRequestReschedule()
        } else {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    SettingsContent(
        settings = settings,
        windowWidthSizeClass = windowWidthSizeClass,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
        onToggleNotifications = onToggleNotifications,
        onRemindMinutes = { minutes ->
            settingsStore.setRemindBeforeMinutes(minutes)
            onRequestReschedule()
        },
        onRefreshOnStart = settingsStore::setRefreshOnStart,
        onThemeMode = settingsStore::setThemeMode,
    )
}

/**
 * Без состояния: удобно для превью и тестов. Все строки и цвета — из ресурсов/темы.
 */
@Composable
internal fun SettingsContent(
    settings: SettingsStore.Settings,
    windowWidthSizeClass: WindowWidthSizeClass,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    onToggleNotifications: (Boolean) -> Unit = {},
    onRemindMinutes: (Int) -> Unit = {},
    onRefreshOnStart: (Boolean) -> Unit = {},
    onThemeMode: (ThemeMode) -> Unit = {},
) {
    ContentColumn(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            ScreenHeader(
                title = stringResource(R.string.screen_settings_title),
                compact = windowWidthSizeClass != WindowWidthSizeClass.Compact,
            )

            SettingsGroup(title = stringResource(R.string.settings_notifications_title)) {
                SwitchRow(
                    icon = PhosphorIcons.Regular.Bell,
                    title = stringResource(R.string.settings_notifications_enabled),
                    hint = stringResource(R.string.settings_notifications_hint),
                    checked = settings.notificationsEnabled,
                    onCheckedChange = onToggleNotifications,
                )
                ChoiceGroup(
                    label = stringResource(R.string.settings_remind_before),
                    hint = stringResource(R.string.settings_remind_before_hint),
                    enabled = settings.notificationsEnabled,
                ) {
                    SettingsStore.ALLOWED_REMIND_MINUTES.forEach { minutes ->
                        FilterChip(
                            selected = settings.remindBeforeMinutes == minutes,
                            onClick = { onRemindMinutes(minutes) },
                            enabled = settings.notificationsEnabled,
                            label = {
                                Text(
                                    text = stringResource(R.string.settings_remind_minutes, minutes),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }
            }

            SettingsGroup(title = stringResource(R.string.settings_update_title)) {
                SwitchRow(
                    icon = PhosphorIcons.Regular.Clock,
                    title = stringResource(R.string.settings_refresh_on_start),
                    hint = stringResource(R.string.settings_refresh_on_start_hint),
                    checked = settings.refreshOnStart,
                    onCheckedChange = onRefreshOnStart,
                )
            }

            SettingsGroup(title = stringResource(R.string.settings_theme_title)) {
                ChoiceGroup(
                    label = stringResource(R.string.settings_theme_mode),
                    hint = stringResource(R.string.settings_theme_hint),
                    enabled = true,
                ) {
                    val modes = listOf(
                        ThemeMode.SYSTEM to R.string.settings_theme_system,
                        ThemeMode.LIGHT to R.string.settings_theme_light,
                        ThemeMode.DARK to R.string.settings_theme_dark,
                    )
                    modes.forEach { (mode, labelRes) ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onThemeMode(mode) },
                            label = {
                                Text(
                                    text = stringResource(labelRes),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
        SnackbarHost(hostState = snackbarHostState)
    }
}

/** Проверка разрешения на уведомления (на Android 13+). */
private fun Context.canPostNotifications(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED

/** Карточка-секция настроек с заголовком и тонким разделителем. */
@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        )
        Surface(
            shape = IubipShapes.Card,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            modifier = Modifier.padding(horizontal = 20.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
                content()
            }
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = IubipTheme.colors.divider,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
        )
    }
}

/** Строка с иконкой, названием, пояснением и переключателем. */
@Composable
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    hint: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
        )
    }
}

/** Подпись + пояснение + ряд чипов (у времени напоминания или темы). */
@Composable
private fun ChoiceGroup(
    label: String,
    hint: String,
    enabled: Boolean,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp),
    ) {
        // Смещение на ширину иконки (24 dp) + зазора (12 dp) в SwitchRow:
        // подписи и чипы начинаются на той же горизонтали, что и текст строк с иконкой.
        Column(modifier = Modifier.padding(start = 36.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    }
}

// ------------------------------------------------------------------------- Превью

@Preview(name = "Настройки — светлая", showBackground = true, widthDp = 393, heightDp = 800)
@Composable
private fun SettingsLightPreview() {
    IubipAppTheme(themeMode = ThemeMode.LIGHT) {
        Surface(color = MaterialTheme.colorScheme.background) {
            SettingsContent(
                settings = SettingsStore.Settings(),
                windowWidthSizeClass = WindowWidthSizeClass.Compact,
                snackbarHostState = remember { SnackbarHostState() },
            )
        }
    }
}

@Preview(name = "Настройки — тёмная", showBackground = true, widthDp = 393, heightDp = 800)
@Composable
private fun SettingsDarkPreview() {
    IubipAppTheme(themeMode = ThemeMode.DARK) {
        Surface(color = MaterialTheme.colorScheme.background) {
            SettingsContent(
                settings = SettingsStore.Settings(),
                windowWidthSizeClass = WindowWidthSizeClass.Compact,
                snackbarHostState = remember { SnackbarHostState() },
            )
        }
    }
}
