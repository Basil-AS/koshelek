# Перекрёсток — 4.3.0

30.11.2026; package `ru.perekrestok.app`, versionCode 4142; min API 28, target 36, compile 37. 4 APK; 6 DEX, 73555 уникальных определённых дескрипторов классов, 268774 уникальных пар класс/имя метода (включая ссылки). 9 ARM64 SO. Application `ru.perekrestok.app.PerekrestokApplication`. Kotlin/Java, Compose, Retrofit, OkHttp, ZXing; модули `com.xfivetech`.

## Авторизация
`com.xfivetech.authService.AuthorizationServiceImpl` представлен именами coroutine-классов: authorize, authorizeInServiceMode, getCredential, loginInFacadeMode, loginInServiceMode, getOrRefreshAccessTokenInternal, isTokenRefreshRequired, readAccessToken, refreshAccessToken, logoutWithBrowser (idToken, refreshToken). В classes.dex `refreshAccessToken$1.invokeSuspend` вызывает обфусцированный `authService.a.x`. Это подтверждает клиентскую ветку refresh, но не полный протокол. Наличие browser logout и idToken — признак OIDC-подобного сценария, а не подтверждение конкретного OAuth flow.

Повторная декомпиляция официального APK 4.3.0 подтвердила параметры текущего публичного `OpenIdConnectClientConfig`: `clientId=tcx_mob`, `scope=offline_access`, `codeChallengeMethod=S256`, `disableNonce=true`, redirect и post-logout redirect `x5id.tcx.kmp://oauth2redirect`. Для окружения `id.x5.ru` APK выбирает соответствующий client secret; значение не публикуется. Discovery URL отличается для `id.x5.ru` и `gw-cmdm.x5.ru`. В Koshelek расходился redirect URI (`x5id.tcx://oauth2redirect`), что исправлено в текущей X5-ветке. Discovery документа `id.x5.ru` на 03.12.2026 разрешает `authorization_code`, PKCE `S256` и методы `client_secret_basic`/`client_secret_post`; это подтверждает поддержку методов сервером, но не объясняет предыдущий HTTP 401.

`com.xfivetech.network.ClientInfoInterceptorPluginKt` ставит `X-Authorization: Bearer <access token>`, `X-SIGN`, `X-DEVICE-ID`, `X-PLATFORM`, `X-APP-VERSION`, `X-PACKAGE-NAME`, `Screen-density`, а при наличии `X-SESSION-ID`. `GetSignHeaderUseCaseImpl` подписывает HS256 JWT с claims `device_id`, Unix `timestamp`, `platform`, `sdk_version`, полный `request_url` и `request_method`; распределённый HMAC ключ берётся из локально настроенной build secret и не хранится в репозитории. Ветка Koshelek формирует эти заголовки, указывая собственные package/version. На Honor X6 barcode endpoint и общий card-list endpoint вернули HTTP 403 как с одним auth header, так и с полным interceptor. Следующий конкретный вопрос — как официальный клиент регистрирует/нормализует device ID до обращений к loyalty API; текущий идентификатор Koshelek — собственный UUID. Опциональный `X-Capabilities` отключён в конфигурации официального клиента (ветка конфигурации возвращает `false`), поэтому в запрос его не добавляем.

Точечная проверка `GetSignHeaderUseCaseImpl` и реализации интерфейса app-info уточнила значения двух claims: `platform` — `Android/<Build.VERSION.RELEASE>`, а `sdk_version` берётся из `PackageInfo.versionName` (несмотря на имя claim). `X-APP-VERSION` также использует `versionName`. Поэтому текущие значения этих полей в X5-клиенте Koshelek соответствуют наблюдаемому APK; подмена `sdk_version` на `Build.VERSION.SDK_INT` была бы расхождением. Это не объясняет HTTP 403 anonymous registration.

## Регистрация клиента TCX перед лояльностью
Декомпиляция `AuthApiTCXImpl` подтвердила последовательность: POST `customer/1.2.4142.0/public/auth/device/anonymous` с `DeviceRequestDto(device: { uuid, name, os })`, затем POST `customer/1.2.4142.0/public/user/v2/sign-in/x5id` с `{ accessToken }`. API host для production клиента строится от `https://api.perekrestok.ru/api/`. Официальная конфигурация содержит gateway `https://gw-tsx.x5.ru/api`; прямой запрос на него с тем же относительным путём ответил HTTP 404, поэтому Koshelek оставлен на документированном `api.perekrestok.ru` host. С собственными package/version и X-SIGN/client headers первый anonymous registration вызов вернул HTTP 403, поэтому X5-ID link и последующие loyalty calls в этой последовательности не исполнялись. Не выдавать предыдущие прямые 403 barcode/card-list как проверку нового flow.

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

Результаты относятся к конкретным APK. Серверный контракт, допуск Koshelek и кассовая работоспособность не подтверждены.

## Первичная проверка входа на Honor X6 (устаревший результат)

03.12.2026 из установленного Koshelek запущен X5 ID в браузере телефона. Существующая браузерная сессия открыла экран согласия; отдельная галочка маркетинговых коммуникаций снята, после продолжения браузер вернул управление в Koshelek. Приложение показало `X5 ID HTTP 401`; сессия и данные карты не появились. Это подтверждает маршрутизацию возврата до обработки ошибки token exchange, но не успешный вход.

На телефоне была сборка от `feature/magnit-otp-contract`, основанная на `develop`, без изменений PR #22. Поэтому этот результат характеризовал базовую версию и не проверял token exchange из PR #22. Позднейшая проверка актуальной X5-ветки описана ниже.

## Повторная проверка из X5 PR #22 на Honor X6

03.12.2026 в установленном Koshelek выполнен выход из X5 ID и новый вход через браузер телефона (Brave). На экране согласия галочка маркетинговых коммуникаций была снята. Callback `x5id.tcx.kmp://oauth2redirect` вернул управление в приложение с `X5 ID: вход выполнен`. Перезапуск приложения сохранил эту сессию.

После изменения PR #22 операция «Обновить сессию» на Honor X6 завершилась сообщением `Сессия X5 обновлена`; клиент больше не выдаёт отказ bootstrap как ошибку OIDC refresh. Первый CI debug APK вернул HTTP 401 на X5 token exchange. После замены repository `X5_CLIENT_SECRET` на значение ранее проверенной конфигурации артефакт CI run `47009906536` прошёл на Honor X6 OAuth login, session refresh и force-stop/relaunch с сохранением авторизации. Для установки поверх существующего debug APK CI-артефакт был переподписан локальным debug-сертификатом; release-подпись этим не проверялась.

Workflow Android CI теперь передаёт `X5_REQUEST_SIGNING_SECRET`; run `47010694996` прошёл все CI jobs. Его debug APK с обеими конфигурациями на Honor X6 по-прежнему получил `X5 TCX API HTTP 403 at public/auth/device/anonymous`. В run `47011969356` безопасная диагностика дополнительно подтвердила `Content-Type: text/html`; HTML-тело не показывается, request ID в ответе отсутствует. На этом APK сессия X5 сохранилась после установки поверх предыдущего debug APK, кнопка ручного refresh снова завершилась `Сессия X5 обновлена`, но anonymous device registration всё ещё запрещена. Таким образом, OAuth/token refresh работает, а успешный server-side onboarding не подтверждён; получению карты, баллов и штрихкода и проверке кассы это не помогло. Не маскировать package identity и не обходить проверку устройства; следующий результат — разрешённый X5 client/device onboarding или подтверждённый endpoint для стороннего клиента.

После выхода из X5 в Koshelek 03.12.2026 этот сценарий проверен ещё раз: на экране согласия marketing checkbox снят перед продолжением, браузер телефона вернул управление приложению и отображается «X5 ID: вход выполнен». Нажатие «Загрузить карту и бонусы» снова показало `HTTP 403 at public/auth/device/anonymous: type=text/html`; X5 ID вход подтверждён, получение карты и бонусов — нет.
