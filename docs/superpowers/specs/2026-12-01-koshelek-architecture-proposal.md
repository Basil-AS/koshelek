# Koshelek: интеграционная архитектура и UX

**Статус:** local-first/integration-first направление одобрено. Архитектура и макеты Calm Ledger приняты как implementation baseline в рамках более позднего поручения автономно довести приложение до релиза; уточнения UI будут основаны на проверке реализации и фактической usability.

## Цель и продуктовая граница

Koshelek — Android-кошелёк программ лояльности, работающий без собственного backend. Основная ценность полноценного релиза — прямые разрешённые интеграции с магазинами: вход пользователя внутри Koshelek, сохранение и восстановление сессии, обновление токенов, получение карт, актуальных кодов, балансов и других разрешённых данных, а также поддерживаемое сканирование QR кассы. Ручная карта и ссылка на официальное приложение — резерв для магазинов без подключённого адаптера.

Не ограничивать исследование публичными API/SDK: изучать технически доступные пути, партнерские каналы и условия владельца программы. Публичная документация — одно из доказательств, не единственная допустимая форма описания. При этом факт вызова из APK не является разрешением и не доказывает текущий серверный контракт. Для каждого внешнего клиента до реализации нужны подтверждение права доступа и поддерживаемая multi-user авторизация. Не обходить device binding, подписи, anti-abuse, согласие, проверки целостности и кассовые подтверждения.

Первый внутренний этап может дать качественную офлайн-основу. Один разрешённый multi-user адаптер — интеграционная альфа. Цель первого полноценного релиза — не менее пяти магазинов, каждый с авторизацией внутри Koshelek, безопасной долговременной сессией, автоматическим renew/refresh по штатному flow, картами, актуальным кодом и всеми доступными данными программы лояльности. Конечная цель — все 13 магазинов и простое добавление новых адаптеров. Динамические/непроверенные действия не маскируются заглушками.

## Доказательная база и очередность

Все 13 приложений (36 исходных APK-файлов, включая split APK) проанализированы в границах, записанных в [сверке](../../../research/verification-2026-12-01.md); оценки внешних партнёрских путей и готовности приведены в [матрице интеграций](../../../research/integration-opportunities.md). Статический call path не подтверждает серверный ответ, срок кода, кассовое принятие, multi-user доступ или разрешение внешнему клиенту. В частности, только у исследованной версии ВкусВилл найден ясный входящий cashier-QR call path (`qr/getQRMobile/`); это не утверждение о других версиях и не готовый API-контракт.

Предварительный discovery порядок: (1) один общий пакет запросов владельцам программ/поставщикам и переговоры о собственном доступе, (2) отдельный VkusVill third-party API/reverse-scan spike, (3) direct discovery с Lenta/Magnit/Ulybka/X5, (4) WinLab/Auchan/Bristol vendor routes, далее Magnolia, SPAR, Dixy, KB. Приоритет пересматривать по внешнему interface, допуску Koshelek, безопасным client credentials и срокам тестирования; исторические integration cases не ранжируют магазины автоматически. Это порядок получения доказательств, не обещание очередности выкладки. Для каждого кандидата пересчитать приоритет по письменно подтверждённому multi-user допуску, contract/onboarding срокам, scopes, sandbox/кассовой среде, стабильности token lifecycle и поддерживаемому пользовательскому охвату.

## Архитектурное решение

```text
Compose UI
  └─ ViewModels → use cases → domain contracts
       ├─ CardRepository → Room (локальная карточная модель)
       ├─ AccountRepository / SessionVault → зашифрованные per-issuer/per-account credentials
       ├─ SnapshotRepository → коды/балансы/предложения с происхождением, временем и expiry
       ├─ IssuerAdapterRegistry → только реально встроенные и разрешённые адаптеры
       └─ BackupService → пользовательский AEAD архив; не системный backup

CameraX → offline decoder → add-card scan OR cashier-QR intake
Issuer adapter → direct HTTPS to approved issuer/provider; no Koshelek backend
ZXing Java core → barcode rendering from exact stored payload
```

Начать с одного Android app module с чёткими пакетами `wallet`, `scanner`, `issuer`, `sessions`, `snapshot`, `security`, `backup`. Отдельные Gradle modules оправданы только при появлении реальной границы сборки/ответственности. UI не получает произвольных URL или HTTP API. Реестр возможностей статичен в приложении: без загрузки исполняемых плагинов.

### Основные модели

- **LoyaltyCard:** локальный ID, магазин/issuer, точный исходный payload, symbology, display name, маскируемый номер, заметка, избранное/порядок/архив и timestamps. Не терять нули, регистр или служебные символы payload.
- **RetailerAccount / IssuerSession:** issuer + локальный account ID, состояние, разрешённые scopes/consent, зашифрованные credential references, expiry токена, версия refresh rotation, время последнего успеха и logout/revoke state. Несколько аккаунтов поддерживать только если issuer допускает; аккаунты и сессии строго изолировать.
- **CodeSnapshot:** непрозрачный код, источник, fetched-at, server expiry (если подтверждён), offline eligibility и freshness state. Интервал опроса не является сроком действия. Без подтверждённого TTL не обещать свежесть.
- **LoyaltySnapshot:** баланс/бонусы/предложения с серверным временем и сроком актуальности; не смешивать кэш с текущим значением.
- **CashierQrRequest:** исходные ограниченные bytes, формат, время сканирования, распознанный issuer/action и выбранный account. Это запрос, не карта, товар, оплата, чек или совершённая покупка.
- **IssuerCapabilities:** отдельные операции: connect/login, refresh, cards, code, balance, offers/history, logout/revoke, cashier QR, offline policy. Не выводить возможность одной операции из другой.

Адаптер предоставляет типизированные операции и typed errors: network unavailable, sign-in/consent required, expired/revoked session, rate limit, unsupported input, stale code, issuer error, cancellation. Не выполнять слепой повтор mutation после timeout; безопасный refresh-and-retry максимум один раз только для идемпотентного чтения.

## Сессии, токены и перезапуск

- OAuth/OIDC: использовать issuer-approved native flow; Authorization Code + PKCE через системный браузер/custom tab, если поддерживается владельцем. AppAuth брать только когда реальный issuer flow совместим. Client secret в APK запрещён.
- Не-OAuth: только подтверждённый или явно одобренный поток. Сохранять OTP/consent шаги и не хранить пароль, если доступна refreshable сессия.
- Данные Room содержат non-secret индекс и ciphertext; AES data key защищён Android Keystore. Для каждого ciphertext использовать AEAD associated data с issuer, account ID, record type и schema version.
- На старте восстановить состояния сессий; до сетевого действия оценить expiry и обновить только когда нужно. Для пары issuer/account — single-flight/mutex, чтобы параллельные запросы не перезаписывали rotating refresh token. Persist ротацию атомарно до успеха операции.
- На `invalid_grant`, явный revoke или безвозвратную ошибку перейти в `reauth-required`, не удаляя офлайн-карты. Выйти можно по одному аккаунту; вызвать официальный revoke endpoint, если он предусмотрен. Ротация refresh-токена не может быть атомарной одновременно на сервере и устройстве: если процесс погиб после выдачи нового токена сервером, но до его сохранения локально, не повторять старый токен вслепую; распознать восстановление сессии/`reauth-required` и сохранить независимые офлайн-карты.
- WorkManager подходит для отложенной синхронизации, не точного таймера. Периодическое выполнение имеет системные ограничения и не должно обеспечивать свежий QR. Короткоживущий код обновлять при foreground показе, соблюдая rate limit; точно показывать deadline/unknown.
- Запросить минимальные scopes. На удаление аккаунта отдельно спросить про локальные карты, если они не являются частью подтверждённого аккаунта.

## Хранение, офлайн и резервные копии

Room/SQLite хранит карты, account metadata, encrypted tokens/sessions, code/balance/benefit snapshots и schema version. Статические карты и весь их локальный поиск/показ работают offline и без GMS. Динамические снимки доступны offline только при подтверждённой issuer policy и неистёкшем сроке.

Шифровать чувствительные payloads, коды, сессии, балансы/персональные offers ключом, обёрнутым Android Keystore. Исключить БД, preferences и секреты из Android Auto Backup/device transfer отдельными правилами `dataExtractionRules` для API 31+ (cloud и device transfer) и `fullBackupContent` для API 23–30; одного XML недостаточно. Не писать токены, cookies, QR payload, номера и расшифрованные записи в логи, clipboard, notifications или crash traces. Key invalidation требует понятного восстановления через повторную авторизацию/пользовательский архив, без plaintext downgrade.

Использовать AES/GCM/NoPadding с тегом 128 бит и случайным IV, созданным криптопровайдером; сохранять IV с ciphertext и никогда не переиспользовать его для того же ключа. Версионировать envelope. Ключ обёртки уникален для установки; versioned wrapped data key хранится в локальном хранилище. Если ключевой alias утрачен/инвалидирован при наличии ciphertext, не создавать ключ молча: отличать потерю ключа от повреждения ciphertext и временной недоступности Keystore, не удалять данные при временной ошибке, сообщать о повторном входе/импорте при необратимой потере.

На Android 12+ исключать app data и из cloud backup, и из device-to-device transfer; для API 23–30 применять legacy rules. Уведомления не содержат сведений о картах, балансах или кодах; если они появятся — только скрытый/секретный preview. Не передавать секреты через WorkManager input/output, Intent или notification extras. Любая диагностика должна исключать URL query, Authorization/Cookie headers и issuer payloads. Динамические коды скрывать из screenshots и non-secure displays, а также из preview в Recents; проверить `FLAG_SECURE` на экранах показа кода. Разрешение камеры запрашивать только при запуске сканера; отказ сохраняет ручной сценарий.

Блокировка приложения — отдельная UI-защита, не auth-gating Keystore и не блокировка фонового обновления: системный BiometricPrompt с device credential fallback при возврате в foreground после настроенного idle/background периода; до разблокировки скрывать приватные экраны и Recents preview. Диагностические журналы не доступны как UI-контроль, пока нет реальной функции безопасного экспорта.

Зашифрованный экспорт/импорт — не блокер интеграционной альфы; после первого end-to-end adapter, до публичного релиза. По умолчанию архив содержит локальные карты, prefs и безопасные snapshots; никакие session tokens не экспортируются. Переносимый refresh token может попасть в отдельный opt-in архив только если issuer это разрешает. Не экспортировать пароль, shared client secret, device-bound key или non-transferable token. Нужны AEAD, парольная KDF, случайные salt/nonce, versioning, bounded input/parameters и атомарный import. Использовать поддерживаемую crypto-библиотеку; формат и параметры выбрать по отдельному security review.

## Кассовый QR и быстрое предъявление

Открыть доступное действие `Сканировать QR кассы` прямо из карточки магазина. Общий сканер доступен только если хотя бы один встроенный адаптер умеет разбирать поддерживаемый вход и маршрутизировать его. Сохранить короткую последовательность: камера → распознанные магазин/действие → одно понятное подтверждение → ответ issuer. До подтверждения не отправлять QR в сеть; не повторять mutation автоматически. Если магазин/тип QR не поддержан, сообщить это и предложить официальное приложение, не показывать фиктивный control.

Показ кода фиксирует область и размер, не анимирует сам QR/штрихкод; динамическая замена производится в неизменной рамке. Свежесть отображается текстом/значком, не только цветом. При уходе со страницы восстанавливать brightness/keep-screen-on state. Не обещать offline acceptance без подтверждённого правила.

## UX и визуальное направление

UX flow отражён в полных макетах Calm Ledger; по более позднему поручению о самостоятельной реализации они являются текущим design baseline без отдельного approval gate. Навигационная схема: список карт и подключённых аккаунтов; быстрое добавление (ручной ввод/камера/реально доступные магазины); карточка магазина с крупным кодом, балансом и возрастом данных; contextual cashier QR, только когда capability встроена; настройки приватности/сессий. Подключённые магазины явно отделяются от вручную сохранённых карт. Экран подключения объясняет права доступа и scopes.

Полные макеты пяти ключевых экранов для светлой и тёмной тем находятся в [визуальной концепции Calm Ledger](2026-12-01-koshelek-visual-mockups.html). Предыдущий moodboard [трёх направлений](2026-12-01-koshelek-visual-concepts.html) больше не является основой review; текущие макеты — концепция, ожидающая визуального одобрения. Мягкое выразительное движение допустимо в навигации и добавлении; код у кассы стабилен. Для сканера с кассовым QR: full-screen camera → summary → confirmation.

Стек перепроверен по официальным Android/Kotlin release notes и опубликованным метаданным Google Maven на 01.12.2026. Последний стабильный Android SDK — API 36; Android 17/API 37 остаётся beta, поэтому minSdk 29, compileSdk/targetSdk 36. Стабильная версия Compose, совместимая с API 36, — UI 1.11.4 через stable BOM 2026.06.01; Material 3 1.4.0 stable. Хотя Material 3 Expressive 1.5.0 стал stable в ноябре, его AAR требует minCompileSdk 37; Compose UI 1.13.0 требует 37.1. Для релиза остаёмся на stable SDK и воплощаем Calm Ledger через Material 3 1.4, собственные токены, формы, типографику и стабильные анимации; после выхода API 37 повторно оценить переход и совместимость всего toolchain. Выбранные версии: Kotlin/KGP 2.4.21, AGP 9.3.1, Gradle 9.6.0, JDK 17, Room 2.8.5 (не Room 3 KMP major), CameraX 1.7.0, Navigation Compose 2.9.8, WorkManager 2.12.0, ZXing Core 3.5.4 для рендера. Проверенные AAR metadata CameraX 1.7.0 и Navigation Compose 2.9.8 допускают compile SDK 36. Версия Navigation 2.10.1 уже требует compile SDK 37. Kotlin docs относят KGP 2.4.20–2.4.21 к fully supported AGP максимум 9.3.1 и Gradle максимум 9.7.0; поэтому выбран AGP 9.3.1 (stable, max API 37, min Gradle 9.5.0) и Gradle 9.6.0. При AGP 9 использовать встроенный Kotlin и KSP, не KAPT; Compose Compiler Plugin 2.4.21 выравнивает KGP с Kotlin, KSP начиная с 2.3.0 не привязан к номеру версии Kotlin и удовлетворяет runtime constraint AGP 9.0–9.5; последняя стабильная на 01.12.2026 версия KSP [2.3.14](https://github.com/google/ksp/releases) выбрана как стартовый pin, но совместимость Room processor должна быть подтверждена чистой сборкой. Проверить полный dependency graph чистой сборкой при создании проекта. Для offline-декодирования сравнить ZXing с bundled ML Kit 17.3.0 на целевых устройствах и выбрать наименьший вариант, который проходит usability/readability; bundled-модель работает offline без Play Services, Google Code Scanner/unbundled ML Kit не использовать. Смотреть официальный [Compose samples](https://github.com/android/compose-samples) как малые паттерны и [Now in Android](https://github.com/android/nowinandroid) как справочник, не копировать из него инфраструктуру. Не использовать устаревший `androidx.security:security-crypto`; использовать platform Android Keystore и проверенный JCA AEAD. Сборка не должна требовать GMS.

Доступность: touch target минимум 48dp, TalkBack говорит тип кода/свежесть, не payload; dynamic type, контраст, dark/light, reduced motion, landscape для нужных символогий. Цвет бренда магазина использовать как малый акцент, а не подмену собственной идентичности.

## Границы и безопасность интеграций

Koshelek не предоставляет backend, cloud sync, рекламу, обязательный профиль, аналитику, payment processing или собственные аккаунты. Приложение делает прямые HTTPS запросы issuer/provider с системными trust anchors и hostname verification; запрещены cleartext и trust-all менеджеры/переопределения проверки. Не вводить универсальный certificate pinning без подтверждённой необходимости: Android не рекомендует общее pinning; если issuer требует/предоставляет pinning, нужны backup key и поддерживаемый план ротации. Без обхода certificate pinning, App Attest/Play Integrity, device binding, подписи, rate limits, CAPTCHA или защитных проверок. Не автоматизировать скрытый WebView login и не собирать чужие session cookies. Разрешённые внешние пути могут быть API/SDK/OAuth или иной путь, который владелец явно одобрил для такого клиента.

Camera permission запрашивается только для сканирования; отказ не мешает ручному вводу. Не просить лишние phone/contact/location/storage permissions. QR считать враждебным вводом: ограничить размер и сложность парсинга, подтвердить issuer/action, отклонить неизвестные схемы.

## Качество и критерии релиза

- Основные локальные карты быстры, офлайн, без GMS; скан сохраняет точную строку/символику.
- Одна end-to-end, multi-user, issuer-authorized integration — порог альфы. Первый полноценный релиз требует минимум пяти магазинов, прошедших одинаковые auth/session/renew/cards/current-code/available-data/security gates. Не засчитывать интеграцию, если она требует ручного повторного входа при нормальном token expiry, или вшитого shared secret. Конечная цель — все 13.
- Все показываемые операции имеют реальный адаптер, наблюдаемый error/recovery state и поддержку backend/issuer permissions.
- Невозможность сети, истечение/отзыв/consent, повторное открытие после process death, вращение refresh token и изоляция двух аккаунтов проверены.
- Снимок динамического кода различает current, unknown expiry, expired, offline-ineligible, refreshing, failure; refresh cadence никогда не служит доказательством TTL.
- Reverse QR подтверждён end-to-end в тестовом/разрешённом окружении и не уходит до явного пользовательского действия.
- Автоматический Android backup исключён; импорт архива атомарен и устойчив к повреждению/неправильному паролю.
- TalkBack/font scale/reduced motion/high contrast и кассовая читаемость проверены на реальных устройствах.
- CI проходит unit, adapter contract, lint/static security checks и Android build; release собирается воспроизводимо, подписывается через CI-managed секреты и доставляется по проектному GitHub Release flow.

## Зафиксированные решения и граница review

- Один реальный магазин — интеграционная альфа; первый полноценный публичный релиз требует минимум **пять** независимо разрешённых интеграций. Каждая считается только при входе внутри Koshelek, долговременной сессии с восстановлением после перезапуска, автоматическом штатном refresh/renew, актуальной карте/коде и всех данных программы, доступных клиенту по разрешённым scopes. Интеграция без автоматического token lifecycle не входит в эти пять. Данные, которые сам issuer не предоставляет, обозначать как недоступные, не симулировать.
- Целевой охват — 13 магазинных приложений/программ лояльности из [матрицы](../../../research/integration-opportunities.md).
- Android: Kotlin, Jetpack Compose, Material 3 design foundation, Room 2.8.5, Android Keystore; minSdk 29, compileSdk/targetSdk 36. Только стабильные зависимости и без обязательного GMS.
- Совместимый стабильный набор на 01.12.2026: Kotlin/KGP 2.4.21, AGP 9.3.1, Gradle 9.6.0/JDK 17, Compose UI 1.11.4 + Material 3 1.4.0 через BOM 2026.06.01, Room 2.8.5, CameraX 1.7.0, Navigation Compose 2.9.8, WorkManager 2.12.0. Официальные источники: [Kotlin releases](https://kotlinlang.org/docs/releases.html), [AGP 9.3 release notes](https://developer.android.com/build/releases/agp-9-3-0-release-notes), [Kotlin Gradle compatibility](https://kotlinlang.org/docs/gradle-configure-project.html), [AGP/Gradle compatibility](https://developer.android.com/build/releases/about-agp), [AGP API versions](https://developer.android.com/reference/tools/gradle-api), [Compose BOM mapping](https://developer.android.com/develop/ui/compose/bom/bom-mapping), [Android 17 preview setup](https://developer.android.com/about/versions/17/setup-sdk), [AndroidX stable channel](https://developer.android.com/jetpack/androidx/versions/stable-channel), [Room](https://developer.android.com/jetpack/androidx/releases/room), [CameraX](https://developer.android.com/jetpack/androidx/releases/camera), [Navigation](https://developer.android.com/jetpack/androidx/releases/navigation), [WorkManager](https://developer.android.com/jetpack/androidx/releases/work), [ZXing](https://github.com/zxing/zxing/releases). Перепроверить версии и AAR compileSdk metadata при настройке сборки.
- Распространение: сначала подписанные артефакты GitHub Releases через CI, затем отдельный этап RuStore; перед публичным sideload перепроверить [Android Developer Verification](https://developer.android.com/developer-verification).
- Для каждого магазина независимо исследовать: (1) техническую осуществимость, (2) наличие интерфейса и onboarding, (3) разрешение использовать его из Koshelek, (4) совместимость клиентских credentials/config с публичным open-source APK. Shared secret в приложении запрещён. Неподтверждённое разрешение блокирует только этот adapter, не локальный wallet или другие интеграции.
- Нет backend Koshelek: прямые запросы только к issuer/provider по разрешённому клиентскому flow. Сессии, локальные карты и кэш — локально; AEAD data key защищён Keystore, ciphertext account-bound, системный backup исключён, plaintext fallback запрещён. Не использовать deprecated `androidx.security:security-crypto`.
- Общий QR scanner маршрутизирует только подтверждённые форматы. До сетевой операции — обзор и явное подтверждение. Сканирование доступно из карточки магазина и глобально при наличии хотя бы одного реального route.

Макеты [Calm Ledger в светлой и тёмной темах](2026-12-01-koshelek-visual-mockups.html) используются как текущая отправная точка. Пользовательский запрос на автономную реализацию снимает отдельный visual approval gate; runtime UI должен пройти визуальную и accessibility-проверку, а до подтверждённого доступа к конкретному магазину показывать только честные capabilities. Полный порядок этапов находится в [implementation plan](../plans/2026-12-01-koshelek-integration-first.md).
