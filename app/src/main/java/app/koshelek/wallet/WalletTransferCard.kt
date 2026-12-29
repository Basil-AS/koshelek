package app.koshelek.wallet

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.koshelek.design.KoshelekIcons
import app.koshelek.security.WalletArchive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.LocalDate

private enum class TransferAction { EXPORT, IMPORT }

@Composable
internal fun WalletTransferCard(
    repository: ManualCardRepository,
    export: WalletExportViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var action by rememberSaveable { mutableStateOf<TransferAction?>(null) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var overwriteExisting by rememberSaveable { mutableStateOf(false) }
    var processing by remember { mutableStateOf(false) }
    val busy = processing || export.writing
    var message by rememberSaveable { mutableStateOf<String?>(null) }

    val createDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ARCHIVE_MIME)) { uri: Uri? ->
        export.finish(context.applicationContext.contentResolver, uri)
    }

    val openDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            processing = true
            scope.launch {
                try {
                    val bytes = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            val output = ByteArrayOutputStream()
                            val chunk = ByteArray(8_192)
                            var total = 0
                            while (true) {
                                val count = input.read(chunk)
                                if (count < 0) break
                                total += count
                                require(total <= WalletArchive.MAX_ARCHIVE_BYTES) { "Архив слишком большой" }
                                output.write(chunk, 0, count)
                            }
                            output.toByteArray()
                        } ?: error("Не удалось открыть файл")
                    }
                    require(WalletArchive.hasValidMagic(bytes)) {
                        bytes.fill(0)
                        "Выбранный файл не является архивом Koshelek"
                    }
                    export.prepareImport(bytes)
                    password = ""
                    confirmPassword = ""
                    showPassword = false
                    overwriteExisting = false
                    action = TransferAction.IMPORT
                    message = null
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    message = error.message ?: "Не удалось прочитать архив"
                } finally {
                    processing = false
                }
            }
        }
    }

    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Перенос локальных карт", style = MaterialTheme.typography.titleMedium)
            Text(
                "Создайте зашифрованный архив v4 (карты, магазины, избранное, заметки, цвета и статистика). Пароль не сохраняется.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                enabled = !busy,
                onClick = {
                    password = ""
                    confirmPassword = ""
                    showPassword = false
                    message = null
                    export.clearMessage()
                    action = TransferAction.EXPORT
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Экспортировать карты") }
            OutlinedButton(
                enabled = !busy,
                onClick = {
                    message = null
                    export.clearMessage()
                    openDocument.launch(arrayOf("*/*"))
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Импортировать архив") }
            (message ?: export.message)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    val activeAction = action
    if (activeAction != null && (activeAction != TransferAction.IMPORT || export.pendingImportArchive != null)) {
        val isExport = activeAction == TransferAction.EXPORT
        val passwordMismatch = isExport && confirmPassword.isNotEmpty() && password != confirmPassword
        val canConfirm = !busy &&
            password.length >= MIN_PASSWORD_LENGTH &&
            (!isExport || password == confirmPassword)
        val strength = remember(password) { passwordStrength(password) }

        AlertDialog(
            onDismissRequest = {
                if (!busy) {
                    action = null
                    password = ""
                    confirmPassword = ""
                    export.discardPendingImport()
                }
            },
            title = { Text(if (isExport) "Пароль архива" else "Откройте архив") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (isExport) {
                            "Введите и подтвердите пароль не короче 12 символов. Без него восстановить архив невозможно."
                        } else {
                            "Введите пароль, заданный при экспорте."
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it.take(128) },
                        label = { Text("Пароль архива") },
                        singleLine = true,
                        enabled = !busy,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) KoshelekIcons.VisibilityOff else KoshelekIcons.Visibility,
                                    contentDescription = if (showPassword) "Скрыть пароль" else "Показать пароль",
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (isExport) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(
                                progress = { strength.score },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                strength.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it.take(128) },
                            label = { Text("Повторите пароль") },
                            singleLine = true,
                            enabled = !busy,
                            isError = passwordMismatch,
                            supportingText = if (passwordMismatch) {
                                { Text("Пароли не совпадают") }
                            } else null,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !busy) { overwriteExisting = !overwriteExisting },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = overwriteExisting,
                                onCheckedChange = { overwriteExisting = it },
                                enabled = !busy,
                            )
                            Text(
                                "Обновлять уже существующие карты",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    message?.let {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = canConfirm,
                    onClick = {
                        processing = true
                        message = null
                        val secret = password.toCharArray()
                        password = ""
                        confirmPassword = ""
                        scope.launch {
                            try {
                                when (activeAction) {
                                    TransferAction.EXPORT -> {
                                        val archive = repository.exportArchive(secret)
                                        export.prepare(archive)
                                        action = null
                                        val datedName = "koshelek-cards-${LocalDate.now()}.kwallet"
                                        try {
                                            createDocument.launch(datedName)
                                        } catch (error: Exception) {
                                            export.discardPending()
                                            throw error
                                        }
                                    }

                                    TransferAction.IMPORT -> {
                                        val archive = checkNotNull(export.pendingImportArchive)
                                        val result = repository.importArchive(
                                            archive = archive,
                                            password = secret,
                                            overwriteExisting = overwriteExisting,
                                        )
                                        export.discardPendingImport()
                                        action = null
                                        message = buildString {
                                            append("Импортировано: ${result.imported}")
                                            if (result.updated > 0) append("; обновлено: ${result.updated}")
                                            append("; пропущено: ${result.skippedExisting}.")
                                        }
                                    }
                                }
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: Exception) {
                                message = error.message ?: "Не удалось обработать архив"
                            } finally {
                                secret.fill('\u0000')
                                processing = false
                            }
                        }
                    },
                ) {
                    Text(
                        when {
                            busy -> "Обработка…"
                            isExport -> "Продолжить"
                            else -> "Импортировать"
                        },
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        action = null
                        password = ""
                        confirmPassword = ""
                        export.discardPendingImport()
                    },
                ) { Text("Отмена") }
            },
        )
    }
}

private data class PasswordStrength(val score: Float, val label: String)

private fun passwordStrength(password: String): PasswordStrength {
    if (password.isEmpty()) return PasswordStrength(0f, "Минимум 12 символов")
    if (password.length < MIN_PASSWORD_LENGTH) {
        return PasswordStrength(
            score = (password.length / 12f).coerceIn(0.05f, 0.35f),
            label = "Слишком короткий (${password.length}/12)",
        )
    }
    var classes = 0
    if (password.any(Char::isLowerCase)) classes++
    if (password.any(Char::isUpperCase)) classes++
    if (password.any(Char::isDigit)) classes++
    if (password.any { !it.isLetterOrDigit() }) classes++
    val lengthBonus = if (password.length >= 16) 1 else 0
    return when (classes + lengthBonus) {
        in 0..2 -> PasswordStrength(0.55f, "Средний пароль")
        3 -> PasswordStrength(0.78f, "Хороший пароль")
        else -> PasswordStrength(1f, "Надёжный пароль")
    }
}

private const val MIN_PASSWORD_LENGTH = 12
private const val ARCHIVE_MIME = "application/vnd.koshelek.wallet"
