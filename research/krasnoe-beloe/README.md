# Красное & Белое — 3.4.3

Package ru.napoleonit.kb; versionCode 183; min API 26, target 36. Один APK, 1 DEX, 11 173 определённых дескриптора классов, 52 162 пары класс/имя метода (включая ссылки), 5 имён SO. Application ru.napoleonit.kb.app.base.BaseApplication. Kotlin/Java, OkHttp, Kotlin serialization, ML Kit barcode resources. Значительная обфускация.

## Авторизация и карта

В classes.dex AuthActivationModel содержит isVirtual:boolean и UserActivationModel; строка UserActivationModel(cardId= и сериализационные имена подтверждают модель активации. CheckCardResponse содержит cardNumber, canResetCard, days, discount, isNew, totalSum, updateDate и getters/setters. Строки call_sms, getCallSms, refreshToken присутствуют, но не установлены связи с конкретными методами авторизации; не считать подтверждённым OTP-протокол.

## QR и сканирование

В classes.dex ru.napoleonit.kb.models.entities.net.discounts.QRDiscount содержит методы getDiscountBarcode, getDiscountHash, getExpirationTime, getHashExpire, getQrStartTimeUnix, setQrStartTimeUnix, isQRValidByTime. Это прямое свидетельство модели временной валидности и отдельных полей barcode/hash; целевой IL-анализ выявил связь времени начала и hashExpire; полный алгоритм, способ серверной выдачи и назначение hash не подтверждены.
QrCodeDataModel: поля checkData, productData, seriesData, shopData, метод getFromJson. Есть ContainerScannerFragment, EnterBarcodeFragment/Presenter, BarcodeScannerFragment/Presenter. В DEX присутствует URL товарного поиска retail-kb.kbapp.ru/api/v1/products/barcode/. Не считать QrCodeDataModel кодом скидочной карты: набор полей указывает на отдельный сценарий чтения внешних данных. assets/qr-code.png может быть иллюстрацией, не персональным QR.

## Приватность

24 uses-permission; AD_ID, камера, геолокация, READ_PHONE_STATE, ACCESS_ADSERVICES_AD_ID. AppMetrica, Firebase Analytics, GMS обнаружены в классах.

## Для Koshelek

Нужны отдельные поля номера карты, предъявляемого кода и срока действия; не генерировать hash по догадке. Проверить фактический QR на кассе, отличие сканирования товаров/чеков от предъявления скидки, способы разрешённой интеграции.

## Границы исследования
Целевой статический анализ присланных APK: AndroidManifest, ZIP, DEX string/type/class/method/field tables, выборочно JavaScript или ASCII-строки нативного AOT. Не проводились запуск приложения, запросы к серверам, авторизация и кассовые операции; подписи не проверялись криптографически (извлечены отпечатки сертификатов). Наличие класса, строки, ресурса, SDK или feature flag не доказывает активацию функции. Не установленные параметры не следует подставлять в реализацию. Для интеграции проверять официально разрешённые интерфейсы и собственную тестовую учётную запись.

## Повторная независимая проверка

[Отчёт второй партии](../apk-audit/remaining-seven-apk-research.md) · [Инвентарь](../apk-audit/remaining-seven-apk-inventory.json). VersionCode совпадает с предыдущим исследованием; совпадение всех прежних SHA-256 не установлено.

C: getExpirationTime/isQRValidByTime используют начало QR, hashExpire и TimeUnit.SECONDS; дополнительно UserDiscountWrapper.addWithQRExpirationUpdate/replaceWith вызывают setQrStartTimeUnix. Это подтверждает связь QRDiscount с моделью скидок, но не основной карты. QrCodeDataModel.getFromJson читает shop/check/series/product; не классифицировать как cashier loyalty без доказательства. Основная карта, renewal, checkout U.

Смещения и методы приведены в отчёте. Динамические тесты, серверный контракт и кассовое принятие не подтверждены.
