package app.koshelek.wallet

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.koshelek.design.KoshelekIcons
import app.koshelek.security.ManualCardCipher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun CardEditorScreen(
    initial: ManualCard?,
    editor: CardEditorViewModel,
    modifier: Modifier = Modifier,
    startWithScanner: Boolean = false,
    startWithImportPicker: Boolean = false,
    onCancel: () -> Unit,
    onSave: suspend (ManualCardDraft) -> Unit,
) {
    val pendingDraft = editor.pendingImportDraft
    var name by rememberSaveable(initial?.id) {
        mutableStateOf(pendingDraft?.name ?: initial?.name.orEmpty())
    }
    val value = editor.barcode ?: pendingDraft?.value ?: initial?.value.orEmpty()
    val note = editor.note ?: pendingDraft?.note ?: initial?.note.orEmpty()
    var format by rememberSaveable(initial?.id) {
        mutableStateOf(pendingDraft?.format ?: initial?.format ?: CardFormat.CODE_128)
    }
    var retailerId by rememberSaveable(initial?.id) {
        mutableStateOf(pendingDraft?.retailerId ?: initial?.retailerId ?: RetailerBrand.OTHER.id)
    }
    var colorArgb by rememberSaveable(initial?.id) {
        mutableStateOf(pendingDraft?.colorArgb ?: initial?.colorArgb)
    }
    val brand = RetailerBrand.fromId(retailerId)
    var choosingStore by rememberSaveable(initial?.id) {
        mutableStateOf(initial == null && pendingDraft == null && !startWithScanner && !startWithImportPicker)
    }
    var formatsExpanded by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var scannerOpen by rememberSaveable(initial?.id) { mutableStateOf(startWithScanner) }
    var importingFile by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // Consume pending share/.pkpass draft once into local saveable state.
    LaunchedEffect(pendingDraft) {
        if (pendingDraft != null) {
            name = pendingDraft.name
            format = pendingDraft.format
            retailerId = pendingDraft.retailerId ?: RetailerBrand.OTHER.id
            colorArgb = pendingDraft.colorArgb
            editor.barcode = pendingDraft.value
            editor.note = pendingDraft.note
            choosingStore = false
            editor.pendingImportDraft = null
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && !importingFile) {
            importingFile = true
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
                    importingFile = false
                }
            }
        }
    }

    val pkPassPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !importingFile) {
            importingFile = true
            scope.launch {
                try {
                    val parsed = readPkPassFromUri(context, uri).draft
                    name = parsed.name
                    format = parsed.format
                    retailerId = parsed.retailerId ?: RetailerBrand.OTHER.id
                    colorArgb = parsed.colorArgb
                    editor.barcode = parsed.value
                    editor.note = parsed.note
                    choosingStore = false
                    error = null
                } catch (failure: CancellationException) {
                    throw failure
                } catch (failure: Exception) {
                    error = failure.message ?: "Не удалось импортировать файл .pkpass"
                } finally {
                    importingFile = false
                }
            }
        }
    }

    LaunchedEffect(startWithImportPicker) {
        if (startWithImportPicker) {
            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    val liveValidationError = remember(format, value) { barcodeValidationError(format, value) }
    val valid = name.isNotBlank() &&
        name.length <= ManualCardRepository.MAX_NAME_LENGTH &&
        value.isNotEmpty() &&
        value.length <= ManualCardCipher.MAX_VALUE_LENGTH &&
        note.length <= ManualCardCipher.MAX_NOTE_LENGTH &&
        liveValidationError == null

    val hasUnsavedChanges = remember(name, value, note, format, retailerId, colorArgb, initial) {
        if (initial == null) {
            name.isNotBlank() || value.isNotEmpty() || note.isNotBlank()
        } else {
            name != initial.name ||
                value != initial.value ||
                note != initial.note ||
                format != initial.format ||
                retailerId != (initial.retailerId ?: RetailerBrand.OTHER.id) ||
                colorArgb != initial.colorArgb
        }
    }

    val requestExit = {
        if (!saving) {
            if (hasUnsavedChanges) confirmDiscard = true else onCancel()
        }
    }

    BackHandler(enabled = !scannerOpen && !choosingStore) { requestExit() }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = requestExit, enabled = !saving) {
                Icon(KoshelekIcons.ArrowBack, contentDescription = "Назад")
            }
            Text(
                if (initial == null) "Новая карта" else "Изменить карту",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 4.dp),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !saving) { choosingStore = true },
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RetailerLogo(brand, 48.dp, colorOverride = colorArgb)
                        Column(Modifier.weight(1f)) {
                            Text(brand.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Магазин",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            "Изменить",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { scannerOpen = true },
                        enabled = !saving && !importingFile,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(KoshelekIcons.Camera, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Камера", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        enabled = !saving && !importingFile,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(KoshelekIcons.Gallery, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (importingFile) "…" else "Фото", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { pkPassPicker.launch(arrayOf("*/*")) },
                        enabled = !saving && !importingFile,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(KoshelekIcons.PassFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(".pkpass", maxLines = 1)
                    }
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
                    isError = name.length > ManualCardRepository.MAX_NAME_LENGTH,
                    supportingText = {
                        if (name.length > ManualCardRepository.MAX_NAME_LENGTH) {
                            Text("Максимум ${ManualCardRepository.MAX_NAME_LENGTH} символов")
                        }
                    },
                )
            }

            item {
                Box {
                    OutlinedButton(onClick = { formatsExpanded = true }, enabled = !saving) {
                        Text("Формат: ${format.label}")
                        Spacer(Modifier.width(6.dp))
                        Icon(KoshelekIcons.ChevronDown, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = formatsExpanded, onDismissRequest = { formatsExpanded = false }) {
                        CardFormat.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                trailingIcon = if (option == format) {
                                    { Icon(KoshelekIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                } else null,
                                onClick = {
                                    format = option
                                    formatsExpanded = false
                                    error = null
                                },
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
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, autoCorrectEnabled = false),
                    minLines = 2,
                    maxLines = 5,
                    isError = value.isNotEmpty() && liveValidationError != null,
                    supportingText = {
                        liveValidationError?.let { Text(it) }
                    },
                    enabled = !saving && !importingFile,
                )
            }

            if (value.isNotEmpty() && liveValidationError == null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Предпросмотр",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        CardBarcode(format, value)
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = note,
                    onValueChange = { editor.note = it.take(ManualCardCipher.MAX_NOTE_LENGTH) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Заметка (хранится зашифрованной)") },
                    placeholder = { Text("Например, тариф, ПИН-код или напоминание") },
                    minLines = 1,
                    maxLines = 4,
                    enabled = !saving,
                    supportingText = { Text("${note.length} / ${ManualCardCipher.MAX_NOTE_LENGTH}") },
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Цвет карточки",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val defaultColor = Color(brand.accentColor)
                        ColorSwatch(
                            color = defaultColor,
                            selected = colorArgb == null,
                            contentDescription = "Цвет магазина",
                            onClick = { colorArgb = null },
                        )
                        CARD_COLOR_PRESETS.forEach { preset ->
                            ColorSwatch(
                                color = Color(preset),
                                selected = colorArgb == preset,
                                contentDescription = "Выбрать цвет",
                                onClick = { colorArgb = preset },
                            )
                        }
                    }
                }
            }

            error?.let { message ->
                item { Text(message, color = MaterialTheme.colorScheme.error) }
            }

            item {
                Button(
                    enabled = valid && !saving && !importingFile,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 20.dp),
                    onClick = {
                        saving = true
                        error = null
                        scope.launch {
                            try {
                                onSave(
                                    ManualCardDraft(
                                        id = initial?.id,
                                        name = name,
                                        format = format,
                                        value = value,
                                        retailerId = retailerId.takeUnless { it == RetailerBrand.OTHER.id },
                                        note = note,
                                        colorArgb = colorArgb,
                                    ),
                                )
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

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Отменить изменения?") },
            text = { Text("Несохранённые данные карты будут потеряны.") },
            confirmButton = {
                TextButton(onClick = { confirmDiscard = false; onCancel() }) {
                    Text("Выйти", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("Остаться") }
            },
        )
    }
}

@Composable
private fun ColorSwatch(
    color: Color,
    selected: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(color)
            .then(
                if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                KoshelekIcons.Check,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
