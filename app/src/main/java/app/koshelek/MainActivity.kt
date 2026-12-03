package app.koshelek

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import app.koshelek.design.KoshelekTheme
import app.koshelek.settings.SettingsScreen
import app.koshelek.wallet.CardDetailsScreen
import app.koshelek.wallet.CardEditorScreen
import app.koshelek.wallet.CardLoadStateScreen
import app.koshelek.wallet.CardEditorViewModel
import app.koshelek.wallet.ManualCardRepository
import app.koshelek.wallet.WalletCardsState
import app.koshelek.wallet.WalletExportViewModel
import app.koshelek.wallet.WalletScreen

class MainActivity : ComponentActivity() {
    internal val cardEditor by lazy { ViewModelProvider(this)[CardEditorViewModel::class.java] }
    internal val walletExport by lazy { ViewModelProvider(this)[WalletExportViewModel::class.java] }
    private var x5Result by mutableStateOf<String?>(null)
    private var x5ResultGeneration by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        x5Result = intent.getStringExtra(EXTRA_X5_RESULT)
        x5ResultGeneration = if (x5Result == null) 0 else 1
        enableEdgeToEdge()
        val app = application as KoshelekApplication
        setContent {
            KoshelekTheme {
                KoshelekApp(app.cardRepository, app, cardEditor, walletExport, x5Result, x5ResultGeneration)
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        x5Result = intent.getStringExtra(EXTRA_X5_RESULT)
        x5ResultGeneration++
    }

    companion object {
        const val EXTRA_X5_RESULT = "x5_result"
    }
}

private enum class Destination(val label: String) {
    Wallet("Карты"),
    Settings("Настройки"),
}

@Composable
private fun KoshelekApp(
    repository: ManualCardRepository,
    application: KoshelekApplication,
    cardEditor: CardEditorViewModel,
    walletExport: WalletExportViewModel,
    x5Result: String?,
    x5ResultGeneration: Int,
) {
    var destination by rememberSaveable { mutableStateOf(Destination.Wallet) }
    var route by rememberSaveable { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    val cardsFlow = remember(repository, reload) { repository.observeCards() }
    val cardsState by cardsFlow.collectAsState(initial = WalletCardsState.Loading)
    val cards = (cardsState as? WalletCardsState.Ready)?.cards.orEmpty()

    fun navigateTo(nextRoute: String?) {
        cardEditor.clear()
        route = nextRoute
    }

    androidx.compose.runtime.LaunchedEffect(x5ResultGeneration) {
        if (x5Result != null) {
            navigateTo(null)
            destination = Destination.Settings
        }
    }

    BackHandler(enabled = route != null) { navigateTo(null) }

    Scaffold(
        bottomBar = {
            if (route == null) {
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
                            colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer),
                            icon = {
                                Text(
                                    if (item == Destination.Wallet) "▤" else "⚙",
                                    modifier = Modifier.clearAndSetSemantics {},
                                    fontSize = 20.sp,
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
        when {
            route == "add" -> CardEditorScreen(
                initial = null,
                editor = cardEditor,
                modifier = Modifier.padding(padding),
                onCancel = { navigateTo(null) },
                onSave = { draft ->
                    repository.save(draft)
                    navigateTo(null)
                },
            )

            route?.startsWith("edit:") == true -> {
                val card = cards.firstOrNull { it.id == route?.removePrefix("edit:") }
                if (card == null) CardLoadStateScreen(cardsState, Modifier.padding(padding), { navigateTo(null) }, { reload++ })
                else CardEditorScreen(
                    initial = card,
                    editor = cardEditor,
                    modifier = Modifier.padding(padding),
                    onCancel = { navigateTo("card:${card.id}") },
                    onSave = { draft ->
                        repository.save(draft)
                        navigateTo("card:${card.id}")
                    },
                )
            }

            route?.startsWith("card:") == true -> {
                val card = cards.firstOrNull { it.id == route?.removePrefix("card:") }
                if (card == null) CardLoadStateScreen(cardsState, Modifier.padding(padding), { navigateTo(null) }, { reload++ })
                else CardDetailsScreen(
                    card = card,
                    modifier = Modifier.padding(padding),
                    onBack = { navigateTo(null) },
                    onSetFavorite = { favorite -> repository.setFavorite(card.id, favorite) },
                    onEdit = { navigateTo("edit:${card.id}") },
                    onDelete = {
                        repository.delete(card.id)
                        navigateTo(null)
                    },
                )
            }

            destination == Destination.Wallet -> WalletScreen(
                state = cardsState,
                cards = cards,
                modifier = Modifier.padding(padding),
                onAdd = { navigateTo("add") },
                onOpen = { route = "card:${it.id}" },
                onRetry = { reload++ },
            )

            else -> SettingsScreen(application, x5Result, walletExport, modifier = Modifier.padding(padding))
        }
    }
}
