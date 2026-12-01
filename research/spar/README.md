# SPAR — 2.0.1

Package ru.myspar; versionCode 1268; min API 26, target 37 по манифесту. Один APK, 3 DEX, 29 717 определённых дескрипторов классов, 125 979 пар класс/имя метода (включая ссылки), 8 различных имён SO. Application ru.systems1221.App. Compose, Kotlin, OkHttp, ML Kit barcode models; значительная обфускация. Compose resources имеют namespace ru.systems1221.product.

## Авторизация

DEX содержит строки /api/appv2/spar-auth/otp/signup, /otp/verify, /token/refresh, /logout, /device/update, /device/push-tokens (все под spar-auth). Builder callsites подтверждают клиентские вызовы OTP signup/verify, refresh token и logout, но не полный связанный runtime flow и серверные ответы. Ресурсы login_screen_sms_title, login_screen_sms_resend_button, sms_incorrect_code. Присутствуют сторонние SberPay OTP SDK — не путать их с входом в SPAR. Наличие маршрутов не означает разрешение на их внешнее использование.

## Механизм QR

Строки сериализационных имён и моделей:
- ru.systems1221.product.component.qr.domain.models.QrData.Static и QrData.Dynamic.
- ru.systems1221.product.feature.popus.qr.model.QrContent.QrCode.SpendBonusesAvailable / SpendBonusesUnavailable.
- ru.systems1221.product.feature.view.loyalty_qr.model.LoyaltyQrImage.QrCode / Shimmer.
- QrCode(value=, QrCodePainter(data =, ChangeQrImage(qrImage=, qrData, cardNumber.
- Builder callsites подтверждают GET `/api/appv2/spar-customer/qr` с `deviceId` и PATCH `/api/appv2/spar-customer/qr/status` с телом статуса. Также обнаружены `api/loyalty/info/`, `categories/`, `categories_choose/`.
- SQL-строки определяют qr_statuses с qrcode_id TEXT и status TEXT, составной PK; INSERT OR REPLACE и DELETE по этим полям. Это подтверждает наличие локальной схемы для статусов, но не гарантирует использование кэша самих QR.
- Отдельные ресурсы светлого/тёмного фона QR, SPAR Club card number, активации карты, ошибок бонусов.

Вывод: статические и динамические модели различаются, QR связан с состояниями доступности списания бонусов и учётом статусов. Точный режим выбора, выдача и протокол status не восстановлены. Не считать возможность списания бонусов разрешением на самостоятельную транзакцию.

## Приватность

26 uses-permission; AD_ID, геолокация, камера, микрофон, READ/WRITE_CONTACTS, DETECT_SCREEN_CAPTURE, ACCESS_ADSERVICES_AD_ID. AppMetrica, Firebase Analytics, GMS. Использование SDK динамически не проверено.

## Для Koshelek

Разделять возможности предъявления карты и разрешение расходовать бонусы. Проверить на собственной карте статический и динамический варианты, срок действия, условия получения и корректные статусы. Не имитировать списание бонусов или подтверждение покупки.

## Границы исследования
Целевой статический анализ присланных APK: AndroidManifest, ZIP, DEX string/type/class/method/field tables, выборочно JavaScript или ASCII-строки нативного AOT. Не проводились запуск приложения, запросы к серверам, авторизация и кассовые операции; подписи не проверялись криптографически (извлечены отпечатки сертификатов). Наличие класса, строки, ресурса, SDK или feature flag не доказывает активацию функции. Не установленные параметры не следует подставлять в реализацию. Для интеграции проверять официально разрешённые интерфейсы и собственную тестовую учётную запись.

## Повторная независимая проверка

[Отчёт второй партии](../apk-audit/remaining-seven-apk-research.md) · [Инвентарь](../apk-audit/remaining-seven-apk-inventory.json). VersionCode совпадает с предыдущим исследованием; совпадение всех прежних SHA-256 не установлено.

C: повторно обнаружены client callsites чтения QR/статуса и OTP/refresh/logout; классы обфусцированы. dh4.a создаёт qr_statuses, owd.F содержит удаление записей, но хранение payload и офлайн-приём не доказаны. Static/Dynamic и SpendBonusesAvailable/Unavailable — M. Status mutation отдельная capability, семантика/допуск U. target 37 относится к этому APK, не SDK requirement Koshelek.

Смещения и методы приведены в отчёте. Динамические тесты, серверный контракт и кассовое принятие не подтверждены.
