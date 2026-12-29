package app.koshelek.wallet

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import app.koshelek.MainActivity
import app.koshelek.R

/** Publish up to 4 dynamic launcher shortcuts for favorite / most-used cards. */
internal object WalletShortcuts {
    fun update(context: Context, cards: List<ManualCard>) {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return
        runCatching {
            val maxCount = minOf(4, manager.maxShortcutCountPerActivity)
            if (maxCount <= 0) return@runCatching
            val topCards = filterAndSortCards(
                cards = cards,
                query = "",
                favoritesOnly = false,
                sortOrder = CardSortOrder.MOST_USED,
            ).take(maxCount)

            val shortcuts = topCards.map { card ->
                val brand = RetailerBrand.fromId(card.retailerId)
                val shortLabel = card.name.ifBlank { brand.label }.take(25)
                val longLabel = if (brand != RetailerBrand.OTHER && !card.name.contains(brand.label, ignoreCase = true)) {
                    "${card.name} · ${brand.label}"
                } else {
                    card.name
                }.take(60)
                val intent = Intent(context, MainActivity::class.java)
                    .setAction(Intent.ACTION_VIEW)
                    .putExtra(MainActivity.EXTRA_OPEN_CARD_ID, card.id)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

                ShortcutInfo.Builder(context, "card-${card.id}")
                    .setShortLabel(shortLabel)
                    .setLongLabel(longLabel)
                    .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
                    .setIntent(intent)
                    .build()
            }
            manager.dynamicShortcuts = shortcuts
        }
    }

    fun reportCardOpened(context: Context, cardId: String) {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return
        runCatching { manager.reportShortcutUsed("card-$cardId") }
    }
}
