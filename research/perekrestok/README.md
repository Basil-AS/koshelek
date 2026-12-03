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

## Официальный кабинет X5 Клуба и проверка на тестовом Android-стенде

Справка X5 указывает, что виртуальная карта показывается как QR-код в приложениях «Перекрёсток»/«Пятёрочка» или в личном кабинете X5 Клуба; справка также описывает предъявление этой карты для начисления/списания баллов и скидок ([карты X5 Клуба](https://x5club.ru/faq/cards), [о программе](https://x5club.ru/faq/loyalty)).

03.12.2026 на тестовом Android-стенде по адресу `https://x5club.ru/lk` в уже авторизованной сессии Brave отобразились виртуальный QR и баланс. Содержимое QR не считывалось и не сохранялось. В Koshelek добавлена явная кнопка, открывающая этот официальный кабинет во внешнем браузере. Это даёт рабочий официальный экран предъявления при активной браузерной сессии, но не импортирует карту/баланс в интерфейс Koshelek и само по себе не доказывает сканирование на кассе. Попытка встроенной загрузки получила HTTP 403 на `public/auth/device/anonymous`; неподтверждённые частные запросы карты и списка карт удалены из пользовательского потока и кода. Без разрешённого X5 API-контракта их не возвращать.

Повторная проверка CI APK `d913490` (PR #33, 03.12.2026) на тестовом Android-стенде подтвердила восстановление состояния «X5 ID: вход выполнен» после обновления приложения. Нажатие «Загрузить карту и бонусы» снова показало HTTP 403; карта/бонусы внутри Koshelek не загрузились. Это повторяет известный барьер и не меняет статус интеграции. Та сборка не содержала X5 web-fallback из PR #30; fallback объединён с VkusVill-изменениями в текущей ветке перед повторной установкой.

CI APK объединённого коммита `7c87837` (run `47041214761`) установлен на тестовом Android-стенде поверх предыдущей сборки. Из раздела X5 в Koshelek кнопка открыла `x5club.ru` в сохранённой сессии Brave; экран сайта содержал элементы карты/QR и баланса. Значения баланса и содержимое QR не считывались. Возврат в Koshelek сохранил состояние входа; после force-stop и запуска оно восстановилось. Касса не проверялась, данные сайта в Koshelek не импортируются.

03.12.2026, повторная проверка на тестовом Android-стенде: native refresh сохранённой X5 ID-сессии вернул HTTP 401, хотя интерфейс до этого оставался в состоянии «вход выполнен». После ручного выхода повторный X5 ID вход также завершился HTTP 401; сохранённая авторизация x5club.ru в Brave продолжала работать. Это новая проверка после прежнего успешного callback/refresh и показывает, что текущий native token нельзя обновить.

В PR #33 (`842811b`, CI run `47046865555`, APK SHA-256 `84f13a8e3a81f75b324c010ce14e7ffa4648b3a9d4193ea4cd368c1caf4ff128`) добавлена обработка refresh-401, которая очищает native session state; ссылка на официальный кабинет доступна при signed-out. APK установлено на тестовом Android-стенде после ручного выхода из старой сессии: кнопка при signed-out открыла авторизованный x5club.ru в Brave, а после возврата и force-stop Koshelek остался signed-out с доступными кнопками web-кабинета и повторного входа. Это проверяет новый signed-out web-путь, но не динамическую очистку по refresh-401: прежняя сессия была очищена вручную, а повторный вход токен не выдал. Native карта/баланс и кассовый приём не подтверждены.

03.12.2026, CI APK `0.1.1` с коммита `1f3ee38` на тестовом Android-стенде: из раздела «Перекрёсток» нажата «Открыть X5 Клуб в браузере». Brave открыл сохранённую авторизованную сессию x5club.ru с данными аккаунта и доступной кнопкой QR; QR-экран показал изображение кода и инструкцию для кассы. Значения аккаунта/баланса и QR не считывались и не сохранялись; касса не проверялась. После возврата Koshelek остался signed-out: браузерная сессия и QR не импортируются. Повторный запуск native X5 ID OAuth после восстановления x5club.ru снова показал форму телефона, то есть браузерная сессия не была переиспользована. Запрос нового SMS-кода был принят; экран теперь ждёт ручного ввода пользователем на тестовом Android-стенде. Нативная сессия и callback ещё не подтверждены.

03.12.2026, точечная повторная декомпиляция официального APK Перекрёстка 4.3.0 уточнила публичный OIDC token-form contract. `defpackage/fx1` содержит allowlist параметров authorization request с PKCE S256; `defpackage/gqz` содержит token request параметры `client_id`, `code`, `code_verifier`, `grant_type`, `redirect_uri`, `refresh_token`, `scope` и не содержит `client_secret`. В PR #22 удалено требование `X5_CLIENT_SECRET` из Android-кода, CI и release workflow. Это статическое подтверждение формы запроса, не доказательство успешного входа внешнего клиента; native SMS callback и token exchange всё ещё требуют проверки на тестовом Android-стенде.

03.12.2026, одна свежая проверка на тестовом Android-стенде: после SMS-входа X5 в браузере выполнен возврат в Koshelek, установленный `v0.1.4` (`versionCode=5`, последний CI APK из run `47085439795`). Android callback дошёл до приложения; authorization-code token exchange показал `HTTP 401: unauthorized`. Нативная X5-сессия не создана; refresh, карта/бонусы внутри Koshelek и касса не проверены. Это не Full-интеграция и не подтверждение, что браузерная сессия доступна приложению. Не повторять попытку и не менять параметры наугад: нужен разрешённый X5 client contract.
