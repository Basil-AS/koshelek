# Магнит — 8.132.0

Статическое исследование, 30.11.2026. Package `ru.tander.magnit`, versionCode 1589944; Android API 26–36 (min/target), compile 36. 4 APK, 14 DEX, 218569 уникальных определённых дескрипторов классов, 718333 уникальных пар класс/имя метода (включая ссылки, не число реализаций). ARM64: 8 имён SO. Application: `ru.tander.magnit.core.MagnitApplication`. Kotlin/Java, Compose, Retrofit, OkHttp, ZXing; наличие классов.

## Авторизация
Признаки OTP и отдельного Magnit ID:
- `ru.tander.magnit.magnit_core.data.login.repository.MagnitIdLoginRepositoryImpl`; `domain.login.interactor.OtpInteractorImpl`.
- `AuthorizationGenerateTokenResponseMapper`, `MagnitIdCheckOtpResponseEntityMapper`, `MagnitIdRequestOtpResponseEntityMapper`.
- `ru.tander.magnit.id.session.network.TokenRepositoryImpl`, `DeviceRepositoryImpl`; `magnit_core.data.session.repository.SessionRepositoryImpl`, `DeviceIdGenerator`; `TokenPrematureExpirationUseCaseImpl`.
Вывод: отдельно моделируются OTP, токены, устройство и сессия; точные способы доставки кода, контракт, сроки, защищённость хранилища и доступность стороннему клиенту неизвестны.

### OTP request trace recheck, 03.12.2026

Официальный RuStore APK 8.132.0 (versionCode 1589944), полученный 02.12.2026, SHA-256 `7f743026232c3ffd7d088fa4ae845cfc304d4bd5dd4d7a12c37764ae841925eb`; signer certificate SHA-256 `d067fde067781b17b4b8f2503182b923f29ea750f85c14f3b51c9959c6f2711a`.

`MagnitIdApi.authRequestOtp` задаёт `POST /v1/auth/otp`, заголовки `auth-phone-number`, nullable `x-cfids`, nullable `x-sa-token` и тело `AuthorizationSendOTPRequest`. DTO содержит `aud`, `phone`, nullable `captcha-token`, nullable `clientName` и `forceSMS`. `MagnitIdLoginRepositoryImpl$requestOtp$2` конструирует тело с фиксированным значением `captcha-token`, `clientName=null` и `forceSMS=true`; это литерал из официального APK, не динамическая CAPTCHA. `OtpInteractorImpl` берёт `cfids` и `saToken` из `AntifraudUseCase`; `AntifraudUseCaseImpl` отдаёт FACCT-данные только при включённом `IsFacctEnabledFeature`. Значения зависят от официального антифрод-компонента и не генерируются Koshelek.

Точечная декомпиляция официального APK 8.132.0 подтвердила условный lifecycle: `AntifraudUseCaseImpl.init()` при активном `is_facct_enabled_android` запускает `FacctUseCase.init()` и `KfpUseCase`; при выключенном флаге `c()` возвращает `null`. При включённом флаге OTP получает три значения из FACCT provider, а не вычисляет их из телефона/обычного device ID. Feature flag и выдачу этих значений определяет официальный runtime/backend; результат в аккаунте пользователя не установлен. Это не обосновывает отправку фиктивных заголовков и не даёт безопасного обходного способа.

На тестовом Android-стенде один запрос с полями официального DTO (включая фиксированный `captcha-token`) всё ещё вернул HTTP 400 `invalid request data`. Вызов сделан без `x-cfids`/`x-sa-token`, поскольку Koshelek не интегрирует официальный FACCT/KFP provider. Точный валидируемый атрибут сервер не назвал; этот результат не доказывает, что только антифрод-заголовки вызывают отказ. Не подделывать их и не объявлять OTP работающим.

### Официальный веб-вход на тестовом Android-стенде, 03.12.2026

На тестовом Android-стенде открыт официальный `https://my.magnit.ru/`. Страница описывает Магнит Онлайн с виртуальной картой, балансом бонусов и QR-кодом для кассы; вход ведёт на `my.magnit.ru/login`. До ввода телефона сайт запросил Yandex SmartCaptcha. CAPTCHA оставлена для ручного решения пользователем; автоматизированный обход, подстановка anti-fraud данных и запрос SMS не выполнялись. Это подтверждает доступность официального браузерного входа, но пока не подтверждает вход аккаунта, получение карты/QR/баланса или пригодность QR на кассе. Даже после проверки это будет браузерный маршрут, а не разрешённый API-контракт Koshelek. В текущей UI native OTP форма удалена после HTTP 400; добавлена ссылка на официальный сайт, чьи данные не импортируются в Koshelek.

CI APK из run `47042440553` установлен на тестовом Android-стенде; из раздела Магнита в Koshelek кнопка открыла официальный `my.magnit.ru` в Brave. Доступный текст страницы показал вход, но не SMS-код; маркетинговое согласие не менялось. Возврат в приложение оставил карточку Магнита открытой. Это подтверждает переход из приложения, но не вход, получение данных или принятие карты на кассе.

## Карта и QR
В `ru.tander.magnit.loyaltycard.card` присутствуют `QRInteractorImpl`, `QRCodeFormatter`, `QRData`, `QRType`, `LoyaltyCardSmartQrRepository`.
В classes14.dex подтверждены вызовы:
- `QRInteractorImpl.d` → `LoyaltyCardInteractor.d`, создание coroutine `loadCard$1`.
- `QRInteractorImpl.e` → `LoyaltyCardInteractor.c`, coroutine `generateQRData$1`.
- `QRInteractorImpl.a` → `LoyaltyCardInteractor.f`, coroutine `generateQRDataFlow`.
- `LoyaltyCardSmartQrRepository` конструктор подключает наблюдение событий сессии и действий.
- `loyaltycard.smartqr.domain.implementations.SmartQrInteractorImpl.c` → `SmartQrRepository.a` и combine-корутины; конструктор подключает auth events.
Также `SmartQrMergedState`, `QrEntity`, `TokensMerger`, `WarningsMerger` и `DynamicLoyaltyCardFeature`, `IsCardQrCodeOnSplashEnabledExperiment`. Целевой разбор тела `LoyaltyCardInteractor` подтвердил локальную генерацию кода TOTP (HMAC-SHA1, 6 цифр) из сущности карты с временным смещением. В `QRInteractorImpl` обнаружена ветка 5-секундного обновления для конкретного условия/типа QR; это не универсальный TTL. При отсутствии сессии метод может вернуть имеющуюся кэшированную карту, при активной сессии обновление карты уходит в фон. `FintechSmartQrRepository` означает, что платёжные компоненты Smart QR надо отделять от обычной лояльности. `network.paymentqr.V1TotpGenerateRequestPost` сам по себе не доказывает TOTP карты; вывод о TOTP основан на отдельном теле LoyaltyCardInteractor.

## Приватность
38 uses-permission в base; среди них AD_ID, контакты, геолокация, камера, NFC, READ_PHONE_STATE, Bluetooth, DETECT_SCREEN_CAPTURE/RECORDING. Классы AppMetrica, Firebase Analytics, AppsFlyer, Sentry, InAppStory, GMS, RuStore. `VpnEnabledMpaySmartQrComponentProviderImpl` — признак VPN-связанного компонента платёжного сценария, не доказательство слежки или блокировки приложения.

## Для Koshelek
Не считать QR просто номером карты. Модель должна учитывать разные типы кода, состояние сессии, обновление и недоступность. Статически подтверждена генерация TOTP, но формат/секрет не публикуются и не воспроизводятся; cashier acceptance, серверный контракт, доступность внешней интеграции и допустимость офлайн-показа неизвестны. Сначала отделить loyalty от оплаты и установить разрешённый интерфейс.

## Границы проверки
Статический анализ предоставленных APK: бинарный AndroidManifest.xml, ZIP, DEX string/type/class/method tables, выборочные invoke/const-string инструкции, при наличии нативные строки. Полный JADX/IL/Dart-декомпилятор недоступен. Приложение не запускалось, серверы не опрашивались, трафик и реальные кассовые операции не проверены. Названия классов/методов и строк не равнозначны подтверждению серверного контракта или активной функции. SDK в коде не доказывает отправку данных. Отпечатки сертификатов извлечены из v2/v3 signing block; криптографическая проверка подписей APK не выполнялась. Не публикуются секреты, ключи или персональные данные.

## Повторный статический аудит

[Отчёт и уровни доказательств M/C/R/H/U](../apk-audit/koshelek-apk-research.md) · [инвентарь файлов](../apk-audit/koshelek-apk-inventory.json). VersionCode совпадает с предыдущим исследованием; идентичность всех исходных APK по SHA-256 не установлена.

- **C:** Повторно подтверждены вызовы загрузки карты, получения QR-данных и времени-зависимой локальной генерации, события авторизации и отдельная ветка преимуществ. Кэш карточного объекта и готовность предъявляемого артефакта различаются.
- **R/U:** Точные условия прежней ветки кэша и интервала, универсальный TTL и принятие на кассе текущей проверкой не установлены. Не переносить защищённую генерацию или ключевой материал в Koshelek.

Результаты относятся к конкретным APK. Динамические тесты, серверный контракт, допуск Koshelek и кассовая работоспособность не подтверждены.
