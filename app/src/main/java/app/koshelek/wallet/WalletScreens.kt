package app.koshelek.wallet

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
    val filtered = remember(cards, query) { cards.filter { it.name.contains(query, ignoreCase = true) } }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, top = 28.dp, end = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text("Koshelek", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            Text("Ваш кошелёк", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            Text(
                "Ручные карты и подключённые программы лояльности.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
                    item { EmptyWalletCard(onAdd) }
                } else {
                    item {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Поиск по названию") },
                            singleLine = true,
                        )
                    }
                    item { Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text("Добавить карту") } }
                    if (filtered.isEmpty()) {
                        item { Text("Ничего не найдено", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    } else {
                        items(filtered, key = ManualCard::id) { card -> CardListItem(card, onOpen) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyWalletCard(onAdd: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                modifier = Modifier.size(72.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("▣", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("Пока здесь пусто", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                "Добавьте номер карты вручную. Подключение магазинных аккаунтов появится после готовности разрешённых интеграций.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = onAdd) { Text("Добавить карту") }
        }
    }
}

@Composable
private fun CardListItem(card: ManualCard, onOpen: (ManualCard) -> Unit) {
    OutlinedButton(
        onClick = { onOpen(card) },
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(20.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(card.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(card.format.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun CardDetailsScreen(
    card: ManualCard,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: suspend () -> Unit,
) {
    var confirmDelete by rememberSaveable(card.id) { mutableStateOf(false) }
    var deleting by remember(card.id) { mutableStateOf(false) }
    var deleteError by rememberSaveable(card.id) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { TextButton(onClick = onBack) { Text("←  Все карты") } }
        item { Text(card.name, style = MaterialTheme.typography.displaySmall) }
        item { Text(card.format.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                CardBarcode(card.format, card.value, Modifier.padding(16.dp))
            }
        }
        item {
            Text(
                card.value,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item { Button(onClick = onEdit, modifier = Modifier.fillMaxWidth()) { Text("Изменить") } }
        item { OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) { Text("Удалить карту") } }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!deleting) confirmDelete = false },
            title = { Text("Удалить карту?") },
            text = { Text(deleteError ?: "Эту карту нельзя будет восстановить.") },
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
                                if (failure is kotlinx.coroutines.CancellationException) throw failure
                                deleteError = if (failure is WalletStorageException) {
                                    storageMessage(failure.problem)
                                } else {
                                    "Не удалось удалить карту. Запись сохранена; попробуйте ещё раз."
                                }
                            } finally {
                                deleting = false
                            }
                        }
                    },
                ) { Text(if (deleting) "Удаление…" else "Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }, enabled = !deleting) { Text("Отмена") }
            },
        )
    }
}

@Composable
fun CardEditorScreen(
    initial: ManualCard?,
    modifier: Modifier = Modifier,
    onCancel: () -> Unit,
    onSave: suspend (ManualCardDraft) -> Unit,
) {
    var name by rememberSaveable(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    // Card payload stays out of the Activity saved-state Bundle; losing an unsaved draft is safer than persisting it in plaintext state.
    var value by remember(initial?.id) { mutableStateOf(initial?.value.orEmpty()) }
    var format by rememberSaveable(initial?.id) { mutableStateOf(initial?.format ?: CardFormat.CODE_128) }
    var formatsExpanded by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var scannerOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var importingImage by remember { mutableStateOf(false) }
    var importedSnapshot by remember { mutableStateOf(false) }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !importingImage) {
            importingImage = true
            scope.launch {
                try {
                    val decoded = readBarcodeFromImage(context, uri)
                    format = decoded.format
                    value = decoded.value
                    importedSnapshot = true
                    error = null
                } catch (failure: CancellationException) {
                    throw failure
                } catch (failure: Exception) {
                    error = if (failure is IllegalArgumentException) {
                        failure.message ?: "Не удалось распознать изображение"
                    } else {
                        "Не удалось прочитать изображение. Попробуйте другое"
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
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { TextButton(onClick = onCancel, enabled = !saving) { Text("←  Назад") } }
        item { Text(if (initial == null) "Новая карта" else "Изменить карту", style = MaterialTheme.typography.displaySmall) }
        item {
            OutlinedButton(onClick = { scannerOpen = true }, enabled = !saving && !importingImage,
                modifier = Modifier.fillMaxWidth()) {
                Text("Сканировать штрихкод")
            }
        }
        item {
            OutlinedButton(
                onClick = { imagePicker.launch(arrayOf("image/*")) },
                enabled = !saving && !importingImage,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (importingImage) "Распознавание…" else "Загрузить QR/штрихкод из изображения")
            }
        }
        if (importedSnapshot) {
            item {
                Text(
                    "Проверьте распознанный код перед сохранением. Это статическая копия: динамические и одноразовые коды магазинов могут перестать действовать.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Название") },
                supportingText = { Text("До ${ManualCardRepository.MAX_NAME_LENGTH} символов") },
                singleLine = true,
                enabled = !saving,
            )
        }
        item {
            Box {
                OutlinedButton(onClick = { formatsExpanded = true }, enabled = !saving) { Text("Формат: ${format.label}  ▾") }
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
                    value = it
                    error = if (it.length > ManualCardCipher.MAX_VALUE_LENGTH) "Слишком длинный код" else null
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Код карты") },
                supportingText = { Text("Символы сохраняются без изменения. Для EAN-13 и UPC-A укажите полный номер с контрольной цифрой.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, autoCorrectEnabled = false),
                minLines = 2,
                maxLines = 5,
                enabled = !saving,
            )
        }
        if (error != null) item { Text(error!!, color = MaterialTheme.colorScheme.error) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onCancel, enabled = !saving) { Text("Отмена") }
                Button(
                    enabled = valid && !saving && !importingImage,
                    onClick = {
                        saving = true
                        error = null
                        scope.launch {
                            try {
                                onSave(ManualCardDraft(initial?.id, name, format, value))
                            } catch (failure: Exception) {
                                if (failure is kotlinx.coroutines.CancellationException) throw failure
                                error = when (failure) {
                                    is WalletStorageException -> storageMessage(failure.problem)
                                    is IllegalArgumentException -> failure.message ?: "Проверьте введённые данные"
                                    else -> "Не удалось сохранить карту. Данные не удалены. Попробуйте ещё раз."
                                }
                            } finally {
                                saving = false
                            }
                        }
                    },
                ) { Text(if (saving) "Сохранение…" else "Сохранить") }
            }
        }
    }

    if (scannerOpen) {
        BarcodeScannerDialog(
            onDismiss = { scannerOpen = false },
            onScanned = { detectedFormat, scannedValue ->
                format = detectedFormat
                value = scannedValue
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
