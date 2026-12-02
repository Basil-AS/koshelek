# Ашан — 4.1.2

30.11.2026; package `ru.myauchan.droid`, versionCode 4012; min API 26, target/compile 36. 1 APK; 4 DEX, 26853 уникальных определённых дескрипторов классов, 168443 уникальных пар класс/имя метода (включая ссылки). 172 различных имени SO; ARM64 и ARMv7. Application `crc64aa332189f4eef90d.App`.

## Стек
.NET/Mono Android, не обычное Kotlin-приложение: `libassembly-store.so`, `libaot-Auchan.Android.Net.dll.so`, `libaot-Auchan.Common.Net.dll.so`, `libaot-Mono.Android.dll.so`, `libaot-Microsoft.Maui.Essentials.dll.so`, Java wrappers crc64*. Присутствуют SkiaSharp, Akavache/SQLite, Newtonsoft.Json, Scanflow. Payload assembly store извлечён из ELF-секции, XABA v3; извлечены 151 управляемая сборка и декомпилированы целевые типы ILSpy. Это не полная реконструкция приложения; наличие MAUI-компонентов не доказывает полностью MAUI UI.

## Авторизация
DEX wrappers: `crc641fab4c2806a31706.AuthOrRegisterFragment`, LoginActivity, DidntReceiveSmsBottomSheet, `crc646d63916efc9fc995.LoginFragment`, EnterPinToUpdatePhoneFragment, WebAuthenticatorIntermediateActivity. Это подтверждает экраны входа и SMS-подсказку, но не действующий API, токены и конкретный протокол.

## Карты и форматы
- `crc64f3dd990328beca9c.LoyaltyCardPdf417LandscapeFragment`, LoyaltyCardPdf417PortraitFragment, LoyaltyCardDetailsFragment, CantScanLoyaltyCardFragment, LoyaltyCardBlockedFragment, LoyaltyCardReattachPlasticFragment, LoyaltyCardPointsExpirationFragment.
- `crc64fac7521b55e1fcf3.LoyaltyQrCardView`, `Auchan.Android.Controls.LoyaltyCardView`.
- Ресурсы `res/layout/fragment_loyalty_card_pdf_417.xml`, fragment_loyalty_card_qr_code.xml, fragment_loyalty_card_cannot_scan.xml, loyalty_card_qr_layout.xml.
Вывод: определены отдельные экраны PDF417 и QR лояльности, включая альбомную/портретную ориентацию PDF417. IL подтверждает, что `LoyaltyCardService.GetLoyaltyCode` получает сохранённый токен и вызывает `ILoymaxLoyaltyApi.GetQrCode`; Refit объявляет `GET /loyalty/qr`, заголовок `X-Token-CMD`. Ответ содержит `data.qr` и `data.card_number`. Это подтверждает клиентский call path и форму DTO, но не реальный ответ/серверный домен, срок действия, обновление, офлайн-принятие или работу на кассе. Scanflow/ZXing присутствуют; это не подтверждает выбор конкретного сканера.

## Приватность
43 uses-permission; AD_ID, контакты, камера, фоновая/обычная геолокация, READ_PHONE_STATE, биометрия. AppMetrica и GMS присутствуют. Java SDK — неполная картина managed-зависимостей.

## Для Koshelek
PDF417 — необходимый кандидат для поддержки; режимы ориентации и контраст полезны на кассе. Дальнейшая работа: проверить фактический экран карты, сетевое поведение и штатные способы интеграции; целевой IL-анализ выполнен. Не предполагать, что PDF417 — просто номер карты.

## Границы проверки
Статический анализ предоставленных APK: бинарный AndroidManifest.xml, ZIP, DEX, целевые вызовы и выборочные управляемые IL-типы. .NET assembly store распакован в `/tmp`, декомпиляты и сборки не включены в репозиторий. Приложение не запускалось, серверы не опрашивались, трафик и реальные кассовые операции не проверены. Код клиента не подтверждает серверный контракт/доступность сторонней интеграции. SDK в коде не доказывает отправку данных. Отпечатки сертификатов извлечены из v2/v3 signing block; криптографическая проверка подписей APK не выполнялась. Не публикуются секреты, ключи или персональные данные.

## Повторный статический аудит

[Отчёт и уровни доказательств M/C/R/H/U](../apk-audit/koshelek-apk-research.md) · [инвентарь файлов](../apk-audit/koshelek-apk-inventory.json). VersionCode совпадает с предыдущим исследованием; идентичность всех исходных APK по SHA-256 не установлена.

- **C:** Повторный разбор XABA v3 и двух целевых DLL подтвердил CLR-цепочку LoyaltyCardService.GetLoyaltyCode через сохранённый токен к ILoymaxLoyaltyApi.GetQrCode, а также LoyaltyCardView.SetPDF417Code → BarcodeGenerator.CreatePDF417Code. Наблюдаются отдельный QR UI, blocked state и бонусные данные.
- **R/U:** Атрибуты запроса/поля сериализации из прежнего отчёта не все повторно установлены. Теперь требуется не первичное извлечение .NET, а проверка внешнего контракта, renewal, выбора формата, срока/офлайн-политики и реального кассового принятия.

Результаты относятся к конкретным APK. Динамические тесты, серверный контракт, допуск Koshelek и кассовая работоспособность не подтверждены.
