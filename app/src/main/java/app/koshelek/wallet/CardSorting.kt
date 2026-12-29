package app.koshelek.wallet

enum class CardSortOrder(val label: String) {
    FAVORITES_AND_NAME("Избранные и алфавит"),
    MOST_USED("Частые"),
    RECENTLY_USED("Недавние"),
}

internal fun filterAndSortCards(
    cards: List<ManualCard>,
    query: String,
    favoritesOnly: Boolean,
    sortOrder: CardSortOrder,
): List<ManualCard> {
    val needle = query.trim()
    val filtered = cards.filter { card ->
        if (favoritesOnly && !card.favorite) return@filter false
        if (needle.isEmpty()) return@filter true
        card.name.contains(needle, ignoreCase = true) ||
            RetailerBrand.fromId(card.retailerId).label.contains(needle, ignoreCase = true) ||
            card.format.label.contains(needle, ignoreCase = true) ||
            card.note.contains(needle, ignoreCase = true)
    }
    return when (sortOrder) {
        CardSortOrder.FAVORITES_AND_NAME -> filtered.sortedWith(
            compareByDescending<ManualCard> { it.favorite }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
        )
        CardSortOrder.MOST_USED -> filtered.sortedWith(
            compareByDescending<ManualCard> { it.favorite }
                .thenByDescending { it.useCount }
                .thenByDescending { it.lastUsedAt }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
        )
        CardSortOrder.RECENTLY_USED -> filtered.sortedWith(
            compareByDescending<ManualCard> { it.lastUsedAt }
                .thenByDescending { it.favorite }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
        )
    }
}
