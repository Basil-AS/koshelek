package app.koshelek.wallet

/**
 * Stable store identity. Keep IDs independent from display names so renaming a card
 * never changes its logo, and imported backups retain the same brand across devices.
 * All 13 original brand icons remain preserved via [hasOriginalIcon].
 */
enum class RetailerBrand(
    val id: String,
    val label: String,
    val accentColor: Long,
    val monogram: String,
    val webCabinetUrl: String? = null,
    val hasOriginalIcon: Boolean = false,
) {
    OTHER("other", "Другая карта", 0xFF17634F, "К"),
    PEREKRESTOK("perekrestok", "Перекрёсток", 0xFF005C3B, "П", "https://x5club.ru/lk", hasOriginalIcon = true),
    PYATEROCHKA("pyaterochka", "Пятёрочка", 0xFFD9261C, "5", "https://x5club.ru/lk", hasOriginalIcon = true),
    VKUSVILL("vkusvill", "ВкусВилл", 0xFF1B8A5A, "ВВ", "https://vkusvill.ru/", hasOriginalIcon = true),
    MAGNIT("magnit", "Магнит", 0xFFDF0024, "М", "https://my.magnit.ru/", hasOriginalIcon = true),
    LENTA("lenta", "Лента", 0xFF003B95, "Л", "https://lenta.com/", hasOriginalIcon = true),
    DIXY("dixy", "Дикси", 0xFFFF6600, "Д", "https://dixy.ru/", hasOriginalIcon = true),
    SPAR("spar", "SPAR", 0xFF00843D, "S", "https://myspar.ru/", hasOriginalIcon = true),
    AUCHAN("auchan", "Ашан", 0xFFE30613, "А", "https://www.auchan.ru/", hasOriginalIcon = true),
    VINLAB("vinlab", "ВинЛаб", 0xFF6B1E3B, "ВЛ", "https://www.winelab.ru/", hasOriginalIcon = true),
    BRISTOL("bristol", "Бристоль", 0xFF8C1D2C, "Б", "https://bristol.ru/", hasOriginalIcon = true),
    MAGNOLIA("magnolia", "Магнолия", 0xFF2D6A4F, "МГ", "https://shop.mgnl.ru/", hasOriginalIcon = true),
    KRASNOE_BELOE("krasnoe_beloe", "Красное & Белое", 0xFFC8102E, "КБ", "https://krasnoeibeloe.ru/", hasOriginalIcon = true),
    ULYBKA_RADUGI("ulybka_radugi", "Улыбка радуги", 0xFFD81B60, "УР", "https://www.r-ulybka.ru/", hasOriginalIcon = true),

    // Extended Russian retail catalog with clean monogram badges.
    CHIZHIK("chizhik", "Чижик", 0xFFF2C200, "Ч", "https://chizhik.club/"),
    OKEY("okey", "О'КЕЙ", 0xFFD71920, "ОК", "https://www.okmarket.ru/"),
    GLOBUS("globus", "Глобус", 0xFFE35205, "Г", "https://www.globus.ru/"),
    AZBUKA_VKUSA("azbuka_vkusa", "Азбука вкуса", 0xFF1E5631, "АВ", "https://av.ru/"),
    METRO("metro", "METRO", 0xFF003B7E, "M", "https://www.metro-cc.ru/"),
    FIX_PRICE("fix_price", "Fix Price", 0xFF43A047, "FP", "https://fix-price.com/"),
    VERNY("verny", "Верный", 0xFFCC1F26, "В", "https://www.verno-info.ru/"),
    SPORTMASTER("sportmaster", "Спортмастер", 0xFF0057B8, "СМ", "https://www.sportmaster.ru/"),
    DETSKY_MIR("detsky_mir", "Детский мир", 0xFF009FE3, "ДМ", "https://www.detmir.ru/"),
    GOLD_APPLE("gold_apple", "Золотое Яблоко", 0xFF9AC91D, "ЗЯ", "https://goldapple.ru/"),
    LETUAL("letual", "ЛЭТУАЛЬ", 0xFF1D3557, "ЛЭ", "https://www.letu.ru/"),
    APTEKA_366("apteka_366", "Аптека 36,6", 0xFF147D3F, "36", "https://366.ru/"),
    RIGLA("rigla", "Ригла", 0xFF007A78, "Р", "https://www.rigla.ru/"),
    LEMANA_PRO("lemana_pro", "Лемана ПРО", 0xFF53861B, "ЛП", "https://lemanapro.ru/"),
    GAZPROMNEFT("gazpromneft", "Газпромнефть", 0xFF0066B3, "ГП", "https://www.gpnbonus.ru/"),
    LUKOIL("lukoil", "ЛУКОЙЛ", 0xFFD91E2A, "ЛК", "https://club-lukoil.ru/"),
    ;

    companion object {
        fun fromId(id: String?): RetailerBrand =
            entries.firstOrNull { it.id == id } ?: OTHER

        fun isKnownId(id: String?): Boolean = id == null || entries.any { it.id == id }

        /** Best-effort brand match for offline imports (for example `.pkpass` organizationName). */
        fun matchByQuery(text: String): RetailerBrand? {
            val normalized = text.trim().lowercase()
            if (normalized.isEmpty()) return null
            return entries.firstOrNull { brand ->
                brand != OTHER && (
                    normalized.contains(brand.label.lowercase()) ||
                        brand.label.lowercase().contains(normalized) ||
                        normalized.contains(brand.id.replace('_', ' '))
                    )
            }
        }
    }
}

val CARD_COLOR_PRESETS: List<Long> = listOf(
    0xFF17634F,
    0xFF005C3B,
    0xFF003B95,
    0xFF007A78,
    0xFF6B1E3B,
    0xFFC8102E,
    0xFFD95F02,
    0xFF7B3F98,
    0xFF455A64,
    0xFF3E2723,
)
