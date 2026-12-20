# HIKI VPN

**HIKI VPN** — универсальный VPN-клиент для Android на **Kotlin** и **Jetpack Compose** с использованием VPN-движка [sing-box](https://github.com/SagerNet/sing-box).

Проект разрабатывается с упором на удобный интерфейс, поддержку популярных VPN-протоколов, управление серверами и подписками.

> **Текущий статус: этап 1 — архитектура приложения и основные экраны.**
>
> Реализованы слои **UI / Domain / Data / Engine / Parser / Config**, хранение серверов в Room с шифрованием чувствительных параметров через Android Keystore (AES-GCM), настройки в DataStore, парсер ссылок `vless://`, экраны «Главная», «Серверы», «Добавление сервера», «Подписки» и «Настройки», а также реальная статистика трафика через `CommandClient` sing-box.
>
> Подключение к пользовательскому VLESS-серверу по-прежнему требует фактической проверки на физическом устройстве. Импорт QR-кодов и файлов, обновление подписок и остальные протоколы запланированы на следующие этапы.
>
> *Проект находится в активной разработке. Функциональность, интерфейс и архитектура могут изменяться. Пока приложение не предназначено для повседневного использования.*

---

## Содержание

- [Возможности](#возможности)
- [Технологии](#технологии)
- [Архитектура проекта](#архитектура-проекта)
- [Поддерживаемые протоколы](#поддерживаемые-протоколы)
- [Требования](#требования)
- [Сборка на Android через Termux](#сборка-на-android-через-termux)
- [Сборка на Windows](#сборка-на-windows)
- [Сборка libbox.aar](#сборка-libboxaar)
- [Добавление сервера](#добавление-сервера)
- [Планы развития](#планы-развития)
- [Лицензия](#лицензия)

---

## Возможности

### Реализовано

- [x] Android-приложение на Kotlin и Jetpack Compose.
- [x] Интеграция sing-box 1.14.9 через `libbox.aar`.
- [x] Собственный Android `VpnService` и запрос системного разрешения VPN.
- [x] Подключение к реальному VLESS-серверу и проверка конфигурации через `Libbox.checkConfig()`.
- [x] Разделение на слои: UI не зависит от libbox и обращается к domain-интерфейсам.
- [x] Хранение серверов, групп, подписок и статистики в Room.
- [x] Шифрование параметров подключения и исходных ссылок (AES-256-GCM, ключ в Android Keystore).
- [x] Настройки (тема, автоподключение, уведомления) в Jetpack DataStore.
- [x] Парсер реальных ссылок `vless://` (TCP, WebSocket, gRPC, TLS, Reality, flow).
- [x] Ручной ввод VLESS-параметров и вставка из буфера обмена.
- [x] Экраны «Главная», «Серверы», «Добавление сервера», «Подписки», «Настройки».
- [x] Адаптивная навигация: нижняя панель на телефоне, рельс на широких экранах.
- [x] Реальная статистика трафика текущей сессии через `CommandClient` sing-box.
- [x] Сохранение итогов завершённых сессий в Room.
- [x] Тёмная (по умолчанию), светлая и системная тема.
- [x] Совместимая миграция профиля этапа 0 (`test_profile.json` → Room с резервной копией).
- [x] 38 JVM-модульных тестов (парсер, конфиг, codec, формат миграции, форматтеры).

### В разработке

- [ ] Импорт серверов из QR-кодов и файлов (интерфейс подготовлен, кнопки отключены).
- [ ] Парсеры и outbound для vmess, trojan, ss, hysteria2, tuic, socks, http (модели данных уже заведены).
- [ ] Реальное обновление подписок и импорт серверов из них.
- [ ] Автоподключение при запуске и управление уведомлениями.
- [ ] Измерение задержки серверов, автопереподключение, раздельное туннелирование, расширенные DNS и маршрутизация.

---

## Технологии

| Компонент | Технология |
|---|---|
| Язык | Kotlin |
| UI | Jetpack Compose |
| VPN-движок | sing-box 1.14.9 |
| Интеграция VPN | `libbox.aar` |
| Android API | `VpnService` |
| Асинхронность | Kotlin Coroutines |
| Хранение настроек | Jetpack DataStore (Preferences) |
| Локальная база данных | Room 2.8.5 (KSP) |
| Защита секретов | Android Keystore, AES-256-GCM |
| Навигация | Navigation Compose 2.9.8 |
| Сборка | Gradle |
| CI/CD | GitHub Actions |

---

## Архитектура проекта

Слои приложения: **UI → Domain ← Data / Engine / Parser / Config**. UI не импортирует `libbox` и работает только с доменными моделями, репозиториями и `VpnController`.

```text
app/src/main/java/com/hiki/vpn/
├── HikiApplication.kt
├── MainActivity.kt
│
├── config/
│   └── EngineConfig.kt              # доменный профиль → JSON sing-box (VLESS)
│
├── data/
│   ├── legacy/                      # TestProfile, ProfileStore, миграция этапа 0
│   ├── local/                       # HikiDatabase, Room-сущности и DAO
│   ├── repository/                  # реализации Server/Subscription/Stats репозиториев
│   ├── security/                    # CryptoManager (Keystore), ProtocolConfigCodec
│   └── settings/                    # SettingsDataStore, SettingsRepositoryImpl
│
├── di/
│   └── AppContainer.kt              # ручной DI-контейнер
│
├── domain/
│   ├── model/                       # VpnProtocol, ProtocolConfig, ServerProfile, настройки, состояние
│   ├── repository/                  # интерфейсы репозиториев
│   └── vpn/
│       └── VpnController.kt         # контракт подключения для UI
│
├── engine/
│   ├── EngineStatus.kt
│   ├── IpChecker.kt
│   ├── LibboxRuntime.kt
│   ├── PlatformBridge.kt
│   ├── SingboxEngine.kt             # CommandServer + CommandClient (трафик)
│   └── VpnControllerImpl.kt
│
├── parser/
│   ├── LinkParser.kt                # интерфейс и результат разбора
│   ├── VlessLinkParser.kt           # реальный парсер vless://
│   └── LinkParserRegistry.kt        # реестр схем; остальные честно Unsupported
│
├── service/
│   └── HikiVpnService.kt
│
└── ui/
    ├── HikiViewModel.kt
    ├── components/HikiComponents.kt
    ├── navigation/HikiApp.kt        # нижняя панель / рельс, маршруты
    ├── home/                        # HomeScreen, HomeViewModel
    ├── servers/                     # ServersScreen, ServersViewModel
    ├── addserver/                   # AddServerScreen, AddServerViewModel
    ├── subscriptions/               # SubscriptionsScreen, SubscriptionsViewModel
    ├── settings/                    # SettingsScreen, SettingsViewModel
    ├── theme/                       # Color, Type, Theme (Material 3)
    └── util/Formatters.kt
```

### Основные компоненты

- **HikiApplication** — инициализация DI-контейнера и libbox, запуск фоновой миграции устаревшего профиля.
- **MainActivity** — применяет сохранённую тему и открывает `HikiApp`.
- **AppContainer** — ручной DI без Hilt/Koin.
- **Domain** — модели (`ServerProfile`, `ProtocolConfig`, `VpnProtocol`, настройки, состояние подключения) и интерфейсы репозиториев/`VpnController`.
- **Data** — Room (серверы, группы, подписки, статистика), DataStore (настройки и активный сервер), Keystore (шифрование параметров).
- **Parser** — `LinkParserRegistry` и `VlessLinkParser`; форматы vmess/trojan/ss/hysteria2/tuic/socks/http распознаются по схеме, но возвращают честный `Unsupported`.
- **Config / EngineConfig** — генерация конфигурации sing-box из доменного профиля VLESS (TUN hijack DNS, route, outbound).
- **Engine** — `SingboxEngine` управляет `CommandServer` и подписывается на статус через `CommandClient`; `PlatformBridge` создаёт TUN и вызывает `protect()`.
- **HikiVpnService** — foreground-сервис: берёт активный сервер из Room, запускает движок, сохраняет статистику сессии при отключении.
- **UI** — пять экранов Material 3 в собственной тёмной теме с адаптивной навигацией.

---

## Поддерживаемые протоколы

| Протокол | Статус |
|---|---|
| VLESS | Парсер `vless://` и генерация outbound (TCP/WS/gRPC, TLS/Reality, flow). Подключение к пользовательскому серверу ожидает проверки на устройстве |
| VMess | Модель данных и хранение заведены; парсер и outbound — этап 2 |
| Trojan | Модель данных и хранение заведены; парсер и outbound — этап 2 |
| Shadowsocks | Модель данных и хранение заведены; парсер и outbound — этап 2 |
| Hysteria2 | Модель данных и хранение заведены; парсер и outbound — этап 2 |
| TUIC | Модель данных и хранение заведены; парсер и outbound — этап 2 |
| SOCKS | Модель данных и хранение заведены; парсер и outbound — этап 2 |
| HTTP | Модель данных и хранение заведены; парсер и outbound — этап 2 |

> Наличие поддержки протокола в sing-box не означает, что соответствующий функционал уже реализован в интерфейсе HIKI VPN. При попытке подключения к профилю неподдерживаемого протокола движок возвращает понятную ошибку.

---

## Требования

Для сборки проекта необходимы:

- Git.
- JDK.
- Android SDK.
- Android SDK Platform 36.
- Android Build Tools 36.0.0.
- Gradle Wrapper, поставляемый вместе с проектом.

Для полноценной работы приложения дополнительно необходим `libbox.aar`.

> **Важно:** для обычной сборки APK Go и Android NDK не требуются, если готовая библиотека `libbox.aar` уже находится в `app/libs/`.

---

## Сборка на Android через Termux

Проект можно собирать непосредственно на Android-смартфоне, используя Termux.

### 1. Установка инструментов

Установить необходимые пакеты:

```bash
pkg update && pkg upgrade
pkg install git openjdk-21
```

Android SDK должен быть установлен отдельно.

### 2. Клонирование проекта

```bash
git clone https://github.com/PoNcHiK1337/hiki-vpn.git
cd hiki-vpn
```

### 3. Настройка Android SDK

Создать файл `local.properties` в корне проекта:

```properties
sdk.dir=/data/data/com.termux/files/home/android-sdk
```

При необходимости изменить путь на фактическое расположение SDK.

### 4. Подготовка libbox

Поместить готовый файл `libbox.aar` в:

```text
app/libs/libbox.aar
```

### 5. Сборка APK

```bash
./gradlew :app:assembleDebug --no-daemon
```

Готовый APK:

```text
app/build/outputs/apk/debug/app-debug.apk
```

---

## Сборка на Windows

HIKI VPN также можно собирать на обычном компьютере под Windows 10/11.

### 1. Необходимые инструменты

Установить:

- Android Studio.
- JDK 17 или другую версию, совместимую с Gradle-конфигурацией проекта.
- Android SDK Platform 36.
- Android Build Tools 36.0.0.
- Git.

Для локальной сборки `libbox.aar` дополнительно потребуются:

- Go.
- Android NDK.
- gomobile.

### 2. Клонирование проекта

Открыть PowerShell:

```powershell
git clone https://github.com/PoNcHiK1337/hiki-vpn.git
cd hiki-vpn
```

### 3. Настройка Android SDK

Создать файл `local.properties` в корне проекта:

```properties
sdk.dir=C\:\\Users\\USERNAME\\AppData\\Local\\Android\\Sdk
```

Вместо `USERNAME` указать имя пользователя Windows.

При необходимости изменить путь на фактическое расположение Android SDK.

### 4. Подготовка libbox

Поместить готовую библиотеку в:

```text
app/libs/libbox.aar
```

### 5. Сборка через PowerShell

```powershell
.\gradlew.bat :app:assembleDebug
```

Либо открыть проект в Android Studio и выбрать:

```text
Build → Build Bundle(s) / APK(s) → Build APK(s)
```

Готовый APK:

```text
app/build/outputs/apk/debug/app-debug.apk
```

---

## Сборка libbox.aar

VPN-движок sing-box интегрируется в приложение через библиотеку `libbox.aar`.

Сам файл не хранится непосредственно в Git-репозитории.

Получить библиотеку можно двумя способами.

### Способ 1. GitHub Actions (рекомендуется)

1. Открыть репозиторий HIKI VPN на GitHub.
2. Перейти во вкладку **Actions**.
3. Выбрать workflow **Build libbox.aar**.
4. Запустить сборку с тегом `v1.14.9`.
5. Дождаться завершения workflow.
6. Скачать готовый артефакт.

### Способ 2. Локальная сборка

Возможна локальная сборка через Go, gomobile и Android NDK.

- Для Windows используется полноценный Android NDK.
- Для Termux предусмотрен экспериментальный вариант на базе Termux NDK.

Канонический рецепт сборки (Go, Android NDK, gomobile и теги) закреплён в workflow:

```text
.github/workflows/libbox.yml
```

После получения библиотеки необходимо поместить её в:

```text
app/libs/libbox.aar
```

---

## Добавление сервера

На этапе 1 серверы добавляются на экране **«Серверы»** кнопкой «+»:

- **Ссылка** — вставьте `vless://…` из буфера обмена и нажмите «Разобрать». Поддерживаются транспорты `tcp`/`raw`, `ws`, `grpc`, TLS и Reality (`pbk`/`sid`), `flow`. Фрагмент ссылки становится названием сервера.
- **Вручную** — адрес, порт, UUID, TLS/Reality, SNI, fingerprint, транспорт и параметры WS/gRPC.
- Профиль можно привязать к группе, отредактировать, удалить или выбрать активным.

Чувствительные поля (параметры протокола и исходная ссылка) хранятся в Room только в зашифрованном виде: AES-256-GCM, ключ генерируется в Android Keystore и не покидает устройство.

Старый файл этапа 0 `files/test_profile.json` при первом запуске автоматически переносится в Room и переименовывается в `files/test_profile.json.legacy-backup` (исходные данные не удаляются). Формат устаревшего JSON и примеры сохранены в `docs/TEST_PROFILE.md` и `examples/test_profile.example.json`.

> **Не публикуйте реальные UUID, пароли, ключи и другие данные доступа к VPN-серверам.**

---

## Планы развития

Разработка разделена на несколько этапов.

| Этап | Задача | Статус |
|---|---|---|
| 0 | Технический прототип и интеграция sing-box | Выполнен |
| 1 | Архитектура приложения и основные экраны | Реализован (сборка и JVM-тесты пройдены; проверка на устройстве ожидается) |
| 2 | Парсер ссылок и поддержка протоколов | Запланирован |
| 3 | Управление серверами и подписками | Запланирован |
| 4 | Расширенные возможности VPN-движка | Запланирован |
| 5 | Статистика и проверка задержек | Запланирован |
| 6 | Полировка интерфейса и UX | Запланирован |
| 7 | Подготовка релиза | Запланирован |

> Статусы этапов отражают общий план проекта. Отдельные функции могут разрабатываться и тестироваться независимо.

---

## Лицензия

HIKI VPN распространяется под лицензией **GNU General Public License v3.0 (GPL-3.0)** с учётом лицензионных обязательств используемых компонентов.

Основной VPN-движок sing-box также распространяется под GPL-3.0.

Полный текст лицензии находится в файле:

```text
LICENSE
```

Дополнительная информация:

```text
docs/LICENSING.md
```

---

**HIKI VPN** — проект находится в активной разработке.
