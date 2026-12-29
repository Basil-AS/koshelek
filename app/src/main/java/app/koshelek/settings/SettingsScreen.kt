package app.koshelek.settings

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.koshelek.KoshelekApplication
import app.koshelek.design.KoshelekIcons
import app.koshelek.security.AppLock
import app.koshelek.wallet.RetailerBrand
import app.koshelek.wallet.WalletExportViewModel
import app.koshelek.wallet.WalletTransferCard

@Composable
internal fun SettingsScreen(
    application: KoshelekApplication,
    settings: AppSettings,
    preferences: AppPreferences,
    walletExport: WalletExportViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showTransfer by rememberSaveable { mutableStateOf(true) }
    var showCabinets by rememberSaveable { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var appLockNotice by remember { mutableStateOf<String?>(null) }

    val deviceSecure = remember(context) { AppLock.isDeviceSecure(context) }
    val versionName = remember(application) {
        application.packageManager.getPackageInfo(application.packageName, 0).versionName.orEmpty()
    }
    val cabinets = remember {
        RetailerBrand.entries.filter { it.webCabinetUrl != null }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Настройки", style = MaterialTheme.typography.headlineLarge)

        // Offline guarantee badge.
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    KoshelekIcons.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        "Без доступа в сеть",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        "У приложения нет разрешений INTERNET. Карты и заметки не покидают устройство.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        // Appearance and checkout behavior.
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Внешний вид и касса", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Тема",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { preferences.setThemeMode(mode) },
                            label = { Text(mode.label) },
                        )
                    }
                }
                Text(
                    "Отображение карт",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WalletLayout.entries.forEach { layout ->
                        FilterChip(
                            selected = settings.walletLayout == layout,
                            onClick = { preferences.setWalletLayout(layout) },
                            label = { Text(layout.label) },
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ToggleRow(
                    title = "Автояркость на экране карты",
                    subtitle = "Временно повышать яркость экрана при открытии штрихкода.",
                    checked = settings.autoBrightness,
                    onCheckedChange = preferences::setAutoBrightness,
                )
            }
        }

        // Privacy and security.
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Приватность и защита", style = MaterialTheme.typography.titleMedium)
                ToggleRow(
                    title = "Запретить скриншоты",
                    subtitle = "Включает FLAG_SECURE и скрывает карты в списке недавних приложений.",
                    checked = settings.secureScreen,
                    onCheckedChange = preferences::setSecureScreen,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ToggleRow(
                    title = "Блокировка входа",
                    subtitle = if (deviceSecure) {
                        "Запрашивать биометрию или PIN устройства при запуске Koshelek."
                    } else {
                        "На устройстве не задан PIN, графический ключ или биометрия."
                    },
                    checked = settings.appLockEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && !AppLock.isDeviceSecure(context)) {
                            appLockNotice = "Сначала настройте блокировку экрана в системе Android."
                        } else {
                            appLockNotice = null
                            preferences.setAppLockEnabled(enabled)
                        }
                    },
                )
                appLockNotice?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        // Encrypted transfer.
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showTransfer = !showTransfer }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Резервная копия", style = MaterialTheme.typography.titleMedium)
                Icon(
                    imageVector = if (showTransfer) KoshelekIcons.ChevronDown else KoshelekIcons.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (showTransfer) WalletTransferCard(application.cardRepository, walletExport)

        // Browser links to official retailer cabinets (requires zero app permissions).
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Официальные кабинеты", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Открываются во внешнем браузере. Сессии и бонусы не импортируются в Koshelek.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = { showCabinets = !showCabinets }) {
                    Text(if (showCabinets) "Скрыть список" else "Открыть список (${cabinets.size})")
                }
                if (showCabinets) {
                    cabinets.forEach { brand ->
                        val url = brand.webCabinetUrl ?: return@forEach
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                                    }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(brand.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Icon(
                                KoshelekIcons.OpenExternal,
                                contentDescription = "Открыть ${brand.label}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        // About & help.
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Koshelek $versionName", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(
                    onClick = { showHelp = !showHelp },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(if (showHelp) "Скрыть справку" else "Справка")
                }
                if (showHelp) {
                    Text(
                        "Все карты, коды и заметки шифруются через Android Keystore (AES-256-GCM) и обрабатываются локально.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "Поддерживаются 11 форматов: QR Code, Code 128, EAN-13, EAN-8, UPC-A, Code 39, ITF, PDF417, Data Matrix, Aztec и Codabar.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "Системное резервное копирование отключено. Перед сменой или сбросом устройства сохраните зашифрованный архив v4 и пароль к нему.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "Импорт из скриншота и файлов .pkpass создаёт локальную карту. Динамические QR-коды магазинов могут устаревать.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
