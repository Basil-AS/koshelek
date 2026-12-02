package app.koshelek.retail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MagnitLoginCard(repository: MagnitIdRepository, modifier: Modifier = Modifier) {
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var attemptId by remember { mutableStateOf<String?>(null) }
    var profile by remember { mutableStateOf<MagnitIdProfile?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(repository) {
        busy = true
        try {
            if (withContext(Dispatchers.IO) { repository.isSignedIn() }) runCatching { repository.refreshProfile() }
                .onSuccess { profile = it }.onFailure {
                    if (it is CancellationException) throw it
                    message = it.message
                }
        } finally { busy = false }
    }

    Surface(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Магнит", style = MaterialTheme.typography.titleLarge)
            if (profile != null) {
                Text("Magnit ID · ${profile!!.name?.let { "$it · " }.orEmpty()}${profile!!.phone}")
                Text("Профиль загружен. Карта для кассы и бонусный баланс пока недоступны.", style = MaterialTheme.typography.bodySmall)
                Button(enabled = !busy, onClick = { busy = true; scope.launch {
                    runCatching { repository.refreshProfile() }.onSuccess { profile = it; message = "Данные обновлены" }
                        .onFailure {
                            if (it is CancellationException) throw it
                            message = it.message
                        }; busy = false
                } }) { Text("Обновить") }
                OutlinedButton(enabled = !busy, onClick = { busy = true; scope.launch {
                    runCatching { repository.signOut() }
                        .onSuccess { profile = null; attemptId = null; code = ""; message = null }
                        .onFailure {
                            if (it is CancellationException) throw it
                            message = it.message ?: "Не удалось выйти"
                        }
                    busy = false
                } }) { Text("Выйти") }
            } else {
                OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth(), label = { Text("Телефон") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true,
                    enabled = !busy && attemptId == null)
                if (attemptId == null) {
                    Button(enabled = !busy && phone.isNotBlank(), onClick = { busy = true; message = null; scope.launch {
                        runCatching { repository.requestOtp(phone) }.onSuccess { attemptId = it; message = "Запрос отправлен. Проверьте SMS." }
                            .onFailure {
                                if (it is CancellationException) throw it
                                message = it.message
                            }; busy = false
                    } }) { Text("Получить код") }
                } else {
                    OutlinedTextField(code, { code = it.filter { char -> char in '0'..'9' }.take(8) }, Modifier.fillMaxWidth(),
                        label = { Text("Код из SMS") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true, enabled = !busy)
                    Button(enabled = !busy && code.isNotBlank(), onClick = { busy = true; message = null; scope.launch {
                        runCatching { repository.confirmOtp(phone, attemptId!!, code) }
                            .onSuccess { profile = it; attemptId = null; code = "" }
                            .onFailure {
                                if (it is CancellationException) throw it
                                message = it.message
                            }; busy = false
                    } }) { Text("Войти") }
                    OutlinedButton(enabled = !busy, onClick = { attemptId = null; code = ""; message = null }) { Text("Изменить номер") }
                }
                Text("Код отправляет Магнит. Проверка входа с реальным аккаунтом ещё не завершена.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (busy) CircularProgressIndicator()
            message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
