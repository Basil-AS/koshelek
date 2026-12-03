# Аудит APK программ лояльности

Две независимые статические проверки: 36 APK, 13 программ. Это покрытие исследовательского набора, не подтверждение интеграций.

| Партия | Программы | Отчёт | Инвентарь |
| --- | --- | --- | --- |
| 1 — 20 APK | Магнит, Лента, Перекрёсток, ВкусВилл, Дикси, Ашан | [Аудит](koshelek-apk-research.md) | [JSON](koshelek-apk-inventory.json) |
| 2 — 16 APK | Улыбка радуги, Магнолия, Пятёрочка, ВинЛаб, SPAR, Бристоль, Красное & Белое | [Аудит](remaining-seven-apk-research.md) | [JSON](remaining-seven-apk-inventory.json) |

Методики и доказательные уровни — внутри отчётов. Статические traces не устанавливают серверный контракт, доступ внешнего клиента, срок действия или принятие кассой. APK, локальные имена загрузок, секреты и восстановленный код не хранятся в Git.

Источники девяти дополнительных значков в `drawable-nodpi` (ресурсы APK RuStore, перенесены без перекодирования):

| Сеть | Версия APK | Ресурс |
| --- | --- | --- |
| Пятёрочка | 4.4.0 | `res/mipmap-xxxhdpi-v4/ic_launcher_5ka.webp` |
| Дикси | 4.18.0 | `res/mipmap-xxxhdpi-v4/ic_launcher.png` |
| SPAR | 2.0.1 | `res/sK.webp` |
| Ашан | 4.1.2 | `res/mipmap-xxxhdpi-v4/ic_launcher_default_foreground.png` |
| ВинЛаб | 5.35.0 | `res/mipmap-xxxhdpi-v4/ic_winelab_launcher.webp` |
| Бристоль | 9.0.8 | `res/mipmap-xxxhdpi-v4/ic_launcher.webp` |
| Магнолия | 3.6.06 | `res/o-.png` |
| Красное & Белое | 3.4.3 | `res/o-.png` |
| Улыбка радуги | 2.39.5 | `res/mipmap-xxxhdpi-v4/ic_launcher.webp` |

[Исследовательские карточки](../README.md) · [Матрица возможностей](../integration-opportunities.md).
