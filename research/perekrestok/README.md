# Перекрёсток — 4.3.0

30.11.2026; package `ru.perekrestok.app`, versionCode 4142; min API 28, target 36, compile 37. 4 APK; 6 DEX, 73555 уникальных определённых дескрипторов классов, 268774 уникальных пар класс/имя метода (включая ссылки). 9 ARM64 SO. Application `ru.perekrestok.app.PerekrestokApplication`. Kotlin/Java, Compose, Retrofit, OkHttp, ZXing; модули `com.xfivetech`.

## Авторизация
`com.xfivetech.authService.AuthorizationServiceImpl` представлен именами coroutine-классов: authorize, authorizeInServiceMode, getCredential, loginInFacadeMode, loginInServiceMode, getOrRefreshAccessTokenInternal, isTokenRefreshRequired, readAccessToken, refreshAccessToken, logoutWithBrowser (idToken, refreshToken). В classes.dex `refreshAccessToken$1.invokeSuspend` вызывает обфусцированный `authService.a.x`. Это подтверждает клиентскую ветку refresh, но не полный протокол. Наличие browser logout и idToken — признак OIDC-подобного сценария, а не подтверждение конкретного OAuth flow.

## Карта и QR
Присутствуют две отдельные подсистемы:
- `com.xfivetech.loyalty.model.data.repository.BarcodeRepositoryImpl` (getBarcode, getBarcodeFromCache, getOfflineBarcode), `LoyaltySharedRepositoryImpl` (getBarcode, getCachedBarcode, getRemoteBarcode), `LoyaltyPreferences$getBarcode$1`.
- `com.xfivetech.loyalty.model.data.repository.qrgeneration.QrGenerationRepositoryImpl` (имена coroutine: generateLoyaltyFingerPrint, generateQrOrangeString, registerKeyPairAndGenerateFingerprint, persistRegisteredKeyPair, handleMissingPrivateKey, tryRecoverKeyPair, timerTicker, validateCardAndContinueGeneration, trackQrSignedIfChanged). Есть `KeyRecoveryOutcome`, `QrGenerationStatus` и `QrKeyPairDebugActionsImpl$verifyLocalSignature$1`.
В classes3.dex подтверждены вызовы coroutine getBarcodeFromCache/getOfflineBarcode к repository.c.d/c.c; целевой анализ runtime-класса `com.xfivetech.loyalty.model.data.repository.c` показал ветви remote fetch→model→cache, чтение кэша и fallback на offline value. Это доказывает клиентский fallback кодового значения, но не его допустимый возраст/TTL и не принятие кассой. Для QR подтверждены вызовы generateLoyaltyFingerPrint и registerKeyPairAndGenerateFingerprint к qrgeneration.a.j/a.v. Это сильные статические признаки отдельного формирования/подписи QR, регистрации ключевой пары и восстановления ключей. Алгоритм, формат подписи, применимость к каждой карте и точные правила не установлены.
- UI: `QrPageViewModel` coroutine handleBarcodeFromCache, offlineBarcodeState, observeNetworkStatusChanges, onRetryQrCodeClick, updateQrBlockState; `GreenBlockV2ViewModel` observeQr, restoreCurrentQr.
- Сканер `BarcodeScannerViewModel` содержит openProductCard и startBarcodeSearch — не путать с кассовым кодом.

## Приватность
28 uses-permission; AD_ID, READ_PHONE_STATE, READ_CONTACTS, геолокация, камера, DETECT_SCREEN_CAPTURE. Классы AppMetrica, Firebase Analytics, InAppStory, GMS; `ru.x5.media` присутствует.

## Для Koshelek
Отдельно моделировать онлайн/офлайн barcode и подписанный QR. Не воспроизводить защищённую подпись или регистрацию устройства в обход штатной авторизации. Проверить разрешённые способы интеграции, поведение на кассе при потере сети, различия карт и Orange Pay, срок действия. Конкретный endpoint, QR payload и KDF/подпись не установлены.

## Границы проверки
Статический анализ предоставленных APK: бинарный AndroidManifest.xml, ZIP, DEX string/type/class/method tables, выборочные invoke/const-string инструкции, при наличии нативные строки. Полный JADX/IL/Dart-декомпилятор недоступен. Приложение не запускалось, серверы не опрашивались, трафик и реальные кассовые операции не проверены. Названия классов/методов и строк не равнозначны подтверждению серверного контракта или активной функции. SDK в коде не доказывает отправку данных. Отпечатки сертификатов извлечены из v2/v3 signing block; криптографическая проверка подписей APK не выполнялась. Не публикуются секреты, ключи или персональные данные.

## Повторный статический аудит

[Отчёт и уровни доказательств M/C/R/H/U](../apk-audit/koshelek-apk-research.md) · [инвентарь файлов](../apk-audit/koshelek-apk-inventory.json). VersionCode совпадает с предыдущим исследованием; идентичность всех исходных APK по SHA-256 не установлена.

- **C:** Повторно проверены независимые пути получения и кэширования barcode, offline fallback, auth/session refresh и отдельное состояние QR keypair/recovery. Валидность сессии не гарантирует readiness предъявления.
- **U:** Конкретные правила приёма кэшированных и локально подготовленных артефактов не установлены. Поддержка возможна только через разрешённый механизм; не воспроизводить закрытую криптографию или регистрацию устройства.

Результаты относятся к конкретным APK. Динамические тесты, серверный контракт, допуск Koshelek и кассовая работоспособность не подтверждены.

## Honor X6: Koshelek → официальный X5 Клуб

03.12.2026: установленная CI-сборка Koshelek `0.1.1` показала сохранённое состояние `X5 ID: вход выполнен.`. Кнопка открытия карты/бонусов запустила официальный кабинет `x5club.ru` в браузере Honor; уже сохранённая браузерная сессия открыла личный кабинет с данными программы и пунктом «QR код». После возврата в Koshelek X5 ID-сессия оставалась отмечена как выполненная. Новый OTP не запрашивался.

Это подтверждает переход из приложения в авторизованный официальный web-кабинет и сохранение статуса X5 ID в Koshelek. Браузерные данные/QR не импортируются в приложение; payload кода не считывался. Доступность страницы и раздела QR не доказывает актуальность кода или его приём кассой. Нативная загрузка карты/баланса остаётся заблокирована наблюдавшимся HTTP 403, поэтому X5 не считается полнофункциональной интеграцией.
