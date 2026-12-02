# Koshelek: повторный статический аудит оставшихся семи программ лояльности

## Объём и идентификация

Вторая независимая статическая проверка дополняет [аудит шести программ](koshelek-apk-research.md) и исходное [исследование 13 программ](../verification-2026-12-01.md). Проверены 16 APK семи приложений. Совокупный охват двух партий — 13 программ, 36 APK, без утверждения о совпадении всех хешей с исходными исследовательскими наборами. VersionCode каждого приложения совпадает с ранее задокументированным. Даты и версии относятся к исследуемым артефактам, не к утверждению о последнем релизе магазина.

| Программа | Package | Версия / versionCode | APK | min / target / compile | DEX | Определения классов | Стек |
| --- | --- | --- | ---: | --- | ---: | ---: | --- |
| Улыбка радуги | com.platfomni.rulybka | 2.39.4 / 11165 | 1 | 26 / 36 / 35 | 5 | 65390 | Android/JVM |
| Магнолия | ru.shop.mgnl.app | 3.6.06 / 3606 | 1 | 26 / 36 / 36 | 2 | 12388 | Capacitor/JavaScript |
| Пятёрочка | ru.pyaterochka.app.browser | 4.3.0 / 103917831 | 4 | 28 / 36 / 37 | 7 | 83517 | Android/JVM |
| ВинЛаб | ru.winelab | 5.35.0 / 5350 | 4 | 26 / 36 / 36 | 10 | 95440 | Android/JVM |
| SPAR | ru.myspar | 2.0.1 / 1268 | 1 | 26 / 37 / 37 | 3 | 29717 | Android/JVM (obfuscated) |
| Бристоль | ru.bristol.bristol_app | 9.0.7 / 1074 | 4 | 24 / 36 / 36 | 4 | 24862 | Flutter/Dart AOT |
| Красное & Белое | ru.napoleonit.kb | 3.4.3 / 183 | 1 | 26 / 36 / 36 | 1 | 11173 | Android/JVM |

В [реестре](remaining-seven-apk-inventory.json) SHA-256, размер, нормализованное имя part, versionCode, извлечённый fingerprint сертификата и статистика файлов. Все три split-комплекта согласуются по package/versionCode/fingerprint. Подпись не верифицировалась apksigner. 32 DEX, 322 487 определений классов, 1 742 899 записей method_id (сумма по DEX, включая повторные ссылки, не число уникальных реализованных методов). Число native libraries в реестре — ZIP entries с учётом ABI.

## Методика и границы

- SHA-256 каждого APK; binary AXML manifest, ZIP directory, v2/v3 APK Signing Block и доступные v1 certificate entries. Не публикуются локальные имена загрузок.
- Самостоятельный разбор DEX headers/string/type/proto/method/field/class tables и class_data code_item. Выборочный проход по Dalvik-инструкциям с учётом ширины instruction/payload; отличать const-string, field reference и invoke от простого имени. Смещения code_item — в байтах от начала указанного DEX, не runtime адреса. Неполное восстановление control/data flow; не заявлять полную декомпиляцию.
- Магнолия: чтение minified JS и веток, дубликаты legacy не считаются отдельной реализацией.
- Бристоль: чтение ELF headers, snapshot symbols, строк и прямых BL ARM64. Сопоставление относительных AOT labels предыдущего отчёта с isolate instruction base; не полная реконструкция Dart.
- Пятёрочка: сравнение множества определённых дескрипторов com/xfivetech/ с ранее полученным base Перекрёстка. Равенство имени не равно равенству bytecode.
- M — метаданные/строка/тип/ресурс; C — проверенный вызов, ссылка или JS ветка; R — предыдущий результат, не перепроверенный в полном объёме; H — гипотеза; U — неизвестно. Для JS C означает чтение тела функции, для AOT C — машинное ребро, не полную семантику.
- Не выполнялись сетевые запросы к магазинам, запуск приложений, авторизация, проверка кассового принятия, покупок или списания. Статический анализ не устанавливает разрешённость внешнего доступа, реальный TTL или доступность API. Секреты, содержимое реальных карт, private payload/signature, распакованные файлы и decompiled implementations не публикуются.

## Механизмы лояльности по приложениям

### Улыбка радуги — 2.39.4

**C: получение, SSO и кэш.** В classes4.dex найден непрерывный набор вызываемых компонентов. BarcodeRepositoryImpl$observeBarcode$1.invokeSuspend (code_item 0x3161c8) обращается к BFFBarcodeRepository.d и подключает onEach. BFFBarcodeRepository.d (0x2b1350) создаёт coroutine barcode$2 и вызывает BFFBaseRepository.b; barcode$2.invokeSuspend (0x2b123c) вызывает API-метод и публикует результат. BFFBaseRepository.b создаёт flowWithRefresh; в flowWithRefresh$2.invokeSuspend (0x2b156c) есть вызов SSOService.g и чтение StateFlow. Это клиентская ветка refresh/retry, не доказательство конкретного token lifecycle.

BFFBarcode (0x25f474) имеет отдельные строковые поля cardNumber и barcode. В observeBarcode$1$1.invokeSuspend (0x316044) прочитаны обе величины и вызываются DataStoreManager.g и e; проверены тела этих методов (0x4cb9d0, 0x4cb948) и отдельные coroutine saveQrString$2 (0x4cb630) и saveCardNumber$2 (0x4cb4c4) с записью MutablePreferences. LoyaltyHomeViewModel$fetchQRcode$1$2.invokeSuspend (0x41c334) читает обе строки, создаёт QrCodeState.Success, обновляет MutableStateFlow; есть Loading/Error.

**M/R:** номера, QR UI, balance/VIP/tariff use cases, auth via SSO, ранее описанный BFF route. Атрибут HTTP-интерфейса не перепроверялся в этой партии. Не доказаны TTL, точный формат всех barcode, допустимость offline, устойчивость к завершению процесса между двумя записями, шифрование storage или фактический сетевой ответ.

**Следствие для Koshelek:** карточная идентичность и полученный артефакт различаются. Согласованный snapshot номера и артефакта сохраняется одной локальной транзакцией с account binding; тесты interruption/смены аккаунта/logout/refresh, чтобы не показать новый номер со старым кодом. Не переносить неподтверждённое кэширование как offline-valid.

### Магнолия — 3.6.06

**M:** Capacitor bridge, 2 DEX и 148 JavaScript-файлов assets/public (включая legacy-дубликаты). Основная логика лояльности не в JVM. В JS-бандле 1873.a572ba3b.js присутствуют отдельные auth, call-sms, validate-sms для лояльности; ранее исследованный app auth в app.3ad12517.js остаётся R.

**C (чтение JS-тел):** 563.4e8317fe.js (LoyaltyQrPage) и 6914.15f549dc.js содержат loadQr. В success JSON ответа разбирается и назначаются qrString, qrSize, terms и alert. Компонент QR получает value=qrString, size=qrSize, render-as=svg; код выдаёт сервер, клиент рендерит его. startInterval прекращает предыдущий polling, вызывает loadQr и при активной странице устанавливает setInterval с 12e4 мс. stopInterval очищает таймер. Встречаются fadedqr, blocked, refresh, cleartoken, failure и ручная перезагрузка. В refresh/cleartoken наблюдаются ветки токенов, отдельные auth состояния лояльности; не доказано завершение штатного refresh при всех ошибках. console.log получает объект ответа (статический callsite, не доказательство утечки конкретных полей).

**U:** валидность и пригодность faded QR, одноразовость, механизм внешней авторизации и реальный ответ. 120 секунд — частота опроса, не TTL; нет основания предъявлять старый QR как действующий.

**Следствие:** независимые auth/consent realms по разрешённому контракту; разделение token validity, artifact validity, refresh hint и UI timer. Блокировка и повторный вход должны отображаться честно; не встраивать JS-приложение или закрытый login, не логировать объекты ответов.

### Пятёрочка — 4.3.0

**C:** classes7.dex, LoyaltyCardsRepositoryImpl$getCards$1.invokeSuspend (0x3055c0): вызов LoyaltyUrlsProvider.getCardsUrl, проверка длины, loadCards и дальнейшая обработка CardInformation.getCardData → CardData.getCards. LoyaltyUrlsProvider.getCardsUrl (0x305830) обращается к remoteConfigRepository и выполняет concat; фиксированный сетевой контракт не выводится из этого места. CardModelKt.mapCardModel (0x306af0) отдельно обращается к CardData. Есть вызов logger при обработке ошибки/модели; фактическое содержимое логов и редактирование не проверены.

**M/C, сравнение X5:** по уникальным определённым дескрипторам классов с префиксом com/xfivetech/ — 332 в Пятёрочке, 9 745 в ранее полученном base Перекрёстка, пересечение 239. Среди общих: PatrikiDataBase, PatrikiDataBase_Impl, VirtualQrScanException и PublicKeyNotFound. Это подтверждает сходство namespace и отдельных компонентов, но не равенство реализаций. Ранее описанные OIDC/QR generation flags — M/R. Именованные реализации защищённого QR Перекрёстка не установлены в Пятёрочке; из общей БД/исключения нельзя вывести способ формирования кода.

**U:** активный checkout, формат, TTL, офлайн, общий token/consent и внешняя регистрация клиента.

**Следствие:** два issuer/brand контракта, независимые capability, storage namespace и проверка scopes. Никакого произвольного URL из UI, QR, внешней конфигурации или ответа сервера: для разрешённого контракта валидировать scheme/origin/redirect и не передавать секреты вне утверждённых origins. Не наследовать QR readiness или credentials Перекрёстка.

### ВинЛаб — 5.35.0

**C:** classes9.dex BonusProgramInteractorImpl.getDynamicQRCode (0x225cd8) читает LoyaltyQRCodeSettings.isDynamicQRCodeEnabled, вызывает StoreInteractor.getSelectedStoreId, BonusProgramRepository.getDynamicQRCode и mapper. classes8.dex BonusProgramRepositoryImpl создаёт coroutine getDynamicQRCode$2 (invokeSuspend 0x54be8c), обращающийся к BonusProgramService. DTO DynamicQRCode содержит value и expiration, номер карты запрашивается отдельно. Feature flag и выбранный магазин — часть текущего сценария, а не идентичность карты.

**C (новое уточнение времени):** BonusProgramMappersKt.toDynamicQRCodeDataResult (classes9.dex, 0x22764c) вызывает getValue, getExpiration и DateUtilsKt.toLocalDateTime$default. В classes8.dex toLocalDateTime (0x48bb28) вызывает OffsetDateTime.parse → toInstant → atZone → toLocalDateTime; default wrapper (0x48baf8) выбирает ZoneId.systemDefault. Подтверждён клиентский разбор offset-aware времени. Не следует хранить deadline исключительно как LocalDateTime: возможна неоднозначность при смене часового пояса/переходе времени. Реальные форматы сервера, некорректные значения и TTL не проверены. В classes10.dex BonusProgramDynamicQRCodeStateKt.decrementTimer (0x246aa8) читает timerValueInMillis и копирует состояние; isDynamicQRCodeExpired (0x246954) проверяет timer и наличие значения.

**C/M:** classes9.dex RefreshTokenUseCaseImpl.refreshToken (0x38d568) обращается к AuthorizationRepository.refreshToken и преобразует результат. classes8.dex HistoryLoyaltyRepositoryImpl.login (0x53aa1c), getHistoryLoyalty (0x53a4e4), getHistoryLoyaltyDetails (0x53a760), getPeriods (0x53a918) обращаются к отдельному HistoryLoyaltyService; HistoryLoyaltyToken — отдельный маркер модели (M/R). Не доказано, что credentials истории и основного сервиса взаимозаменяемы или что отдельный вход требуется всегда.

**Следствие:** хранить Instant/offset-aware deadline и исходную семантику времени; тесты смены зоны, DST, clock skew, reboot и unknown. Не переиспользовать артефакт для другого магазина/аккаунта без подтверждённой policy. Scope/context ключ кэша задаётся issuer, а не UI. Отдельная freshness истории/баланса; не включать коды заказа/оплаты в loyalty.

### SPAR — 2.0.1 (ru.myspar)

**M:** манифест target/compile API 37, min 26; это свойства данного APK, не основание повышать SDK Koshelek. Сериализационные/типовые строки QrData.Dynamic/Static, SpendBonusesAvailable/Unavailable, cardNumber и QrStatusActionEntity. Значительная обфускация: строки не выдаются за восстановленные source class names.

**C:** classes2.dex obfuscated kxd.b (0x4c0e78) строит клиентский запрос чтения QR, содержит маркер deviceId; kxd.a (0x4c0ba4) — отдельная операция статуса QR. pn0.d (0x210ba0) и pn0.e (0x210e74) содержат signup/verify, pn0.b (0x21067c) и sn0.a (0x2111b4) — refresh, pn0.a (0x2103a8) — logout; все связаны с клиентским request builder. pa7.a/b относятся к push/device update, не к выдаче карты. SQL: dh4.a (0x2e3668) создаёт qr_statuses, dh4.h проверяет схему, owd.F (0x4c016c) содержит DELETE для qr_statuses, Database_Impl.d имеет ссылку на таблицу. Это свидетельство локального хранения статусов, не доказательство кэша QR payload или offline acceptance. Полная семантика мутации/списания не установлена.

**Следствие:** статический/динамический режим, eligibility бонусов и статус операции различать. Status mutation не становится частью обязательного refresh, не выполняется автоматически при предъявлении и не повторяется после неопределённого timeout. Подтверждать значение каждого результата, наличие допустимого consumer-контракта и регионального оператора отдельно; не собирать контакты или обязательный device identifier ради неподтверждённой интеграции.

### Бристоль — 9.0.7

**M:** четыре APK, Flutter assets в base; в ARM64 split libapp.so, ELF .text начинается с VA/file offset 0x3c0000, _kDartIsolateSnapshotInstructions = 0x3d6a40. SHA-256 libapp.so: e9e70e5ea9b44b3f48b9c020bbf692d5ff41b867edaeb3e02d71c867a361c426. В AOT данных повторно найдены QrCodeEntity, currentQrCode, loyaltyQrCodes, сообщения о fetching/cached fallback, отсутствующем actual code, expired, concurrent refresh и проверках personification/device. Присутствуют строки платёжной сессии, которые нельзя автоматически относить к лояльности.

**C (прямая проверка ARM64 BL):** относительно isolate instruction base 0x3d6a40 сверены ранее описанные позиции: инструкция по VA 0xd25120 вызывает 0xd25170 (sub_94e730), VA 0xd25290 вызывает 0xd252f8 (sub_94e8b8), VA 0xd26030 вызывает 0xd26100 (sub_94f6c0). Это подтверждает конкретные непосредственные машинные связи. Названия sub_* и границы функций из предыдущего AOTopsy — R; полный Dart control flow и связь каждой строки с веткой не реконструировались. Ранее описанные роли batch fetch, cache save/load и current-code selection сохраняются R; наличие соответствующих строк независимо подтверждено M.

**U:** точная модель набора, TTL и правила отбора/погашения, авторизация/renewal, связь с платежом и работа без сети. Не путать наличие набора с разрешением сохранять или предъявлять его.

**Следствие:** допустить несколько opaque artifacts на инструмент, не предвычислять и не генерировать чужие коды. Если согласованный issuer contract действительно выдаёт набор, атомарно заменять snapshot набора, не переиспользовать consumed/uncertain элементы, не смешивать loyalty/payment, не продлевать срок из-за ошибки сети. Выбор элемента только по документированной policy и с корректной привязкой к аккаунту/context.

### Красное & Белое — 3.4.3

**M/C:** classes.dex CheckCardResponse содержит cardNumber и связанные данные скидочной карты; getCardNumber (0x4f6718) читает поле. AuthActivationModel и UserActivationModel — признаки virtual/card activation, но flow входа и refresh не установлен. QRDiscount относится к пакету models.entities.net.discounts. В getExpirationTime (0x4f3858) и isQRValidByTime (0x4f3808) есть чтение начала QR, hashExpire и TimeUnit.SECONDS.toMillis. Это подтверждает локальную временную проверку скидочного артефакта; не раскрывается защищённый формат или способ создания hash. Дополнительно найдены конкретные вызывающие функции UserDiscountWrapper.addWithQRExpirationUpdate (0x4f472c) и replaceWith (0x4f47a4), обращающиеся к setQrStartTimeUnix. Это укрепляет связь с обновлением набора пользовательских скидок, не доказывает динамический QR основной карты.

**C:** QrCodeDataModel.getFromJson (0x4ed3cc) читает shopData, checkData, seriesData, productData; это отдельный тип сканируемых данных, не установленный loyalty checkout.

**U:** способ предъявления основной карты, связь QRDiscount с обычной покупкой/кассой, actual auth renewal, внешний API. Нельзя считать наличие скидочного QR полноценной интеграцией.

**Следствие:** promotion artifact и основной loyalty instrument различаются по purpose; сканирование товара/чека/серии — отдельные неактивируемые по догадке сценарии. Не выдавать promo QR или фото карты за актуальную основную карту.

## Сравнение и последствия для архитектуры

| Механизм | Примеры из двух партий | Требование |
| --- | --- | --- |
| Карточная идентичность отдельно от представления | Улыбка радуги, Лента, Ашан, ВинЛаб | Account/instrument/presentation раздельно, атомарный связанный snapshot |
| Серверный payload и клиентский renderer | Магнолия, ВинЛаб, Ашан; Дикси/Bristol — traces с оговорками | Не генерировать credential; renderer получает разрешённый opaque payload |
| Локальная генерация / защищённая readiness | Магнит, Перекрёсток | Только issuer-approved provider capability, без восстановления закрытых алгоритмов |
| Несколько символик | Лента и Ашан | QR, 1D, PDF417, Data Matrix, ориентация/contrast |
| Контекст выдачи | ВинЛаб; SPAR — device-bound маркер | Scope/context ключ артефакта, проверка policy при смене магазина/аккаунта |
| Набор артефактов | Бристоль (R/M, BL C); Лента — список инструментов C | Модель поддерживает несколько артефактов только по подтверждённому контракту |
| Отдельная авторизация/ресурс | Магнолия, ВинЛаб, X5 | Разделить scope/realm/credential audience, не смешивать токены и не расширять framework заранее |
| Операция статуса | SPAR | Отдельная capability, без скрытых mutation и retry |
| Купон/промо против карты | Красное & Белое | Purpose и отдельная готовность, не считать promo full integration |
| QR кассы | ВкусВилл | Отдельный входящий маршрут с подтверждением, не равен продукту/чеку/платежу |

## Приватность

Число uses-permission в базовых APK: Улыбка радуги 32, Магнолия 33, Пятёрочка 29, ВинЛаб 34, SPAR 26, Бристоль 19, Красное & Белое 24. Все имеют декларации camera/location/AD_ID (в соответствующем namespace). В SPAR и Бристоле есть READ_CONTACTS, в SPAR также WRITE_CONTACTS. У ряда приложений присутствуют READ_PHONE_STATE и SCREEN_CAPTURE/RECORDING. Декларация permission не означает, что оно запрошено или использовано, а SDK presence не устанавливает передачу данных. Магнолия статически логирует ответ; Пятёрочка содержит logger вызовы. Рекомендация: Koshelek не наследует эти permissions/SDK, не логирует сырые DTO, токены, коды или origin credentials; network доступ строго в согласованных пределах, camera request-on-use, offline core не зависит от сети или GMS.

## Уточнения текущего плана P0–P10

- P0: два аудита и два хеш-реестра; обновить все 13 research cards/matrix. Открытый доступ каждого issuer остаётся U до отдельного подтверждения.
- P2/P5: атомарные account/instrument/artifact snapshots, scoped identities, разные credential audiences только при реальной необходимости, защищённый storage. Смена/удаление аккаунта и незавершённая запись не смешивают данные. Не создавать общий token broker заранее.
- P3/P5: purpose-specific рендер, absolute Instant validity (offset-aware parsing, reject ambiguity, wall clock/reboot tests); отдельные refresh/poll/display timer; контекст выбранного магазина только по contract. Unknown не current.
- P5/P6: origin/redirect allowlist для утверждённого внешнего интерфейса; approved context, несколько artifacts и status action только по подтверждённой capability; ни одного запроса по произвольному QR/remote URL, не повторять mutation. Promotion/receipt/order/payment не выдаются за loyalty.
- P7/P8/P9: цели 1/5/13 сохранены; для каждого Full — подтверждённый primary checkout, штатное автоматическое поддержание авторизации, весь доступный набор данных, реальные тесты. Новые проверки: атомарное обновление набора, смена store/zone/account, unknown expiry/offline, исчерпание/uncertain, неверный purpose/region, запрет передачи credentials другому origin. Не добавлять shared secret, закрытые генераторы или операции оплаты.
- P1/P2 не ждут внешнего доступа. Следующая реализационная задача остаётся запускаемой Compose-оболочкой и защищённым кошельком.

## Ссылки

[Реестр APK](remaining-seven-apk-inventory.json) · [Аудит первой партии](koshelek-apk-research.md) · [Общий индекс](README.md) · [Матрица](../integration-opportunities.md) · [План](../../docs/superpowers/plans/2026-12-01-koshelek-integration-first.md) · [Архитектура](../../docs/superpowers/specs/2026-12-01-koshelek-architecture-proposal.md)
