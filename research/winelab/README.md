# ВинЛаб — 5.35.0

Package `ru.winelab`, versionCode 5350, min API 26, target/compile API 36. Application `ru.winelab.MainApplication`. Получен основной APK, дополняющий ARM64, xxxhdpi и ru split из предыдущей партии. Base требует ABI и density split. Все четыре части имеют одинаковые package/versionCode и извлечённый SHA-256 сертификата v2/v3: `dc60e058b6a324ef0a04e6fd266fd53a634140be0eaf0b98eed220d669103a64`. Подписи криптографически не валидировались.

Base: 135959268 байт; SHA-256 `26eb2676534e8d886a71ba88bac3979f9c63eda177ac01c6d64022ef027828d9`. Итого комплект 171521194 байта. 10 DEX, 95440 уникальных определённых дескрипторов классов, 486888 уникальных пар класс/имя метода (включая ссылки), 10 различных имён SO.

## Стек

Kotlin/Java, Compose, Retrofit, OkHttp, Kotlin Serialization, ZXing, DataStore (признаки). Есть libnative-keys-container.so, libnative-keys-pinning-container.so, liboauth-keys-container.so, libbms_fp.so, libmaps-mobile.so, AndroidX native и yooprofiler. Сходство имён ряда библиотек с Улыбкой радуги не доказывает общую систему авторизации или лояльности. Секреты из библиотек не извлекались.

## Авторизация

В classes8.dex:
- `ru.winelab.auth.auth.data.AuthRepositoryImpl` содержит зависимости AuthService, Json и MutableStateFlow timerValue. Методы checkPhone, checkUser, getCode, authorize, authorizeExistUser, preRegister, registerUser, restorePassword, setName.
- `AuthService` также содержит checkSberbankUser, checkTbankUser, checkYandexUser. Наличие методов означает возможные интеграции, а не доказательство доступности всех способов входа.
- `ru.winelab.data.loyalty.LoyaltyService` содержит confirmPhone, sendConfirmCode, postAgrees, postBrands, getBonusProducts, getDoubleBonuses. Отдельно моделируется подтверждение телефона для участия в программе лояльности.
В classes9.dex `ru.winelab.network.domain.RefreshTokenUseCaseImpl` зависит от AuthorizationRepository, GetUserUseCase, Json, UpdateTokenUseCase. Есть результаты RefreshTokenResult.Success, TokenExpired, RefreshTokenRequestError, UsingSecureApiWithoutAuthorization.
Отдельно есть HistoryLoyaltyRepository/Service и HistoryLoyaltyToken, методы login/refreshToken для истории лояльности. Не предполагать, что токен истории взаимозаменяем с токеном магазина. Точный порядок входа, срок жизни и защита хранения токенов не установлены.

## Динамический QR: подтверждено выборочным разбором инструкций DEX

### Модели

| Класс | Поля |
|---|---|
| data.loyalty.qrcode.model.DynamicQRCode (classes8.dex) | value:String, expiration:String |
| domain.loyalty.qrcode.DynamicQRCodeResult.QRCodeData (classes9.dex) | value:String, expiration:java.time.LocalDateTime |
| contract.remote_config.models.LoyaltyQRCodeSettings (classes8.dex) | isDynamicQRCodeEnabled:boolean, description:String, dynamicQRCodeExpireText:String |
| view.compose.models.BonusProgramDynamicQRCodeState (classes10.dex) | dynamicQRCodeValue:String, expirationInMillis:Long, timerValueInMillis:Long, timerValue:String, isDynamicQRCodeEnabled:boolean, errorText:String, codeExpirationText:String, defaultDynamicQRCodeExpirationText:String |

Классы находятся под ru.winelab. Nullability не следует выводить из JVM-типа поля.

### Связи между методами

- classes9.dex: BonusProgramInteractorImpl.getDynamicQRCode вызывает getQrCodeRemoteConfigSettings, LoyaltyQRCodeSettings.isDynamicQRCodeEnabled, StoreInteractor.getSelectedStoreId, BonusProgramRepository.getDynamicQRCode и мапперы результата. Это подтверждает зависимость от настройки динамического QR и контекста выбранного магазина.
- classes8.dex: `BonusProgramRepositoryImpl.getDynamicQRCode` создаёт coroutine `getDynamicQRCode$2`, где есть поле `storeId`. Вызов идёт в BonusProgramService; Retrofit-аннотация использует путь-константу `/restapi/v2/siteWineLab/loyalty/code` с query `storeId`.
- classes9.dex: BonusProgramMappersKt.toDynamicQRCodeDataResult вызывает DynamicQRCode.getValue, getExpiration, DateUtilsKt.toLocalDateTime и создаёт QRCodeData. Следовательно, клиент обрабатывает серверное значение и переданное время истечения; формат времени и timezone не восстановлены.
- classes10.dex: BonusProgramDynamicQRCodeStateKt.decrementTimer обращается к timerValueInMillis и копирует состояние; isDynamicQRCodeExpired/isDynamicQRCodeNotExpired обращаются к timerValueInMillis и dynamicQRCodeValue. Есть initDynamicQrCodeState, isTimerValueLessThanMin, isTimerVisible.
- UI: BonusProgramQRCode, LoyaltyQRCode, BonusProgramQRCodeTimer, UpdateQRCodeButton, BonusProgramInteractorImpl.onUpdateQRCodeClick. Отдельные OrderQRCode, OrderQRCodeYandexPayContent и OrderQRCodeItem.getComboQrCodeValue — коды заказов/платёжные сценарии; не смешивать их с обычной лояльностью.
- getLoyaltyCardNumber — отдельный метод интерактора. Номер карты и динамический QR не следует считать одним значением.

Вывод: динамический QR запрашивается через сетевой сервис, преобразуется в доменную модель с expiration, затем UI имеет отдельное состояние таймера и ручного обновления. Remote config управляет доступностью сценария. Прямой вызов сервиса и маппинг подтверждены байткодом, фактический ответ сервера не получался. Не установлены конкретный TTL, правила выбора статического режима, возможность офлайн-предъявления, полный контракт API и доступность разрешённой сторонней интеграции.

## Приватность

34 uses-permission в base. Среди них AD_ID, ACCESS_ADSERVICES_AD_ID, геолокация, камера, микрофон, READ/WRITE_CALENDAR, CALL_PHONE, READ_PHONE_STATE, DETECT_SCREEN_CAPTURE/RECORDING, биометрия, доступ к медиа. allowBackup=true, имеются ссылки на fullBackupContent и dataExtractionRules; их содержимое здесь не проверено, поэтому нельзя утверждать, что чувствительные данные резервируются. Обнаружены AppMetrica, Firebase Analytics, Mindbox, GMS; факт сетевой передачи не установлен.

## Для Koshelek

Учитывать серверный payload и абсолютное время истечения, независимое состояние сессии и номера карты, настройку динамического режима и контекст магазина. На этапе разрешённой интеграции проверить штатную авторизацию и участие в программе, доступность интерфейса получения QR, поведение при смене магазина и потере сети. Не переносить платёжные коды/секреты.

## Границы исследования

AndroidManifest, ZIP, SHA-256, APK Signing Block, DEX string/type/class/field/method tables, выборочный разбор invoke-инструкций с учётом размеров DEX-опкодов. Не выполнена полная декомпиляция, динамическое тестирование, проверка сертификатов или серверных контрактов. Исследованы предоставленные файлы, происхождение из конкретного магазина приложений не подтверждено.

## Повторная независимая проверка

[Отчёт второй партии](../apk-audit/remaining-seven-apk-research.md) · [Инвентарь](../apk-audit/remaining-seven-apk-inventory.json). VersionCode совпадает с предыдущим исследованием; совпадение всех прежних SHA-256 не установлено.

C: подтверждены выбранный storeId и feature flag, repository/service и mapper; DateUtilsKt.toLocalDateTime вызывает OffsetDateTime.parse → Instant → zone → LocalDateTime, default zone — systemDefault. В Koshelek хранить абсолютный deadline и учитывать смену зоны, clock skew и store context. Отдельный HistoryLoyaltyService подтверждён вызовами login/history/details; совместимость токенов U. TTL/кассовое принятие/внешний доступ U.

Смещения и методы приведены в отчёте. Динамические тесты, серверный контракт и кассовое принятие не подтверждены.
