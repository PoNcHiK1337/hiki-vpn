# HIKI VPN — техническое исследование и архитектура (этап 0)

Файлы не создавал, зависимости не устанавливал. Ниже — только результаты проверки среды, изучения sing-box/Android API и предлагаемая архитектура.

---

## 1. Что уже проверено в этой среде (факты, не предположения)

| Компонент | Фактическое состояние |
|---|---|
| Каталог | `/data/data/com.termux/files/home`, Android 15 kernel, aarch64, 8 ядер, 11 ГБ RAM, 360 ГБ свободно |
| JDK | OpenJDK **21.0.13.1** (Termux) |
| Gradle | системный **9.9.3**, в кэше wrapper уже лежит **9.8.2** (распакован) |
| Android SDK | `~/android-sdk`: **platform 36**, build-tools **36.0.0**, cmdline-tools, platform-tools |
| aapt2 | подменён на нативный Termux-бинарник через `~/.gradle/gradle.properties` → `android.aapt2FromMavenOverride` |
| Сборка APK | уже проверена на `~/AndroidProjects/FirstApp` (AGP 8.7.3 + Kotlin 2.0.21) |
| Установка/отладка | есть `adb-local` / `adb-debug` (wireless debugging к этому же телефону) |
| Go | **не установлен**, в репозитории Termux есть `golang 1.27.5` |
| NDK | **не установлен**. `sdkmanager` предлагает NDK 27/28, но это x86_64-бинарники — на телефоне не запустятся. В Termux есть только `ndk-sysroot` |
| SDK 37 | доступен как `platforms;android-37.0`, но пока не скачан |

**Вывод:** сборка APK в Termux реальна и уже проверена. Узкое место — не Gradle, а сборка `libbox.aar` (Go + NDK), об этом ниже.

---

## 2. sing-box: актуальное состояние (проверено по исходникам и релизам)

- Стабильный релиз: **v1.14.9** (последний на GitHub), в разработке 1.15.0-beta.1.
- Лицензия ядра — **GPL-3.0** (важно, см. риски).
- Android-клиент SFA теперь живёт отдельным репозиторием `SagerNet/sing-box-for-android` (submodule в `clients/android`), активно обновляется.
- Все 8 требуемых протоколов есть как **outbound**-типы: `vless`, `vmess`, `trojan`, `shadowsocks`, `hysteria2`, `tuic`, `socks`, `http`. Hysteria2/TUIC требуют сборки с тегом `with_quic`.
- sing-box **не умеет** импортировать share-ссылки (`vless://…`) — это задача клиента. SFA, например, принимает только готовый JSON-конфиг. Значит, парсер ссылок пишем сами (см. §6).

### 2.1. Как интегрируется в Android (единственный рабочий путь без root)

Ключевой факт из `experimental/libbox/platform.go`:

```go
type PlatformInterface interface {
    OpenTun(options TunOptions) (int32, error)   // сюда Android отдаёт fd от VpnService
    AutoDetectInterfaceControl(fd int32) error   // VpnService.protect(fd)
    FindConnectionOwner(...)                     // /proc/net + uid
    StartDefaultInterfaceMonitor(...)            // ConnectivityManager
    GetInterfaces() (NetworkInterfaceIterator, error)
    SendNotification(notification *Notification) error
    ...
}
```

Схема, подтверждённая кодом SFA (`VPNService.kt`, `BoxService.kt`):

1. `VpnService.Builder(...).addAddress/addRoute/addDnsServer/...` → `establish()` → `ParcelFileDescriptor`.
2. `pfd.fd` возвращается в Go через `openTun()`; объект `ParcelFileDescriptor` **нельзя закрывать**, пока сервис работает.
3. Go-ядро строит `tun` из этого fd, `protect()` вызывается в `autoDetectInterfaceControl` — иначе трафик до сервера уйдёт в тот же туннель (петля).
4. Управление и статистика — через `CommandServer` (встроенный gRPC/Clash-API) и `CommandClient` из Kotlin.

Я проверил: в JSON-схеме `tun` **нет** поля для готового fd (`option/tun.go`), т.е. вариант «запустить sing-box отдельным процессом и передать fd» официально не поддерживается. Root-процесс, CLI-бинарь, `hev-socks5-tunnel` и т.п. — не подходят. Остаётся **libbox.aar в том же процессе**.

### 2.2. Как собирается libbox.aar (точная команда из репозитория)

`cmd/internal/build_libbox/main.go` вызывает:

```
gomobile bind -v -o libbox.aar -target android -androidapi 24 \
  -javapkg=<pkg> -libname=box -tags "<tags>" ./experimental/libbox
```

- используется форк `github.com/sagernet/gomobile`;
- скрипт **требует JDK 17** (у нас 21 — проверку придётся обойти/пропатчить);
- нужен полноценный Android NDK (r28 для 16-KB page size);
- `-target android` = 4 ABI (arm64-v8a, armeabi-v7a, x86, x86_64);
- теги, которые нам нужны: `with_quic`, `with_utls`, `with_clash_api`, `with_gvisor`, `badlinkname`, `tfogo_checklinkname0`;
- теги, которые **не** нужны (уменьшают размер и риск): `with_tailscale`, `with_naive_outbound`, `with_openvpn`, `with_usbip`, `with_openconnect`.

**Риск №1 проекта:** собрать это в Termux напрямую проблематично (NDK — x86_64, gomobile ожидает его layout). Поэтому предлагаю два пути:

- **A (рекомендуется):** один раз собрать AAR в GitHub Actions (workflow пишем в репозиторий), скачать артефакт, положить в `engine/singbox/libs/libbox.aar`. ~15–20 минут CI, воспроизводимо, обновляется при апгрейде sing-box.
- **B (эксперимент, timebox 1 день):** Termux + `golang 1.27.5` + самодельный NDK-шим на базе Termux clang, только `android/arm64`. Если не взлетит — откат к A.

Третий вариант — брать чужие готовые AAR — не предлагаю: supply-chain риск и вопросы совместимости.

---

## 3. Android VPN API: что реально можно, а что нельзя

| Требование | Реальность |
|---|---|
| Подключение/отключение | `VpnService` + `prepare()` (согласие пользователя обязательно, запуск только из Activity) |
| Состояние, время | своё состояние + `CommandClient.GetStartedAt()` |
| Скорость | `StatusMessage.Uplink/Downlink` (текущая) и `…Total` (накопленная) из libbox |
| Автопереподключение | `ConnectivityManager.NetworkCallback` + `VpnService.onRevoke()` + watchdog с backoff; sing-box сам отслеживает смену сети через `StartDefaultInterfaceMonitor` |
| Проверка серверов | `CommandClient.URLTest(tag)` + группа `urltest` в конфиге (реальная задержка через прокси); до подключения — TCP-хендшейк |
| Раздельное туннелирование | `addAllowedApplication`/`addDisallowedApplication` (per-app) + `excludeRoute` (API 33+) + `route_exclude_address` в конфиге (LAN bypass) |
| DNS | внутри sing-box (`tun.dns_mode: hijack` + `dns.servers` UDP/DoT/DoH); настройки Android здесь не работают |
| Автоподключение | `BOOT_COMPLETED` + `MY_PACKAGE_REPLACED`; если согласие уже дано (`prepare()==null`) — старт, иначе уведомление |
| **Kill Switch** | **Программного API нет.** Только системный Always-on VPN + «Блокировать соединения без VPN». Приложение может лишь открыть настройки и показать статус. Обещать «встроенный kill switch» было бы обманом |
| Фоновая работа | Foreground service с типом `systemExempted` (в официальной таблице FGS этот тип явно покрывает VPN-приложения) + `FOREGROUND_SERVICE_SYSTEM_EXEMPTED` |
| Always-on VPN | системный механизм сам поднимает наш `VpnService` после загрузки — сервис должен уметь стартовать без UI |
| Исключение приложений | список ставим через `<queries>` (launcher-приложения), без `QUERY_ALL_PACKAGES` — чище для приватности |
| Android 14+/15/16 | FGS-типы обязательны; native-библиотеки должны быть 16-KB-aligned (NDK 28/Go 1.24+); на новых прошивках доступ к локальной сети регулируется отдельно — проверяем на устройстве |

---

## 4. Архитектура

### 4.1. Принципы

- **UI ↔ Domain ↔ Data ↔ Engine** — строго через интерфейсы; Compose не знает про libbox, парсер не знает про Android.
- Всё, что можно, — **чистый Kotlin/JVM** (без Android API): это будущий общий слой для Windows.
- Никакой имитации: если движок не отдал fd или упал `checkConfig` — состояние `Error`, а не «Connected».
- Конфиг всегда валидируется `Libbox.checkConfig()` перед запуском.

### 4.2. Слои и поток данных

```
Compose UI (screens, design system)
        │ StateFlow / events
    ViewModel (androidx.lifecycle)
        │
   Use Cases  (:core:domain, pure Kotlin)
     ├── ProfileRepository      ──┐
     ├── SubscriptionRepository ──┤
     ├── SettingsRepository     ──┤
     └── EngineController       ──┤
                                  │
   ┌──────────────────────────────┴───────────────────────────┐
   │ :data (Android)                                          │
   │  Room: profiles, groups, subscriptions, traffic_daily     │
   │  DataStore: настройки                                     │
   │  Keystore+AES-GCM: шифрование конфигов/секретов           │
   │  OkHttp: загрузка подписок                                │
   └──────────────────────────────┬───────────────────────────┘
                                  │ EngineConfig (JSON)
                        :engine:singbox (Android)
                          ├── Libbox Setup / CommandServer
                          ├── CommandClient (stats, groups, logs)
                          ├── PlatformInterface (OpenTun, protect, network monitor)
                          └── VpnService + foreground notification
                                  │ fd
                              sing-box core (Go, libbox.aar)
```

### 4.3. Модули Gradle

| Модуль | Тип | Содержимое |
|---|---|---|
| `:app` | Android app | MainActivity, навигация, ViewModel’ы, DI-контейнер, `HikiVpnService`, BootReceiver, QS Tile, уведомления |
| `:core:model` | Kotlin/JVM | `ServerProfile`, `Protocol`, `Subscription`, `ConnectionState`, `TrafficStats`, `AppSettings` |
| `:core:parser` | Kotlin/JVM | разбор `vless://`, `vmess://`, `ss://`, `trojan://`, `hysteria2://`, `tuic://`, `socks://`, `http://` → `OutboundDraft` |
| `:core:config` | Kotlin/JVM | сборка sing-box JSON 1.14 (tun/dns/route/outbounds/selector/urltest) |
| `:core:subscription` | Kotlin/JVM | определение формата (base64-список / JSON), дедуп, `subscription-userinfo` |
| `:core:domain` | Kotlin/JVM | use cases + интерфейсы репозиториев и движка |
| `:data` | Android lib | Room, DataStore, шифрование, OkHttp-загрузчик |
| `:engine:api` | Kotlin/JVM | `VpnEngine` интерфейс, события, `EngineConfig` |
| `:engine:singbox` | Android lib | libbox AAR, `PlatformInterface`, `CommandClient`, `VpnService`-glue через `TunProvider` |
| `:ui:designsystem` | Android lib | тема (dark-first), компоненты, анимации |
| `:ui:screens` | Android lib | 6 экранов + навигация (можно разбить на feature-модули позже) |

Почему не KMP сразу: AGP 9 + KMP — дополнительный риск. Модули `:core:*` пишем на чистом Kotlin **без Android API**, поэтому позже они механически становятся `commonMain`. Для Windows потом добавляется `:desktop` (Compose Desktop) и `:engine:windows` (libbox C-ABI/DLL или sing-box + Wintun, требует прав администратора).

### 4.4. Структура каталогов

```
hiki-vpn/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle/libs.versions.toml
├── gradle.properties
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       └── java/com/hiki/vpn/
│           ├── HikiApplication.kt
│           ├── MainActivity.kt
│           ├── di/AppContainer.kt
│           ├── service/{HikiVpnService.kt, ConnectionSupervisor.kt, BootReceiver.kt, TileService.kt}
│           └── ui/{navigation/, screens/, theme/}
├── core/
│   ├── model/  common/  parser/  config/  subscription/  domain/
├── data/
│   └── src/main/java/com/hiki/vpn/data/{db/, prefs/, crypto/, remote/}
├── engine/
│   ├── api/
│   └── singbox/
│       ├── libs/libbox.aar        ← артефакт сборки (не в git LFS, а скриптом)
│       └── src/main/java/com/hiki/vpn/engine/singbox/{LibboxRuntime.kt, PlatformBridge.kt, SingboxEngine.kt}
├── ui/{designsystem, screens}
├── tools/{build-libbox.sh, .github/workflows/libbox.yml}
└── docs/{ARCHITECTURE.md, ADR/, PROTOCOLS.md}
```

---

## 5. Зависимости (все версии реально существуют; основные — из рабочей сборки SFA на декабрь 2026)

**Сборка:** Gradle **9.8.2** (уже в кэше Termux), AGP **9.3.1**, Kotlin **2.4.10**, KSP **2.3.10**, Compose compiler plugin 2.4.10, `android.builtInKotlin=false`, `android.newDsl=false` (проверенная комбинация SFA), compileSdk **36** (37 при требовании библиотек), targetSdk **36**, minSdk **26**, Java 17.

**Runtime:**
- Compose BOM `2026.12.00`, material3, material-icons-extended, navigation-compose `2.9.8`, activity-compose `1.13.0`, lifecycle-* `2.11.0`
- Room `2.8.4` (+ KSP), WorkManager `2.11.2`, DataStore `1.3.0`
- kotlinx-coroutines `1.11.0`, kotlinx-serialization-json `1.11.0`, kotlinx-datetime (для времени/статистики)
- OkHttp `5.5.1`
- ZXing core `3.5.4` + CameraX `1.7.0` (сканер QR, полностью офлайн)
- libbox.aar — наша сборка из sing-box v1.14.9
- DI: **вручную** (`AppContainer`) — меньше риска, чем Hilt на AGP 9; Koin `4.2.2` как альтернатива

**Хранение секретов:** `configJson` (UUID/пароли/ключи) шифруется AES-GCM ключом из Android Keystore; в Room лежат только метаданные и шифротекст. Альтернатива на будущее — SQLCipher `4.21.0`.

---

## 6. Ключевые технические решения

1. **Конфиг генерируем сами** (не просим пользователя писать JSON): `tun` + `dns` (hijack) + `route` + выбранный outbound + `selector` + `urltest`-группа для замеров. Обязательная валидация `checkConfig`.
2. **Переключение серверов без переподключения** — `selector` + `CommandClient.SelectOutbound`, либо `ServiceReload` при смене типа транспорта.
3. **Парсер ссылок** — отдельный модуль с unit-тестами на реальных примерах каждого протокола; VMess (base64-JSON), SS (SIP002 + плагины), Hysteria2 (obfs/salamander, `insecure`), TUIC (congestion control, udp relay mode) — самые «зубастые», им отдельные тесты.
4. **Подписки** — OkHttp, поддержка base64-списка и JSON, `ETag/If-Modified-Since`, Basic Auth, `subscription-userinfo` (трафик/срок), атомарное обновление (обновление не ломает рабочую конфигурацию при ошибке).
5. **Прогрев и честность статуса** — состояния `Idle → Preparing → Connecting → Connected → Reconnecting → Error`; `Connected` только после успешного `StartOrReloadService`.
6. **Безопасность** — `allowBackup=false`, никаких секретов в логах, `BuildConfig.DEBUG` для debug-логов, ключи только в Keystore.

---

## 7. План по этапам (каждый этап заканчивается проверкой)

| Этап | Содержание | Критерий готовности |
|---|---|---|
| **0. Spike (0.5–1 день)** | CI-сборка `libbox.aar` v1.14.9 (arm64+arm), минимальный проект: кнопка → `prepare()` → сервис → hardcoded VLESS → `curl ifconfig.me` показывает IP сервера | Трафик реально идёт через туннель; лог `checkConfig` чистый |
| **1. Каркас (1–2 дня)** | Модули, версионный каталог, тема, навигация, Room/DataStore, DI | `assembleDebug` в Termux, приложение запускается, экраны-заглушки |
| **2. Парсер + конфиг (2–4 дня)** | 8 протоколов, генератор JSON, unit-тесты, импорт текста/файла/QR | Все тесты зелёные, `checkConfig` проходит на каждом тестовом профиле |
| **3. Серверы и подписки (1–2 дня)** | CRUD, группы, избранное, подписки + WorkManager, шифрование | Импорт по ссылке/QR/подписке, перезапуск приложения сохраняет данные |
| **4. Движок целиком (3–5 дней)** | connect/disconnect/reload, статистика, время, группы, per-app, DNS, LAN bypass, автопереподключение, boot, QS tile | Реальный VPN, смена сети, revoke, автозапуск |
| **5. Статистика и задержки (1–2 дня)** | экран статистики, история трафика, URLTest/TCP-замеры | Задержки отображаются и совпадают с реальностью ± |
| **6. Полировка (2–3 дня)** | анимации, onboarding с объяснением Always-on/kill switch, обработка ошибок | UX-прогон на устройстве одной рукой |
| **7. Релиз (1 день)** | R8, подпись, GPLv3-исходники, README, APK | Подписанный release-APK ставится и работает |

Ориентир: **2–3 недели** при работе неполный день, без учёта форс-мажоров OEM-прошивок.

---

## 8. Сборка и тестирование в Termux (конкретно)

```bash
# debug-сборка (wrapper 9.8.2 уже в кэше)
cd ~/hiki-vpn && ./gradlew :app:assembleDebug --no-daemon

# юнит-тесты парсера/конфига (быстро, без устройства)
./gradlew :core:parser:test :core:config:test

# установка и логи
adb-local install app/build/outputs/apk/debug/app-debug.apk
adb logcat -s HikiVpnService:I SingboxEngine:I AndroidRuntime:E
```

Release: keystore генерируем `keytool` в `~/.hiki/`, `keystore.properties` — в `.gitignore`, сумма для GPL-исходников.

---

## 9. Риски и меры

| Риск | Вероятность | Мера |
|---|---|---|
| Сборка libbox.aar в Termux невозможна (NDK) | высокая | CI-сборка (путь A), Termux — только эксперимент |
| AGP 9 / Kotlin 2.4 ломают сборку | средняя | взять точную комбинацию SFA (Gradle 9.7–9.8, AGP 9.3.1, Kotlin 2.4.10, KSP 2.3.10), `newDsl=false`, `builtInKotlin=false` |
| GPL-3.0 sing-box | **юридическая** | HIKI распространяется с исходниками под GPLv3; имя/бренд не пересекается с SFA |
| OEM убивает foreground-сервис | средняя | настройки батареи, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (с объяснением), Always-on |
| Утечка DNS/IPv6 | средняя | DNS hijack внутри tun, `strict_route`, IPv6 либо в туннель, либо отключён |
| Hysteria2/TUIC на мобильных сетях (UDP) | средняя | явные ошибки + fallback, тесты на LTE |
| «Kill switch» ожидания пользователя | высокая | честный UI: deep-link в Always-on, без имитации |
| Парсер ссылок (экзотические варианты) | средняя | тесты на реальных ссылках, ручное редактирование как выход |

---

## 10. Что мне нужно от вас, чтобы начать

1. **Подтверждение архитектуры** (модули, слои, выбор libbox.aar + CI-сборка).
2. **Идентификатор приложения:** предлагаю `com.hiki.vpn` (или ваш вариант).
3. **minSdk:** предлагаю **26** (Android 8+) — меньше legacy-кода; SFA держит 24.
4. **Сборка AAR:** есть ли у вас GitHub-аккаунт/репозиторий, куда можно положить workflow? Если нет — сначала пробуем Termux-эксперимент (timebox 1 день), затем решаем.
5. **GPLv3:** согласны публиковать исходники HIKI (обязательное условие при использовании sing-box)?
6. **DI:** ручной `AppContainer` (рекомендую) или Koin?
7. **Объём v1:** оставляем ли fake-IP, пользовательские rule-set и split по доменам на потом (рекомендую отложить), или нужно сразу?

После вашего «ок» я начну с **этапа 0**: подготовлю проект, CI-workflow для `libbox.aar` и минимальный проверочный APK — без «заготовок на будущее», только то, что можно собрать и проверить на этом телефоне.
