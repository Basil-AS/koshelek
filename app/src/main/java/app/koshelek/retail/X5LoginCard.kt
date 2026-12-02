package app.koshelek.retail

import android.content.Intent
import android.net.Uri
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
import app.koshelek.wallet.CardBarcode
import app.koshelek.wallet.CardFormat
import kotlinx.coroutines.launch

@Composable
fun X5LoginCard(repository: X5IdRepository, message: String?, modifier: Modifier = Modifier) {
    val signedIn by repository.signedIn.collectAsState()
    val loyalty by repository.loyalty.collectAsState()
    val pyaterochkaCard by repository.pyaterochkaCard.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var loadingCard by remember { mutableStateOf(false) }
    LaunchedEffect(message) { if (message != null) statusMessage = message }
    Surface(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Перекрёсток", style = MaterialTheme.typography.titleLarge)
            if (signedIn) {
                Text("X5 ID: вход выполнен.", style = MaterialTheme.typography.bodyMedium)
                if (loyalty != null) {
                    CardBarcode(CardFormat.CODE_128, loyalty!!.barcode)
                    if (loyalty!!.points >= 0) Text("Баллы: ${loyalty!!.points}")
                    if (loyalty!!.rubles.isFinite()) Text("Рубли: ${loyalty!!.rubles}")
                    if (loyalty!!.barcodeTtlSeconds > 0) {
                        Text("Срок штрихкода: ${loyalty!!.barcodeTtlSeconds} сек.", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Button(enabled = !loadingCard, onClick = { scope.launch {
                    loadingCard = true
                    runCatching { repository.refreshLoyaltyData() }
                        .onSuccess { statusMessage = "Карта и баланс обновлены" }
                        .onFailure { statusMessage = it.message ?: "Не удалось загрузить карту X5" }
                    loadingCard = false
                } }) { Text(if (loadingCard) "Загрузка…" else "Загрузить карту и бонусы") }
                Text("Пятёрочка", style = MaterialTheme.typography.titleMedium)
                pyaterochkaCard?.let { card ->
                    Text(listOfNotNull(card.type, card.status).joinToString(" · ").ifBlank { "Карта X5" })
                    Text("Номер карты: ${card.number}", style = MaterialTheme.typography.bodySmall)
                    CardBarcode(CardFormat.CODE_128, card.number)
                }
                OutlinedButton(enabled = !loadingCard, onClick = { scope.launch {
                    loadingCard = true
                    runCatching { repository.refreshPyaterochkaCard() }
                        .onSuccess { statusMessage = "Карта Пятёрочки обновлена" }
                        .onFailure { statusMessage = it.message ?: "Не удалось загрузить карту Пятёрочки" }
                    loadingCard = false
                } }) { Text("Загрузить карту Пятёрочки") }
                OutlinedButton(onClick = { scope.launch {
                    runCatching { repository.refreshSession() }.onSuccess { statusMessage = "Токены X5 обновлены" }
                        .onFailure { statusMessage = it.message ?: "Не удалось обновить токены" }
                } }) { Text("Обновить сессию") }
                OutlinedButton(onClick = { scope.launch { repository.signOut() } }) { Text("Выйти") }
            } else {
                Text("Откроется штатная страница X5 ID. После входа Koshelek получает токены по PKCE.", style = MaterialTheme.typography.bodySmall)
                Button(onClick = {
                    val url = repository.authorizationUrl()
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }) { Text("Войти через X5 ID") }
            }
            statusMessage?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
