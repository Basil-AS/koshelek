# Пятёрочка — 4.3.0

Package ru.pyaterochka.app.browser; versionCode 103917831; min API 28, target 36. 4 APK (base, ARM64, ru, xxxhdpi), 7 DEX, 83 517 определённых дескрипторов классов, 333 679 пар класс/имя метода (включая ссылки), 8 имён SO. Application ru.pyaterochka.app.FiveAppApplication. Kotlin/Java, Compose, Retrofit, OkHttp, ZXing, ML Kit признаки.

## X5 ID

Строки id.x5.ru/auth/realms/ssox5id/protocol/openid-connect/ и gw-cmdm.x5.ru с аналогичным realm; auth_refresh_token, isTokenRefreshRequired, RefreshAccessToken и модель com.xfivetech.webview.jsbridge.auth.params.RefreshAccessTokenParams. Наличие OIDC-инфраструктуры X5 ID подтверждено статически; конкретный активный flow, параметры токенов и права стороннего клиента не подтверждены.

## Лояльность и QR

В classes7.dex:
- pyaterochka.app.delivery.loyalty.data.LoyaltyCardsRepositoryImpl имеет поля loyaltyCardsService, loyaltyUrlsProvider, logger и getCards.
- pyaterochka.app.delivery.loyalty.data.remote.LoyaltyCardsService.loadCards.
- Целевой разбор runtime-класса показывает, что repository берёт URL у `LoyaltyUrlsProvider.getCardsUrl()` и выполняет Retrofit `@GET @Url`; фиксированный адрес по этому callsite не задан. В одном статическом пути logger получает объект карты, но уровень логирования, редакция полей и фактическая запись в логи не проверены.
- delivery/cart/loyalty/data/LoyaltyCardApi и LoyaltyCardRepositoryImpl; getLoyaltyCardDetail coroutine.
- ProfitsRepositoryImpl/getProfits и ProfitsService: данные выгоды; не путать с кассовым QR.
В других DEX: com.xfivetech.loyalty.model.data.db.PatrikiDataBase и Room Impl; VirtualQrScanException.PublicKeyNotFound, строки VirtualQrScanService, QR_CODE_NEW_GENERATION_FLOW_EPL, QR_CODE_NEW_GENERATION_FLOW_EPL_DEV, qr_code_orange, QR_PAGE_BARCODE, qr_page_qr_block_qr_with_barcode_description, qr_page_confirm_device_button/text. Ресурсы программы X5/Апельсин, QR и barcode страницы. Отдельный BarcodeSearchApi, BarcodeSearchRepositoryImpl.getProductByBarcode, CatalogSearchBarcodeViewModel — поиск товара, не сканирование кассового QR.

## Сравнение с Перекрёстком 4.3.0

Оба приложения содержат пространство com.xfivetech и X5-инфраструктуру. У Пятёрочки значительная часть имен обфусцирована: классы QrGenerationRepositoryImpl и методы регистрации ключевой пары из прежнего отчёта по Перекрёстку не найдены под теми же именами. Feature flags новой генерации и признаки подтверждения устройства не доказывают идентичность реализации, формата QR или взаимозаменяемость сессий. Не переносить алгоритм из Перекрёстка по одному совпадению пространства имён. Проверить общие разрешённые возможности X5 ID и лояльности.

## Приватность

29 uses-permission: AD_ID, камера, геолокация, READ_PHONE_STATE, DETECT_SCREEN_CAPTURE, ACCESS_ADSERVICES_AD_ID. AppMetrica, Firebase Analytics, GMS. Нативные ML Kit barcode и SQLite компоненты; наличие не доказывает сетевое использование.

## Следующий шаг

Углубить анализ обфусцированного DEX, сопоставить QR/штрихкод с версией Перекрёстка по моделям и ресурсам; проверить UI и разрешённый способ предъявления собственной карты. Пока алгоритм, срок и офлайн-поведение неизвестны.

## Границы исследования
Целевой статический анализ присланных APK: AndroidManifest, ZIP, DEX string/type/class/method/field tables, выборочно JavaScript или ASCII-строки нативного AOT. Не проводились запуск приложения, запросы к серверам, авторизация и кассовые операции; подписи не проверялись криптографически (извлечены отпечатки сертификатов). Наличие класса, строки, ресурса, SDK или feature flag не доказывает активацию функции. Не установленные параметры не следует подставлять в реализацию. Для интеграции проверять официально разрешённые интерфейсы и собственную тестовую учётную запись.

## Повторная независимая проверка

[Отчёт второй партии](../apk-audit/remaining-seven-apk-research.md) · [Инвентарь](../apk-audit/remaining-seven-apk-inventory.json). VersionCode совпадает с предыдущим исследованием; совпадение всех прежних SHA-256 не установлено.

C: classes7.dex getCards вызывает LoyaltyUrlsProvider.getCardsUrl → loadCards → CardInformation.getCardData → CardData.getCards; provider зависит от remote config. Сравнение определённых com/xfivetech/ дескрипторов: 332 в Пятёрочке, 9 745 в base Перекрёстка, 239 общих; среди них PatrikiDataBase и VirtualQrScanException.PublicKeyNotFound. Не доказана одинаковая реализация QR и совместимость токенов. Проверять каждый issuer/approved origin, не наследовать capabilities.

Смещения и методы приведены в отчёте. Динамические тесты, серверный контракт и кассовое принятие не подтверждены.
