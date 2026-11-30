# Бристоль — 9.0.7

Package ru.bristol.bristol_app; versionCode 1074; min API 24, target 36. 4 APK (base, ARM64, ru, xxxhdpi), 4 DEX, 24 862 определённых дескрипторов классов, 123 437 пар класс/имя метода (включая ссылки), 11 имён SO. Flutter/Dart AOT: assets/flutter_assets, libflutter.so, libapp.so в ARM64 split. Основную бизнес-логику искали по ASCII-строкам libapp.so; Dart call graph не восстановлен.

## Авторизация

Строки RefreshToken, refresh_token, User not personified, skipping QR codes refresh, Device ID is null, cannot refresh QR codes. Признаки связности выдачи QR с состоянием идентифицированного пользователя и наличием device ID. Точный вход (SMS/звонок/OAuth), срок сессии, защищённое хранение и требования устройства неизвестны.

## Лояльность

В libapp.so обнаружены QrCodeEntity(id:, currentQrCode, currentQrCodeString, qrCodes, loyaltyQrCodes, qrCodesField. Диагностика:
- Fetching QR codes from server...
- Error saving QR codes to cache / Error loading loyalty data from cache.
- Failed to fetch QR codes, using cached data.
- Failed to find actual QR code / Updated current QR code / Marking current QR code as expired / QR codes refresh already in progress.
- Отдельные реакции на отмену/истечение YxPay и изменение YxPay subscription; наличие активной Yandex Quick Pay session связано со строкой о пропуске refresh.

Это сильные признаки получения набора кодов, локального кэширования и выбора актуального кода, но размер набора, срок, механизм смены, доступность офлайн и структура ответа не установлены. Не путать сценарий YxPay с чистой лояльностью; не воспроизводить платёжные операции. Barcode Data Matrix присутствует среди библиотечных строк, не доказательство формата карты. BarcodeScannerScreenWrapperRoute и товарные barcode ресурсы — отдельные кандидаты для исследования.

## Приватность

19 uses-permission; AD_ID, контакты, геолокация, камера, DETECT_SCREEN_CAPTURE. AppMetrica, Sentry, GMS и 2GIS native. DEX не отражает все Dart зависимости.

## Следующий шаг

Понадобится углублённый анализ Dart AOT и проверка штатного пользовательского сценария. Установить реальные свойства массива кодов и кэша, отделить платёжные коды, подтвердить активный формат и сроки.

## Границы исследования
Целевой статический анализ присланных APK: AndroidManifest, ZIP, DEX string/type/class/method/field tables, выборочно JavaScript или ASCII-строки нативного AOT. Не проводились запуск приложения, запросы к серверам, авторизация и кассовые операции; подписи не проверялись криптографически (извлечены отпечатки сертификатов). Наличие класса, строки, ресурса, SDK или feature flag не доказывает активацию функции. Не установленные параметры не следует подставлять в реализацию. Для интеграции проверять официально разрешённые интерфейсы и собственную тестовую учётную запись.
