# План реализации Koshelek

## 1. Текущее состояние

- Последний опубликованный подписанный prerelease: **[v0.1.10](https://github.com/Basil-AS/koshelek/releases/tag/v0.1.10)** (`versionCode=11`, SHA-256 `bc4b32b7aac65f2ed3d2590e6981bc11c3b1bb7b886335116c83f321f04dc9ef`).
- В ветке переработки (`feat/wallet-overhaul`) устранено противоречие с нерабочими реверс-клиентами магазинов:
  - удалены `retail/`, `X5RedirectActivity`, `EncryptedSessionStore` и разрешения `INTERNET` / `ACCESS_NETWORK_STATE`;
  - сохранены все 13 оригинальных иконок магазинов и расширен каталог до 29 сетей;
  - добавлены 11 форматов штрихкодов, `.pkpass` и `ACTION_SEND` импорт, Room v4, AEAD заметки (payload v2), `WalletArchive` v4, покарточная изоляция повреждённых записей, полноэкранный сканер CameraX, Calm Ledger 2.0 (сетка/список, поиск, сортировка, цвет), App Shortcuts, `FLAG_SECURE`, `BiometricPrompt` App Lock, адаптивная иконка и R8 shrinking;
  - добавлены `CHANGELOG.md`, `SECURITY.md`, шаблоны GitHub и `dependabot.yml`; релизный скрипт читает release notes из `CHANGELOG.md`, формирует CycloneDX 1.5 SBOM и `SHA256SUMS.txt`.

Исторические материалы статического аудита 13 сетей/36 APK сохранены в [research/](research/README.md).

## 2. Активная очередь задач

| Статус | Задача | Критерий готовности |
|---|---|---|
| В проверке (ветка `feat/wallet-overhaul`) | **V1 — Zero-network ядро и Calm Ledger 2.0** | Зелёные `:app:assembleDebug`, `:app:assembleRelease` (R8), `:app:lintDebug` (0 предупреждений в коде проекта), `:app:testDebugUnitTest`, `:app:checkLicense`, `unittest`, `shellcheck`, `osv-scanner`, `gitleaks`; в манифесте APK нет `INTERNET`/`ACCESS_NETWORK_STATE`. |
| Ожидает устройства | **R1 — Физическая приёмка обновлённого APK** | Проверка на устройстве API 29+: обновление поверх `v0.1.10` (`MIGRATION_3_4`), сканер с фонариком/фокусом/инверсией, `.pkpass` и `ACTION_SEND`, архив v4 с подтверждением пароля, TalkBack и независимый оптический сканер для всех 11 форматов. |
| Ожидает решения | **L1 — Выбор лицензии и очистка веток** | Выбрать open-source лицензию (`LICENSE`) и очистить устаревшие смерженные ветки на `origin`. |
| Вне релизного блока | **I1 — Официальные интеграции магазинов** | Начинать только при получении разрешённого public-client контракта (OAuth/API без общего секрета в APK и без обхода антифрода). |
| После релиза GitHub | **D1 — Дистрибуция в RuStore / F-Droid** | Подготовка карточки приложения, политики приватности и проверка прав на бинарные логотипы (если планируется публикация в магазинах). |

## 3. Правила приёмки

- Обновление выпуска требует увеличения `versionCode` в `version.properties` и сохранения существующего ключа подписи.
- Компиляция и unit-тесты не заменяют проверку на физическом устройстве и кассе; статусы фиксируются раздельно.
- Детали сценариев проверки — в [docs/ACCEPTANCE.md](docs/ACCEPTANCE.md).
