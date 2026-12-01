# Улыбка радуги — 2.39.4

Package com.platfomni.rulybka; versionCode 11165; min API 26, target 36. Один APK с 5 DEX, 65 390 уникальными определёнными дескрипторами классов, 224 093 парами класс/имя метода (включая ссылки), 8 различными именами SO. Application: com.platfomni.rulybka.UlybkaApplication. Kotlin/Java, Compose, Hilt, Retrofit, OkHttp, ZXing, DataStore.

## Авторизация

В com.platfomni.rulybka.ui.auth.new_auth: AuthorizationViewModel, AuthorizationMethod, ClientDataFromJWTToken, FetchClientDataFromJwtTokenKt, LoyaltyCardSearchViewModel. В подкаталоге phone_number: AuthPhoneNumberViewModel, ConfirmCallViewModel, ConfirmCodeViewModel, экран повторного получения кода. Обнаружены собственные классы AlfaBankViewModel и VKIDViewModel, а также сторонние SDK идентификации. SSOService содержит coroutine observeCallAuthSse. Модели AccountRepository, AuthToken, UserAuthData, поиск карты (searchCard), создание аккаунта (createAccount), обновление карты (updateCardData). Строки API включают /api/v1/login/call/check-auth и SSE-вариант; это свидетельство наличия сценария подтверждения звонком, не проверенный контракт. Наличие сторонних OAuth SDK не означает, что все способы доступны пользователю.

## Лояльность и предъявление карты

Подтверждённые поля в classes4.dex:
- bffservice.models.barcode.BFFBarcode: barcode:String, cardNumber:String, соответствующие getters.
- BarcodeResponse: data:BFFBarcode, message:String, success:boolean.
- ui.barcode.repository.BarcodeRepositoryImpl: BFFGetBarcodeUseCase, DataStoreManager и boolean поле; отдельные coroutine clearCachedBarcode, clearLoyaltyCardNumber, observeBarcode, reloadBarcode, syncBarcodeInBackground.
- LoyaltyHomeViewModel содержит поля BFFGetVipInfoUseCase, AccountRepository, TariffsRepository, BFFGetCardsBalanceUseCase, MindboxRepository, BarcodeRepository и StateFlow; coroutine fetchQRcode, reloadVipInfo.
- `BarcodeRepositoryImpl.observeBarcode` при доступной авторизации получает токен и вызывает GET `/api/barcode`; ответные `barcode` и `cardNumber` сохраняются отдельно в DataStore. Есть чтение сохранённого QR-значения, очистка отдельных полей и фоновая синхронизация. Это подтверждает клиентский путь и кэширование; не доказывает, что UI показывает сохранённое без сети, его свежесть или acceptance на кассе.
- QrCodeDialogData, QrCodeState (Loading/Error/Success), activity_show_qrcode_with_error_connection.xml.
- CardLinkingInfo, CardRegistrationInfo, CardsUserResponse, SearchByPhoneResponse; ActivateCardViewModel с checkCard/createContact/loadUser. Есть балансы, VIP, история карты, тарифы и купоны.

Вывод: идентификатор карты и предъявляемый barcode разделены. Есть удалённое получение, локальное хранение и синхронизация кода; QR UI не доказывает конкретную символогию ответа. Точный TTL, алгоритм, офлайн-пригодность сохранённого значения и кассовое принятие не подтверждены. Не считать barcode автоматически равным cardNumber.

## Приватность и зависимости

32 uses-permission; среди них AD_ID, геолокация, камера, READ_PHONE_STATE, DETECT_SCREEN_CAPTURE, ACCESS_ADSERVICES_AD_ID. AppMetrica, Firebase Analytics, Mindbox и GMS обнаружены. Native SO включают контейнеры native keys, pinning и OAuth keys; их содержимое не извлекалось, обход защиты не проводился.

## Следующий шаг

Установить фактический штатный способ входа, разрешённую интеграцию BFF, поведение при потере сети и после выхода, формат предъявляемого кода и условия обновления. Для Koshelek нужны самостоятельные сущности карты и снимка кода.

## Границы исследования
Целевой статический анализ присланных APK: AndroidManifest, ZIP, DEX string/type/class/method/field tables, выборочно JavaScript или ASCII-строки нативного AOT. Не проводились запуск приложения, запросы к серверам, авторизация и кассовые операции; подписи не проверялись криптографически (извлечены отпечатки сертификатов). Наличие класса, строки, ресурса, SDK или feature flag не доказывает активацию функции. Не установленные параметры не следует подставлять в реализацию. Для интеграции проверять официально разрешённые интерфейсы и собственную тестовую учётную запись.

## Повторная независимая проверка

[Отчёт второй партии](../apk-audit/remaining-seven-apk-research.md) · [Инвентарь](../apk-audit/remaining-seven-apk-inventory.json). VersionCode совпадает с предыдущим исследованием; совпадение всех прежних SHA-256 не установлено.

C: подтверждены observeBarcode → BFFBarcodeRepository → BFFBaseRepository.flowWithRefresh, вызов API в barcode$2, отдельные DataStoreManager.saveQrString/saveCardNumber и QrCodeState.Success. Номер и код пишутся отдельными coroutine; не утверждается атомарность или шифрование оригинала. Koshelek сохраняет согласованный snapshot одной защищённой транзакцией. TTL, формат, offline и допустимость внешнего доступа U.

Смещения и методы приведены в отчёте. Динамические тесты, серверный контракт и кассовое принятие не подтверждены.
