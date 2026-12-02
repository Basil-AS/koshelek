package app.koshelek.retail

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.koshelek.wallet.CardBarcode
import app.koshelek.wallet.CardFormat
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException

@Composable
fun X5LoginCard(repository: X5IdRepository, message: String?, modifier: Modifier = Modifier) {
    val signedIn by repository.signedIn.collectAsState()
    val loyalty by repository.loyalty.collectAsState()
    val pyaterochkaCard by repository.pyaterochkaCard.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var loadingCard by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) nowMillis = SystemClock.elapsedRealtime()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(loyalty) {
        do {
            nowMillis = SystemClock.elapsedRealtime()
            delay(1_000)
        } while (loyalty != null)
    }
    LaunchedEffect(message) { if (message != null) statusMessage = message }
    Surface(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Перекрёсток", style = MaterialTheme.typography.titleLarge)
            if (signedIn) {
                Text("X5 ID: вход выполнен.", style = MaterialTheme.typography.bodyMedium)
                loyalty?.let { card ->
                    val remaining = remainingBarcodeSeconds(card.barcodeTtlSeconds,
                        card.barcodeRequestedAtElapsedMillis, nowMillis)
                    when {
                        remaining == null -> Text("Сервер не сообщил срок действия кода. Показ на кассе недоступен.",
                            style = MaterialTheme.typography.bodySmall)
                        remaining <= 0 -> Text("Срок действия кода истёк. Обновите карту.",
                            style = MaterialTheme.typography.bodySmall)
                        else -> {
                            CardBarcode(CardFormat.CODE_128, card.barcode)
                            Text("Код действителен ещё $remaining сек.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (card.points >= 0) Text("Баллы: ${card.points}")
                    if (card.rubles.isFinite()) Text("Рубли: ${card.rubles}")
                }
                Button(enabled = !loadingCard, onClick = { scope.launch {
                    loadingCard = true
                    runCatching { repository.refreshLoyaltyData() }
                        .onSuccess { statusMessage = "Карта и баланс обновлены" }
                        .onFailure {
                            if (it is CancellationException) throw it
                            statusMessage = it.message ?: "Не удалось загрузить карту X5"
                        }
                    loadingCard = false
                } }) { Text(if (loadingCard) "Загрузка…" else "Загрузить карту и бонусы") }
                Text("Пятёрочка", style = MaterialTheme.typography.titleMedium)
                pyaterochkaCard?.let { card ->
                    Text(listOfNotNull(card.type, card.status).joinToString(" · ").ifBlank { "Карта X5" })
                    Text("Номер карты: ${card.number}", style = MaterialTheme.typography.bodySmall)
                    Text("Получен номер карты. Кассовый код для этой программы пока не подтверждён.",
                        style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(enabled = !loadingCard, onClick = { scope.launch {
                    loadingCard = true
                    runCatching { repository.refreshPyaterochkaCard() }
                        .onSuccess { statusMessage = "Карта Пятёрочки обновлена" }
                        .onFailure {
                            if (it is CancellationException) throw it
                            statusMessage = it.message ?: "Не удалось загрузить карту Пятёрочки"
                        }
                    loadingCard = false
                } }) { Text("Загрузить карту Пятёрочки") }
                OutlinedButton(enabled = !loadingCard, onClick = { scope.launch {
                    loadingCard = true
                    runCatching { repository.refreshSession() }.onSuccess { statusMessage = "Сессия X5 обновлена" }
                        .onFailure {
                            if (it is CancellationException) throw it
                            statusMessage = it.message ?: "Не удалось обновить сессию"
                        }
                    loadingCard = false
                } }) { Text("Обновить сессию") }
                OutlinedButton(enabled = !loadingCard, onClick = { scope.launch {
                    loadingCard = true
                    runCatching { repository.signOut() }
                        .onSuccess { statusMessage = "Вы вышли из X5 ID" }
                        .onFailure {
                            if (it is CancellationException) throw it
                            statusMessage = it.message ?: "Не удалось выйти"
                        }
                    loadingCard = false
                } }) { Text("Выйти") }
            } else {
                Text("Откроется страница X5 ID в браузере. После входа вернитесь в Koshelek.", style = MaterialTheme.typography.bodySmall)
                Button(enabled = !loadingCard, onClick = { scope.launch {
                    loadingCard = true
                    runCatching {
                        val url = repository.authorizationUrl()
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }.onFailure {
                        if (it is CancellationException) throw it
                        statusMessage = it.message ?: "Не удалось открыть страницу входа"
                    }
                    loadingCard = false
                } }) { Text("Войти через X5 ID") }
            }
            statusMessage?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
