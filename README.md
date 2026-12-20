# HIKI VPN

Универсальный VPN-клиент для Android на **Kotlin + Jetpack Compose** с движком
**sing-box 1.14.9** (через `libbox.aar`).

Текущий статус: **этап 0 — технический прототип**. Реализовано подключение к
реальному VLESS-серверу через собственный `VpnService`, проверка `checkConfig`,
отображение реального состояния и внешнего IP.

- Репозиторий: https://github.com/PoNcHiK1337/hiki-vpn
- CI-сборка `libbox.aar` (arm64-v8a + armeabi-v7a): Actions → «Build libbox.aar».

## Структура

```
app/src/main/java/com/hiki/vpn/
├── HikiApplication.kt        # инициализация libbox
├── MainActivity.kt           # Compose UI, разрешение VPN
├── data/
│   ├── TestProfile.kt        # модель тестового профиля
│   └── ProfileStore.kt       # хранение в filesDir/test_profile.json
├── di/AppContainer.kt        # ручной DI
├── engine/
│   ├── EngineConfig.kt       # генератор конфигурации sing-box
│   ├── EngineStatus.kt       # общее состояние (StateFlow)
│   ├── IpChecker.kt          # проверка внешнего IP
│   ├── LibboxRuntime.kt      # Libbox.setup / checkConfig
│   ├── PlatformBridge.kt     # PlatformInterface: TUN, protect(), сеть
│   └── SingboxEngine.kt      # CommandServer: start/stop
├── service/HikiVpnService.kt # VpnService + foreground service
└── ui/                       # Compose-экран и тема
```

## Сборка libbox.aar

`libbox.aar` не хранится в репозитории. Два способа получить его:

1. **GitHub Actions** (рекомендуется): Actions → «Build libbox.aar» →
   Run workflow (тег `v1.14.9`) → скачать артефакт `libbox-...`.
2. **Локально в Termux** (проверено): см. `docs/PHASE_0_REPORT.md`, раздел
   «Сборка libbox.aar в Termux» (termux-ndk r30 + gomobile v0.1.12).

Положить файл в `app/libs/libbox.aar`.

## Сборка APK

```bash
cd ~/hiki-vpn
./gradlew :app:assembleDebug
# app/build/outputs/apk/debug/app-debug.apk
```

Требуется `local.properties` с `sdk.dir=...` (в Termux: `~/android-sdk`).

## Тестовый профиль

Сервер задаётся в приложении: «Тестовый профиль (VLESS)» → JSON → «Сохранить».
Файл: `/data/data/com.hiki.vpn/files/test_profile.json` (не попадает в git).

Формат и пример: `docs/TEST_PROFILE.md`.

## Лицензия

GPL-3.0 (из-за sing-box). Подробности: `LICENSE`, `docs/LICENSING.md`.
