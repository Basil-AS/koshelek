package app.koshelek.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.koshelek.KoshelekApplication
import app.koshelek.retail.LentaLoginCard
import app.koshelek.retail.MagnitLoginCard
import app.koshelek.retail.VkusVillAccount
import app.koshelek.retail.VkusVillRepository
import app.koshelek.retail.X5LoginCard
import app.koshelek.wallet.WalletExportViewModel
import app.koshelek.wallet.WalletTransferCard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun SettingsScreen(
    application: KoshelekApplication,
    x5Result: String?,
    walletExport: WalletExportViewModel,
    modifier: Modifier = Modifier,
) {
    var showConnections by rememberSaveable { mutableStateOf(false) }
    var showTransfer by rememberSaveable { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    val versionName = remember(application) {
        application.packageManager.getPackageInfo(application.packageName, 0).versionName.orEmpty()
    }
    LaunchedEffect(x5Result) {
        if (x5Result != null) showConnections = true
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Настройки", style = MaterialTheme.typography.headlineLarge)
        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Резервная копия", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { showTransfer = !showTransfer }) {
                    Text(if (showTransfer) "Свернуть" else "Экспорт и импорт карт")
                }
            }
        }
        if (showTransfer) WalletTransferCard(application.cardRepository, walletExport)

        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Подключения", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { showConnections = !showConnections }) {
                    Text(if (showConnections) "Свернуть" else "Магазины (экспериментально)")
                }
            }
        }
        // Opening Settings does not trigger retailer network requests until explicitly expanded.
        if (showConnections) {
            VkusVillLoginCard(application.vkusVillRepository)
            MagnitLoginCard(application.magnitIdRepository)
            X5LoginCard(application.x5IdRepository, x5Result)
            LentaLoginCard(application.lentaRepository)
        }
        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Koshelek ${versionName}", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { showHelp = !showHelp }) {
                    Text(if (showHelp) "Скрыть справку" else "Справка")
                }
                if (showHelp) {
                    Text("Карты и изображения обрабатываются на устройстве. После удаления приложения локальные карты можно восстановить только из ранее созданного зашифрованного архива.")
                    Text("Импорт из галереи сохраняет статический код. Динамические QR магазинов могут перестать действовать; для них требуется поддерживаемое подключение.")
                    Text("Подключения к магазинам проходят проверку и не гарантируют вход, получение бонусов или приём кода на кассе.")
                }
            }
        }
    }
}

@Composable
private fun VkusVillLoginCard(repository: VkusVillRepository) {
    val context = LocalContext.current
    var phone by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    var awaitingOtp by remember { mutableStateOf(false) }
    var signedIn by remember { mutableStateOf(false) }
    var account by remember { mutableStateOf<VkusVillAccount?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val perform: (suspend () -> Unit) -> Unit = { action ->
        if (!busy) {
            busy = true
            message = null
            scope.launch {
                try {
                    action()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    signedIn = withContext(Dispatchers.IO) { repository.isSignedIn() }
                    if (!signedIn) account = null
                    message = error.message ?: "Не удалось выполнить запрос. Попробуйте ещё раз."
                } finally {
                    busy = false
                }
            }
        }
    }

    LaunchedEffect(repository) {
        busy = true
        try {
            signedIn = withContext(Dispatchers.IO) { repository.isSignedIn() }
            if (signedIn) account = repository.refreshAccount()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            signedIn = withContext(Dispatchers.IO) { repository.isSignedIn() }
            if (!signedIn) account = null
            message = error.message ?: "Не удалось загрузить данные ВкусВилл"
        } finally {
            busy = false
        }
    }

    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("ВкусВилл", style = MaterialTheme.typography.titleLarge)
            val current = account
            if (signedIn) {
                Text(current?.let { "Вход выполнен · ${it.phone}" } ?: "Вход выполнен.",
                    style = MaterialTheme.typography.bodyMedium)
                if (current == null) {
                    Text("Сессия сохранена, но данные карты и бонусов пока не загрузились.",
                        style = MaterialTheme.typography.bodySmall)
                } else {
                    Text("Номер карты: ${current.number}", style = MaterialTheme.typography.bodyLarge)
                    Text("Номер получен. Кассовый сценарий ВкусВилл пока не подтверждён.", style = MaterialTheme.typography.bodySmall)
                    current.balance?.let { Text("Бонусный баланс: $it", style = MaterialTheme.typography.headlineSmall) }
                    if (current.balance == null) Text("Сервер не вернул бонусный баланс.")
                    current.history.take(5).forEach { entry ->
                        Text(entry.title, style = MaterialTheme.typography.titleSmall)
                        entry.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        entry.value?.let { Text("Бонусы: $it", style = MaterialTheme.typography.bodyMedium) }
                    }
                    Text("История за последние 3 месяца.", style = MaterialTheme.typography.bodySmall)
                }
                Button(enabled = !busy, onClick = { perform {
                    account = repository.refreshAccount()
                    message = "Данные обновлены"
                } }) { Text("Обновить") }
                OutlinedButton(enabled = !busy, onClick = { perform {
                    repository.signOut()
                    signedIn = false
                    account = null
                    awaitingOtp = false
                    phone = ""
                    otp = ""
                } }) { Text("Выйти") }
            } else {
                OutlinedTextField(
                    phone, { phone = it }, Modifier.fillMaxWidth(),
                    label = { Text("Телефон") },
                    enabled = !busy && !awaitingOtp,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true,
                )
                if (awaitingOtp) {
                    OutlinedTextField(
                        otp, { otp = it }, Modifier.fillMaxWidth(), label = { Text("Код из SMS") },
                        enabled = !busy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true,
                    )
                    Button(enabled = !busy && otp.isNotBlank(), onClick = { perform {
                        try {
                            account = repository.confirmOtp(phone, otp)
                            signedIn = true
                            awaitingOtp = false
                            otp = ""
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            if (withContext(Dispatchers.IO) { repository.isSignedIn() }) {
                                signedIn = true
                                awaitingOtp = false
                                otp = ""
                                message = "Вход выполнен, но данные не загрузились: ${error.message ?: "попробуйте обновить"}"
                            } else {
                                throw error
                            }
                        }
                    } }) { Text("Войти") }
                    OutlinedButton(enabled = !busy, onClick = { awaitingOtp = false; otp = ""; message = null }) {
                        Text("Изменить номер или запросить новый код")
                    }
                } else {
                    Button(enabled = !busy && phone.isNotBlank(), onClick = { perform {
                        repository.requestOtp(phone)
                        awaitingOtp = true
                        message = "Запрос принят. Проверьте SMS."
                    } }) { Text("Получить код") }
                }
                Text("Код отправляет ВкусВилл.", style = MaterialTheme.typography.bodySmall)
            }
            OutlinedButton(onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(VKUSVILL_WEB_URL)))
                }.onFailure { message = it.message ?: "Не удалось открыть сайт ВкусВилл" }
            }) { Text("Открыть ВкусВилл на сайте") }
            Text("Официальный сайт откроется в браузере. Вход, карта и бонусы не импортируются в Koshelek.",
                style = MaterialTheme.typography.bodySmall)
            if (busy) CircularProgressIndicator()
            message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

private const val VKUSVILL_WEB_URL = "https://vkusvill.ru/"
