# Дикси — 4.18.0

30.11.2026; package `com.ru.dixy`, versionCode 1236; min API 26, target/compile 36. 3 APK; 2 DEX, 18446 уникальных определённых дескрипторов классов, 91732 уникальных пар класс/имя метода (включая ссылки); 14 ARM64 SO. Application `com.dixy.DixyApplication`.

## Стек и метод
Flutter/Dart AOT: `io.flutter.embedding`, `assets/flutter_assets/`, `lib/arm64-v8a/libapp.so` в ABI split. Основная бизнес-логика не обязана присутствовать в Java DEX. Проведён поиск ASCII-строк нативного libapp.so, без полноценного восстановления Dart snapshot или call graph.

## Авторизация
В libapp.so присутствуют строки путей регистрации/подтверждения через AGW, call-register/call-confirm, sign_out, oauth2/agw-magnit, а также smsCodeRegexPattern. Это признаки SMS/телефонного и AGW-сценариев, не доказательство действующего общего аккаунта с Магнитом или конкретной последовательности. Полный OAuth/token flow, хранение и обновление сессии не восстановлены.

## Карта
В libapp.so: LoyaltyQrBloc, BonusCardBloc, LoyaltyCardFullScreenEphemeralScope, loyalty_card_number, qr_code_time_to_show_ms, update_qr_data, путь discount_card_codes/generate, api/v1/cards. Наличие генерационного пути вместе с QR bloc и временем отображения — сильный признак получения временного кода, но связи вызовов, единицы/значение TTL и формат ответа ещё не доказаны. Отдельные строки barcode-библиотеки и купонные экраны не доказывают формат карты. Наблюдается широкий набор loyalty-функций (coupons, receipts, favorite_products, favorite_categories, cashbacks, estickers).

## Приватность
26 uses-permission; AD_ID, контакты, камера, геолокация, DETECT_SCREEN_CAPTURE, уведомления. Классы AppMetrica, Sentry, GMS; Java Retrofit/OkHttp могут обслуживать плагины, а не основной Dart API.

## Для Koshelek
Следующий технический уровень — разрешённый анализ Dart AOT и проверка пользовательского QR на реальном устройстве. Установить связь LoyaltyQrBloc с генерацией и контролем времени; проверить, нужен ли интернет и какой формат используется. Не выдавать найденные строки за готовый API.

## Границы проверки
Статический анализ предоставленных APK: бинарный AndroidManifest.xml, ZIP, DEX string/type/class/method tables, выборочные invoke/const-string инструкции, при наличии нативные строки. Полный JADX/IL/Dart-декомпилятор недоступен. Приложение не запускалось, серверы не опрашивались, трафик и реальные кассовые операции не проверены. Названия классов/методов и строк не равнозначны подтверждению серверного контракта или активной функции. SDK в коде не доказывает отправку данных. Отпечатки сертификатов извлечены из v2/v3 signing block; криптографическая проверка подписей APK не выполнялась. Не публикуются секреты, ключи или персональные данные.
