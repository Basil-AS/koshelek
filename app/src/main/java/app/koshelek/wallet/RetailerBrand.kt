package app.koshelek.wallet

/**
 * Stable store identity. Keep IDs independent from display names so renaming a card
 * never changes its logo, and imported backups retain the same brand across devices.
 */
enum class RetailerBrand(val id: String, val label: String, val monogram: String) {
    OTHER("other", "Другая карта", "▤"),
    PEREKRESTOK("perekrestok", "Перекрёсток", "П"),
    PYATEROCHKA("pyaterochka", "Пятёрочка", "5"),
    VKUSVILL("vkusvill", "ВкусВилл", "ВВ"),
    MAGNIT("magnit", "Магнит", "М"),
    LENTA("lenta", "Лента", "Л"),
    DIXY("dixy", "Дикси", "Д"),
    SPAR("spar", "SPAR", "S"),
    AUCHAN("auchan", "Ашан", "А"),
    VINLAB("vinlab", "ВинЛаб", "В"),
    BRISTOL("bristol", "Бристоль", "Б"),
    MAGNOLIA("magnolia", "Магнолия", "Мг"),
    KRASNOE_BELOE("krasnoe_beloe", "Красное & Белое", "КБ"),
    ULYBKA_RADUGI("ulybka_radugi", "Улыбка радуги", "УР");

    companion object {
        fun fromId(id: String?): RetailerBrand =
            entries.firstOrNull { it.id == id } ?: OTHER

        fun isKnownId(id: String?): Boolean = id == null || entries.any { it.id == id }
    }
}
