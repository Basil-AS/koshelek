package app.koshelek.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import app.koshelek.retail.VkusVillAccount
import app.koshelek.retail.VkusVillRepository
import app.koshelek.retail.MagnitIdRepository
import app.koshelek.retail.MagnitLoginCard
import app.koshelek.retail.X5IdRepository
import app.koshelek.retail.X5LoginCard
import app.koshelek.retail.LentaRepository
import app.koshelek.retail.LentaLoginCard
import app.koshelek.wallet.CardBarcode
import app.koshelek.wallet.CardFormat
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    repository: VkusVillRepository,
    magnitRepository: MagnitIdRepository,
    x5Repository: X5IdRepository,
    lentaRepository: LentaRepository,
    x5Result: String?,
    modifier: Modifier = Modifier,
) {
    var phone by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    var awaitingOtp by remember { mutableStateOf(false) }
    var account by remember { mutableStateOf<VkusVillAccount?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(repository) {
        if (repository.isSignedIn()) runCatching { repository.refreshAccount() }
            .onSuccess { account = it }.onFailure { message = it.message }
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Программы лояльности", style = MaterialTheme.typography.displaySmall)
        Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("VkusVill", style = MaterialTheme.typography.titleLarge)
                if (account != null) {
                    Text("Вход выполнен · ${account!!.phone}", style = MaterialTheme.typography.bodyMedium)
                    Text("Номер карты: ${account!!.number}", style = MaterialTheme.typography.bodyLarge)
                    CardBarcode(CardFormat.CODE_128, account!!.number)
                    account!!.balance?.let { Text("Бонусный баланс: $it", style = MaterialTheme.typography.headlineSmall) }
                    if (account!!.balance == null) Text("Сервер не вернул бонусный баланс.", style = MaterialTheme.typography.bodyMedium)
                    account!!.history.take(5).forEach { entry ->
                        Text(entry.title, style = MaterialTheme.typography.titleSmall)
                        entry.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        entry.value?.let { Text("Бонусы: $it", style = MaterialTheme.typography.bodyMedium) }
                    }
                    Text("История запрашивается за последние 3 месяца при обновлении.", style = MaterialTheme.typography.bodySmall)
                    Button(enabled = !busy, onClick = { busy = true; scope.launch {
                        runCatching { repository.refreshAccount() }.onSuccess { account = it; message = "Данные обновлены" }
                            .onFailure { message = it.message ?: "Не удалось обновить" }; busy = false
                    } }) { Text("Обновить") }
                    OutlinedButton(enabled = !busy, onClick = { scope.launch { repository.signOut(); account = null; awaitingOtp = false; message = null } }) { Text("Выйти") }
                } else {
                    OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth(), label = { Text("Телефон") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                    if (awaitingOtp) {
                        OutlinedTextField(otp, { otp = it }, Modifier.fillMaxWidth(), label = { Text("Код из SMS") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true)
                        Button(enabled = !busy && otp.isNotBlank(), onClick = { busy = true; message = null; scope.launch {
                            runCatching { repository.confirmOtp(phone, otp) }.onSuccess { account = it; awaitingOtp = false; otp = "" }
                                .onFailure { message = it.message ?: "Вход не выполнен" }; busy = false
                        } }) { Text("Войти") }
                    } else Button(enabled = !busy && phone.isNotBlank(), onClick = { busy = true; message = null; scope.launch {
                        runCatching { repository.requestOtp(phone) }.onSuccess { awaitingOtp = true; message = "Запрос принят. Проверьте SMS." }
                            .onFailure { message = it.message ?: "Не удалось запросить код" }; busy = false
                    } }) { Text("Получить код") }
                    Text("Код отправляет VkusVill. В приложении нет обхода CAPTCHA или защиты магазина.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (busy) CircularProgressIndicator()
                message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            }
        }
        MagnitLoginCard(magnitRepository)
        X5LoginCard(x5Repository, x5Result)
        LentaLoginCard(lentaRepository)
        Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("О приложении", style = MaterialTheme.typography.titleMedium)
                Text("Koshelek 0.1.0", style = MaterialTheme.typography.bodyLarge)
                Text("Сессии хранятся на устройстве в зашифрованном виде.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
