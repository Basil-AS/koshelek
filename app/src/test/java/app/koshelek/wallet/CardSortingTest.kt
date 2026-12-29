package app.koshelek.wallet

import kotlin.test.Test
import kotlin.test.assertEquals

class CardSortingTest {
    private val alpha = ManualCard("1", "Alpha", CardFormat.QR_CODE, "111", 0, 0, RetailerBrand.MAGNIT.id, favorite = false, note = "домашняя", lastUsedAt = 500, useCount = 2)
    private val beta = ManualCard("2", "Beta", CardFormat.CODE_128, "222", 0, 0, RetailerBrand.LENTA.id, favorite = true, note = "", lastUsedAt = 100, useCount = 1)
    private val gamma = ManualCard("3", "Gamma", CardFormat.AZTEC, "333", 0, 0, RetailerBrand.OTHER.id, favorite = false, note = "vip", lastUsedAt = 900, useCount = 10)
    private val cards = listOf(gamma, alpha, beta)

    @Test
    fun sortsByFavoritesAndAlphabet() {
        val sorted = filterAndSortCards(cards, "", favoritesOnly = false, CardSortOrder.FAVORITES_AND_NAME)
        assertEquals(listOf("2", "1", "3"), sorted.map(ManualCard::id))
    }

    @Test
    fun sortsByMostUsedKeepingFavoritesFirst() {
        val sorted = filterAndSortCards(cards, "", favoritesOnly = false, CardSortOrder.MOST_USED)
        assertEquals(listOf("2", "3", "1"), sorted.map(ManualCard::id))
    }

    @Test
    fun sortsByRecentlyUsed() {
        val sorted = filterAndSortCards(cards, "", favoritesOnly = false, CardSortOrder.RECENTLY_USED)
        assertEquals(listOf("3", "1", "2"), sorted.map(ManualCard::id))
    }

    @Test
    fun filtersByNameBrandFormatNoteAndFavorites() {
        assertEquals(listOf("1"), filterAndSortCards(cards, "магнит", false, CardSortOrder.FAVORITES_AND_NAME).map(ManualCard::id))
        assertEquals(listOf("3"), filterAndSortCards(cards, "aztec", false, CardSortOrder.FAVORITES_AND_NAME).map(ManualCard::id))
        assertEquals(listOf("3"), filterAndSortCards(cards, "VIP", false, CardSortOrder.FAVORITES_AND_NAME).map(ManualCard::id))
        assertEquals(listOf("2"), filterAndSortCards(cards, "", true, CardSortOrder.FAVORITES_AND_NAME).map(ManualCard::id))
    }
}
