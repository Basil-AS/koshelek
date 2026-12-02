package app.koshelek.retail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

@Composable
fun LentaLoginCard(repository: LentaRepository, modifier: Modifier = Modifier) {
    val signedIn by repository.signedIn.collectAsState()
    val loyaltyData by repository.loyaltyData.collectAsState()
    val scope = rememberCoroutineScope()
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var awaitingCode by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    Surface(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Лента", style = MaterialTheme.typography.titleLarge)
            if (signedIn) {
                Text("Сессия Ленты сохранена на устройстве.", style = MaterialTheme.typography.bodyMedium)
                loyaltyData?.cards?.forEach { card ->
                    Text(listOfNotNull(card.type, card.status).joinToString(" · ").ifBlank { "Карта №1" }, style = MaterialTheme.typography.titleMedium)
                    Text("Номер карты: ${card.number}", style = MaterialTheme.typography.bodySmall)
                    Text("Показ кассового кода недоступен: его формат и срок действия ещё не подтверждены.",
                        style = MaterialTheme.typography.bodySmall)
                }
                loyaltyData?.points?.let { Text("Баллы: $it") }
                loyaltyData?.pointsToExpire?.takeIf { it > 0 }?.let { Text("Скоро сгорят: $it") }
                Button(enabled = !busy, onClick = { scope.launch {
                    busy = true
                    runCatching { repository.refreshLoyaltyData() }
                        .onSuccess { message = "Карты и бонусный баланс обновлены" }
                        .onFailure {
                            if (it is CancellationException) throw it
                            message = it.message ?: "Не удалось загрузить данные Ленты"
                        }
                    busy = false
                } }) { Text(if (busy) "Загрузка…" else "Обновить карту и бонусы") }
                OutlinedButton(enabled = !busy, onClick = { scope.launch {
                    busy = true
                    runCatching { repository.refreshSession() }
                        .onSuccess { message = "Сессия Ленты обновлена" }
                        .onFailure {
                            if (it is CancellationException) throw it
                            message = it.message ?: "Не удалось обновить сессию"
                        }
                    busy = false
                } }) { Text("Обновить сессию") }
                OutlinedButton(enabled = !busy, onClick = { scope.launch {
                    busy = true
                    runCatching { repository.signOut() }
                        .onSuccess { awaitingCode = false; code = ""; message = "Вы вышли из Ленты" }
                        .onFailure {
                            if (it is CancellationException) throw it
                            message = it.message ?: "Не удалось выйти"
                        }
                    busy = false
                } }) {
                    Text("Выйти")
                }
            } else {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { char -> char.isDigit() || char == '+' }.take(16) },
                    label = { Text("Телефон в международном формате") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    enabled = !busy && !awaitingCode,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (awaitingCode) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.filter(Char::isDigit).take(8) },
                        label = { Text("Код из SMS") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(enabled = !busy, onClick = { scope.launch {
                        busy = true
                        runCatching { repository.verifyCode(phone, code) }
                            .onSuccess { awaitingCode = false; code = ""; message = "Вход в Ленту выполнен" }
                            .onFailure {
                                if (it is CancellationException) throw it
                                message = it.message ?: "Не удалось проверить код"
                            }
                        busy = false
                    } }) { Text("Войти") }
                    OutlinedButton(enabled = !busy, onClick = { awaitingCode = false; code = ""; message = null }) {
                        Text("Изменить номер")
                    }
                } else {
                    Button(enabled = !busy, onClick = { scope.launch {
                        busy = true
                        runCatching { repository.sendCode(phone) }
                            .onSuccess { awaitingCode = true; message = "Код отправлен Лентой" }
                            .onFailure {
                                if (it is CancellationException) throw it
                                message = it.message ?: "Лента не отправила код"
                            }
                        busy = false
                    } }) { Text(if (busy) "Запрос…" else "Получить код") }
                }
                Text("Код отправляет Лента. Проверка входа с реальным аккаунтом ещё не завершена.", style = MaterialTheme.typography.bodySmall)
            }
            message?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
