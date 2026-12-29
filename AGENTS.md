# Работа над Koshelek

Активная очередь задач — [ROADMAP.md](ROADMAP.md), приёмка — [docs/ACCEPTANCE.md](docs/ACCEPTANCE.md), изменения — [CHANGELOG.md](CHANGELOG.md).

- Последний опубликованный подписанный релиз в GitHub Releases: `v0.1.10` (`versionCode=11`). Не менять существующий ключ подписи APK и не удалять пользовательские данные при обновлении.
- Текущая ветка переработки перевела приложение на **zero-network архитектуру** (без `INTERNET` и `ACCESS_NETWORK_STATE`): нерабочие реверс-клиенты магазинов (`retail/`, `X5RedirectActivity`) удалены. Возврат нативной интеграции допустим только при появлении официального разрешённого public-client контракта.
- Сохранять все 13 оригинальных офлайн-иконок в `app/src/main/res/drawable-nodpi/brand_*` и стабильные `RetailerBrand.id`.
- Сохранять обратную совместимость миграций Room (`1→2→3→4`), payload шифра (`v1`–`v2`) и архива `KOSHWLT1` (`v1`–`v4`).
- Точное значение и формат карты не менять; неизвестный формат штрихкода не подменять на `CODE_128`.
- В тестах использовать только синтетические данные. Не публиковать аккаунты, OTP, токены, локальные пути и служебные файлы агента (`.agents/`, `.agent/`, `GEMINI.md`).
- Обязательные проверки перед завершением задачи: `./gradlew --no-daemon :app:assembleDebug :app:assembleRelease :app:lintDebug :app:testDebugUnitTest :app:checkLicense`, `python3 -B -m unittest discover -s .github/scripts -p 'test_*.py'`, `shellcheck .github/scripts/publish-prerelease.sh`, `osv-scanner` и `gitleaks`.
- Не заявлять проверку на физическом устройстве/эмуляторе или кассе, если выполнялась только сборка.
