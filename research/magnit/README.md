# Магнит — 8.132.0

Статическое исследование, 30.11.2026. Package `ru.tander.magnit`, versionCode 1589944; Android API 26–36 (min/target), compile 36. 4 APK, 14 DEX, 218569 уникальных определённых дескрипторов классов, 718333 уникальных пар класс/имя метода (включая ссылки, не число реализаций). ARM64: 8 имён SO. Application: `ru.tander.magnit.core.MagnitApplication`. Kotlin/Java, Compose, Retrofit, OkHttp, ZXing; наличие классов.

## Авторизация
Признаки OTP и отдельного Magnit ID:
- `ru.tander.magnit.magnit_core.data.login.repository.MagnitIdLoginRepositoryImpl`; `domain.login.interactor.OtpInteractorImpl`.
- `AuthorizationGenerateTokenResponseMapper`, `MagnitIdCheckOtpResponseEntityMapper`, `MagnitIdRequestOtpResponseEntityMapper`.
- `ru.tander.magnit.id.session.network.TokenRepositoryImpl`, `DeviceRepositoryImpl`; `magnit_core.data.session.repository.SessionRepositoryImpl`, `DeviceIdGenerator`; `TokenPrematureExpirationUseCaseImpl`.
Вывод: отдельно моделируются OTP, токены, устройство и сессия; точные способы доставки кода, контракт, сроки, защищённость хранилища и доступность стороннему клиенту неизвестны.

## Карта и QR
В `ru.tander.magnit.loyaltycard.card` присутствуют `QRInteractorImpl`, `QRCodeFormatter`, `QRData`, `QRType`, `LoyaltyCardSmartQrRepository`.
В classes14.dex подтверждены вызовы:
- `QRInteractorImpl.d` → `LoyaltyCardInteractor.d`, создание coroutine `loadCard$1`.
- `QRInteractorImpl.e` → `LoyaltyCardInteractor.c`, coroutine `generateQRData$1`.
- `QRInteractorImpl.a` → `LoyaltyCardInteractor.f`, coroutine `generateQRDataFlow`.
- `LoyaltyCardSmartQrRepository` конструктор подключает наблюдение событий сессии и действий.
- `loyaltycard.smartqr.domain.implementations.SmartQrInteractorImpl.c` → `SmartQrRepository.a` и combine-корутины; конструктор подключает auth events.
Также `SmartQrMergedState`, `QrEntity`, `TokensMerger`, `WarningsMerger` и `DynamicLoyaltyCardFeature`, `IsCardQrCodeOnSplashEnabledExperiment`. Наличие `FintechSmartQrRepository` означает, что платёжные компоненты Smart QR надо отделять от обычной лояльности. `network.paymentqr.V1TotpGenerateRequestPost` не является доказательством TOTP для карты лояльности.

## Приватность
38 uses-permission в base; среди них AD_ID, контакты, геолокация, камера, NFC, READ_PHONE_STATE, Bluetooth, DETECT_SCREEN_CAPTURE/RECORDING. Классы AppMetrica, Firebase Analytics, AppsFlyer, Sentry, InAppStory, GMS, RuStore. `VpnEnabledMpaySmartQrComponentProviderImpl` — признак VPN-связанного компонента платёжного сценария, не доказательство слежки или блокировки приложения.

## Для Koshelek
Не считать QR просто номером карты. Модель должна учитывать разные типы кода, состояние сессии, обновление и недоступность. Сначала отделить loyalty от оплаты, проверить фактическую выдачу кода, TTL и офлайн-показ, затем наличие разрешённого интеграционного интерфейса. Точный QR payload, алгоритм, API и срок действия не установлены.

## Границы проверки
Статический анализ предоставленных APK: бинарный AndroidManifest.xml, ZIP, DEX string/type/class/method tables, выборочные invoke/const-string инструкции, при наличии нативные строки. Полный JADX/IL/Dart-декомпилятор недоступен. Приложение не запускалось, серверы не опрашивались, трафик и реальные кассовые операции не проверены. Названия классов/методов и строк не равнозначны подтверждению серверного контракта или активной функции. SDK в коде не доказывает отправку данных. Отпечатки сертификатов извлечены из v2/v3 signing block; криптографическая проверка подписей APK не выполнялась. Не публикуются секреты, ключи или персональные данные.
