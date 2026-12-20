# HIKI VPN — отчёт по этапу 0 (технический прототип)

Дата: 16 декабря 2026
Версия приложения: `0.1.0-phase0` (`com.hiki.vpn`)

---

## 1. Фактическая структура проекта

```
~/hiki-vpn/
├── .github/workflows/libbox.yml      # CI-сборка libbox.aar (arm64 + armv7a)
├── .gitignore
├── LICENSE                            # GPL-3.0
├── README.md
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradle/wrapper/                    # Gradle 9.8.2
├── local.properties                   # sdk.dir (не в git)
├── docs/
│   ├── ARCHITECTURE_RESEARCH.md       # исследование (предыдущий этап)
│   ├── LICENSING.md
│   ├── TEST_PROFILE.md
│   └── PHASE_0_REPORT.md              # этот файл
├── examples/test_profile.example.json
└── app/
    ├── build.gradle.kts
    ├── libs/libbox.aar                # 20 МБ, не в git (собирается из sing-box)
    ├── libs/libbox-sources.jar        # сгенерированные Java-биндинги (для сверки API)
    └── src/main/
        ├── AndroidManifest.xml
        ├── res/drawable/ic_launcher.xml
        ├── res/drawable/ic_stat_vpn.xml
        ├── res/values/styles.xml
        └── java/com/hiki/vpn/
            ├── HikiApplication.kt
            ├── MainActivity.kt
            ├── data/TestProfile.kt
            ├── data/ProfileStore.kt
            ├── di/AppContainer.kt
            ├── engine/EngineConfig.kt
            ├── engine/EngineStatus.kt
            ├── engine/IpChecker.kt
            ├── engine/LibboxRuntime.kt
            ├── engine/PlatformBridge.kt
            ├── engine/SingboxEngine.kt
            ├── service/HikiVpnService.kt
            ├── ui/DashboardScreen.kt
            └── ui/theme/Theme.kt
```

Реализованные обязательные компоненты этапа 0:
`MainActivity.kt`, `HikiVpnService.kt`, `SingboxEngine.kt`, `LibboxRuntime.kt`,
`PlatformBridge.kt`, `EngineConfig.kt`, `AppContainer.kt` — все присутствуют.

---

## 2. Версии зависимостей

| Компонент | Версия |
|---|---|
| Gradle (wrapper) | 9.8.2 |
| Android Gradle Plugin | 9.3.1 |
| Kotlin | 2.4.10 |
| KSP | не используется на этапе 0 |
| compileSdk / targetSdk | 36 |
| minSdk | 26 |
| Java (toolchain) | 17 (JDK Termux 21.0.13.1) |
| Compose BOM | 2025.12.00 (ui 1.10.0, material3 1.4.0) |
| activity-compose | 1.11.0 |
| core-ktx | 1.17.0 |
| lifecycle-runtime-compose / viewmodel-compose | 2.9.4 |
| kotlinx-coroutines-android | 1.11.0 |
| sing-box | v1.14.9 (commit `45705f2`) |
| gomobile (SagerNet fork) | v0.1.12 |
| Go | 1.27.5 (android/arm64, Termux) |
| Android NDK | termux-ndk r30 (aarch64) |
| Android platform 24 | установлена для `android.jar` (gomobile) |

Выбор Compose BOM 2025.12.00 обусловлен требованием `compileSdk = 36`:
Compose 1.13.x требует `minCompileSdk=37`, Compose 1.10.0 — 35.

---

## 3. libbox.aar

| Параметр | Значение |
|---|---|
| Источник | `https://github.com/SagerNet/sing-box`, тег `v1.14.9` |
| Инструмент | `gomobile bind` v0.1.12 |
| ABI | `arm64-v8a` (только) |
| Java-пакет | `com.hiki.libbox` |
| Имя библиотеки | `box` (`libbox.so`) |
| Android API | 24 |
| Build tags | `with_gvisor,with_quic,with_utls,with_clash_api,badlinkname,tfogo_checklinkname0` |
| LDFLAGS | `-X github.com/sagernet/sing-box/constant.Version=1.14.9 -X runtime.godebugDefault=multipathtcp=0,tlssha1=1 -checklinkname=0 -s -w -buildid=` |
| Размер AAR | 20 МБ |
| Размер `libbox.so` | 60 135 256 байт |
| Проверка версии в рантайме | `Libbox.version() = 1.14.9`, `goVersion = go1.27.5, android/arm64` |

Сборка выполнена **локально в Termux** (официальный исходник, без сторонних AAR).
Для aarch64-хоста потребовались доработки:

1. Установлен `termux-ndk r30` (aarch64) — официальный NDK не работает на телефоне.
2. `gomobile` пропатчен:
   - `archNDK()` возвращает `linux-arm64` (вместо паники `unsupported GOARCH: arm64`);
   - из карты NDK удалены `arm`, `386`, `amd64` (в termux-ndk только arm64-toolchain).
3. `termux-fix-shebang` для 140 скриптов NDK (`#!/usr/bin/env bash` → путь Termux).
4. Установлена платформа `android-24` (gomobile требует `android.jar` для API 24).

Эти же шаги воспроизводимы в CI без патчей: workflow
`.github/workflows/libbox.yml` использует официальный NDK r28 и собирает
`android/arm64,android/arm`.

**Итоговый `app/libs/libbox.aar`** взят из CI (run `50590425229`): содержит
`arm64-v8a` (61,9 МБ) и `armeabi-v7a` (57,6 МБ), собран Go 1.26.11 + NDK r28.
Проверен в JVM Termux: `setup OK`, `version=v1.14.9`, `checkConfig OK`.
Локальная сборка (Go 1.27.5, NDK r30, только arm64) также проверена полностью
(см. раздел 5).

---

## 4. Результаты сборки APK

```
./gradlew :app:assembleDebug
BUILD SUCCESSFUL
app/build/outputs/apk/debug/app-debug.apk — 60 МБ
```

- В APK присутствуют `lib/arm64-v8a/libbox.so` и `lib/armeabi-v7a/libbox.so`
  (обе ABI из CI-сборки).
- APK скопирован для установки: `~/storage/downloads/HIKI-VPN-phase0-debug.apk`.

---

## 5. Результаты тестирования

### 5.1. Проверка AAR в JVM Termux (устройство, arm64)

Нативная библиотека загружена в OpenJDK Termux (тот же Android/arm64), выполнены:

```
setup OK
version=1.14.9
go=go1.27.5, android/arm64
checkConfig OK, hasTunInbound=true
```

`checkConfig` проверял ровно ту схему, которую генерирует `EngineConfig.kt`
(tun + hijack DNS + route + VLESS outbound). Конфигурация валидна для 1.14.9.

### 5.2. Полный жизненный цикл движка (JVM Termux)

Тест `EngineTest`:
1. `Libbox.setup(...)`
2. `Libbox.newCommandServer(handler, platform)`
3. `server.start()`
4. `server.startOrReloadService(config, OverrideOptions())` — конфиг с SOCKS-inbound
   (`127.0.0.1:18080`) и `direct` outbound;
5. HTTPS-запрос **через SOCKS sing-box** к `https://api.ipify.org`;
6. `closeService()` + `close()`.

Результат:

```
command server started
service started
IP через sing-box SOCKS: 128.71.163.30
service stopped
```

То есть движок реально запускается, принимает соединения, резолвит DNS и
выпускает трафик наружу. Это подтверждает корректность интеграции
CommandServer/OverrideOptions и валидность схемы конфига.

1. **CI-артефакт** (`libbox-v1.14.9`, run 50590425229) также проверен в JVM:
   `setup OK`, `version=v1.14.9`, `go=go1.26.11, android/arm64`,
   `checkConfig OK, hasTunInbound=true`.

### 5.3. Найденный и исправленный дефект

При первом прогоне sing-box упал с `SIGSEGV` в
`platformInterfaceWrapper.FindConnectionOwner`: Java-реализация возвращала
`null`, а libbox разыменовывает результат без проверки.

Исправление в `PlatformBridge.findConnectionOwner`:
- API 29+: `ConnectivityManager.getConnectionOwnerUid(...)`;
- API < 29: fallback `Libbox.findConnectionOwner(...)` (поиск по `/proc`);
- если владелец не найден — выбрасывается исключение (sing-box корректно
  логирует «failed to search process»), а не `null`.

После исправления движок в JVM-тесте работает без падений.

### 5.4. Что ещё **не** проверено (требуется действие пользователя)

| Проверка | Причина |
|---|---|
| Установка APK через ADB | Wireless debugging выключен, ADB не подключается |
| Диалог разрешения VPN | Требуется запуск на устройстве |
| `VpnService.Builder.establish()` / TUN fd | Требуется устройство + разрешение |
| `protect(fd)` для сокетов sing-box | Требуется активный VPN |
| Подключение к реальному VLESS-серверу | Нет тестовых учётных данных |
| Смена внешнего IP через туннель | Зависит от п. «VLESS-сервер» |
| Отключение и восстановление интернета | Требуется устройство |

Эти пункты нельзя честно закрыть без ADB и реального сервера. Код для них
реализован и компилируется, но **не объявляется проверенным**.

---

## 6. Известные проблемы и ограничения

1. **Размер APK 60 МБ** (две ABI, `libbox.so` 62 МБ + 58 МБ, не сжаты из-за
   `useLegacyPackaging`). Позже — split по ABI и/или strip.
2. **Нет статистики трафика** — `CommandClient` не подключён (этап 1+).
3. **Нет парсера share-ссылок** — профиль задаётся JSON вручную.
4. **Нет автопереподключения, split tunneling, подписок** — вне этапа 0.
5. **Kill Switch** возможен только системный (Always-on VPN + «Блокировать
   соединения без VPN»), программно недоступен.
6. **Проверка IP** зависит от `api.ipify.org` (fallback: ifconfig.me, icanhazip.com).
7. **`startForeground` с типом `systemExempted`** — на некоторых OEM может
   потребоваться fallback; на Android 15 у VPN-приложений тип разрешён.
8. **`fixAndroidStack = true`** — включает обход переполнения стека при
   Java→Go колбэках (как в SFA).
9. **Fallback `findConnectionOwner` для API 26–28** не проверен на устройстве
   (телефон — Android 15, API 35).
10. **`POST_NOTIFICATIONS`** запрашивается при старте; без разрешения
    foreground-уведомление может быть скрыто, сервис при этом работает.

---

## 7. Что требуется для перехода к этапу 1

1. **Включить Wireless debugging** (Настройки → Для разработчиков →
   Отладка по Wi-Fi) и сообщить порт, либо установить APK вручную из
   `~/storage/downloads/HIKI-VPN-phase0-debug.apk`.
2. **Реальные VLESS-данные** (host, port, uuid, tls/sni/flow/transport),
   которые нужно вставить в «Тестовый профиль».
3. Прогнать на устройстве: разрешение VPN → `establish()` → подключение →
   сравнение IP → отключение → восстановление сети.
4. (Опционально) GitHub-репозиторий для CI-сборки `libbox.aar` под arm64+armv7a
   и для хранения исходников (GPL-3.0).

После этого — этап 1: модульная структура (`:core:*`), парсер share-ссылок,
Room-хранилище профилей, подписки, `CommandClient` (статистика/задержка),
split tunneling, экраны «Серверы/Подписки/Настройки/Статистика».

---

## 8. Как воспроизвести сборку libbox.aar в Termux

```bash
pkg install -y golang
# termux-ndk r30 (aarch64)
curl -L -o ndk.tar.xz https://github.com/lzhiyong/termux-ndk/releases/download/android-ndk/android-ndk-r30-aarch64.tar.xz
tar -xJf ndk.tar.xz
# gomobile v0.1.12 + патчи (archNDK → linux-arm64, только arm64 toolchain)
go install github.com/sagernet/gomobile/cmd/gomobile@v0.1.12
# клонировать sing-box v1.14.9 и собрать
git clone --depth 1 --branch v1.14.9 https://github.com/SagerNet/sing-box.git
cd sing-box
export ANDROID_HOME=$HOME/android-sdk ANDROID_NDK_HOME=$HOME/android-ndk-r30
gomobile bind -o ../libbox.aar -target android/arm64 -androidapi 24 \
  -javapkg=com.hiki -libname=box \
  -tags "with_gvisor,with_quic,with_utls,with_clash_api,badlinkname,tfogo_checklinkname0" \
  -ldflags "-X github.com/sagernet/sing-box/constant.Version=1.14.9 -X runtime.godebugDefault=multipathtcp=0,tlssha1=1 -checklinkname=0 -s -w -buildid=" \
  ./experimental/libbox
```

Подробности патчей gomobile — в разделе 3.

---

## 9. Лицензия

HIKI VPN распространяется под **GPL-3.0** (используется sing-box, GPL-3.0).
Файл `LICENSE` добавлен, сведения о компонентах — `docs/LICENSING.md`.

---

## 10. Публикация на GitHub

- Репозиторий: https://github.com/PoNcHiK1337/hiki-vpn (публичный, ветка `main`).
- В репозиторий не попадают: `libbox.aar`, `libbox-sources.jar`, APK,
  `local.properties` (см. `.gitignore`).
- CI-сборка `libbox.aar`: Actions → «Build libbox.aar» → Run workflow.
  Успешный запуск: https://github.com/PoNcHiK1337/hiki-vpn/actions/runs/50590425229
  (артефакт `libbox-v1.14.9`: `libbox.aar` 40 МБ, `libbox-sources.jar`).
- В ходе настройки CI исправлены две ошибки workflow: SIGPIPE от `yes | sdkmanager`
  при `pipefail` и отсутствие `gomobile init` перед `bind`.
