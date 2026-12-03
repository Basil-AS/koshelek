package app.koshelek.retail

import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import kotlinx.coroutines.delay
import app.koshelek.wallet.CardBarcode
import app.koshelek.wallet.CardFormat

private const val MAGNIT_WEB_URL = "https://my.magnit.ru/"

@Composable
fun MagnitLoginCard(repository: MagnitIdRepository, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var attemptId by remember { mutableStateOf<String?>(null) }
    var profile by remember { mutableStateOf<MagnitIdProfile?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val loyalty by repository.loyalty.collectAsState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(repository) {
        busy = true
        try {
            if (withContext(Dispatchers.IO) { repository.isSignedIn() }) {
                profile = repository.refreshProfile()
                repository.refreshLoyaltyData()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            message = error.message ?: "Не удалось загрузить данные Магнита"
        } finally { busy = false }
    }

    LaunchedEffect(loyalty?.cardNumber, loyalty?.qrPayload != null) {
        while (loyalty?.qrPayload != null) {
            repository.refreshQrCode()
            delay(1_000)
        }
    }

    Surface(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Магнит", style = MaterialTheme.typography.titleLarge)
            if (profile != null) {
                Text("Magnit ID · ${profile!!.name?.let { "$it · " }.orEmpty()}${profile!!.phone}")
                loyalty?.let { card ->
                    Text("Карта Магнита${card.status?.let { " · $it" }.orEmpty()}", style = MaterialTheme.typography.titleMedium)
                    card.qrPayload?.let { payload -> CardBarcode(CardFormat.QR_CODE, payload) }
                    card.qrUnavailableReason?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    Text("Номер карты: ${card.cardNumber}", style = MaterialTheme.typography.bodySmall)
                    card.points?.let { Text("Бонусы: $it") }
                    card.expiringPoints?.takeIf { it > 0 }?.let { Text("Экспресс-баллы: $it") }
                    card.qrSecondsRemaining?.let { Text("Динамический код обновится через $it с", style = MaterialTheme.typography.bodySmall) }
                } ?: Text("Карта и бонусный баланс ещё не загружены.", style = MaterialTheme.typography.bodySmall)
                Button(enabled = !busy, onClick = { busy = true; scope.launch {
                    try {
                        profile = repository.refreshProfile()
                        repository.refreshLoyaltyData()
                        message = "Данные карты и бонусы обновлены"
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        message = error.message ?: "Не удалось обновить данные Магнита"
                    } finally { busy = false }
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
                            .onSuccess {
                                profile = it
                                attemptId = null
                                code = ""
                                runCatching { repository.refreshLoyaltyData() }
                                    .onSuccess { message = "Вход выполнен. Данные карты загружены." }
                                    .onFailure { error ->
                                        if (error is CancellationException) throw error
                                        message = "Вход выполнен, но данные карты не загружены: ${error.message.orEmpty()}"
                                    }
                            }
                            .onFailure {
                                if (it is CancellationException) throw it
                                message = it.message
                            }; busy = false
                    } }) { Text("Войти") }
                    OutlinedButton(enabled = !busy, onClick = { attemptId = null; code = ""; message = null }) { Text("Изменить номер") }
                }
                Text("Код отправляет Магнит. Проверка входа с реальным аккаунтом ещё не завершена.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(MAGNIT_WEB_URL))) }
                    .onFailure { message = it.message ?: "Не удалось открыть Магнит Онлайн" }
            }) { Text("Открыть Магнит Онлайн") }
            Text("Официальный сайт откроется в браузере. Вход, карта и бонусы не импортируются в Koshelek.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (busy) CircularProgressIndicator()
            message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
