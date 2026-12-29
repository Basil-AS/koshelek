package app.koshelek.wallet

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.koshelek.design.KoshelekIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CardDetailsScreen(
    card: ManualCard,
    autoBrightness: Boolean,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpened: suspend () -> Unit,
    onSetFavorite: suspend (Boolean) -> Unit,
    onDelete: suspend () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val brand = RetailerBrand.fromId(card.retailerId)
    val accent = Color(card.colorArgb ?: brand.accentColor)

    var confirmDelete by rememberSaveable(card.id) { mutableStateOf(false) }
    var fullscreen by rememberSaveable(card.id) { mutableStateOf(false) }
    var updatingFavorite by remember(card.id) { mutableStateOf(false) }
    var favoriteError by rememberSaveable(card.id) { mutableStateOf<String?>(null) }
    var deleting by remember(card.id) { mutableStateOf(false) }
    var deleteError by rememberSaveable(card.id) { mutableStateOf<String?>(null) }
    var copiedNotice by remember(card.id) { mutableStateOf(false) }

    CheckoutBrightnessEffect(enabled = autoBrightness && !fullscreen)

    LaunchedEffect(card.id) {
        onOpened()
    }

    LaunchedEffect(copiedNotice) {
        if (copiedNotice) {
            delay(2_000)
            copiedNotice = false
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Top action bar keeps favorite, edit, and delete one tap away without cluttering checkout.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(KoshelekIcons.ArrowBack, contentDescription = "Назад к картам")
            }
            Spacer(Modifier.weight(1f))
            IconButton(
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
                Icon(
                    imageVector = if (card.favorite) KoshelekIcons.StarFilled else KoshelekIcons.StarOutline,
                    contentDescription = if (card.favorite) "Убрать из избранного" else "Добавить в избранное",
                    tint = if (card.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onEdit) {
                Icon(KoshelekIcons.Edit, contentDescription = "Изменить карту")
            }
            IconButton(onClick = { confirmDelete = true }) {
                Icon(KoshelekIcons.Delete, contentDescription = "Удалить карту")
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .background(accent),
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                RetailerLogo(brand, 54.dp, colorOverride = card.colorArgb)
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        card.name,
                                        style = MaterialTheme.typography.headlineSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        if (brand != RetailerBrand.OTHER) "${brand.label} · ${card.format.label}"
                                        else card.format.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { fullscreen = true },
                            ) {
                                CardBarcode(card.format, card.value)
                            }

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        copySensitiveText(context, card.name, card.value)
                                        copiedNotice = true
                                    },
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = card.value,
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                                        textAlign = TextAlign.Center,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Icon(
                                        imageVector = if (copiedNotice) KoshelekIcons.Check else KoshelekIcons.Copy,
                                        contentDescription = "Скопировать код",
                                        tint = if (copiedNotice) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }

                            if (copiedNotice) {
                                Text(
                                    "Код скопирован в буфер обмена",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            if (card.note.isNotBlank()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                "Заметка",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(card.note, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            favoriteError?.let { message ->
                item { Text(message, color = MaterialTheme.colorScheme.error) }
            }

            item {
                Button(
                    onClick = { fullscreen = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(KoshelekIcons.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("На весь экран")
                }
            }

            brand.webCabinetUrl?.let { url ->
                item {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(KoshelekIcons.OpenExternal, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Официальный кабинет (браузер)")
                    }
                }
            }
        }
    }

    if (fullscreen) FullscreenCardCode(card, onClose = { fullscreen = false })
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!deleting) confirmDelete = false },
            title = { Text("Удалить карту?") },
            text = { Text(deleteError ?: "Карта «${card.name}» будет удалена без возможности восстановления.") },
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
                ) { Text(if (deleting) "Удаление…" else "Удалить", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }, enabled = !deleting) { Text("Отмена") }
            },
        )
    }
}

private fun copySensitiveText(context: android.content.Context, label: String, value: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    val clip = ClipData.newPlainText(label, value)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    clipboard.setPrimaryClip(clip)
}
