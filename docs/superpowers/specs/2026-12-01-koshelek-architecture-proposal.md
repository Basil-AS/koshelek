> Исторический документ. Активная очередь и критерии выпуска находятся в [ROADMAP.md](../../../ROADMAP.md). Сохраняется для обоснований; не требует повторного выполнения завершённых исследований и не блокирует офлайн-prerelease.

# Koshelek: архитектура и UX

**Статус:** действующая спецификация. Продуктовые границы и Full gate определены в [DESIGN.md](../../../DESIGN.md), порядок реализации — в [плане](../plans/2026-12-01-koshelek-integration-first.md). Архитектура основана на [повторных APK-аудитах](../../../research/apk-audit/README.md) и [матрице интеграций](../../../research/integration-opportunities.md).

Нативный local-first Android-клиент без собственного backend. Один Gradle-модуль с логическими границами; независимые адаптеры и capability-driven UI. Поддерживаемые кассовые способы, авторизация, карта, инструмент и артефакт имеют независимые состояния. Реальные интеграции развиваются по вертикальным срезам, без заранее разросшегося framework.

## Архитектурная модель

### Разделение объектов

| Сущность | Назначение | Важные свойства |
|---|---|---|
| `IssuerDescriptor` | Статический каталог программ | Стабильный issuerId, display name, регион/оператор при необходимости; не хранит секретов и не обещает интеграцию |
| `ManualCard` | Локально добавленная карта | id, optional issuerId, label, точный payload, symbology, порядок, избранное, заметка |
| `IssuerAccount` | Подключённый аккаунт | Локальный accountId, issuerId, consent/scopes, masked label, состояние подключения |
| `SessionRecord` | Авторизационное состояние | Account-bound encrypted credential reference, срок/renewal, версия записи, последнее состояние |
| `LoyaltyInstrument` | Карта/иной инструмент программы | Stable issuer reference, card number при наличии, тип, active/blocked/unknown, связи с accountId |
| `PresentationArtifact` | То, что действительно предъявляется | instrument ref, purpose, payload/renderer input, symbology, источник, наблюдение, validity, usage policy, offline eligibility |
| `LoyaltyDataSnapshot` | Балансы, предложения, история | Отдельная freshness на конкретный набор данных; не смешивать данные разных аккаунтов |
| `CheckoutIntent` / `CheckoutResult` | Входящий кассовый сценарий | Предмет операции, выбранный аккаунт, состояние подтверждения и проверенный результат |

Для `ManualCard` не требуется фальшивый `IssuerAccount`. У аккаунта может не быть предъявляемого инструмента, если программа использует другой кассовый способ. Не хранить секреты в модели, которую UI сериализует в навигацию.

### Код и формат

`PresentationArtifact` не обязан содержать номер карты и не обязан быть QR. Минимальный набор форматов первой инженерной версии: QR, Code 128, EAN-13, UPC-A, PDF417, Data Matrix. Расширение набора — по тестируемому спросу. Тип карты (`REGULAR`, `PRO`, брендированный и др.) не равен типу штрихкода.

Политика кодов задаётся отдельными параметрами:

- `source`: manual, provider-issued, provider-managed, verified offline — только подтверждённые варианты;
- `validity`: unknown, explicit deadline, issuer-confirmed non-expiring, provider-managed;
- `usage`: reusable / single-use / unknown, с отдельным состоянием consumed или uncertain;
- `offlineEligibility`: permitted / prohibited / unknown;
- `observedAt`: момент получения; при наличии официального server time сохраняется источник;
- `refreshHint`: время следующего допустимого или рекомендуемого обновления, отдельно от validity;
- `status`: current / cached-valid / stale / unavailable / blocked / unknown, вычисляемый на основе подтверждённой политики, а не наличия строки.

Не использовать `expiresAt = null` как универсальное обозначение статического кода. Не превращать неизвестный TTL в произвольные 30/60/120/300 секунд. Не сохранять и не предъявлять автоматически одноразовый либо не разрешённый офлайн артефакт.

### Состояния сессии и предъявления

Сессия имеет собственный lifecycle: disconnected, connecting, active, renewal-in-progress, reauth-required, revoked, transient-error. Отдельно определяется доступность кассового маршрута: ready, preparing, offline-allowed, unavailable, provider-setup-required, blocked, unknown. Отдельно — статус полученных балансов и других данных.

Токен и readiness QR не связываются одним boolean. Это важно для Перекрёстка и подобных приложений с отдельным issuer-managed состоянием предъявления. При этом Koshelek не реализует закрытые генераторы, извлечение ключей, подмену устройств или собственный аналог защищённой регистрации: интеграция использует поддерживаемый внешний контракт либо официальный компонент, если он существует и совместим с архитектурой.

### Границы кода

```text
app / design
  -> wallet feature: local cards, list, presentation
  -> connected feature: accounts, verified issuer data
  -> scanner: card capture / supported checkout intake
  -> settings: security, import/export

Core
  -> CardRepository / AccountRepository / SnapshotRepository
  -> SessionCoordinator + SessionVault
  -> minimal IssuerAdapter registry
  -> BarcodeRenderer / BarcodeDecoder
  -> RecordCipher + ArchiveCodec

Per-issuer adapter
  -> only documented and approved provider/client contracts
  -> optional checkout presentation or cashier scan capability
  -> normalized data and typed errors
```

Оставить один Android Gradle-модуль `app` на начальном этапе. Пакеты организовывать по пользовательским функциям и реальным границам: `app`, `design`, `wallet`, `scanner`, `issuer`, `sessions`, `snapshot`, `security`, `backup`, `integration/<id>`. Не создавать отдельные build-модули на каждый магазин без фактической необходимости. Контракты находятся в `issuer`, конкретные реализации — только в `integration/<id>`.

### Минимальные контракты интеграций

Не вводить общий язык запросов, универсальный сетевой DSL или динамически загружаемые исполняемые плагины. На первом этапе достаточно следующих концептуальных границ:

| Граница | Обязанность |
|---|---|
| Account connection | Начать и завершить согласованный flow входа/consent, восстановить/закрыть состояние |
| Session maintenance | Поддерживать авторизацию штатным способом; сообщать о reauth, revoke, временных ошибках |
| Loyalty read | Получать инструменты, допустимые артефакты и данные по разрешённым scopes |
| Presentation capability | При необходимости подготовить актуальный артефакт через официальный поддерживаемый механизм |
| Cashier intake capability | Распознать поддерживаемый вход, объяснить действие и выполнить только подтверждённую операцию |

Использовать типизированные результаты: network unavailable, cancellation, rate-limited, unsupported, stale, blocked, consent required, auth revoked, provider error, outcome uncertain. Не предписывать всем issuer одинаковый набор методов или фальшивый no-op для неподдерживаемой функции. Перед началом реализации первого адаптера проверить эти границы на реальном разрешённом контракте и упростить их, если это возможно.

### Хранение и безопасность

Room/SQLite, локальная metadata и encrypted records. Проектировать schema и `RecordCipher` совместно. Чувствительный payload карты, коды и сессионные данные не проходят через временные plaintext-таблицы в рабочих сборках. Поиск по пользовательским именам и безопасным метаданным отделён от чувствительных данных; не создавать индекс открытых номеров или кодов по умолчанию.

Android Keystore защищает пер-инсталляционный ключ обёртки. AEAD AES-GCM с provider-generated свежим IV, версионированным envelope и associated data, связывающей issuer/account/record/schema. Нет plaintext fallback, нет безусловного удаления БД при временном сбое Keystore, нет создания нового ключа поверх существующего ciphertext без явной процедуры восстановления. При окончательной потере ключа — понятный reauth/import, локальные пользовательские данные не удалять без подтверждения.

Backup exclusion с правилами для API 29–30 и API 31+ (cloud и transfer), а не только `allowBackup=false`. Отдельное защищённое логирование без payload, токенов, cookies, URL query, Authorization/Cookie headers и личных данных. BiometricPrompt/device credential — опциональный foreground UI gate, не способ сделать background refresh зависимым от разблокировки приложения. Динамические чувствительные коды скрывать из screenshots/Recents/non-secure displays; политика для ручных карт может быть отдельной настройкой.

Single-flight по issuer/account; ротация credentials атомарно сохраняется локально до объявления успеха. Учитывать невозможность общей атомарности между сервером и устройством: при потере процесса между server rotation и local commit не повторять старый токен вслепую. Ошибка auth может вызвать один поддерживаемый refresh/retry для безопасного идемпотентного чтения; checkout mutation не повторять автоматически. Rate limits соблюдаются. TLS с системной проверкой, без trust-all, cleartext и обхода защит.

### Таймеры и обновления

При открытии карты использовать безопасный локальный путь и при необходимости выполнять обновление в foreground с отменой при уходе с экрана. WorkManager использовать только для допускающей отложенное выполнение синхронизации данных, а не как гарантию секундного обновления QR. Не делать фоновый polling всех магазинов.

Хранить подтверждённое время сервера/источник и момент наблюдения, проверять изменения wall clock, восстановление после процесса/перезагрузки и неизвестное состояние. Для локального countdown можно использовать монотонный источник времени при известных предпосылках, но не восстанавливать TTL из старого elapsed time после перезагрузки. При невозможности надёжно оценить срок — unknown/reauth/refresh, а не ложный Current.

### Контекст, наборы и срок действия (уточнение по всем 13 программам)

- ВинЛаб: при подтверждённой семантике хранить deadline как Instant, исходный offset/источник и момент наблюдения; не сериализовать абсолютный срок как LocalDateTime без zone/offset. Некорректный/неоднозначный формат → unknown, не guessed TTL. Проверять смену timezone/DST/wall clock, reboot и выбранного магазина.
- Улыбка радуги/Лента/Бристоль: согласованно сохранять инструмент, связанные артефакты и snapshot generation одной локальной транзакцией, не смешивая accountId, issuer, purpose и подтверждённый context. Набор кодов допустим только при документированной batch/selection/usage/offline policy; не придумывать локальные правила выбора и не хранить запрещённые артефакты. При частичном ответе, race, logout или смене контекста исключить несовместимый snapshot. Не пересчитывать срок истёкшего кода при восстановлении из кэша.
- Магнолия/ВинЛаб/X5: credential realm/audience и scope задаются фактическим контрактом. Не предполагать взаимозаменяемость токена магазина, loyalty/history, sibling brand. Общая инфраструктура появляется только после реальных срезов. Для сетевых клиентов — разрешённые HTTPS origins и политика redirect, с запретом отправки секретов на иной origin. Удалённая конфигурация и сканируемый ввод не дают произвольного маршрута.
- SPAR: status action и eligibility бонусов отличаются от выдачи/валидности кода. Не инициировать status mutation при рендере без подтверждённой семантики и допустимости, не повторять неопределённый результат. Не требовать контакты/геолокацию/device spoofing.
- Красное & Белое: promo/discount artifact, основной loyalty instrument и внешние чековые/товарные данные — разные purpose. Только подтверждённый checkout засчитывается в Full.

Детальные основания: [аудит второй партии](../../../research/apk-audit/remaining-seven-apk-research.md), [индекс двух аудитов](../../../research/apk-audit/README.md).

## Дополнительные обязательные технические ограничения

- AES-GCM с 128-битным tag и provider-generated random IV; версионированный envelope. Запрещены plaintext fallback, самовольное пересоздание ключа при существующем ciphertext и удаление данных при временной ошибке.
- dataExtractionRules (API 31+, cloud/device transfer) и fullBackupContent (API 29–30) явно исключают БД, preferences и секреты. Не передавать чувствительные значения через WorkManager input/output, Intent, notifications, clipboard или crash traces.
- Для OAuth/OIDC при поддержке issuer использовать Authorization Code + PKCE через системный браузер/Custom Tabs; AppAuth только при совместимом контракте. Не собирать чужие cookies через скрытый WebView, не хранить пароли для обхода reauth.
- HTTPS с системными trust anchors и hostname verification. Не использовать trust-all, cleartext или обход защит. Pinning только при подтверждённом требовании с поддерживаемой ротацией. Scope минимальны.
- Системный BiometricPrompt/device credential защищает foreground UI, не блокирует допустимый background refresh. Для чувствительных динамических кодов проверить FLAG_SECURE и скрытие Recents. Камера запрашивается при использовании; отказ не мешает ручной карте.
- Архив: версионированный AEAD envelope, стойкая парольная KDF, случайные salt/nonce, bounded input/parameters, атомарный import. Сессии, одноразовые коды, device-bound key и non-transferable secrets не экспортируются в базовом формате. Дополнительный перенос issuer data возможен лишь при подтверждённом разрешении и отдельном security review.

## Интерфейс и сканирование

Сохранить Calm Ledger как исходную визуальную систему, не привязывая продукт к пиксельно идентичным HTML-макетам. Основной сценарий — быстрое использование у кассы.

| Экран | Изменение |
|---|---|
| Главная | Быстрые карточки, избранное, поиск; ручные и подключённые карты различимы. Не показывать unsupported магазины как подключаемые |
| Добавление | Ручной ввод/камера доступны всегда; подключение магазина показывается только если реально поддерживается |
| Карта / аккаунт | Код и кассовое действие имеют приоритет; поддержка нескольких инструментов/представлений без навязчивого переключения; отдельно бонусы и свежесть |
| Предъявление | Неизменная рамка, контраст и quiet zone; для длинного PDF417 — проверяемая ориентация; яркость повышается только на экране кода и восстанавливается на выходе |
| Сканирование | Явный контекст «добавить карту» или «сканировать кассу»; распознавание товара, чека, платежа не запускается автоматически |
| Ошибки | Нет сети, неизвестная валидность, блокировка, истечение согласия, временная ошибка, необходимость повторного входа — разные состояния |
| Настройки | Управление аккаунтами, приватностью и архивами; не показывать недоступные настройки |

CameraX остаётся базой камеры. Сравнить ZXing JVM и bundled ML Kit по реальному устройству без GMS, размеру, скорости и качеству распознавания. Для рендера — ZXing Core как исходный кандидат. Точная символика, payload, ведущие нули, кодировка, контрольные цифры и допустимые параметры не должны изменяться молча. При ошибке валидации показывать результат и запрашивать исправление, а не генерировать другой код.

Проверки читаемости на кассовом оборудовании важнее визуальной декоративности. Для PDF417 и Data Matrix проверить размеры/плотность, поворот, quiet zone, контраст, разные дисплеи и сканирование с экрана. Не считать успешный decode собственной библиотекой доказательством приёма реальным POS. Кассовый QR до подтверждения не вызывает сеть; один успешный scan event не должен дублироваться из-за нескольких кадров камеры.

Макеты: [Calm Ledger light/dark](2026-12-01-koshelek-visual-mockups.html). [Moodboard](2026-12-01-koshelek-visual-concepts.html) — исторические варианты. Фактический UI проверяется на реальных устройствах, отдельного approval gate нет.

## Стек и исходные ограничения сборки

Kotlin, Compose, Material 3, minSdk 29, compile/target 36. Базовые Gradle pins и lockfile являются фактическим источником версий для build foundation. Следующие сведения о версиях сохранены как историческая проверка от 01.12.2026, а не новая проверка их актуальности или обязательство подключить все библиотеки сразу:

Стек перепроверен по официальным Android/Kotlin release notes и опубликованным метаданным Google Maven на 01.12.2026. Текущий проверенный baseline проекта: minSdk 29, compileSdk/targetSdk 36. [Android 17](https://developer.android.com/about/versions/17) и новые стабильные версии AndroidX требуют повторной оценки перед обновлением toolchain; не считать API 36 последним стабильным. Стабильная версия Compose, совместимая с API 36, — UI 1.11.4 через stable BOM 2026.06.01; Material 3 1.4.0 stable. Хотя Material 3 Expressive 1.5.0 стал stable в ноябре, его AAR требует minCompileSdk 37; Compose UI 1.13.0 требует 37.1. Для релиза остаёмся на stable SDK и воплощаем Calm Ledger через Material 3 1.4, собственные токены, формы, типографику и стабильные анимации; перед переходом на API 37 проверить совместимость всего toolchain. Выбранные версии: Kotlin/KGP 2.4.21, AGP 9.3.1, Gradle 9.6.0, JDK 17, Room 2.8.5 (не Room 3 KMP major), CameraX 1.7.0, Navigation Compose 2.9.8, WorkManager 2.12.0, ZXing Core 3.5.4 для рендера. Проверенные AAR metadata CameraX 1.7.0 и Navigation Compose 2.9.8 допускают compile SDK 36. Версия Navigation 2.10.1 уже требует compile SDK 37. Kotlin docs относят KGP 2.4.20–2.4.21 к fully supported AGP максимум 9.3.1 и Gradle максимум 9.7.0; поэтому выбран AGP 9.3.1 (stable, max API 37, min Gradle 9.5.0) и Gradle 9.6.0. При AGP 9 использовать встроенный Kotlin и KSP, не KAPT; Compose Compiler Plugin 2.4.21 выравнивает KGP с Kotlin, KSP начиная с 2.3.0 не привязан к номеру версии Kotlin и удовлетворяет runtime constraint AGP 9.0–9.5; последняя стабильная на 01.12.2026 версия KSP [2.3.14](https://github.com/google/ksp/releases) выбрана как стартовый pin, но совместимость Room processor должна быть подтверждена чистой сборкой. Проверить полный dependency graph чистой сборкой при создании проекта. Для offline-декодирования сравнить ZXing с bundled ML Kit 17.3.0 на целевых устройствах и выбрать наименьший вариант, который проходит usability/readability; bundled-модель работает offline без Play Services, Google Code Scanner/unbundled ML Kit не использовать. Смотреть официальный [Compose samples](https://github.com/android/compose-samples) как малые паттерны и [Now in Android](https://github.com/android/nowinandroid) как справочник, не копировать из него инфраструктуру. Не использовать устаревший `androidx.security:security-crypto`; использовать platform Android Keystore и проверенный JCA AEAD. Сборка не должна требовать GMS.

Вводить зависимости только при необходимости рабочего среза. Перед изменением SDK или зависимостей проверить совместимость toolchain, стабильность, лицензии и AAR metadata; проверить запуск без GMS. Не добавлять аналитические SDK. Room, Keystore, CameraX и декодер — ранний локальный срез; HTTP/OAuth/WorkManager и общие интеграционные абстракции — по подтверждённой потребности адаптера.

## Качество и критерии

[Матрица тестирования и release gates](../plans/2026-12-01-koshelek-integration-first.md#9-проверки-качества) определяет unit, storage, session, contract, scanner, UI и физические кассовые проверки. Подписанный CI APK, checksum, SBOM/license inventory и release notes; GitHub Releases сначала, RuStore позже. Не считать статический анализ или fixture-тест доказательством работы сервера.
