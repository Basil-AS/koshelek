# ВкусВилл — 26.21.6

30.11.2026; package `ru.vkusvill`, versionCode 2621006; min API 26, target/compile 36. 4 APK; 4 DEX, 62038 уникальных определённых дескрипторов классов, 204043 уникальных пар класс/имя метода (включая ссылки). 13 ARM64 SO. Application `ru.vkusvill.Application`. Kotlin/Java, Compose и View Binding, Retrofit, OkHttp.

## Авторизация
`ru.vkusvill.core.network.services.AuthApi` (8 обфусцированных методов a–h), `Login2Api`, `ui.screens.login.LoginFragmentV2`, `LoginCodeFragmentV2`, `LoginViewModelV2`, `LoginResponse`, `GetAccessTokenBody`, `GetAccessTokenResponse`. Присутствуют `AuthStorage`, `CardNumberInterceptor`, строки PREF_CARD_NUMBER, PREF_REFRESH_TOKEN, PREF_STORED_REFRESH_TOKEN.
В classes3.dex `core.network.utils.authentication.Authenticator.a` содержит строку refresh-пути и имени заголовка access token, вызывает методы AuthStorage и создаёт `AuthNoLogoutException`. Это подтверждает ветку refresh и работу с хранилищем авторизации, но не доказывает способ его шифрования, контракт входа или конкретный TTL.

### Гостевая карта до OTP (03.12.2026)

В официальном APK `Application.onCreate` читает `DEVICE_ID` из `user_preferences`; если значения нет, генерирует UUID, сохраняет его и присваивает `VvDeviceId.id`. При запуске без телефона либо до инициализации карты `MainActivity` вызывает `MainActivityViewModel.requestCreateAnonymousCard(VvDeviceId.id)`. `UserApi` задаёт `POST guest/createAnonymousCard/` с form-urlencoded полем `device_id`. Ответ `CreateAnonymousCardResponse` содержит `number` и `token`; success-path сохраняет номер в `AppSharedPref` и токен в `SecureSharedPref`. Общий `VkusVillHeadersInterceptor` затем добавляет `X-VKUSVILL-TOKEN`, если токен есть.

Этот конкретный предшествующий шаг отсутствовал в Koshelek при HTTP 406 «Нет обязательных заголовков». Клиент Koshelek теперь создаёт UUID один раз, вызывает тот же endpoint перед OTP и сохраняет гостевые номер/токен в EncryptedSessionStore. **Ещё не подтверждено:** что шаг устранит 406, что endpoint доступен стороннему клиенту, что OTP будет отправлен и что сессия пригодна для предъявления карты. После CI нужна одна проверка на Honor; при отказе не угадывать дополнительные заголовки.

На Honor X6 CI debug APK PR #23 с гостевой инициализацией изменил наблюдаемый отказ с HTTP 406 на HTTP 400 `application/json`. Текущая диагностика показала request ID, но не имя endpoint и не распознанный текст причины, поэтому нельзя установить, отказала ли гостевая инициализация или OTP-запрос; SMS и вход не подтверждены. В следующей сборке к диагностике добавлены безопасный путь endpoint без query-параметров и дополнительные структурированные поля ошибки. После CI допустим один диагностический запрос; повторять его далее без нового факта не следует.

`AuthApi` задаёт `POST v1/user/otp/confirm/auth` с `OtpConfirmBody(phone, name, appsflyer_parameters, is_news, number, otp)`. На штатном login path `LoginRepositoryImpl.otpConfirmAuth` передаёт `AppSharedPref.k()` как `number`, то есть сохранённый номер гостевой карты. Koshelek добавляет этот номер в confirmation body, если guest-card initialization его вернул, и явно оставляет `is_news=0`; необязательные `name`/attribution не отправляются.

После CI run `47018702851` с endpoint-aware/redacted diagnostics на Honor X6 Koshelek показал «Запрос принят. Проверьте SMS» и открыл ввод SMS-кода. Это подтверждает успешный ответ OTP-запроса после guest-card initialization; фактическое получение SMS, подтверждение кода, сессия, бонусы и предъявляемый код пока не подтверждены. Код остаётся на устройстве пользователя и в чат не передаётся.

`LoginRepositoryImpl.postOtpAuth` создаёт `OtpAuthBody(phone, number, captcha)`. `number` приходит из необязательного `AppSharedPref.k()` (`PREF_CARD_NUMBER`); при отсутствии сохранённой карты это `null`, который Gson опускает. Koshelek раньше посылал `number: ""`; теперь не включает поле, если значения нет. Исправленное тело проверено на Honor X6: сервер снова вернул HTTP 406 «Нет обязательных заголовков», поэтому устранение 406 и доставка SMS не подтверждены.

### OTP path recheck, 03.12.2026

Официальный RuStore APK 26.21.6 (versionCode 2621006), полученный 02.12.2026, SHA-256 `e40421c3aa8d7dcf56332ab57d1acc894a04b06542fe13c7fa375b8d8b05326a`. В `AuthApi.g` подтверждён `POST v1/user/otp/auth` с `OtpAuthBody`; Gson-модель содержит `phone`, `number` и nullable `captcha`. `LoginRepositoryImpl.j` создаёт эту модель из phone/number/captcha, а `VkusVillHeadersInterceptor` добавляет `User-Agent`, `X-VKUSVILL-DEVICE`, `X-VKUSVILL-SOURCE`, `X-VKUSVILL-VERSION`, `X-VKUSVILL-MODEL` и `X-VKUSVILL-VPN-ENABLED`; token-заголовки добавляются только при наличии сохранённых значений.

На Honor X6 исправленное тело без optional `number` отправлено один раз; ответ — HTTP 406. Обезличенное поле `errors[0].message`: «Нет обязательных заголовков»; тип ответа — JSON, ответ также содержит request ID (его значение в репозиторий не записывается). SMS не отправлен. Известные имена заголовков и схема запроса сопоставлены со статическим APK, но сервер не указывает, какой header отсутствует; точные динамические/edge требования не установлены. Причина 406 остаётся неизвестной: не перебирать заголовки наугад и не объявлять OTP работающим. Koshelek показывает очищенную серверную причину, тип ответа и request ID; тело ограничено по размеру, длинные числовые последовательности скрываются.

На обновлённом CI APK с X5 changes PR #22 (`47025076709`; тот же VkusVill source, что в `develop`) на Honor X6 выполнен один новый OTP-запрос без повтора. Ответ — HTTP 400 JSON на `v1/user/otp/auth`, со структурой верхнего уровня `response_code`, `response_data`, `response_message`, `response_status`; SMS не отправлен. Текущий диагностический разбор вывел только имена этих полей, потому что вложенное сообщение не извлекалось. В PR #27 добавлен разбор только allowlisted message/error полей в ограниченной вложенности; произвольные поля ответа не выводятся. Повторный live-запрос после исправления не выполнялся.

### Повторный OTP-запрос в обновлённом Honor APK, 03.12.2026

CI APK PR #22 (`47027796452`, установлен поверх прежнего debug APK с тем же локальным debug-сертификатом) на Honor X6 принял один новый запрос OTP для аккаунта владельца и открыл экран «Код из SMS». Номер проверен локально на точное совпадение; SMS-код не читался и не вводился автоматически. Вход, сессия, карта, штрихкод, бонусы, refresh и касса остаются неподтверждёнными до ручного ввода кода владельцем на телефоне и последующих проверок.

### Официальный веб-вход на Honor, 03.12.2026

Справка ВкусВилл подтверждает доступ к карте после авторизации по телефону в личном кабинете сайта; в магазине официально разрешено показать карту в приложении, назвать телефон или ввести номер на кассе самообслуживания ([справка о карте](https://vkusvill.ru/faq/kak-ispolzovat-kartu-loyalnosti-vkusvilla/)). На Honor X6 открыт `https://vkusvill.ru/`, выбран переход «Остаться на сайте», затем штатная форма «Войти». Форма заранее отметила рассылку новостей и специальных предложений; галочка была снята. После ввода номера и нажатия «Продолжить» сайт принял запрос и перешёл к экрану «Введите код из СМС». Защитный экран Brave затем запросил Widevine для `smartcaptcha.cloud.yandex.ru`; Widevine отклонён, условия Google не принимались. За экраном уже отображалась форма ввода SMS. Доставку SMS, ручной ввод, вход, данные карты/баланса, QR и кассовое предъявление ещё нужно подтвердить. Это официальный браузерный маршрут, не интеграция данных сайта внутрь Koshelek.

На CI APK PR #33 с X5 session-expiry fix (run `47046865555`) выполнен один нативный OTP-запрос с корректным 11-значным номером в формате +7. Ответ `HTTP 400`, endpoint `v1/user/otp/auth`, текст сервера «Неправильный формат данных»; SMS-форма не открылась. Запрос не повторялся. Ранее официальный сайт принимал OTP-запрос и открывал ввод SMS, но аккаунт и данные после этого не проверены. Отдельно в Brave сайт вновь дошёл до запроса Widevine для SmartCaptcha; разрешение не выдано, native HTTP 400 не меняет этот браузерный барьер.

## Касса: сканирование в обратную сторону
Особенно важное отличие:
- `ui.screens.camera.CameraViewModel$cashBoxQR$1/$2` и `core.common.models.camera.CashBox`.
- В classes4.dex `CameraViewModel$cashBoxQR$1.invokeSuspend` действительно создаёт объект CashBox.
- `core.common.models.qrCashbox.QrProducts`, `ScanYourselfApi`, `ScanYourselfRepository`, `ScanYourselfRepositoryImpl`. Целевой разбор подтвердил `ScanYourselfApi` с Retrofit `@FormUrlEncoded @POST("qr/getQRMobile/")`, полями `sGUID`, `sPARAMS` и ответом `CashBox`.
Это сильное подтверждение отдельного клиентского пути сканирования QR кассы. Однако привязку покупки к аккаунту, подтверждение/завершение операции, допустимость стороннего вызова, наличие/отсутствие других способов предъявления карты и формат кассового QR нужно проверить отдельно.
Не путать с `ui.screens.qr.QrViewModel`: его метод o в classes4.dex создаёт coroutine requestProductByBarcode$1/$2/$3, конструктор обращается к QrProductRepository. Это сценарий поиска товара. Отдельно присутствуют HistoryCheckBindFragment/ViewModel и ManualEntryCheckActivity — признаки отдельного сценария привязки чека; runtime не подтверждён.
`CardsApi` содержит 18 обфусцированных методов; CardNumberBody — модель номера карты. Номер карты в приложении присутствует, но показ персонального QR не подтверждён.

## Приватность
47 uses-permission; AD_ID, READ_CONTACTS, NFC, камера, геолокация, AdServices topics/custom audience, уведомления. Классы AppMetrica, Firebase Analytics, AppsFlyer, Sentry, GMS, RuStore.

## Для Koshelek
Нужна абстракция кассового действия, а не только отображаемого кода. Возможность сканировать QR кассы и выполнить разрешённое действие с аккаунтом должна быть отдельной от товарного сканера и привязки чека. Проверить официальный сценарий на собственной карте, какие подтверждения нужны, поддерживается ли ручной номер, доступно ли стороннее использование. Не имитировать покупку или платёж.

## Границы проверки
Статический анализ предоставленных APK: бинарный AndroidManifest.xml, ZIP, DEX и выборочные callsites/API-аннотации. Приложение не запускалось, серверы не опрашивались, трафик и реальные кассовые операции не проверены. Названия классов/методов и клиентские API-аннотации не подтверждают фактический серверный контракт или доступность сторонней интеграции. SDK в коде не доказывает отправку данных. Отпечатки сертификатов извлечены из v2/v3 signing block; криптографическая проверка подписей APK не выполнялась. Не публикуются секреты, ключи или персональные данные.

## Повторный статический аудит

[Отчёт и уровни доказательств M/C/R/H/U](../apk-audit/koshelek-apk-research.md) · [инвентарь файлов](../apk-audit/koshelek-apk-inventory.json). VersionCode совпадает с предыдущим исследованием; идентичность всех исходных APK по SHA-256 не установлена.

- **C:** Повторно подтверждён путь CameraViewModel.o → ScanYourselfRepository → ScanYourselfApi, отдельная модель CashBox, отдельные товарные/чековые сценарии; в auth подсистеме наблюдается синхронизация обновления сессии в AccessTokenRefresher.
- **U:** Предъявляемый собственный QR не установлен, но его отсутствие не доказано. Кассовая семантика, принятие, внешний контракт и реальный renewal требуют отдельной проверки. Входящий кассовый QR — самостоятельная capability.

Результаты относятся к конкретным APK. Динамические тесты, серверный контракт, допуск Koshelek и кассовая работоспособность не подтверждены.
