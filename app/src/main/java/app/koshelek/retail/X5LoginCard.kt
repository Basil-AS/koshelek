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
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

@Composable
fun X5LoginCard(repository: X5IdRepository, message: String?, modifier: Modifier = Modifier) {
    val signedIn by repository.signedIn.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var statusMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(message) { if (message != null) statusMessage = message }
    Surface(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Перекрёсток", style = MaterialTheme.typography.titleLarge)
            OutlinedButton(onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(X5_CLUB_CABINET_URL)))
                }.onFailure { statusMessage = it.message ?: "Не удалось открыть кабинет X5 Клуба" }
            }) { Text("Открыть X5 Клуб в браузере") }
            Text("Официальный кабинет доступен и без входа в Koshelek. Браузерную сессию и QR-код нельзя импортировать в приложение.",
                style = MaterialTheme.typography.bodySmall)
            if (signedIn) {
                Text("X5 ID: вход выполнен.", style = MaterialTheme.typography.bodyMedium)
                Text("Встроенная загрузка карты недоступна: X5 вернул HTTP 403.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { scope.launch {
                    runCatching { repository.refreshSession() }.onSuccess { statusMessage = "Сессия X5 обновлена" }
                        .onFailure {
                            if (it is CancellationException) throw it
                            statusMessage = it.message ?: "Не удалось обновить сессию"
                        }
                } }) { Text("Обновить сессию") }
                OutlinedButton(onClick = { scope.launch {
                    runCatching { repository.signOut() }
                        .onSuccess { statusMessage = "Вы вышли из X5 ID" }
                        .onFailure {
                            if (it is CancellationException) throw it
                            statusMessage = it.message ?: "Не удалось выйти"
                        }
                } }) { Text("Выйти") }
            } else {
                Text("Откроется страница X5 ID в браузере. После входа вернитесь в Koshelek.", style = MaterialTheme.typography.bodySmall)
                Button(onClick = { scope.launch {
                    runCatching {
                        val url = repository.authorizationUrl()
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }.onFailure {
                        if (it is CancellationException) throw it
                        statusMessage = it.message ?: "Не удалось открыть страницу входа"
                    }
                } }) { Text("Войти через X5 ID") }
            }
            statusMessage?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

private const val X5_CLUB_CABINET_URL = "https://x5club.ru/lk"
