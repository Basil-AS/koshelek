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
            if (signedIn) {
                Text("X5 ID: вход выполнен. Штрихкод и QR ещё не получены.", style = MaterialTheme.typography.bodyMedium)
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
