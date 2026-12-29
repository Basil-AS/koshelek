package app.koshelek

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import app.koshelek.design.KoshelekIcons
import app.koshelek.design.KoshelekTheme
import app.koshelek.security.AppLock
import app.koshelek.settings.AppPreferences
import app.koshelek.settings.SettingsScreen
import app.koshelek.settings.ThemeMode
import app.koshelek.wallet.CardDetailsScreen
import app.koshelek.wallet.CardEditorScreen
import app.koshelek.wallet.CardEditorViewModel
import app.koshelek.wallet.CardLoadStateScreen
import app.koshelek.wallet.ManualCardDraft
import app.koshelek.wallet.ManualCardRepository
import app.koshelek.wallet.RetailerBrand
import app.koshelek.wallet.WalletCardsState
import app.koshelek.wallet.WalletExportViewModel
import app.koshelek.wallet.WalletScreen
import app.koshelek.wallet.WalletShortcuts
import app.koshelek.wallet.readBarcodeFromImage
import app.koshelek.wallet.readPkPassFromUri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    internal val cardEditor by lazy { ViewModelProvider(this)[CardEditorViewModel::class.java] }
    internal val walletExport by lazy { ViewModelProvider(this)[WalletExportViewModel::class.java] }

    private var openCardId by mutableStateOf<String?>(null)
    private var openCardGeneration by mutableIntStateOf(0)
    private var importGeneration by mutableIntStateOf(0)
    private var importError by mutableStateOf<String?>(null)
    private var unlocked by mutableStateOf(false)
    private var lockSignal: CancellationSignal? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as KoshelekApplication
        unlocked = !app.appPreferences.settings.value.appLockEnabled || !AppLock.isDeviceSecure(this)
        handleIncomingIntent(intent)

        setContent {
            val settings by app.appPreferences.settings.collectAsState()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            val view = LocalView.current
            DisposableEffect(settings.secureScreen) {
                if (settings.secureScreen) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                onDispose {}
            }
            DisposableEffect(darkTheme, view) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
                onDispose {}
            }

            KoshelekTheme(darkTheme = darkTheme) {
                val lockRequired = settings.appLockEnabled && AppLock.isDeviceSecure(this) && !unlocked
                if (lockRequired) {
                    AppLockScreen(
                        onUnlockClick = { triggerAppLock() },
                    )
                    LaunchedEffect(Unit) { triggerAppLock() }
                } else {
                    KoshelekApp(
                        repository = app.cardRepository,
                        application = app,
                        preferences = app.appPreferences,
                        cardEditor = cardEditor,
                        walletExport = walletExport,
                        openCardId = openCardId,
                        openCardGeneration = openCardGeneration,
                        importGeneration = importGeneration,
                        importError = importError,
                        onClearImportError = { importError = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onDestroy() {
        lockSignal?.cancel()
        lockSignal = null
        super.onDestroy()
    }

    private fun triggerAppLock() {
        lockSignal?.cancel()
        lockSignal = AppLock.authenticate(
            activity = this,
            onSuccess = { unlocked = true },
            onError = { /* Keep lock screen visible with manual retry button. */ },
        )
    }

    private fun handleIncomingIntent(intent: Intent?) {
        intent ?: return
        val cardShortcutId = intent.getStringExtra(EXTRA_OPEN_CARD_ID)
        if (!cardShortcutId.isNullOrBlank()) {
            openCardId = cardShortcutId
            openCardGeneration++
            return
        }

        when (intent.action) {
            Intent.ACTION_SEND -> {
                val type = intent.type.orEmpty()
                if (type.startsWith("image/")) {
                    val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    if (uri != null) {
                        importSharedImage(uri)
                        intent.action = Intent.ACTION_MAIN
                    }
                }
            }

            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return
                if (intent.type == PKPASS_MIME || uri.lastPathSegment.orEmpty().endsWith(".pkpass", ignoreCase = true)) {
                    importPkPass(uri)
                    intent.action = Intent.ACTION_MAIN
                    intent.data = null
                }
            }
        }
    }

    private fun importSharedImage(uri: Uri) {
        lifecycleScope.launch {
            try {
                val decoded = readBarcodeFromImage(applicationContext, uri)
                cardEditor.pendingImportDraft = ManualCardDraft(
                    name = "",
                    format = decoded.format,
                    value = decoded.value,
                    retailerId = RetailerBrand.OTHER.id,
                )
                importError = null
                importGeneration++
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                importError = error.message ?: "Не удалось распознать код на изображении"
            }
        }
    }

    private fun importPkPass(uri: Uri) {
        lifecycleScope.launch {
            try {
                val parsed = readPkPassFromUri(applicationContext, uri)
                cardEditor.pendingImportDraft = parsed.draft
                importError = null
                importGeneration++
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                importError = error.message ?: "Не удалось открыть файл .pkpass"
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_CARD_ID = "open_card_id"
        private const val PKPASS_MIME = "application/vnd.apple.pkpass"
    }
}

private enum class Destination(val label: String) {
    Wallet("Карты"),
    Settings("Настройки"),
}

private sealed interface AppRoute {
    data object Root : AppRoute
    data class Add(val scanner: Boolean = false, val importPicker: Boolean = false) : AppRoute
    data class Card(val id: String) : AppRoute
    data class Edit(val id: String) : AppRoute
}

@Composable
private fun AppLockScreen(onUnlockClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Icon(
            imageVector = KoshelekIcons.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp),
        )
        Text("Koshelek заблокирован", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(
            "Подтвердите личность, чтобы открыть сохранённые карты.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onUnlockClick) { Text("Разблокировать") }
    }
}

@Composable
private fun KoshelekApp(
    repository: ManualCardRepository,
    application: KoshelekApplication,
    preferences: AppPreferences,
    cardEditor: CardEditorViewModel,
    walletExport: WalletExportViewModel,
    openCardId: String?,
    openCardGeneration: Int,
    importGeneration: Int,
    importError: String?,
    onClearImportError: () -> Unit,
) {
    var destination by rememberSaveable { mutableStateOf(Destination.Wallet) }
    var routeKey by rememberSaveable { mutableStateOf("root") }
    var reload by remember { mutableIntStateOf(0) }
    val settings by preferences.settings.collectAsState()
    val cardsFlow = remember(repository, reload) { repository.observeCards() }
    val cardsState by cardsFlow.collectAsState(initial = WalletCardsState.Loading)
    val cards = (cardsState as? WalletCardsState.Ready)?.cards.orEmpty()
    val route = remember(routeKey) { decodeRoute(routeKey) }

    fun navigateTo(next: AppRoute, clearEditor: Boolean = true) {
        if (clearEditor) cardEditor.clear()
        routeKey = encodeRoute(next)
    }

    LaunchedEffect(cards) {
        WalletShortcuts.update(application, cards)
    }

    LaunchedEffect(openCardGeneration) {
        if (!openCardId.isNullOrBlank()) {
            destination = Destination.Wallet
            navigateTo(AppRoute.Card(openCardId))
        }
    }

    LaunchedEffect(importGeneration) {
        if (importGeneration > 0 && cardEditor.pendingImportDraft != null) {
            destination = Destination.Wallet
            navigateTo(AppRoute.Add(), clearEditor = false)
        }
    }

    BackHandler(enabled = route !is AppRoute.Root) {
        when (route) {
            is AppRoute.Edit -> navigateTo(AppRoute.Card(route.id))
            is AppRoute.Card, is AppRoute.Add -> navigateTo(AppRoute.Root)
            AppRoute.Root -> Unit
        }
    }

    Scaffold(
        bottomBar = {
            if (route is AppRoute.Root) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    Destination.entries.forEach { item ->
                        val isSelected = destination == item
                        val selectTab = { destination = item }
                        NavigationBarItem(
                            selected = isSelected,
                            modifier = Modifier.clearAndSetSemantics {
                                contentDescription = item.label
                                role = Role.Tab
                                selected = isSelected
                                onClick {
                                    selectTab()
                                    true
                                }
                            },
                            onClick = selectTab,
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                            icon = {
                                Icon(
                                    imageVector = if (item == Destination.Wallet) KoshelekIcons.Wallet else KoshelekIcons.Settings,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clearAndSetSemantics {},
                                )
                            },
                            label = { Text(item.label) },
                        )
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        when (route) {
            is AppRoute.Add -> CardEditorScreen(
                initial = null,
                editor = cardEditor,
                startWithScanner = route.scanner,
                startWithImportPicker = route.importPicker,
                modifier = Modifier.padding(padding),
                onCancel = { navigateTo(AppRoute.Root) },
                onSave = { draft ->
                    val saved = repository.save(draft)
                    navigateTo(AppRoute.Card(saved.id))
                },
            )

            is AppRoute.Edit -> {
                val card = cards.firstOrNull { it.id == route.id }
                if (card == null) {
                    CardLoadStateScreen(cardsState, Modifier.padding(padding), { navigateTo(AppRoute.Root) }, { reload++ })
                } else {
                    CardEditorScreen(
                        initial = card,
                        editor = cardEditor,
                        modifier = Modifier.padding(padding),
                        onCancel = { navigateTo(AppRoute.Card(card.id)) },
                        onSave = { draft ->
                            repository.save(draft)
                            navigateTo(AppRoute.Card(card.id))
                        },
                    )
                }
            }

            is AppRoute.Card -> {
                val card = cards.firstOrNull { it.id == route.id }
                if (card == null) {
                    CardLoadStateScreen(cardsState, Modifier.padding(padding), { navigateTo(AppRoute.Root) }, { reload++ })
                } else {
                    CardDetailsScreen(
                        card = card,
                        autoBrightness = settings.autoBrightness,
                        modifier = Modifier.padding(padding),
                        onBack = { navigateTo(AppRoute.Root) },
                        onOpened = {
                            WalletShortcuts.reportCardOpened(application, card.id)
                            repository.recordUsage(card.id)
                        },
                        onSetFavorite = { favorite -> repository.setFavorite(card.id, favorite) },
                        onEdit = { navigateTo(AppRoute.Edit(card.id)) },
                        onDelete = {
                            repository.delete(card.id)
                            navigateTo(AppRoute.Root)
                        },
                    )
                }
            }

            AppRoute.Root -> if (destination == Destination.Wallet) {
                WalletScreen(
                    state = cardsState,
                    cards = cards,
                    layout = settings.walletLayout,
                    sortOrder = settings.sortOrder,
                    modifier = Modifier.padding(padding),
                    onChangeLayout = preferences::setWalletLayout,
                    onChangeSortOrder = preferences::setSortOrder,
                    onAdd = { navigateTo(AppRoute.Add()) },
                    onAddWithScanner = { navigateTo(AppRoute.Add(scanner = true)) },
                    onAddFromImport = { navigateTo(AppRoute.Add(importPicker = true)) },
                    onOpen = { navigateTo(AppRoute.Card(it.id), clearEditor = false) },
                    onDeleteUnreadable = { repository.delete(it) },
                    onRetry = { reload++ },
                )
            } else {
                SettingsScreen(
                    application = application,
                    settings = settings,
                    preferences = preferences,
                    walletExport = walletExport,
                    modifier = Modifier.padding(padding),
                )
            }
        }
    }

    importError?.let { msg ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onClearImportError,
            title = { Text("Не удалось импортировать") },
            text = { Text(msg) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = onClearImportError) { Text("Понятно") }
            },
        )
    }
}

private fun encodeRoute(route: AppRoute): String = when (route) {
    AppRoute.Root -> "root"
    is AppRoute.Add -> when {
        route.scanner -> "add:scan"
        route.importPicker -> "add:import"
        else -> "add"
    }
    is AppRoute.Card -> "card:${route.id}"
    is AppRoute.Edit -> "edit:${route.id}"
}

private fun decodeRoute(encoded: String): AppRoute = when {
    encoded == "add" -> AppRoute.Add()
    encoded == "add:scan" -> AppRoute.Add(scanner = true)
    encoded == "add:import" -> AppRoute.Add(importPicker = true)
    encoded.startsWith("card:") -> AppRoute.Card(encoded.removePrefix("card:"))
    encoded.startsWith("edit:") -> AppRoute.Edit(encoded.removePrefix("edit:"))
    else -> AppRoute.Root
}
