# Устаревший тестовый профиль VLESS (этап 0)

> **Актуально только для совместимости.** Начиная с этапа 1 серверы добавляются
> в приложении на экране «Серверы» по ссылке `vless://…` или вручную, а хранятся
> в Room (чувствительные поля зашифрованы ключом Android Keystore).
>
> Файл `files/test_profile.json`, созданный на этапе 0, при первом запуске
> автоматически переносится в Room и переименовывается в
> `files/test_profile.json.legacy-backup`. Исходный файл не удаляется.

Старый формат JSON (секреты **не** хранятся в репозитории — файл лежит в приватном
каталоге приложения):

```
/data/data/com.hiki.vpn/files/test_profile.json
```

## Как это работало на этапе 0

1. Запустить HIKI VPN.
2. Нажать «Тестовый профиль (VLESS)».
3. Вставить JSON (см. ниже), нажать «Сохранить».
4. Нажать «checkConfig» — должна появиться строка `checkConfig: OK`.
5. Нажать «Подключить», разрешить VPN.

## Формат

| Поле | Тип | Обязательно | Описание |
|---|---|---|---|
| `name` | string | нет | Отображаемое имя |
| `server` | string | **да** | Адрес сервера (IP или домен) |
| `server_port` | int | **да** | Порт (1–65535) |
| `uuid` | string | **да** | UUID пользователя VLESS |
| `flow` | string | нет | `xtls-rprx-vision` или пусто |
| `tls` | bool | нет | TLS (по умолчанию `true`) |
| `sni` | string | нет | TLS Server Name |
| `allow_insecure` | bool | нет | Не проверять сертификат |
| `fingerprint` | string | нет | uTLS: `chrome`, `firefox`, `safari`, … |
| `transport` | string | нет | `""`, `ws`, `grpc` |
| `ws_path` | string | нет | Путь WebSocket |
| `ws_host` | string | нет | Host для WebSocket |
| `grpc_service_name` | string | нет | gRPC service name |

## Пример (VLESS + TLS + Vision)

```json
{
  "name": "my-vless",
  "server": "vpn.example.com",
  "server_port": 443,
  "uuid": "00000000-0000-0000-0000-000000000000",
  "flow": "xtls-rprx-vision",
  "tls": true,
  "sni": "vpn.example.com",
  "allow_insecure": false,
  "fingerprint": "chrome",
  "transport": "",
  "ws_path": "",
  "ws_host": "",
  "grpc_service_name": ""
}
```

Готовый шаблон: `examples/test_profile.example.json`.

## Соответствие ссылке `vless://`

```
vless://UUID@HOST:PORT?type=tcp&security=tls&sni=SNI&flow=xtls-rprx-vision&fp=chrome#name
```

- `UUID` → `uuid`
- `HOST` → `server`
- `PORT` → `server_port`
- `security=tls` → `tls: true`
- `sni` → `sni`
- `flow` → `flow`
- `fp` → `fingerprint`
- `type=ws` → `transport: "ws"`, `path` → `ws_path`, `host` → `ws_host`
- `type=grpc` → `transport: "grpc"`, `serviceName` → `grpc_service_name`

## Через ADB (альтернатива)

```bash
adb shell "run-as com.hiki.vpn sh -c 'cat > files/test_profile.json'" < profile.json
```

Работает только для debug-сборки.
