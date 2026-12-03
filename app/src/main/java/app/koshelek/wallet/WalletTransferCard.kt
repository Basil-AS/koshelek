package app.koshelek.wallet

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import app.koshelek.security.WalletArchive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private enum class TransferAction { EXPORT, IMPORT }

@Composable
fun WalletTransferCard(repository: ManualCardRepository, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var action by remember { mutableStateOf<TransferAction?>(null) }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingArchive by remember { mutableStateOf<ByteArray?>(null) }

    val createDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ARCHIVE_MIME)) { uri: Uri? ->
        val archive = pendingArchive
        if (uri != null && archive != null) {
            busy = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(archive) }
                            ?: error("Не удалось записать файл")
                    }
                    message = "Зашифрованный архив сохранён. Пароль не хранится в приложении."
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    message = error.message ?: "Не удалось сохранить архив"
                } finally {
                    archive.fill(0)
                    pendingArchive = null
                    busy = false
                }
            }
        } else {
            archive?.fill(0)
            pendingArchive = null
        }
    }

    val openDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            busy = true
            scope.launch {
                try {
                    pendingArchive = withContext(Dispatchers.IO) {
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
                    password = ""
                    action = TransferAction.IMPORT
                    message = null
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    message = error.message ?: "Не удалось прочитать архив"
                } finally {
                    busy = false
                }
            }
        }
    }

    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Перенос локальных карт", style = MaterialTheme.typography.titleLarge)
            Text(
                "Создайте зашифрованный архив и перенесите его на другое устройство. Пароль не сохраняется; магазинные сессии в архив не входят.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(enabled = !busy, onClick = {
                password = ""
                message = null
                action = TransferAction.EXPORT
            }, modifier = Modifier.fillMaxWidth()) { Text("Экспортировать карты") }
            OutlinedButton(enabled = !busy, onClick = {
                message = null
                openDocument.launch(arrayOf(ARCHIVE_MIME, "application/octet-stream"))
            }, modifier = Modifier.fillMaxWidth()) { Text("Импортировать архив") }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }

    action?.let { selected ->
        AlertDialog(
            onDismissRequest = { if (!busy) { action = null; password = ""; pendingArchive?.fill(0); pendingArchive = null } },
            title = { Text(if (selected == TransferAction.EXPORT) "Пароль архива" else "Откройте архив") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (selected == TransferAction.EXPORT)
                        "Введите пароль не короче 12 символов. Сохраните его отдельно: восстановить архив без пароля нельзя."
                        else "Введите пароль, заданный при экспорте. Существующие карты останутся без изменений.")
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it.take(128) },
                        label = { Text("Пароль архива") },
                        singleLine = true,
                        enabled = !busy,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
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
                TextButton(enabled = !busy && password.length >= MIN_PASSWORD_LENGTH, onClick = {
                    busy = true
                    message = null
                    val secret = password.toCharArray()
                    password = ""
                    scope.launch {
                        try {
                            when (selected) {
                                TransferAction.EXPORT -> {
                                    val archive = repository.exportArchive(secret)
                                    pendingArchive = archive
                                    action = null
                                    createDocument.launch(ARCHIVE_FILENAME)
                                }
                                TransferAction.IMPORT -> {
                                    val archive = checkNotNull(pendingArchive)
                                    val result = repository.importArchive(archive, secret)
                                    archive.fill(0)
                                    pendingArchive = null
                                    action = null
                                    message = "Импортировано: ${result.imported}; уже существовало и пропущено: ${result.skippedExisting}."
                                }
                            }
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            message = error.message ?: "Не удалось обработать архив"
                        } finally {
                            secret.fill('\u0000')
                            busy = false
                        }
                    }
                }) { Text(if (busy) "Обработка…" else if (selected == TransferAction.EXPORT) "Продолжить" else "Импортировать") }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = {
                    action = null
                    password = ""
                    pendingArchive?.fill(0)
                    pendingArchive = null
                }) { Text("Отмена") }
            },
        )
    }
}

private const val MIN_PASSWORD_LENGTH = 12
private const val ARCHIVE_MIME = "application/vnd.koshelek.wallet"
private const val ARCHIVE_FILENAME = "koshelek-cards.kwallet"
