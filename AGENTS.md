# AGENTS.md — IubipApp

Android-приложение (студенческий проект ИУБиП). Экран «Расписание» по умолчанию ходит
напрямую на публичный HTTPS-эндпоинт iubip.ru (`POST …/read-file-groups.php`, без шлюза,
логина, пароля и cookie) и кэширует ответ для офлайн-просмотра; локальные тестовые данные
`res/raw` остаются как запасной источник. Экран «О себе» — на тестовых данных профиля;
оба оформлены в дизайне с акцентом #0F48AD.

> **Статус данных:** по умолчанию старт — живое расписание группы `К2И1(11),К3И1(9)`
> (`ServiceLocator.START_GROUP` / `R.string.schedule_group`), реально присутствующей в
> каталоге сайта. Стрелка вниз рядом с названием группы открывает лист выбора групп:
> список приходит напрямую с iubip.ru (`do=groups`, 4 академии, все 108 групп сайта),
> расписание (`do=schedule`) кэшируется и показывается без сети. Пустой ответ `[]`
> (у группы нет расписания) не считается успешным и не пишется в кеш. Шлюз и локальный IP
> для демо не требуются. Календарь выбора даты и листание неделями — СДЕЛАНО.
> Локальные тестовые данные `К3И1(9)` (2 недели, прошлая удалена намеренно) остаются
> в `res/raw` и доступны при `ServiceLocator.useRemote = false`.
> Профиль (`ProfileSample.kt`) — тестовые ФИО и поля, источником позже станет Moodle.
> **Выбор группы не сохраняется как настройка**; на диск пишется только кеш публичного
> расписания, чтобы оно работало офлайн.
> **Настройки** (уведомления, обновление, тема) хранятся отдельно — в SharedPreferences
> `settings` (см. раздел «Настройки и уведомления»).

> **Прямой доступ к iubip.ru (текущий default):** `DirectIubipScheduleSource` и
> `DirectGroupsRepository` работают с `https://www.iubip.ru/local/templates/univer/include/schedule/ajax/read-file-groups.php`
> через `HttpURLConnection` (`POST`, `Content-Type: application/x-www-form-urlencoded`,
> таймаут 15 с). `do=groups` → `{ "<Академия>": { "<Группа>": 1, … } }` (4 академии,
> 108 групп); `do=schedule&group=<URLEncoder.encode(group, "UTF-8")>` → JSON в формате
> `JsonScheduleParser`, работает для всех групп сайта, включая составные
> (`К3Ю1(9),К3Ю2(9)`). Ответ `[]`/`{}` отбрасывается (`isUsableResponse`), чтобы
> отсутствие пар не закрепилось в кеше; наличие конкретной группы проверяет `JsonScheduleParser`.
> Логин/пароль/cookie не нужны; CORS не применяется, т.к. это
> нативное приложение. `gateway/` и `BuildConfig.GATEWAY_BASE_URL` остаются в файлах,
> но отключены от default-пути (`RemoteScheduleSource`, `RemoteGroupsRepository`
> сохранены для будущей серверной части).

## Стек и версии

| Что | Версия / значение |
|---|---|
| Язык | Kotlin 2.1.0 |
| UI | Jetpack Compose (Material 3), Compose BOM 2025.02.00 |
| Навигация | Navigation Compose 2.8.7 |
| ViewModel | `androidx.lifecycle:lifecycle-viewmodel-compose` 2.8.7 |
| Тесты ViewModel | kotlinx-coroutines-test 1.9.0 (`testImplementation`, подмена `Dispatchers.Main`) |
| Сериализация | kotlinx.serialization (plugin `org.jetbrains.kotlin.plugin.serialization`), `kotlinx-serialization-json` 1.8.0 |
| Android Gradle Plugin | 8.9.1 |
| Gradle | 8.14.3 (wrapper, `distributionType=bin`) |
| JDK / JVM target | JDK 21 для сборки, `jvmTarget = 17` |
| compileSdk / targetSdk | 36 / 36 |
| minSdk | 26 |
| Пакет / applicationId / namespace | `ru.iubip.student` |
| rootProject.name | `IubipApp` |

## Структура каталогов

```
.
├── AGENTS.md
├── DEMO.md                    # короткая инструкция по запуску демо (APK, что показать, офлайн)
├── gateway/                   # Node.js-шлюз iubip.ru (без зависимостей, только http+fetch)
│   ├── server.js              # GET /api/groups (DBF + кэш + таймер + локальный fallback) и /api/schedule?group=..., CORS *, PORT
│   ├── schedule.DBF           # реальная копия DBF института (3,6 МБ) для офлайн-fallback
│   ├── package.json           # без зависимостей, Node.js 18+
│   └── README.md              # запуск, DBF-источник + локальный fallback, интервал, env, endpoints
├── settings.gradle.kts        # rootProject.name = "IubipApp", модуль :app
├── build.gradle.kts           # плагины объявлены с apply false (в т.ч. kotlin.serialization)
├── gradle/libs.versions.toml  # единый источник версий (version catalog)
├── gradle.properties          # AndroidX, nonTransitiveRClass, jvmargs
├── gradlew / gradlew.bat
├── local.properties           # sdk.dir — НЕ коммитится (.gitignore)
└── app/
    ├── build.gradle.kts       # android { }, compileOptions, kotlinOptions, Compose, зависимости
    ├── proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml            # одна Activity: .MainActivity (launcher)
        ├── java/ru/iubip/student/
        │   ├── MainActivity.kt            # ComponentActivity + enableEdgeToEdge + IubipApp()
        │   ├── navigation/
        │   │   └── BottomDestination.kt   # Routes ("schedule", "profile", "settings") + enum: SCHEDULE, SETTINGS (профиль скрыт для демо)
        │   ├── data/                      # слой данных (экран его не знает)
        │   │   ├── ScheduleRepository.kt          # interface: schedule(group) + table(group)
        │   │   ├── DefaultScheduleRepository.kt   # источник → JSON → парсер
        │   │   ├── CachedScheduleRepository.kt    # кеш → сеть, статус Fresh/Stale/Waiting
        │   │   ├── ScheduleCacheStore.kt          # SharedPreferences: сырой JSON + время + группа
        │   │   ├── GroupsRepository.kt            # interface + RemoteGroupsRepository (шлюз, не default)
        │   │   ├── DirectGroupsRepository.kt      # default: POST do=groups напрямую на iubip.ru
        │   │   ├── CalendarAvailability.kt        # доступность дат для календаря (чистые функции)
        │   │   ├── BellSchedule.kt                # ТАБЛИЦА ЗВОНОКОВ (единственное место)
        │   │   ├── ServiceLocator.kt              # ручной DI: репозиторий по Context
        │   │   ├── SettingsStore.kt               # SharedPreferences settings: 4 настройки + ThemeMode
        │   │   ├── NotificationScheduler.kt       # AlarmManager + чистые функции remindersFor()
        │   │   └── ClassReminderReceiver.kt       # BroadcastReceiver + канал class_reminders
        │   │   ├── model/Schedule.kt              # data class Day, data class ClassPair
        │   │   └── source/
        │   │       ├── ScheduleSource.kt          # fun interface: строку JSON → suspend load(group)
        │   │       ├── RawScheduleSource.kt       # реализация: чтение res/raw
        │   │       ├── DirectIubipScheduleSource.kt # default: POST do=schedule на iubip.ru, сохраняет кеш
        │   │       ├── RemoteScheduleSource.kt    # шлюз (BuildConfig.GATEWAY_BASE_URL), не default
        │   │       ├── WeekSchedule.kt            # неделя: группа + понедельник + 7 дней
        │   │       ├── ScheduleTable.kt           # ВСЕ недели группы (таблица, dates/dayFor)
        │   │       └── JsonScheduleParser.kt      # разбор ответа сайта: parse(одна) / parseAll(все)
        │   └── ui/
        │       ├── components/
        │       │   ├── ScreenHeader.kt            # ScreenHeader (заголовок+подпись+слот action), MetaRow
        │       │   ├── IconCircleButton.kt        # круглая иконка-кнопка 48 dp без ряби (шапка, панели)
        │       │   ├── IubipBottomBar.kt          # нижняя панель: без заливки, разделитель, таблетка
        │       │   ├── ProfileAvatarPlaceholder.kt # круг-аватарка с силуэтом-заглушкой
        │       │   └── ProfileFieldRow.kt         # ProfileFieldRow, ProfileFieldsCard
        │       ├── icons/
        │       │   └── PhosphorIcons.kt           # ImageVector-иконки Phosphor (thin/regular/fill)
        │       ├── screens/
        │       │   ├── settings/
        │       │   │   └── SettingsScreen.kt      # третий экран: уведомления/обновление/тема
        │       │   ├── profile/
        │       │   │   ├── ProfileScreen.kt       # экран «О себе» + @Preview
        │       │   │   └── ProfileSample.kt       # Profile + тестовые данные SampleProfile
        │       │   └── schedule/
        │       │       ├── ScheduleScreen.kt      # ScheduleScreen + ScheduleContent (шапка+кнопка календаря, лента, список, лист)
        │       │       ├── ScheduleViewModel.kt   # ScheduleUiState (StateFlow): таблица, неделя, дата; load/selectGroup/selectDate/goToWeek/onUserSwipe*
        │       │       ├── GroupPickerSheet.kt    # лист выбора группы с поиском (триггер — стрелка в шапке)
        │       │       ├── FreshnessIndicator.kt  # индикатор Fresh/Stale/Waiting + диалог объяснения
        │       │       ├── WeekDayStrip.kt        # лента недели Пн..Вс на HorizontalPager, одна страница = неделя
        │       │       ├── PairCard.kt            # карточка пары + formatRange()
        │       │       ├── PairStatus.kt          # прошедшая/идущая/будущая пара (чистая функция)
        │       │       └── calendar/              # лист календаря
        │       │           ├── CalendarSheet.kt        # CalendarSheetContent (заголовок, стрелки, пейджер месяцев)
        │       │           ├── CalendarComponents.kt   # MonthArrowButton, MonthWeekdayHeader, DayCell, WeekRow, легенда
        │       │           ├── CalendarDays.kt         # подписи дней недели и описание даты для диктора
        │       │           └── CalendarModel.kt        # CalendarScreenModel/CalendarPage, месяцы и ячейки (без Compose)
        │       └── theme/                         # Color.kt, Theme.kt, Type.kt, Shape.kt
        ├── test/java/ru/iubip/student/          # JUnit4 unit-тесты (без Android)
        │   ├── data/CalendarAvailabilityTest.kt       # состояния дат, границы ноября 2026
        │   ├── data/DirectGroupsRepositoryTest.kt     # разбор do=groups (2 академии, сортировка, ошибки)
        │   ├── data/DefaultScheduleRepositoryTest.kt  # table() и schedule() на тестовом файле
        │   ├── data/source/JsonScheduleParserTest.kt  # разбор всех недель, неполные данные
        │   ├── data/source/DirectIubipScheduleSourceTest.kt # конфигурация POST-источника
        │   └── ui/screens/schedule/ScheduleViewModelTest.kt # неделя/дата в VM: выбор, свайп, границы + selectGroup
        └── res/
            ├── raw/schedule_k3i1_9.json   # тестовое расписание К3И1(9): ДВЕ недели, формат сайта
            ├── values/strings.xml         # ВСЕ строки интерфейса (ru)
            ├── values/colors.xml          # цвет фона иконки лаунчера (#0F48AD)
            ├── values/themes.xml          # Theme.IubipApp (parent android:Theme.Material.Light.NoActionBar)
            ├── values-night/themes.xml    # тёмный вариант темы окна
            ├── drawable/ic_launcher_foreground.xml
            ├── drawable/ic_phosphor_*.xml # иконки Phosphor + caret-left/right/down, x (календарь)
            └── mipmap-anydpi-v26/ic_launcher.xml   # adaptive icon
```

## Слой данных

- **Модели.** `Day(date: LocalDate, pairs: List<ClassPair>)` и
  `ClassPair(subject, type, teacher, room, slot, start: LocalTime, end: LocalTime)`.
  Тип занятия — **строка** (`«лек.»`, `«пр.»`), не enum: новые типы не требуют правок кода.
  Время начала/конца уже посчитано по таблице звонков — экран форматирует только `HH:mm`.
- **Таблица звонков** — `object BellSchedule` (`data/BellSchedule.kt`), единственное место
  с расписанием звонков. `BellSchedule.bellFor(slot)` / `BellSchedule.bells`:
  1) 08:20–09:50, 2) 10:00–11:30, 3) 11:40–13:10, 4) 13:30–15:00, 5) 15:10–16:40,
  6) 17:00–18:30, 7) 18:40–20:10, 8) 20:20–21:50 — официальная таблица из файла
  расписания института (никаких «ориентировочных» времён).
- **Адрес данных по умолчанию** — `DirectIubipScheduleSource.ENDPOINT_URL` =
  `https://www.iubip.ru/local/templates/univer/include/schedule/ajax/read-file-groups.php`.
  `ServiceLocator` по умолчанию (`useRemote = true`) собирает `DirectIubipScheduleSource`
  + `DirectGroupsRepository` + `CachedScheduleRepository` + `ScheduleCacheStore`.
  `gateway/` и `buildConfigField("String", "GATEWAY_BASE_URL", …)` в `app/build.gradle.kts`
  (`buildFeatures.buildConfig = true`) оставлены в файлах, но не используются default-путем:
  `RemoteScheduleSource` / `RemoteGroupsRepository` сохранены на будущее. Никаких IP/Wi-Fi
  к ноутбуку для демо не требуется — нужен только интернет на телефоне (или кеш офлайн).
- **Источник за интерфейсом.** `interface ScheduleRepository`:
  `suspend fun schedule(group): Result<WeekSchedule>` — ОДНА неделя (её использует старый экран);
  `suspend fun table(group): Result<ScheduleTable>` — ВСЕ выложенные недели (источник для календаря).
  Экран и ViewModel видят только его. Реализация `DefaultScheduleRepository(source: ScheduleSource)`
  берёт строку JSON из `ScheduleSource` и отдаёт в `JsonScheduleParser.parse` / `.parseAll`.
  `RawScheduleSource` читает `res/raw/schedule_k3i1_9.json` (IO-диспатчер, `readBytes`).
  Для сети: новый класс `ScheduleSource` + передать его в `DefaultScheduleRepository` в `ServiceLocator`.
- **DI без Hilt.** `object ServiceLocator.scheduleRepository(context)` — единственное место
  сборки графа; ViewModel создаётся `ScheduleViewModel.factory(context, group)` через `viewModelFactory`.
- **Модель «все недели» — `ScheduleTable`** (`data/source/ScheduleTable.kt`):
  `ScheduleTable(group, weeks: List<WeekSchedule>)` — упорядоченные по дате начала недели без дублей дат.
  Методы: `dates()` (все даты по порядку), `dayFor(date)`, `hasDate(date)`, `firstDate`, `lastDate`,
  `ScheduleTable.of(group, weeks)` (сортировка + склейка дублей), `ScheduleTable.empty(group)`.
  `WeekSchedule` не менялся по смыслу, добавлены `dayFor(date)`, `hasDate(date)`, `end` (воскресенье).
- **Разбор — `JsonScheduleParser`**: `parse(raw, group): WeekSchedule` — первая неделя таблицы
  (совместимость со старым экраном); `parseAll(raw, group): ScheduleTable` — ВСЕ недели.
  Группа в ответе — массив, элементы которого разбираются **по типу**, а не по позиции:
  строковый период группы (необязателен) и объект «номер недели». Поэтому ответ без периода
  тоже читается. Порядок недель в JSON произвольный — сортируются по дате начала.
  Неделя без восстановимой даты начала **пропускается**, остальные читаются нормально.
  Дата начала берётся по очереди: `per` недели → первый разборчивый элемент `days[]`
  («02 ноября 2026 г.», «Сегодня» пропускается) → период группы → `DATE` любой пары.
  Пары собираются обходом дерева дня, а не фиксированной глубины (`pairsOf`):
  `{ "<день>": { "<пара>": [ {...} ] } }` и лишняя обёртка над массивом одинаково работают.
  Все значения полей **триммятся** (сайт отдаёт строки с хвостовыми пробелами);
  `DATE` разбирается и без ведущего нуля (`3-11-2026`). Некорректный JSON / нет группы → `IllegalArgumentException`.
- **Структура `res/raw/schedule_k3i1_9.json`** — копия формата ответа сайта `/sched_js`:
  `{ "<ГРУППА>": [ "<период dd.MM.yyyy - dd.MM.yyyy>", { "<№ недели>": [ {per, today, days[]},
  { "<день 1..7>": { "<номер пары>": [ { GROUP, DAY, LES, AUD, WEEK, SUBG, POST, NAME, SUBJECT,
  SUBJ_TYPE, DATE, CAFEDRA, THEME, ID, COURSE, FACULTY, FORMOBUCH, deleted } ] } } ] } ] }`.
  Значения — строки (часто с пробелами). Пустой день = отсутствие ключа дня (пример: воскресенье).
  `LES` вне таблицы звонков пропускается из времени, но пара не теряется (время 00:00).
- **Состав `res/raw` сейчас:** ДВЕ недели группы К3И1(9) — №45 (`02.11.2026 – 08.11.2026`)
  и №46 (`09.11.2026 – 15.11.2026`), период группы в заголовке `02.11.2026 - 15.11.2026`.
  Каждая неделя: Пн–Сб по 2–4 пары, воскресенье пустое (ключа дня `7` нет).
  **тестовые данные содержат 2 недели, прошлая удалена намеренно** — поэтому 01.11.2026
  и всё до 02.11 в календаре недоступны (имитация «прошлую неделю удалили»), а с 16.11 —
  недоступны как «ещё не выложено». Предметы/преподаватели/аудитории вымышленные, формат значений
  повторяет сайт (хвостовые пробелы в полях).
- **Доступность дат для календаря — `object CalendarAvailability`** (`data/CalendarAvailability.kt`),
  чистые функции без Android (покрыты unit-тестами):
  - `stateFor(date, table): DayAvailability` — состояние одной даты;
  - `availability(table, month: YearMonth)` и перегрузка `availability(table, month: Int, year: Int)` →
    `MonthAvailability(month, states: Map<LocalDate, DayAvailability>)`, в `states` ровно все дни месяца;
    у `MonthAvailability` есть `stateFor(date)` (дата вне месяца → `UNAVAILABLE`) и `belongsToMonth(date)`;
  - `isSelectable(date, table)`, `availableDates(table)`.
  Состояния (`enum DayAvailability`), правило одно на весь календарь:
  - `AVAILABLE` — дата есть в `ScheduleTable` и в этот день есть хотя бы одна пара;
  - `AVAILABLE_EMPTY` — дата есть в таблице, но пар нет (воскресенье, выходной);
  - `UNAVAILABLE` — даты нет в таблице вообще: неделя удалена или ещё не выложена,
    включая даты до `firstDate` и после `lastDate`, и «дырки» между неделями
    (недостающие недели не заполняются пустыми днями).
  `isSelectable` = `AVAILABLE` или `AVAILABLE_EMPTY` — `UNAVAILABLE` не выбираются.
  «Монолитной серой» заливкой UI-календарь рисует именно `UNAVAILABLE`; `AVAILABLE_EMPTY`
  показывается как доступный день с пустым расписанием («Пар нет»).
- **Тесты.** `app/src/test/java/...`, JUnit4 (`junit:junit:4.13.2` из version catalog), без Android
  и Robolectric: `./gradlew testDebugUnitTest` (**52 теста**: 43 исходных + 9 новых
  (DirectGroupsRepositoryTest, DirectIubipScheduleSourceTest)).
  `ScheduleViewModelTest` — единственный, что зависит от `viewModelScope`: там подменяется
  `Dispatchers.Main` через `kotlinx-coroutines-test` (testImplementation, см. version catalog)
  и в ViewModel подаётся `initialState` с уже загруженной таблицей. Тесты разбора читают настоящий файл
  `src/main/res/raw/schedule_k3i1_9.json` по относительному пути — файл должен оставаться
  в формате сайта, иначе упадут и тесты.

## Экран «Расписание»

- Шапка: группа **К2И1(11),К3И1(9)** на старте (`R.string.schedule_group`), после выбора — выбранная
  группа с сайта; **название + стрелка вниз — кликабельная область, тап открывает лист выбора
  группы** (Phosphor `CaretDown` regular, 20 dp в портрете / 16 dp в compact,
  `contentDescription` `R.string.cd_select_group`). Справа в той же строке — индикатор
  актуальности и кнопка календаря
  (Phosphor `CalendarDots` regular, 24 dp, `onSurfaceVariant`,
  `contentDescription` `R.string.cd_open_calendar`, клик без ряби). Ниже подпись дня
  («Сегодня, Пятница, 06 ноября» / «Вторник, 03 ноября»).
- Лента дней — **одна неделя Пн–Вс** (`WeekDayStrip` на `HorizontalPager`, страница = неделя),
  активный день — таблетка `IubipTheme.colors.accentPill`, точка под числом — «сегодня».
  Старт: неделя, где идёт сегодня; дата — сегодня (или понедельник, если сегодня нет в данных).
- Кнопка календаря скрыта, пока данных нет (загрузка/ошибка).
- Список карточек `PairCard` в порядке номеров: время «08:20–09:50» и справа «1-я пара»
  второстепенным; строка «тип + предмет» (тип серым, предмет полужирным); преподаватель
  (`Icons.Outlined.Person`) и аудитория (`Icons.Outlined.MeetingRoom`) с мелкими иконками.
- Пустой день — иконка календаря + «Пар нет» по центру (`EmptyDay`).
- Выбранная дата, которой нет в выложенном расписании (возможно на старте, если данные
  начинаются с будущей недели) — нейтральное «Расписание на эту дату не выложено».
- Состояния: загрузка (progress), ошибка («Не удалось загрузить расписание» + «Повторить»).

## Календарь и недели

### Один источник истины (правило, обязательное)
Какая неделя активна и какой день выбран — знает **только `ScheduleViewModel`**
(`ScheduleUiState.weekIndex` + `selectedDate`). Лента дней и календарь — «глупые»:
показывают состояние и сообщают ОДНО действие пользователя.

- Лента (`WeekDayStrip`) сообщает только завершённый жест: `onUserSwipeNext` /
  `onUserSwipePrevious`, когда `pagerState.settledPage` отличается от последней
  известной страницы и `!isScrollInProgress`. Промежуточные кадры и программную
  прокрутку лента НЕ озвучивает (никакой обратной синхронизации из `snapshotFlow`
  и никакого `onWeekChange(index)`).
- Календарь сообщает только `onDateSelected(date)` (выбор даты) или закрытие.
- Синхронизация пейджера из состояния — односторонняя: `LaunchedEffect(weekIndex)` →
  `animateScrollToPage`. Она ничего не отправляет в ViewModel.
- `rememberPagerState(initialPage = weekIndex)` не реагирует на смену `weekIndex` при
  совпадении identity, поэтому лента обёрнута в `key(weeks.first().start)` и создаётся
  только под уже загруженные недели.

Методы ViewModel:
| Метод | Кто зовёт | Что делает |
|---|---|---|
| `selectDate(date)` | тап по дню в ленте, выбор в календаре | `weekIndex` по дате + `selectedDate = date` (недоступную дату игнорирует) |
| `goToWeek(index)` | программный переход | меняет неделю, сохраняет дату, если она в новой неделе, иначе сегодня/понедельник |
| `onUserSwipeToWeek(index)`, `onUserSwipeNext()` / `onUserSwipePrevious()` | только жест ленты | неделя + СБРОС дня: сегодня, если оно в неделе, иначе понедельник; за границей — no-op |
| `load()` | init / «Повторить» | `repository.table(group)`; неделя — где сегодня, иначе ближайшая опубликованная |

### Листание неделями
- Лента — `HorizontalPager` в `compose foundation` (зависимостей не добавляли),
  `beyondViewportPageCount = 1`. Страницы — только `ScheduleTable.weeks`: свайп за
  край данных не уводит (границы пейджера), «пустых недель» нет.
- Внутри недели свободной прокрутки нет: 7 ячеек делят ширину поровну (даже при
  крупном системном шрифте не уезжают за край).
- Одна прокрутка свайпом = ровно одна неделя.

### Лист календаря (`calendar/`)
- `ModalBottomSheet` (`skipPartiallyExpanded = true`, `IubipShapes.Panel`,
  `containerColor = surface`), внутри — `CalendarSheetContent`.
- Заголовок листа «Выберите дату» + крестик (`IconCircleButton`). Строка месяца
  «‹ Ноябрь 2026 ›»: стрелки `MonthArrowButton` (круг 40 dp в зоне 48 dp, без ряби);
  на первом/последнем месяце стрелка выключена (`semantics { disabled() }`).
- Сетка: подписи «Пн Вт Ср Чт Пт Сб Вс» (`labelMedium`, `onSurfaceVariant`), неделя —
  одна строка. Высота строки 42 dp, круг дня 34 dp — лист помещается на экран без прокрутки.
- Состояния дня (из `CalendarAvailability.stateFor`):
  - `AVAILABLE` — обычная цифра `onSurface`, нажимается;
  - `AVAILABLE_EMPTY` — обычная цифра с прозрачностью 0.75, нажимается;
  - `UNAVAILABLE` — монолитная серая плашка `surfaceVariant` (тёмная тема — `#232A33`),
    цифра `onSurfaceVariant` с прозрачностью 0.6, НЕ нажимается;
  - выбранная дата — круг `primary`, цифра `onPrimary`; «сегодня» — тонкая (1 dp)
    обводка `primary` (выбранный день обводки не имеет).
  - дни соседних месяцев (хвост недели) — обычная цифра с прозрачностью 0.5, не нажимаются.
- **Месяц показан целиком, только месяцы с данными.** Кадр месяца: от понедельника
  недели с 1-м числом до воскресенья недели с последним числом. Даты вне месяца — серая
  плашка (в сетке нет пустых клеток, неделя всегда — одна строка). Месяцы календаря =
  от месяца первой выложенной недели до месяца последней, отфильтрованные по пересечению
  с выложенными неделями, по порядку учебного года (сентябрь → август). Перелистывание
  месяца внутри листа — свайп по сетке или стрелки, последний месяц с данными не листается дальше.
- Под сеткой — легенда «Серым — расписания нет».
- Доступность: у дня `contentDescription` вида «среда, 11 ноября», «…, пар нет»,
  «…, расписания нет», «…, другой месяц»; у стрелок — «Предыдущий/Следующий месяц»,
  у крестика — «Закрыть календарь». Подписи дней берутся из `CalendarPage.inMonth`,
  чтобы на странице соседнего месяца не было двух одинаковых «11 ноября»
  (`CalendarDays.description(date, label)`).
- Выбор даты: лист монтирует своё `rememberSaveable`-состояние (`show()`), поэтому
  выбранная дата применяется к экрану **после** `sheetState.hide()` (в экране —
  `closeCalendar(selected)`), а не до него.
- В исходном `Hidden`-состоянии `ModalBottomSheet` всё равно рисует пустой каркас поверх
  контента — поэтому лист монтируется только при `currentValue/targetValue != Hidden`.

### Новые строки (`strings.xml`)
`cd_open_calendar` («Открыть календарь»), `calendar_title` («Выберите дату»),
`calendar_legend_unavailable` («Серым — расписания нет»), `cd_calendar_previous_month`,
`cd_calendar_next_month`, `cd_calendar_close`, `cd_day_cell` («%1$s»),
`cd_day_cell_unavailable` («%1$s, расписания нет»), `cd_day_cell_empty` («%1$s, пар нет»),
`cd_day_cell_other_month` («%1$s, другой месяц»), `cd_week_swipe` («Свайп влево или вправо — соседняя неделя»),
`schedule_not_published` («Расписание на эту дату не выложено»),
`schedule_not_published_hint`, `schedule_no_data` («Расписание ещё не выложено»).

### `ScreenHeader` — слот действия и выбор группы
`ScreenHeader(title, modifier, subtitle, maxSubtitleLines, action: (@Composable () -> Unit)? = null,
compact, inlineSubtitle, topGap, onTitleClick, titleIcon, titleIconContentDescription)`.
Если `action != null`, заголовок и действие стоят в одной `Row` (заголовок `weight(1f)`,
обрезается многоточием, действие прижато вправо). Без `action` шапка выглядит как раньше —
профиль (`ProfileScreen`) не менялся. Правило: действия в шапке — только через этот слот,
внутри `action` использовать `IconCircleButton` (48 dp зона, 24 dp иконка, без ряби).
**Выбор группы:** `onTitleClick` + `titleIcon` делают название со стрелкой единой
кликабельной областью; клик не перекрывает слот `action` (индикатор и календарь остаются).
В `compact` (горизонталь) иконка 16 dp, адаптивность не ломается.

## Дизайн-токены

- **Акцент вуза — `#0F48AD`** (`BrandBlue`, снят с iubip.ru) = `primary` светлой схемы;
  в тёмной схеме `primary` = `#8FB0F0` (для контраста на тёмном фоне).
- Фон светлой темы `#F7F8FA`, поверхности (карточки) `#FFFFFF`; тёмная тема:
  фон `#101318`, карточки `#1A1E25`. Вторичный текст — `onSurfaceVariant` (`#6B7280` / `#9AA3B0`).
- Все цвета — в `ui/theme/Color.kt`, схемы — в `Theme.kt` (`lightColorScheme`/`darkColorScheme`,
  `surfaceTint = Transparent`). Доп. токены `IubipTheme.colors` (`accentPill`, `divider`) через
  `LocalIubipColors`; `accentPill` = primary с прозрачностью 12% (`AccentPillLight`).
  Дополнительно: `statusOk` / `statusWarning` (зелёный/жёлтый индикаторы кеша, токены в `Color.kt`).
- Скругления — `ui/theme/Shape.kt`: `IubipShapes.Card` 18 dp, `Panel` 20 dp,
  `Small` 12 dp, `Pill` (percent 50 — кнопки/индикаторы в полную высоту).
- Типографика — `Type.kt`: заголовок экрана `headlineLarge` 28 sp SemiBold, группа
  `headlineMedium` 26 sp, предмет `titleLarge` 17 sp SemiBold, время `titleSmall` 15 sp,
  вторичный текст `bodySmall` 13 sp. Жирный только у заголовка и предмета.
- Иконки контурные (`Icons.Outlined.*`), тени не используются, градиентов нет.
- Локаль форматирования дат фиксирована `ru` (`dayDateFormat`), интерфейс следует
  системной теме (`isSystemInDarkTheme()`).

## Принятые решения

- **Навигация через Navigation Compose.** `NavHost` с `startDestination = "schedule"`,
  маршруты в `object Routes`. Переключение вкладок: `popUpTo(startDestination) { saveState = true }`
  + `launchSingleTop = true` + `restoreState = true`. Пункты панели — `enum class BottomDestination`.
- **Нижняя панель** — собственный `IubipBottomBar` (не `NavigationBar`): фон = фон приложения,
  тонкий `HorizontalDivider` сверху. Раскладка пункта вертикальная: иконка 22 dp сверху,
  подпись `labelSmall` под ней. Активный пункт — таблетка `accentPill` вокруг И КОЛОНКИ
  «иконка + подпись» целиком, внутри неё всё в `primary`, текст SemiBold.
  Неактивный — `onSurfaceVariant`, иконка thin, подпись Normal. Высота 64 dp.
- **Без квадратной ряби Material при нажатии.** Пункт панели кликается через
  `clickable(interactionSource = null, indication = null, role = Role.Tab)` +
  `semantics { selected = ... }`, а визуальное выделение даёт только собственная
  таблетка активного пункта. Не заменять обратно на `selectable`/`NavigationBarItem` —
  вернётся прямоугольная подсветка вокруг кнопки.
- **Иконки панели — свои Phosphor, не Material.** `BottomDestination.icon` (thin) для
  неактивного состояния и `iconSelected` (fill) для активного. Расписание —
  `CalendarDots` (календарь с точками), профиль — `UserCircle` (персона в круге),
  настройки — `Gear` (шестерёнка), как в референсе интерфейса. Порядок пунктов:
  `SCHEDULE, SETTINGS` — `PROFILE` убран из `BottomDestination` и из NavHost для демо,
  но `Routes.PROFILE` и файлы профиля остаются в проекте. Material Icons в проекте
  больше не используются.
- **Клики без стандартной ряби.** И в панели, и в чипах дней недели используется
  `clickable(interactionSource = null, indication = null)`: Android не должен рисовать
  прямоугольный отклик нажатия поверх наших скруглённых плашек.
- **JVM target 17.** `compileOptions { source/targetCompatibility = VERSION_17 }` и
  `kotlinOptions { jvmTarget = "17" }`. Без этого сборка падает с
  «Inconsistent JVM-target compatibility» (JDK 21 компилирует в 21, а AGP ждёт 17).
- **Строки в resources.** Весь пользовательский текст — в `res/values/strings.xml`
  (русский), в коде берётся через `stringResource(R.string...)`. Хардкода русского текста
  в Kotlin нет.
- **Версии в version catalog.** Все зависимости и плагины — в `gradle/libs.versions.toml`,
  не хардкодятся в `build.gradle.kts`.

## Правила вёрстки (обязательно для всех агентов)

Эти правила появились потому, что два агента, работавшие параллельно, разошлись в мелочах
(радиусы, обводки, заглушки, дубликаты экранов). Нарушение = задача не принята.

### 1. Цвета — только из темы
- Любой цвет берётся из `MaterialTheme.colorScheme.*`. HEX-код в файлах экранов и компонентов запрещён.
- `#0F48AD` (фирменный синий вуза) живёт ТОЛЬКО в `ui/theme/Color.kt` как `primary` светлой схемы.
  В тёмной схеме `primary` — `#8FB0F0`. Смысл: один акцент, ничего больше не «синее».
- Фон экрана — `background` (`#F7F8FA` светлая / `#101318` тёмная), карточки — `surface`.
  Не смешивать: если фон и карточка одинаковые, карточка исчезает.
- Второстепенный текст — `onSurfaceVariant`. Подписи полей и меты (время, преподаватель) — им.
- Акцент (`primary`) использовать скупо: активная вкладка, сегодняшний день, ссылки. Не красить им заголовки.

### 2. Скругления — через `IubipShapes`
- Только `IubipShapes.Card` (18 dp), `IubipShapes.Panel` (20 dp), `IubipShapes.Pill` (полностью круглое).
- Локальный `RoundedCornerShape(...)` в файлах экранов/компонентов запрещён. Если нужного размера нет —
  добавить токен в `ui/theme/Shape.kt` и описать его здесь.

### 3. Типографика — через `MaterialTheme.typography`
- Заголовок экрана — `headlineMedium` (28 sp, SemiBold) через `ScreenHeader`.
- Основной текст/значение — `bodyLarge`; мелкий текст и меты — `bodySmall`/`labelMedium`.
- Жирность вручную (`FontWeight.Bold`) в экранах не задавать — она уже в токенах типов.

### 4. Отступы
- Горизонтальный отступ экрана — 20 dp. Расстояние между карточками — 12 dp. Внутренний паддинг карточки — 16–20 dp.
- Не использовать «на глаз» 14 dp / 18 dp / 22 dp — только 4, 8, 12, 16, 20, 24, 32.

### 5. Компоненты не дублировать
Перед созданием нового компонента проверить `ui/components/`:
- `ScreenHeader` — заголовок экрана с подписью и необязательным слотом `action` справа;
- `IconCircleButton` — круглая иконка-кнопка 48 dp без ряби (действия в шапке, стрелки);
- `MetaRow` — строка «иконка + текст» (преподаватель, аудитория);
- `IubipBottomBar` — нижняя панель;
- `ProfileAvatarPlaceholder` — круглая аватарка-заглушка;
- `ProfileFieldRow`, `ProfileFieldsCard` — строки и карточка полей профиля.

Если нужного нет — создать и вписать сюда. Если похожий есть — расширить существующий.

### 6. Экраны — по одному файлу в своём пакете
- `ui/screens/schedule/`, `ui/screens/profile/` и `ui/screens/settings/`. Никаких «заглушек в общем файле»,
  никаких фасадов вида `SomethingCompat.kt` для обхода ошибок импорта — менять импорт в `MainActivity`.
- Имя функции экрана должно быть уникальным в проекте (`ScheduleScreen`, `ProfileScreen`).

### 7. Иконки
- Новая иконка: только Phosphor (SVG из `phosphor-icons/core` → VectorDrawable + `ImageVector`),
  без внешних библиотек иконок. Размер 24 dp, цвет через `tint` (`onSurfaceVariant` или `primary`).
- Material Icons — не добавлять.

### 8. Тем, кто пишет экран, запрещено
- Трогать `ui/theme/` (менять цвета/типы/формы — только с записью здесь и объяснением зачем).
- Трогать `MainActivity.kt` и `navigation/` (навигация — отдельная задача).
- Трогать `data/` и `res/raw/` (данные — отдельная задача).
- Добавлять свои `Color.kt`, свои `theme`-функции, свои нижние панели.

### Чек-лист перед сдачей задачи
1. `./gradlew assembleDebug` — BUILD SUCCESSFUL.
2. Приложение открывается на эмуляторе, экран открывается.
3. Скриншот светлой и тёмной темы (`adb shell cmd uimode night yes|no`).
4. Длинный текст не обрезается (проверить ФИО/предмет в 2 строки, font scale 1.3).
5. Пустое состояние осмысленное (например «Пар нет»), а не пустой экран.
6. Нет HEX-цветов, `RoundedCornerShape`, `FontWeight.Bold` в файлах экранов.
7. AGENTS.md обновлён: новые компоненты/файлы добавлены, удалённые — вычеркнуты.

## Календарь и листание недель

**Один источник истины.** Текущая неделя и выбранная дата живут ТОЛЬКО в
`ScheduleUiState` (`weekIndex`, `selectedDate`). Лента дней их не хранит и не сообщает
обратно номер страницы — она отправляет одно событие «пользователь свайпнул
направо/налево» (`onUserSwipeNext` / `onUserSwipePrevious`) по `pagerState.settledPage`
при `!isScrollInProgress`. Обратная запись страницы в состояние запрещена: это
приводило к тому, что выбор даты из календаря затирался сбросом недели.

**Сброс дня.** При свайпе на другую неделю день сбрасывается: на сегодня, если
сегодня в этой неделе, иначе на понедельник. При программном переходе
(`goToWeek`, выбор даты в календаре) дата НЕ сбрасывается — ставится выбранная.

**Границы.** Листаются только недели из `ScheduleTable.weeks`; свайп за границу
ничего не делает (Pager ограничен `pageCount`).

**Доступность дат** — `data/CalendarAvailability.kt`: `AVAILABLE` (есть пары),
`AVAILABLE_EMPTY` (дата есть, пар нет — нажимается, «Пар нет»), `UNAVAILABLE`
(недели нет в данных — «монолитная серая» плашка, не нажимается).

**Компоненты:** `ui/screens/schedule/calendar/` (`CalendarSheet`, `CalendarModel`,
`CalendarComponents`, `CalendarDays`), `ui/components/IconCircleButton.kt`.
`ScreenHeader` получил опциональный слот `action`.

**Тесты:** `ScheduleViewModelTest` — старт, выбор даты, сброс по свайпу, границы,
недоступная дата, данные с будущей недели.

## Адаптивность (горизонталь и планшеты)

Раскладка решается по **ширине окна**, а не по ориентации. Пороги — `ui/components/IubipResponsive.kt`
(`IubipBreakpoints`), источник ширины — `currentWindowWidthDp()` (`LocalConfiguration.screenWidthDp`).

| Ширина | Панель навигации | Календарь на «Расписании» | Профиль |
|---|---|---|---|
| < 600 dp | снизу (`IubipBottomBar`) | модальный лист по кнопке | одна колонка |
| 600–839 dp | справа (`IubipSideBar`) | модальный лист по кнопке | две колонки |
| ≥ 840 dp (`CALENDAR_COLUMN_MIN`) | справа | **постоянная колонка справа**, лента дней скрыта | две колонки |

Правила:

- **Панель справа — только иконки** (`IubipNavigationItem(compact = true)`): подпись в узкой колонке
  рвётся по буквам. Название раздела остаётся в `contentDescription`. Ширина панели 64 dp.
- **Выделение активного пункта в боковой панели — КРУГ** (`CircleShape`) диаметром 48 dp,
  а не «таблетка»: овал в узкой колонке выглядит вытянутым. В нижней панели остаётся
  `IubipShapes.Pill` (96×56 dp).
- **Подсветка — отдельный слой фиксированного размера**, а не `background` у `Column`
  с контентом. Если красить сам Column, он растягивается по высоте ячейки (флекс-стиль)
  и вместо круга получается вытянутый блок — именно это и было замечено на скриншоте.
- **Инсеты применяются РАЗДЕЛЬНО:** контенту — полный `WindowInsets.safeDrawing`,
  панели — `windowInsetsPadding(safeDrawing)` на самой панели. Общий отступ на весь `Row`
  заставлял панель упираться в системную панель навигации снизу (в горизонтали она внизу),
  и панель выглядела «обрезанной снизу с лишним отступом».
- **`Scaffold` в узком режиме не отступает сам:** `contentWindowInsets = WindowInsets(0)`.
  Иначе отступ безопасной зоны учитывался дважды (Scaffold + `IubipBottomBar`), и в узкой
  горизонтали кнопки нижней панели прижимались к системной полосе без воздуха.
  Контенту отступ отдаётся через `windowInsetsPadding(safeDrawing)` на NavHost.
- **Нижняя панель держит воздух снизу:** `windowInsetsPadding(navigationBars)` +
  `BOTTOM_BAR_BOTTOM_GAP` **16 dp** (было 8 dp). Одних системных инсетов мало: полоса
  `navigationBars` на жестовой навигации — 63 px ≈ 24 dp, и она накрывает верхнюю половину
  своего капсульного «ползунка» вместе с местом вокруг него, поэтому 8 dp визуально не
  читались. Зазор — ПОВЕРХ полосы, не вместо неё (см. ниже «Зазор под нижней панелью»).
- **Безопасные зоны** — один раз в `MainActivity` через `WindowInsets.safeDrawing`: панель и контент
  не заходят под камеру-каплю и «остров».
- **Ограничение ширины контента** — `ContentColumn(maxWidth = …)`:
  `CONTENT_MAX_WIDTH` (840 dp) для одной зоны, `CONTENT_MAX_WIDTH_WITH_COLUMN` (1100 dp),
  когда на экране две зоны (пары + календарь).
- **Лента дней скрыта**, когда календарь показан колонкой: дублировать выбор даты не нужно,
  высота экрана дорогая.
- **Дата в шапке** — `ScreenHeader(inlineSubtitle = …)`: в режиме колонки дата стоит справа
  в строке с названием группы и не занимает отдельную строку.
- **Порог 840 dp, а не 900** — 10" планшет в вертикали это ровно 800–840 dp; при 900 он оставался
  без календаря-колонки (проверено на 1920x1200 @ 240 dpi).

**Проверка на эмуляторе:** `wm size 1920x1200` + `wm density 240` применяются только к НОВОМУ
процессу приложения — после смены обязательно `am force-stop` и запуск заново, иначе система
держит старую плотность и приложение видит неверную ширину.

### Зазор под нижней панелью (портрет): измерения и правило

**Правило.** Собственный зазор `BOTTOM_BAR_BOTTOM_GAP` = **16 dp** и он лежит ПОВЕРХ инсета
`navigationBars`, а не вместо него: `.windowInsetsPadding(WindowInsets.navigationBars)`
→ `.padding(bottom = BOTTOM_BAR_BOTTOM_GAP)`. Зазор — всегда 16 dp в любом режиме навигации.
Не уменьшать до 8 dp и не «замешивать» его в инсет — см. ниже, почему.

**Откуда взялся спор «есть воздух / нет воздуха».** Оба наблюдателя были правы, меряя разные
величины. На эмуляторе 1080×2400 @ 420 dpi (1 dp = 2.625 px) в жестовой навигации:

| Величина | Было (8 dp) | Стало (16 dp) |
|---|---|---|
| Таблетка активного пункта (низ) | 2315 | 2294 |
| Верх полосы `navigationBars` (из `dumpsys`) | 2337 | 2337 |
| **Таблетка → полоса `navigationBars`** | **21 px = 8.0 dp** | **42 px = 16.0 dp** |
| Верх видимой капсулы-ползунка | 2364 | 2364 |
| Таблетка → видимая капсула | 48 px = 18.3 dp | 69 px = 26.3 dp |
| Таблетка → низ экрана | 84 px = 32 dp | 105 px = 40 dp |

Причина расхождения: видимая капсула ползунка заканчивается на y≈2373, а полоса
`navigationBars` начинается на y=2337 — то есть 36 px внутри системной полосы вообще ничего
не нарисовано, это «мёртвая» зона для пальца. Разработчик мерил до капсулы (получалось
~18 dp, «воздух есть»), заказчик — до реально ощутимого края UI (8 dp, «прилипает»). Плюс
фон панели равен фону экрана (`background`), поэтому единственная граница — разделитель
`divider` (1 dp, 2145–2146), и между таблеткой и полосой визуально нет ничего. **Ориентир —
всегда граница `navigationBars` из `dumpsys window`, а не нарисованная капсула.**

**Три кнопки / две кнопки.** Инсет трёхкнопочной навигации существенно выше (126 px = 48 dp)
и он РАЗНЫЙ по режимам — поэтому зазор задан отдельным `padding`, а не «поправкой» к инсету:

| Режим | Полоса `navigationBars` | Таблетка (было) | Таблетка (стало) | Зазор стало |
|---|---|---|---|---|
| жесты | [2337..2400] = 63 px (24 dp) | 2148–2315 | 2127–2294 | 42 px = 16.0 dp |
| три кнопки | [2274..2400] = 126 px (48 dp) | 2085–2252 | 2064–2231 | 42 px = 16.0 dp |
| две кнопки | [2337..2400] = 63 px (24 dp) | 2148–2315 | 2127–2294 | 42 px = 16.0 dp |

Панель не «раздувается»: высота самого блока панели = разделитель + 64 dp пунктов + 16 dp
зазора + инсет режима (в портрете 276 px при жестах/двух кнопках, 339 px при трёх кнопках;
168 px = 64 dp из них — сами пункты). На экран 2400 px это 11.5–14.1%.

**Горизонталь не затрагивается.** Боковая панель (`IubipSideBar`) не использует
`BOTTOM_BAR_BOTTOM_GAP`; дифф скриншотов «до/после» в горизонтали: 231 изменённый пиксель
из 2 592 000, и все — в часах статус-бара (242,23)–(259,51). Ни одного сдвига раскладки.

**Как проверить, что зазор есть (а не «кажется»):**
```bash
adb shell dumpsys window | grep -m1 "type=navigationBars frame"   # верх полосы
adb exec-out screencap -p > /tmp/p.png                            # низ таблетки — по центру/краю пиксели
```
Скриншоты и замеры — `.probe/shots/gap-*`. Режимы включаются
`adb shell cmd overlay enable com.android.internal.systemui.navbar.gestural|threebutton|twobutton`;
**после проверки обязательно вернуть жестовую** (`disable` у остальных двух, `enable` gestural) —
эмулятор помнит, что overlays были включены, и `navmode` при этом остаётся прежним.

## Сборка и запуск

Требуется JDK 21 (системная java 25 не подходит из-за JVM target), Android SDK 36.

```bash
export JAVA_HOME=/home/fxrar/Android/android-studio/jbr
export ANDROID_HOME=/home/fxrar/Android/sdk
export PATH=$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH

# сборка
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk

# установка на подключённый эмулятор/устройство (например emulator-5554)
adb install -r app/build/outputs/apk/debug/app-debug.apk

# запуск
adb shell am start -n ru.iubip.student/.MainActivity

# тёмная тема эмулятора
adb shell cmd uimode night yes   # вернуть: night no
```

`local.properties` с `sdk.dir=/home/fxrar/Android/sdk` создан локально и не коммитится —
на другой машине его нужно создать заново (или задать `ANDROID_HOME`).

## Экран «О себе» (профиль)

Реализован. Порядок элементов сверху вниз строго такой:
аватарка (круг 96 dp с силуэтом) → ФИО крупно по центру → «Группа К3И1(9)» под ним →
карточка с полями: адрес электронной почты, страна, город, часовой пояс.
Подписи полей — `onSurfaceVariant`, значения — `onSurface`. Кнопок и редактирования нет.

### Файлы профиля

| Файл | Что внутри |
|---|---|
| `ui/screens/profile/ProfileScreen.kt` | `ProfileScreen(profile = SampleProfile)` — сам экран + 3 `@Preview` (светлая, тёмная, длинное ФИО) |
| `ui/screens/profile/ProfileSample.kt` | `data class Profile` и `SampleProfile`; `SampleProfileLongName` — только для превью |
| `ui/components/ProfileAvatarPlaceholder.kt` | `ProfileAvatarPlaceholder` — круглая заглушка: фон `surface`, контур `outlineVariant`, контурный силуэт `PhosphorIcons.Thin.User` в `onSurfaceVariant` alpha 0.45 |
| `ui/components/ProfileFieldRow.kt` | `ProfileFieldRow` (подпись + значение) и `ProfileFieldsCard` (карточка) |
| `ui/icons/PhosphorIcons.kt` | `ImageVector`-иконки Phosphor |

**Данные тестовые и игрушечные.** `SampleProfile` повторяет скриншот личного кабинета
(Волков Даниил Сергеевич, К3И1(9), 12k1i192024@mail.ru, Россия, Ростов-на-Дону,
Europe/Moscow). Источником в будущем станет личный кабинет Moodle — тогда `ProfileSample.kt`
удаляется и данные приходят из слоя `data/`. Все строки интерфейса — в `strings.xml`
(`profile_*`, `cd_profile_avatar`); выдуманные значения — это данные, они лежат в Kotlin.

### Стиль профиля

Только токены темы: `MaterialTheme.colorScheme.*` и `MaterialTheme.typography.*`.
Hex-цветов в файлах профиля нет. Заглушка аватарки — «спокойная»: круг `surface` с тонким
контуром `outlineVariant`, контурный (Thin) силуэт 46% от диаметра, цвет `onSurfaceVariant`
с прозрачностью 45%. Не делать силуэт залитым (`Fill`) и не брать `onSurfaceVariant` в полную
силу: получается тёмное пятно, перетягивающее внимание с ФИО. `outline`/`outlineVariant`
для силуэта не годятся — в светлой схеме они почти белые (`#DCE0E6` / `#EDEFF3`).
Радиус карточки и обводку задавать через токены темы: `IubipShapes.Card`/`Panel`
и `MaterialTheme.colorScheme.surfaceContainer*`; локальный `RoundedCornerShape` в файлах экранов
не использовать (см. раздел «Правила вёрстки»).

### Иконки Phosphor (без внешних зависимостей)

Зависимость Phosphor НЕ подключалась. SVG скачаны из официального репозитория
`https://github.com/phosphor-icons/core` (каталог `assets/<стиль>/`) и сконвертированы
в VectorDrawable: viewport `0 0 256 256`, `android:fillColor="#FF000000"`, цвет приходит
через `tint`. Лежат в `res/drawable/`:

| Файл | Стиль | Назначение |
|---|---|---|
| `ic_phosphor_calendar_blank.xml` | thin | «Расписание», неактивное |
| `ic_phosphor_user.xml` | thin | «О себе», неактивное |
| `ic_phosphor_calendar_blank_fill.xml` | fill | «Расписание», активное |
| `ic_phosphor_user_fill.xml` | fill | «О себе», активное (им же нарисован силуэт аватарки) |
| `ic_phosphor_calendar_blank_regular.xml`, `ic_phosphor_user_regular.xml` | regular | базовый контур |
| `ic_phosphor_chalkboard_teacher.xml` | regular | преподаватель (на будущее) |
| `ic_phosphor_door.xml` | regular | аудитория (на будущее) |
| `ic_phosphor_clock.xml` | regular | часы / время пары (на будущее) |
| `ic_phosphor_caret_left_regular.xml`, `ic_phosphor_caret_right_regular.xml` | regular | стрелки месяца в календаре |
| `ic_phosphor_caret_down_regular.xml` | regular | стрелка «вниз» в шапке — выбор группы |
| `ic_phosphor_x_regular.xml` | regular | закрыть лист календаря |
| `ic_phosphor_gear.xml`, `ic_phosphor_gear_regular.xml`, `ic_phosphor_gear_fill.xml` | thin/regular/fill | «Настройки» (неактивное/базовое/активное) |
| `ic_phosphor_bell.xml`, `ic_phosphor_bell_regular.xml`, `ic_phosphor_bell_fill.xml` | thin/regular/fill | уведомления (иконка канала/настроек) |

В Kotlin они обёрнуты в `ImageVector` в `ui/icons/PhosphorIcons.kt`:
`PhosphorIcons.Thin.CalendarBlank` / `.User`, `PhosphorIcons.Fill.CalendarBlank` / `.User`,
`PhosphorIcons.Regular.CalendarBlank` / `.User` / `.ChalkboardTeacher` / `.Door` / `.Clock` /
`.CaretLeft` / `.CaretRight` / `.CaretDown` / `.X` / `.Gear` / `.Bell`.
Используются как обычные Material-иконки: `Icon(PhosphorIcons.Fill.User, null, tint = ...)`.
pathData продублирован в `PhosphorIcons.kt` и в `res/drawable` — при добавлении иконки
обновлять обе стороны (в конце `PhosphorIcons.kt` есть `PhosphorPathData`).

**Подключены к нижней панели.** `BottomDestination.icon` = `PhosphorIcons.Thin.*`
(неактивное состояние), `BottomDestination.iconSelected` = `PhosphorIcons.Fill.*`
(активное). Проверено на эмуляторе: иконки рендерятся и красятся через `tint`.

**Ключи в LazyColumn списка пар.** Ключ строки — `itemsIndexed(pairs, key = { index, pair -> "${index}-${pair.slot}-${pair.subject}" })`.
Индекс обязателен: в реальных данных встречается несколько пар с одинаковым номером и предметом
(например две «5-Физ. культура» в один день), и ключ `slot-subject` приводил к
`IllegalArgumentException: Key ... was already used` при быстром переключении дней.
Добавлять только индекс, без него баг возвращается.

**Даты соседнего месяца в календаре.** `DayCell.clickable = state.isSelectable` —
`outOfMonth` НЕ должен блокировать тап. Если 26–31 октября есть в выложенном расписании,
пользователь должен выбрать их прямо с листа ноября. `outOfMonth` влияет только на
приглушённый цвет цифры и `contentDescription` («другой месяц»).

**Верстка экрана настроек.** Карточка секции имеет горизонтальный padding 20 dp.
Строки с иконкой: иконка 24 dp + зазор 12 dp, текст начинается со смещением 36 dp.
Подписи и чипы в `ChoiceGroup` смещены на те же 36 dp — левые края всех текстов
внутри карточки совпадают. Чипы при этом занимают полную ширину карточки (без
дополнительного `start`-padding), иначе «20 мин» переносится по буквам.

## Выбор группы по стрелке в шапке

**Правило:** выбор группы НЕ сохраняется между запусками как пользовательская настройка:
никакого DataStore/SharedPreferences для выбранной группы. Единственное, что пишется
на диск — кеш публичного расписания (см. ниже), чтобы оно открывалось без сети; имя группы
в кеше — технические метаданные этого кеша, а не «запомненный пользовательский выбор».

- **Триггер:** стрелка вниз (Phosphor `CaretDown` regular) рядом с названием группы в
  `ScreenHeader`. Всё название + стрелка — одна кликабельная область; слот `action` (индикатор
  актуальности и кнопка календаря) остаётся отдельным и не перекрывается. В `compact`
  (горизонталь) иконка 16 dp, в портрете 20 dp. Плавающей кнопки-«пульта» больше нет.
- **Лист:** `ModalBottomSheet` («Выбрать группу»), поиск (`TextField`) фильтрует по подстроке
  без учёта регистра, список сгруппирован по академиям (`AcademyGroups.name` → заголовок,
  `groups` → строки). Загрузка — индикатор; ошибка — «Не удалось получить список групп» + повтор.
- **Переключение источника:** `ServiceLocator.useRemote` (только в памяти, по умолчанию `true` —
  прямой iubip.ru). При выборе группы экран выставляет `true`, передаёт в
  `ScheduleViewModel.selectGroup(name, newRepository)` репозиторий из
  `ServiceLocator.cachedScheduleRepository(context)` и тем самым меняет источник внутри уже
  существующего ViewModel. Шапка показывает имя группы КАК НА САЙТЕ (например `К3Ю1(9),К3Ю2(9)`).
- **Сеть без зависимостей:** `DirectIubipScheduleSource` и `DirectGroupsRepository` —
  `HttpURLConnection` POST на `https://www.iubip.ru/.../read-file-groups.php`, разбор групп
  через уже подключённый kotlinx.serialization. OkHttp/Hilt не добавлялись. В манифесте —
  `INTERNET`.
- **Иконки Phosphor:** `CaretDown`, `Check`, `WarningCircle`, `CircleDashed`, `X`
  (regular, 256×256) — SVG из `phosphor-icons/core` → `res/drawable/ic_phosphor_*.xml` +
  pathData в `PhosphorIcons.kt` (обе стороны обновлять вместе). `SlidersHorizontal` удалён
  вместе с плавающей кнопкой.

**Клик по названию группы.** Название со стрелкой — кликабельная область;
слот `action` (индикатор + календарь) остаётся отдельными кнопками. В строке шапки
НЕ добавлять `Spacer(weight(1f))` между названием и `action`: он отбирает ширину,
и название обрезается («БДК1…»). Название получает `weight(1f)`, action прижимается
к правому краю сам. Проверено на скриншоте после выбора группы.

## Шлюз iubip.ru (`gateway/`, не используется по умолчанию)

Отдельное Node.js-приложение без зависимостей (только `node:http`, `fetch`, `TextDecoder`,
Node.js 18+). Осталось в репозитории для будущей серверной части; приложение по умолчанию
ходит напрямую на iubip.ru и шлюз не запускает. Запуск вручную: `node gateway/server.js`,
порт `3000` или `PORT`. CORS `*`, логи в stdout.

**Источник списка групп — DBF-файл института (cp1251), не AJAX:**
`https://iubip.ru/upload/iblock/ab7/vr7vuzn1u41ly0mmcs6tah16c2ytu59k.DBF`
Из записи читается поле `GROUP` (`record[0]`), значение нормализуется (`trim()` +
схлопывание пробелов), список уникален и отсортирован через `localeCompare('ru')`.
Свой минимальный dBase III/IV-парсер: заголовок 32 байта, дескрипторы полей по 32 байта,
записи фиксированной длины, флаг удаления `0x2A`. npm-зависимостей нет.
**Локальный fallback:** если загрузка с сайта упала (сеть, HTTP не 2xx, пустой список
или битый файл), шлюз читает `gateway/schedule.DBF` (env `DBF_LOCAL_FILE`, по умолчанию
файл рядом с `server.js`) тем же `readDbfField()`: тот же массив групп, тот же stale/fresh.
Отсутствующий файл — мягкий no-op (пустой список + предупреждение в логах), фейковых
DBF в репозитории нет. Реальный DBF института (3,6 МБ, 6009 записей) скачан и лежит
в `gateway/schedule.DBF`. Подробности — `gateway/README.md`.

**Кэш:** при старте список грузится в память, затем обновляется каждые **30 минут**
(константа `GROUPS_REFRESH_MS`, переопределяется env; для проверки таймера —
`GROUPS_REFRESH_MS=10000`). `GET /api/groups` отдаёт из памяти мгновенно; при неудачном
обновлении старый список остаётся и в ответе появляется `stale: true`; если не удалась
первая загрузка — 502 с JSON (`/health` при этом всё равно `ok`).

| Endpoint | Ответ |
|---|---|
| `GET /api/groups` | `{ "academies": [ { "name": "Все группы", "groups": ["…"] } ], "stale": false }` — одна секция, список из памяти |
| `GET /api/schedule?group=<имя>` | ответ сайта `do=schedule&group=…` **как есть**, без разбора (парсер в приложении) |
| `GET /health` | `{ "status": "ok" }` |

Расписание: `POST http://iubip.ru/local/templates/univer/include/schedule/ajax/read-file-groups.php`,
заголовки `X-Requested-With: XMLHttpRequest`, `Cookie: beget=begetok`, тело только для
расписания. Перед первым POST шлюз делает «прогрев» `http://iubip.ru/schedule/?special_version=N`
и берёт `Set-Cookie`; если ответ не JSON/пустой — повторяет с запасной cookie. Таймаут 15 с,
ошибки — HTTP 502 с JSON. `node_modules` в `.gitignore`.

## Кеш и индикатор актуальности

- **Хранилище:** `ScheduleCacheStore` (`data/ScheduleCacheStore.kt`) — SharedPreferences
  `schedule_cache`: сырой JSON ответа + `updatedAt` + имя группы для каждой группы и
  `last_group` последнего успешного ответа. DataStore в проекте не подключён, новых зависимостей
  не добавляли. Это НЕ настройка выбора группы, а только офлайн-копия публичного расписания.
- **Загрузка:** `CachedScheduleRepository.loadWithStatus(group, onOutcome)` — двухфазная:
   1) сразу читает кеш и показывает его (`LoadOutcome.Stale(updatedAt)`) или сообщает
      `LoadOutcome.Waiting`, если кеша нет;
   2) затем тянет сеть; успех → `LoadOutcome.Fresh`, кеш обновляется `DirectIubipScheduleSource`;
     ошибка → уже показанный кеш остаётся, статус снова `Stale`. Если кеша нет и сеть упала —
     экран показывает обычную заглушку ошибки.
  `ScheduleViewModel` хранит `ScheduleUiState.freshness` и `lastUpdatedAt`. При `selectGroup`
  статус сбрасывается в `Waiting`.
- **Три состояния (`DataFreshness`):**
  - `Fresh` — зелёная галочка `PhosphorIcons.Regular.Check` (`IubipTheme.colors.statusOk`),
    данные только что загружены;
  - `Stale` — жёлтый `PhosphorIcons.Regular.WarningCircle` (`statusWarning`), данные есть,
    но из кеша (сеть недоступна или обновление ещё не прошло);
  - `Waiting` — нейтральный `PhosphorIcons.Regular.CircleDashed` (`onSurfaceVariant`), данных нет.
- **Размещение:** индикатор 20 dp в зоне 28 dp в слоте `action` `ScreenHeader` рядом с кнопкой
  календаря; в широком режиме остаётся в строке заголовка справа от даты. По тапу — `AlertDialog`
  «О расписании» с человеческим текстом: группа, время обновления (формат `d MMMM, HH:mm`,
  локаль `ru`), что делать. Все строки — в `strings.xml` (`pult_status_*`, `cd_status_*`).
- **Цвета:** зелёный/жёлтый определены ТОЛЬКО в `ui/theme/Color.kt`
  (`StatusOkLight/Dark`, `StatusWarningLight/Dark`) и доступны как `IubipTheme.colors.statusOk` /
  `.statusWarning`. В экранах HEX-кодов нет.

## Настройки и уведомления

### Навигация
Маршрут `Routes.SETTINGS = "settings"` добавлен в `BottomDestination` **последним**:
порядок пунктов `SCHEDULE, SETTINGS` — `PROFILE` скрыт для демо (удалён из enum и NavHost,
файлы и константа маршрута сохранены). `startDestination` остаётся `"schedule"`.
Разрешение `POST_NOTIFICATIONS` НЕ запрашивается при старте; запрос происходит только по
тапу на переключатель «Напоминания о парах». При отказе переключатель возвращается в выкл
и показывается Snackbar.

### Хранилище `SettingsStore`
Отдельные SharedPreferences `settings` (НЕ `schedule_cache`). Поля `Settings`:
`notificationsEnabled` (по умолчанию `true`), `remindBeforeMinutes` (по умолчанию **10**,
допустимо 5/10/15/20), `refreshOnStart` (по умолчанию `true`), `themeMode` (`ThemeMode.SYSTEM`
по умолчанию; `LIGHT` / `DARK` принудительно). Enum `ThemeMode` лежит в `data/SettingsStore.kt`
(избегаем цикла `data → ui → data`). Публичные методы `flow()` / `get()` и `set...`;
Compose подписывается через `collectAsState()`. `IubipAppTheme(themeMode: ThemeMode)` применяет
тему сразу (превью по-прежнему используют `darkTheme = true/false` как override).

### Уведомления
- Канал `CHANNEL_ID = "class_reminders"`, имя «Напоминания о парах», `IMPORTANCE_HIGH`,
  описание. Создаётся при запуске (`NotificationChannels.ensure`) и в `ClassReminderReceiver`.
- Разрешение: `POST_NOTIFICATIONS` на Android 13+. Для точных alarm'ов выбран
  `SCHEDULE_EXACT_ALARM` (не `USE_EXACT_ALARM`): приложение должно уведомлять о паре
  в конкретное время, но разрешение остаётся под контролем пользователя. Перед
  `setExactAndAllowWhileIdle` проверяется `canScheduleExactAlarms()`.
- Планирование: `NotificationScheduler` → `AlarmManager.setExactAndAllowWhileIdle` →
  `ClassReminderReceiver` → уведомление «Пара скоро» / «Через N минут: предмет, аудитория».
  ID стабильный: дата + номер пары + хэш предмета.
- Окно планирования — **ближайшие 24 часа**; `remindersFor(table, minutes, now)` — чистая
  функция с инъекцией времени. Планируются только пары, которые ещё не начались;
  пары с `start == LocalTime.MIN` (время 00:00) пропускаются; напоминание в прошлом
  не ставится. **Правило: уведомления не на прошедшие пары.**
- Перепланирование происходит ТОЛЬКО при реальном изменении расписания из сети:
  `CachedScheduleRepository.loadDetailed()` сравнивает хэш сырого JSON кеша и ответа
  (`Loaded.changed`). Простое открытие экрана/запуск alarms не перепланирует.
  При выключении уведомлений и при смене времени напоминания — `cancelAll()` +
  перепланирование по уже загруженной таблице. `cancelAll()` перебирает только
  сохранённые ID (перебор 2^21 ID блокирует главный поток и вызывает ANR).
- `refreshOnStart = false` → `loadDetailed(allowNetwork = false)`: сеть не дёргается,
  показывается кеш со статусом `Stale`.

### Визуальный статус пар
`PairStatus` (`ui/screens/schedule/PairStatus.kt`) — чистая функция
`pairStatus(pair, selectedDate, nowDate, nowTime)`: `PAST` (`end < now`, alpha 0.45),
`ONGOING` (`start <= now <= end`, акцентная обводка 2 dp из `MaterialTheme.colorScheme.primary`
через `Surface.border = BorderStroke(...)`, по всему периметру включая верхнюю сторону),
`UPCOMING` (без изменений). Статус считается **только если `selectedDate == сегодня`**;
для остальных дней все пары обычные. Время обновляется раз в 60 секунд, пока экран
в фронте (`Lifecycle.Event.ON_RESUME` / `ON_PAUSE` + `LaunchedEffect` с `delay(60_000)`),
в фоне таймера нет. Текст карточек и иконки не меняются.

### Тесты
Добавлены `NotificationSchedulerTest` (окно 24 ч, прошедшие, 00:00, стабильный ID),
`PairStatusTest` (границы `start`/`end`, другой день, без времени),
`DirectGroupsRepositoryTest` и `DirectIubipScheduleSourceTest`. Итого **51 тест**, все зелёные.

## Ограничения текущего этапа

Нет моделей данных профиля из Moodle, цветовых пометок типа занятия и логина LMS
(отдельная задача). `ProfileScreen` — тестовые данные из `ProfileSample.kt`. Выбор группы
по стрелке не сохраняется как настройка; сохраняется только кеш публичного расписания
для работы без сети.
