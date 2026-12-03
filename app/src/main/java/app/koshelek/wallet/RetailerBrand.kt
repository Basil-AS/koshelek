package app.koshelek.wallet

/**
 * Stable store identity. Keep IDs independent from display names so renaming a card
 * never changes its logo, and imported backups retain the same brand across devices.
 */
enum class RetailerBrand(val id: String, val label: String) {
    OTHER("other", "Другая карта"),
    PEREKRESTOK("perekrestok", "Перекрёсток"),
    PYATEROCHKA("pyaterochka", "Пятёрочка"),
    VKUSVILL("vkusvill", "ВкусВилл"),
    MAGNIT("magnit", "Магнит"),
    LENTA("lenta", "Лента"),
    DIXY("dixy", "Дикси"),
    SPAR("spar", "SPAR"),
    AUCHAN("auchan", "Ашан"),
    VINLAB("vinlab", "ВинЛаб"),
    BRISTOL("bristol", "Бристоль"),
    MAGNOLIA("magnolia", "Магнолия"),
    KRASNOE_BELOE("krasnoe_beloe", "Красное & Белое"),
    ULYBKA_RADUGI("ulybka_radugi", "Улыбка радуги");

    companion object {
        fun fromId(id: String?): RetailerBrand =
            entries.firstOrNull { it.id == id } ?: OTHER

        fun isKnownId(id: String?): Boolean = id == null || entries.any { it.id == id }
    }
}
