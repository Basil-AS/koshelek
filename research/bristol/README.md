# Бристоль — 9.0.7

Package ru.bristol.bristol_app; versionCode 1074; min API 24, target 36. 4 APK (base, ARM64, ru, xxxhdpi), 4 DEX, 24 862 определённых дескрипторов классов, 123 437 пар класс/имя метода (включая ссылки), 11 имён SO. Flutter/Dart AOT: assets/flutter_assets, libflutter.so, libapp.so в ARM64 split. Для статического анализа Dart AOT дополнительно применён AOTopsy 1.0.0 (ARM64 `libapp.so`); результаты ниже расширяют прежний поиск строк, но не заменяют runtime-проверку.

## Авторизация

Статически восстановленная функция `sub_94e4bc` содержит ветки `User not personified, skipping QR codes refresh`, `QR codes refresh already in progress`, `Device ID is null, cannot refresh QR codes`, а также пропуск обновления при активной Yandex Quick Pay session. Это связывает обновление набора QR с personified-пользователем, device ID и состоянием платёжной сессии. В том же приложении есть refresh-token маркеры, но их связь с конкретным endpoint и срок сессии не установлены. Точный вход (SMS/звонок/OAuth), требования устройства, хранение и поддержка стороннего клиента неизвестны.

## Лояльность

В libapp.so обнаружены QrCodeEntity(id:, currentQrCode, currentQrCodeString, qrCodes, loyaltyQrCodes, qrCodesField. Диагностика:
- Fetching QR codes from server...
- Error saving QR codes to cache / Error loading loyalty data from cache.
- Failed to fetch QR codes, using cached data.
- Failed to find actual QR code / Updated current QR code / Marking current QR code as expired / QR codes refresh already in progress.
- Отдельные реакции на отмену/истечение YxPay и изменение YxPay subscription; наличие активной Yandex Quick Pay session связано со строкой о пропуске refresh.

Вызовная цепочка AOT содержит `sub_94e730 → sub_94e8b8`; последняя формирует запрос `api/v3/discount_card_codes/generate` с полями `device_identifier`, `with_user_external_id` и условным `yandex_qr_token`, затем выбирает `discount_card_codes` в ответе. Отдельная функция `sub_94f6c0` обращается к полю `loyaltyQrCodes`; `sub_94f5b0` сохраняет QR-набор, `sub_9c9f38` загружает loyalty-кэш, а `sub_94f118` выбирает текущий код и журналирует его id/time/subscriptions. Это подтверждает клиентский запрос генерации набора кодов и обработку/кэширование loyalty QR. Точная схема, TTL/предикат истечения, формат предъявления, пригодность на кассе и связь `yandex_qr_token` с конкретными кодами без runtime нельзя подтвердить. Ошибочные ветки показывают fallback к кэшу, но офлайн-предъявление не проверено. Общий сканер в APK есть; статическая цепочка не связывает его с обратным сканированием QR кассы для лояльности. Не воспроизводить платёжные операции. Barcode Data Matrix присутствует среди библиотечных строк, не доказательство формата карты. BarcodeScannerScreenWrapperRoute и товарные barcode ресурсы — отдельные кандидаты для исследования.

## Приватность

19 uses-permission; AD_ID, контакты, геолокация, камера, DETECT_SCREEN_CAPTURE. AppMetrica, Sentry, GMS и 2GIS native. DEX не отражает все Dart зависимости.

## Следующий шаг

Следующий уровень — разрешённая runtime-проверка штатного сценария на собственной учётной записи: установить TTL и офлайн-пригодность кода, проверить принятие кассой и определить auth/session lifecycle. Yandex Quick Pay не включать в интеграцию лояльности без отдельного разрешённого сценария.

## Границы исследования
Целевой статический анализ присланных APK: AndroidManifest, ZIP, DEX string/type/class/method/field tables, выборочно JavaScript или ASCII-строки нативного AOT. Не проводились запуск приложения, запросы к серверам, авторизация и кассовые операции; подписи не проверялись криптографически (извлечены отпечатки сертификатов). Наличие класса, строки, ресурса, SDK или feature flag не доказывает активацию функции. Не установленные параметры не следует подставлять в реализацию. Для интеграции проверять официально разрешённые интерфейсы и собственную тестовую учётную запись.

## Повторная независимая проверка

[Отчёт второй партии](../apk-audit/remaining-seven-apk-research.md) · [Инвентарь](../apk-audit/remaining-seven-apk-inventory.json). VersionCode совпадает с предыдущим исследованием; совпадение всех прежних SHA-256 не установлено.

M/C/R: в libapp.so повторно обнаружены cache/current/expired/concurrent/personification markers; BL рёбра из предыдущего AOT исследования сверены по isolate instruction base 0x3d6a40 (0xd25290→0xd252f8 и другие). Полная Dart-семантика/границы функций R, не реконструированы. Для разрешённого batch contract поддержать атомарное обновление набора, purpose и consumed/uncertain; TTL, selection policy, auth, offline acceptance U. Отделить платежи.

Смещения и методы приведены в отчёте. Динамические тесты, серверный контракт и кассовое принятие не подтверждены.
