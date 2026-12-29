package app.koshelek.wallet

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.koshelek.design.KoshelekIcons
import app.koshelek.settings.WalletLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun WalletScreen(
    state: WalletCardsState,
    cards: List<ManualCard>,
    layout: WalletLayout,
    sortOrder: CardSortOrder,
    modifier: Modifier = Modifier,
    onChangeLayout: (WalletLayout) -> Unit,
    onChangeSortOrder: (CardSortOrder) -> Unit,
    onAdd: () -> Unit,
    onAddWithScanner: () -> Unit,
    onAddFromImport: () -> Unit,
    onOpen: (ManualCard) -> Unit,
    onDeleteUnreadable: suspend (String) -> Unit,
    onRetry: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var unreadableToDelete by remember { mutableStateOf<UnreadableCardRecord?>(null) }
    val scope = rememberCoroutineScope()

    val hasFavorites = remember(cards) { cards.any(ManualCard::favorite) }
    val effectiveFavoritesOnly = favoritesOnly && hasFavorites
    val filtered = remember(cards, query, effectiveFavoritesOnly, sortOrder) {
        filterAndSortCards(cards, query, effectiveFavoritesOnly, sortOrder)
    }
    val unreadable = (state as? WalletCardsState.Ready)?.unreadable.orEmpty()

    Column(modifier = modifier.fillMaxSize()) {
        // Header stays fixed while cards scroll beneath it.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                "Карты",
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.weight(1f),
            )
            if (state is WalletCardsState.Ready && cards.isNotEmpty()) {
                Box {
                    IconButton(onClick = { sortMenuOpen = true }) {
                        Icon(KoshelekIcons.Sort, contentDescription = "Сортировка")
                    }
                    DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                        CardSortOrder.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        option.label,
                                        fontWeight = if (option == sortOrder) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                },
                                trailingIcon = if (option == sortOrder) {
                                    { Icon(KoshelekIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                } else null,
                                onClick = {
                                    onChangeSortOrder(option)
                                    sortMenuOpen = false
                                },
                            )
                        }
                    }
                }
                IconButton(
                    onClick = {
                        onChangeLayout(
                            if (layout == WalletLayout.GRID) WalletLayout.LIST else WalletLayout.GRID,
                        )
                    },
                ) {
                    Icon(
                        imageVector = if (layout == WalletLayout.GRID) KoshelekIcons.ListView else KoshelekIcons.Grid,
                        contentDescription = if (layout == WalletLayout.GRID) "Показать списком" else "Показать плиткой",
                    )
                }
            }
            if (state is WalletCardsState.Ready) {
                FilledTonalButton(
                    onClick = onAdd,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(KoshelekIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Добавить")
                }
            }
        }

        when (state) {
            WalletCardsState.Loading -> Box(
                Modifier.fillMaxSize().padding(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            is WalletCardsState.Unavailable -> Box(Modifier.padding(20.dp)) {
                StorageErrorCard(state.reason, onRetry)
            }

            is WalletCardsState.Ready -> {
                if (cards.isEmpty() && unreadable.isEmpty()) {
                    EmptyWalletState(
                        onAddWithScanner = onAddWithScanner,
                        onAddFromImport = onAddFromImport,
                        onAddManual = onAdd,
                    )
                } else {
                    if (layout == WalletLayout.GRID) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (unreadable.isNotEmpty()) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    UnreadableCardsBanner(unreadable) { unreadableToDelete = it }
                                }
                            }
                            if (cards.isNotEmpty()) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    SearchAndFilters(
                                        query = query,
                                        onQueryChange = { query = it },
                                        hasFavorites = hasFavorites,
                                        favoritesOnly = effectiveFavoritesOnly,
                                        onToggleFavorites = { favoritesOnly = it },
                                    )
                                }
                            }
                            if (filtered.isEmpty() && cards.isNotEmpty()) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    Text(
                                        "Ничего не найдено",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 16.dp),
                                    )
                                }
                            } else {
                                gridItems(filtered, key = ManualCard::id) { card ->
                                    WalletGridCardItem(card = card, onClick = { onOpen(card) })
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (unreadable.isNotEmpty()) {
                                item {
                                    UnreadableCardsBanner(unreadable) { unreadableToDelete = it }
                                }
                            }
                            if (cards.isNotEmpty()) {
                                item {
                                    SearchAndFilters(
                                        query = query,
                                        onQueryChange = { query = it },
                                        hasFavorites = hasFavorites,
                                        favoritesOnly = effectiveFavoritesOnly,
                                        onToggleFavorites = { favoritesOnly = it },
                                    )
                                }
                            }
                            if (filtered.isEmpty() && cards.isNotEmpty()) {
                                item {
                                    Text(
                                        "Ничего не найдено",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 16.dp),
                                    )
                                }
                            } else {
                                items(filtered, key = ManualCard::id) { card ->
                                    WalletListCardItem(card = card, onClick = { onOpen(card) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    unreadableToDelete?.let { record ->
        var deleting by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!deleting) unreadableToDelete = null },
            title = { Text("Удалить повреждённую запись?") },
            text = {
                Text("Запись «${record.name}» не удаётся расшифровать. Остальные карты не затронуты.")
            },
            confirmButton = {
                TextButton(
                    enabled = !deleting,
                    onClick = {
                        deleting = true
                        scope.launch {
                            try {
                                onDeleteUnreadable(record.id)
                                unreadableToDelete = null
                            } catch (error: CancellationException) {
                                throw error
                            } catch (_: Exception) {
                                unreadableToDelete = null
                            } finally {
                                deleting = false
                            }
                        }
                    },
                ) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(enabled = !deleting, onClick = { unreadableToDelete = null }) { Text("Отмена") }
            },
        )
    }
}

@Composable
private fun SearchAndFilters(
    query: String,
    onQueryChange: (String) -> Unit,
    hasFavorites: Boolean,
    favoritesOnly: Boolean,
    onToggleFavorites: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Поиск карты, магазина или заметки") },
            leadingIcon = { Icon(KoshelekIcons.Search, contentDescription = null) },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(KoshelekIcons.Close, contentDescription = "Очистить поиск")
                    }
                }
            } else null,
            singleLine = true,
            shape = MaterialTheme.shapes.large,
        )
        if (hasFavorites) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !favoritesOnly,
                    onClick = { onToggleFavorites(false) },
                    label = { Text("Все") },
                )
                FilterChip(
                    selected = favoritesOnly,
                    onClick = { onToggleFavorites(true) },
                    label = { Text("Избранное") },
                    leadingIcon = {
                        Icon(
                            KoshelekIcons.StarFilled,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun WalletGridCardItem(card: ManualCard, onClick: () -> Unit) {
    val brand = RetailerBrand.fromId(card.retailerId)
    val accent = Color(card.colorArgb ?: brand.accentColor)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        tonalElevation = 1.dp,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(accent),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    RetailerLogo(brand, size = 44.dp, colorOverride = card.colorArgb)
                    if (card.favorite) {
                        Icon(
                            imageVector = KoshelekIcons.StarFilled,
                            contentDescription = "В избранном",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        card.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (brand == RetailerBrand.OTHER) card.format.label else brand.label,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun WalletListCardItem(card: ManualCard, onClick: () -> Unit) {
    val brand = RetailerBrand.fromId(card.retailerId)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        tonalElevation = 1.dp,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RetailerLogo(brand, 50.dp, colorOverride = card.colorArgb)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    card.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildString {
                        append(if (brand == RetailerBrand.OTHER) card.format.label else brand.label)
                        if (card.note.isNotBlank()) {
                            append(" · ")
                            append(card.note)
                        }
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (card.favorite) {
                Icon(
                    imageVector = KoshelekIcons.StarFilled,
                    contentDescription = "В избранном",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Icon(
                imageVector = KoshelekIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier
                    .size(20.dp)
                    .clearAndSetSemantics {},
            )
        }
    }
}

@Composable
private fun EmptyWalletState(
    onAddWithScanner: () -> Unit,
    onAddFromImport: () -> Unit,
    onAddManual: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = KoshelekIcons.Wallet,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(32.dp),
            )
        }
        Text("Здесь пока нет карт", style = MaterialTheme.typography.titleLarge)
        Text(
            "Карты хранятся зашифрованными только на этом устройстве и работают без интернета.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        Button(onClick = onAddWithScanner, modifier = Modifier.fillMaxWidth()) {
            Icon(KoshelekIcons.Camera, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Сканировать камерой")
        }
        OutlinedButton(onClick = onAddFromImport, modifier = Modifier.fillMaxWidth()) {
            Icon(KoshelekIcons.Gallery, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Из скриншота или .pkpass")
        }
        TextButton(onClick = onAddManual) {
            Text("Ввести номер вручную")
        }
    }
}

@Composable
private fun UnreadableCardsBanner(
    records: List<UnreadableCardRecord>,
    onDeleteRequest: (UnreadableCardRecord) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = KoshelekIcons.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    "Не удалось расшифровать: ${records.size}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Text(
                "Остальные карты работают штатно. Повреждённые записи можно удалить вручную.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            records.forEach { rec ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        rec.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onDeleteRequest(rec) }) {
                        Text("Удалить", color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }
    }
}

@Composable
fun MissingCardScreen(modifier: Modifier = Modifier, onBack: () -> Unit) {
    Column(modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Карта не найдена", style = MaterialTheme.typography.titleLarge)
        TextButton(onClick = onBack) { Text("Вернуться к картам") }
    }
}

@Composable
fun CardLoadStateScreen(
    state: WalletCardsState,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onRetry: () -> Unit,
) {
    when (state) {
        WalletCardsState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        is WalletCardsState.Unavailable -> Column(
            modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Карты временно недоступны", style = MaterialTheme.typography.titleLarge)
            Text(storageMessage(state.reason), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onBack) { Text("Назад") }
                Button(onClick = onRetry) { Text("Повторить") }
            }
        }

        is WalletCardsState.Ready -> MissingCardScreen(modifier, onBack)
    }
}

@Composable
private fun StorageErrorCard(problem: StorageProblem, onRetry: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Карты временно недоступны", style = MaterialTheme.typography.titleMedium)
            Text(storageMessage(problem), color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = onRetry) { Text("Повторить") }
        }
    }
}

internal fun storageMessage(problem: StorageProblem): String = when (problem) {
    StorageProblem.KEY_UNAVAILABLE -> "Ключ защиты недоступен. Данные не удалены. Не удаляйте приложение или его данные."
    StorageProblem.RECORD_UNREADABLE -> "Не удалось проверить целостность карты. Записи не удалены."
    StorageProblem.STORAGE_UNAVAILABLE -> "Хранилище временно недоступно. Записи не удалены; попробуйте ещё раз."
}
