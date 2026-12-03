# Лента — 6.103.0

30.11.2026; package `com.icemobile.lenta.prod`, versionCode 13359; min API 26, target/compile 36. 4 APK; 7 DEX, 98134 уникальных определённых дескрипторов классов, 373100 уникальных пар класс/имя метода (включая ссылки); 13 ARM64 SO. Application `ru.app.LentaApplication`. Kotlin/Java, Compose, признаки KMP (`com.lenta.kmp`), OpenAPI-generated модели, Retrofit/OkHttp, ZXing.

## Авторизация
`com.lenta.kmp.gateway.v1.AuthApi` содержит callAuthStart, sendAuthCode, verifyAuthCode (default wrappers); v2 AuthApi — sendAuthCode, verifyAuthCode. `com.lenta.platform.auth.AuthApi` предоставляет фабрики EnterPhone, EnterSms, ConfirmPhoneCall, AuthMethodSelection. `AuthRepositoryImpl` и V2 содержат socialAuthStart/socialAuthValidate; `com.gateway.api.v2.api.AuthApi` — deleteUserSession, revokeUserSession. Признаки нескольких вариантов входа и сессий; конкретная активная конфигурация неизвестна.

## Карта №1
- `org.openapitools.client.apis.BonusCardsApi.getBonusCards`, `com.a65apps.cardnumberone.data.repository.BonusCardsRepositoryImpl.getBonusCards`.
- `com.gateway.api.v1.BonusCard`: getCardCode, getCardNumber, getCardStatus, getCardType. `BonusCardsResponse`: getCards, getTimeInterval, getBadges, getSubscriptionStatus.
- `BonusCardsTimeIntervalRepositoryImpl`: bonusCardsExpiredFlow, canFetchBonusCards, getActiveBonusCards, updateBonusCards, updateFromFullscreenSetValue. В classes.dex конструктор создаёт timerFlow и logoutFlow и вызывает AuthStatusDataSource.isAuthorizedFlow.
- `CachedBonusCardsRepositoryImpl.getUserBonusCards` в classes.dex вызывает PreferencesApi.getUserBonusCards и Gson TypeToken; setUserBonusCards создаёт BonusCards.Card и вызывает PreferencesApi.setUserBonusCards.
- `BonusCardDatamatrixKt`: BonusCardDatamatrix, CardDatamatrix, DatamatrixBarcode; отдельные legacy barcode и fullscreen barcode экраны; middleware GetBonusCards, CachedBonusCards, BonusCardsExpiredObserve.
Вывод: `BonusCardsRepositoryImpl.getBonusCards()` передаёт `ApiOptions("LOY")`; кэш сериализует карты. `BonusCardsTimeIntervalRepositoryImpl.updateBonusCards` использует `validForSeconds`, а при null/неположительном значении ставит 300 секунд до повторного допуска fetch. Это клиентский интервал обновления списка, не доказанный TTL предъявляемого кода. Есть реакция на expiry/logout и Data Matrix UI наряду с legacy barcode. Не утверждаем, что каждый код обязательно Data Matrix, действителен офлайн или меняется каждые N секунд. Payload неизвестен. QR для выдачи заказов — отдельный сценарий.

## Приватность
35 uses-permission; AD_ID, геолокация, камера, RECORD_AUDIO, CALL_PHONE, WRITE_SETTINGS, DETECT_SCREEN_CAPTURE. Классы AppMetrica, Firebase Analytics, Adjust, Mindbox, Sentry, InAppStory, GMS, RuStore.

## Для Koshelek
Data Matrix следует включить в набор форматов. Разделить номер карты, предъявляемый код, статус, тип и время жизни; учесть обновление при открытии и сброс сессии. Проверить фактический запрос выдачи кода и смысл timeInterval, правила работы кэша, активный формат и официальный путь интеграции.

## Границы проверки
Статический анализ предоставленных APK: бинарный AndroidManifest.xml, ZIP, DEX string/type/class/method tables, выборочные invoke/const-string инструкции, при наличии нативные строки. Полный JADX/IL/Dart-декомпилятор недоступен. Приложение не запускалось, серверы не опрашивались, трафик и реальные кассовые операции не проверены. Названия классов/методов и строк не равнозначны подтверждению серверного контракта или активной функции. SDK в коде не доказывает отправку данных. Отпечатки сертификатов извлечены из v2/v3 signing block; криптографическая проверка подписей APK не выполнялась. Не публикуются секреты, ключи или персональные данные.

## Повторный статический аудит

[Отчёт и уровни доказательств M/C/R/H/U](../apk-audit/koshelek-apk-research.md) · [инвентарь файлов](../apk-audit/koshelek-apk-inventory.json). VersionCode совпадает с предыдущим исследованием; идентичность всех исходных APK по SHA-256 не установлена.

- **C:** Ответ содержит список инструментов с отдельными code, number, status, type. BonusCardDatamatrixKt.CardDatamatrix использует generateSquareDataMatrix → BarcodeFormat.DATA_MATRIX; legacy NewBarcodeKt.NewBarcode и BarcodeKt.Barcode используют BarcodeFormat.PDF_417. Оба формата связаны непосредственно с loyalty UI.
- **C/R:** Подтверждены отдельные состояния обновления списка и validForSeconds; резервное значение 300 с относится к прежнему анализу и не означает TTL кода. Формат — свойство представления, а не магазина. Правила офлайн-приёма не установлены.

Результаты относятся к конкретным APK. Динамические тесты, серверный контракт, допуск Koshelek и кассовая работоспособность не подтверждены.

## HTTP 403 на запросе кода и контракт транспорта

По проверке пользователя на установленной сборке HTTP 403 возникает сразу после ввода телефона, до ввода SMS-кода. Это не подтверждённая отправка OTP.

В исходниках APK `NetworkHeadersBuilder.commonHeaders` строит базовые headers `DeviceId`, `Client`, `AuthToken`, `SessionToken`, `Created`, `LocalTime`, `RequestId`, `X-Retail-Brand`, `AdvertisingId`, `Att`, `MarketingPartnerKey`, `User-Agent`, `X-Storefront-Labels`, `X-Platform`, `AppStore` и условный `Experiments`/`Adid`. `NetworkHeadersBuilder.sign` добавляет отдельную подпись Qrator по методу и пути запроса, секундному timestamp и одной из временных солей; `QratorSigner` зависит от `NetworkClockStore`/server clock. Текущий `LentaRepository` отправляет только часть статических полей и не воспроизводит транспортный контекст или Qrator-подпись. Поэтому его 403 нельзя объяснять одной ошибкой JSON body, а подставлять пустые/выдуманные значения или переносить антибот-подпись без подтверждённого доступа не следует.

Следующий разрешённый шаг — получить от Ленты контракт для стороннего клиента или sandbox/credential set, который включает допустимый транспорт и авторизацию. Пока этого нет, OTP, токены, карта, баланс и кассовый код Ленты не подтверждены. Сам факт наличия в APK нескольких вариантов `/auth/code/send` и `/auth/code/verify` не выбирает рабочую версию gateway.

## Проверка официального сайта на тестовом Android-стенде

03.12.2026: из Koshelek открыт официальный сайт Ленты в браузере телефона. Перед вводом номера снята только предварительно отмеченная галочка маркетинговых сообщений; обязательное согласие с правилами программы оставлено. После отправки номера сайт перешёл на форму ввода SMS-кода с возможностью повторной отправки; ошибка на этом шаге не отображалась. Код не читался и не вводился агентом. Поэтому проверено достижение OTP-экрана сайта, но не завершение авторизации, карта, бонусы, штрихкод/QR или кассовое предъявление. Браузерная сессия не импортируется в Koshelek.
