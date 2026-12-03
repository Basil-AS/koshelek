package app.koshelek.wallet

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.koshelek.security.ManualCardCipher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun WalletScreen(
    state: WalletCardsState,
    cards: List<ManualCard>,
    modifier: Modifier = Modifier,
    onAdd: () -> Unit,
    onOpen: (ManualCard) -> Unit,
    onRetry: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(cards, query) {
        cards.filter {
            it.name.contains(query, ignoreCase = true) ||
                RetailerBrand.fromId(it.retailerId).label.contains(query, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Карты", style = MaterialTheme.typography.headlineLarge)
                if (state is WalletCardsState.Ready) {
                    FilledTonalButton(onClick = onAdd) { Text("＋ Добавить") }
                }
            }
        }
        when (state) {
            WalletCardsState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is WalletCardsState.Unavailable -> item { StorageErrorCard(state.reason, onRetry) }
            is WalletCardsState.Ready -> {
                if (cards.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 64.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Text("Здесь пока нет карт", style = MaterialTheme.typography.titleLarge)
                            Button(onClick = onAdd) { Text("Добавить первую карту") }
                        }
                    }
                } else {
                    if (cards.size >= 5) item {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Найти карту или магазин") },
                            singleLine = true,
                            shape = MaterialTheme.shapes.large,
                        )
                    }
                    if (filtered.isEmpty()) {
                        item { Text("Ничего не найдено", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    } else {
                        items(filtered, key = ManualCard::id) { card ->
                            val brand = RetailerBrand.fromId(card.retailerId)
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable { onOpen(card) },
                                shape = MaterialTheme.shapes.large,
                                tonalElevation = 1.dp,
                                color = MaterialTheme.colorScheme.surface,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    RetailerLogo(brand, 52.dp)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            card.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            if (brand == RetailerBrand.OTHER) card.format.label else brand.label,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                        )
                                    }
                                    if (card.favorite) {
                                        Text(
                                            "★",
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.clearAndSetSemantics { contentDescription = "В избранном" },
                                        )
                                    }
                                    Text(
                                        "›",
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.clearAndSetSemantics {},
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CardDetailsScreen(
    card: ManualCard,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onSetFavorite: suspend (Boolean) -> Unit,
    onDelete: suspend () -> Unit,
) {
    var confirmDelete by rememberSaveable(card.id) { mutableStateOf(false) }
    var fullscreen by rememberSaveable(card.id) { mutableStateOf(false) }
    var updatingFavorite by remember(card.id) { mutableStateOf(false) }
    var favoriteError by rememberSaveable(card.id) { mutableStateOf<String?>(null) }
    var deleting by remember(card.id) { mutableStateOf(false) }
    var deleteError by rememberSaveable(card.id) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val brand = RetailerBrand.fromId(card.retailerId)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item { TextButton(onClick = onBack) { Text("←  Карты") } }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                RetailerLogo(brand, 56.dp)
                Column(Modifier.weight(1f)) {
                    Text(card.name, style = MaterialTheme.typography.headlineSmall)
                    if (brand != RetailerBrand.OTHER) {
                        Text(brand.label, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { CardBarcode(card.format, card.value) }
        item {
            Text(
                card.value,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        item { Button(onClick = { fullscreen = true }, modifier = Modifier.fillMaxWidth()) { Text("Показать на весь экран") } }
        item {
            OutlinedButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) { Text("Изменить карту") }
        }
        item {
            TextButton(
                enabled = !updatingFavorite,
                onClick = {
                    updatingFavorite = true
                    favoriteError = null
                    scope.launch {
                        try {
                            onSetFavorite(!card.favorite)
                        } catch (failure: CancellationException) {
                            throw failure
                        } catch (failure: Exception) {
                            favoriteError = if (failure is WalletStorageException) {
                                storageMessage(failure.problem)
                            } else {
                                "Не удалось изменить избранное"
                            }
                        } finally {
                            updatingFavorite = false
                        }
                    }
                },
            ) {
                Text(if (card.favorite) "Убрать из избранного" else "Добавить в избранное")
            }
        }
        favoriteError?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.error) } }
        item { TextButton(onClick = { confirmDelete = true }) { Text("Удалить") } }
    }

    if (fullscreen) FullscreenCardCode(card, onClose = { fullscreen = false })
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!deleting) confirmDelete = false },
            title = { Text("Удалить карту?") },
            text = { Text(deleteError ?: "Удаление нельзя отменить.") },
            confirmButton = {
                TextButton(
                    enabled = !deleting,
                    onClick = {
                        deleting = true
                        deleteError = null
                        scope.launch {
                            try {
                                onDelete()
                            } catch (failure: Exception) {
                                if (failure is CancellationException) throw failure
                                deleteError = if (failure is WalletStorageException) {
                                    storageMessage(failure.problem)
                                } else {
                                    "Не удалось удалить карту."
                                }
                            } finally {
                                deleting = false
                            }
                        }
                    },
                ) { Text(if (deleting) "Удаление…" else "Удалить") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }, enabled = !deleting) { Text("Отмена") } },
        )
    }
}

@Composable
internal fun CardEditorScreen(
    initial: ManualCard?,
    editor: CardEditorViewModel,
    modifier: Modifier = Modifier,
    onCancel: () -> Unit,
    onSave: suspend (ManualCardDraft) -> Unit,
) {
    var name by rememberSaveable(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    val value = editor.barcode ?: initial?.value.orEmpty()
    var format by rememberSaveable(initial?.id) { mutableStateOf(initial?.format ?: CardFormat.CODE_128) }
    var retailerId by rememberSaveable(initial?.id) {
        mutableStateOf(initial?.retailerId ?: RetailerBrand.OTHER.id)
    }
    val brand = RetailerBrand.fromId(retailerId)
    var choosingStore by rememberSaveable(initial?.id) { mutableStateOf(initial == null) }
    var formatsExpanded by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var scannerOpen by remember { mutableStateOf(false) }
    var importingImage by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && !importingImage) {
            importingImage = true
            scope.launch {
                try {
                    val decoded = readBarcodeFromImage(context, uri)
                    format = decoded.format
                    editor.barcode = decoded.value
                    error = null
                } catch (failure: CancellationException) {
                    throw failure
                } catch (failure: Exception) {
                    error = if (failure is IllegalArgumentException) {
                        failure.message ?: "Не удалось распознать изображение"
                    } else {
                        "Не удалось прочитать изображение"
                    }
                } finally {
                    importingImage = false
                }
            }
        }
    }
    val valid = name.isNotBlank() && name.length <= ManualCardRepository.MAX_NAME_LENGTH &&
        value.isNotEmpty() && value.length <= ManualCardCipher.MAX_VALUE_LENGTH

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { TextButton(onClick = onCancel, enabled = !saving) { Text("←  Карты") } }
        item { Text(if (initial == null) "Новая карта" else "Изменить карту", style = MaterialTheme.typography.headlineMedium) }
        item {
            Surface(
                modifier = Modifier.fillMaxWidth().clickable(enabled = !saving) { choosingStore = true },
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RetailerLogo(brand, 48.dp)
                    Column(Modifier.weight(1f)) {
                        Text(brand.label, style = MaterialTheme.typography.titleMedium)
                        Text("Магазин", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Изменить", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { scannerOpen = true },
                    enabled = !saving && !importingImage,
                    modifier = Modifier.weight(1f),
                ) { Text("Камера") }
                OutlinedButton(
                    onClick = {
                        imagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    enabled = !saving && !importingImage,
                    modifier = Modifier.weight(1f),
                ) { Text(if (importingImage) "Чтение…" else "Галерея") }
            }
        }
        item {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Название карты") },
                singleLine = true,
                enabled = !saving,
            )
        }
        item {
            Box {
                OutlinedButton(onClick = { formatsExpanded = true }, enabled = !saving) {
                    Text("Формат: ${format.label}  ▾")
                }
                DropdownMenu(expanded = formatsExpanded, onDismissRequest = { formatsExpanded = false }) {
                    CardFormat.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            onClick = { format = option; formatsExpanded = false; error = null },
                        )
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = value,
                onValueChange = {
                    editor.barcode = it
                    error = if (it.length > ManualCardCipher.MAX_VALUE_LENGTH) "Слишком длинный код" else null
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Номер или содержимое кода") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, autoCorrectEnabled = false),
                minLines = 2,
                maxLines = 5,
                enabled = !saving && !importingImage,
            )
        }
        if (error != null) item { Text(error!!, color = MaterialTheme.colorScheme.error) }
        item {
            Button(
                enabled = valid && !saving && !importingImage,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    saving = true
                    error = null
                    scope.launch {
                        try {
                            onSave(ManualCardDraft(initial?.id, name, format, value,
                                retailerId = retailerId.takeUnless { it == RetailerBrand.OTHER.id }))
                        } catch (failure: Exception) {
                            if (failure is CancellationException) throw failure
                            error = when (failure) {
                                is WalletStorageException -> storageMessage(failure.problem)
                                is IllegalArgumentException -> failure.message ?: "Проверьте код"
                                else -> "Не удалось сохранить карту"
                            }
                        } finally {
                            saving = false
                        }
                    }
                },
            ) { Text(if (saving) "Сохранение…" else "Сохранить карту") }
        }
    }

    if (choosingStore) {
        RetailerPickerDialog(
            onDismiss = { choosingStore = false },
            onSelect = { selected ->
                val oldDefaultName = brand.label
                if (name.isBlank() || name == oldDefaultName) {
                    name = if (selected == RetailerBrand.OTHER) "" else selected.label
                }
                retailerId = selected.id
                choosingStore = false
            },
        )
    }
    if (scannerOpen) {
        BarcodeScannerDialog(
            onDismiss = { scannerOpen = false },
            onScanned = { detectedFormat, scannedValue ->
                format = detectedFormat
                editor.barcode = scannedValue
                error = null
                scannerOpen = false
            },
        )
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
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Карты временно недоступны", style = MaterialTheme.typography.titleMedium)
            Text(storageMessage(problem), color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = onRetry) { Text("Повторить") }
        }
    }
}

private fun storageMessage(problem: StorageProblem): String = when (problem) {
    StorageProblem.KEY_UNAVAILABLE -> "Ключ защиты недоступен. Данные не удалены. Не удаляйте приложение или его данные."
    StorageProblem.RECORD_UNREADABLE -> "Не удалось проверить целостность одной из карт. Записи не удалены."
    StorageProblem.STORAGE_UNAVAILABLE -> "Хранилище временно недоступно. Записи не удалены; попробуйте ещё раз."
}
