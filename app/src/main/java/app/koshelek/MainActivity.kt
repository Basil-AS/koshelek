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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.sp
import app.koshelek.design.KoshelekTheme
import app.koshelek.settings.SettingsScreen
import app.koshelek.wallet.CardDetailsScreen
import app.koshelek.wallet.CardEditorScreen
import app.koshelek.wallet.CardLoadStateScreen
import app.koshelek.wallet.ManualCardRepository
import app.koshelek.wallet.WalletCardsState
import app.koshelek.wallet.WalletScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var x5Result by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        x5Result = intent.getStringExtra(EXTRA_X5_RESULT)
        enableEdgeToEdge()
        val repository = (application as KoshelekApplication).cardRepository
        val vkusVillRepository = (application as KoshelekApplication).vkusVillRepository
        val magnitRepository = (application as KoshelekApplication).magnitIdRepository
        val x5Repository = (application as KoshelekApplication).x5IdRepository
        val lentaRepository = (application as KoshelekApplication).lentaRepository
        setContent { KoshelekTheme { KoshelekApp(repository, vkusVillRepository, magnitRepository, x5Repository, lentaRepository, x5Result) } }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        x5Result = intent.getStringExtra(EXTRA_X5_RESULT)
    }

    companion object {
        const val EXTRA_OPEN_SETTINGS = "open_settings"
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
    vkusVillRepository: app.koshelek.retail.VkusVillRepository,
    magnitRepository: app.koshelek.retail.MagnitIdRepository,
    x5Repository: app.koshelek.retail.X5IdRepository,
    lentaRepository: app.koshelek.retail.LentaRepository,
    x5Result: String?,
) {
    var destination by rememberSaveable { mutableStateOf(Destination.Wallet) }
    var route by rememberSaveable { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    val cardsFlow = remember(repository, reload) { repository.observeCards() }
    val cardsState by cardsFlow.collectAsState(initial = WalletCardsState.Loading)
    val cards = (cardsState as? WalletCardsState.Ready)?.cards.orEmpty()

    androidx.compose.runtime.LaunchedEffect(x5Result) {
        if (x5Result != null) destination = Destination.Settings
    }

    BackHandler(enabled = route != null) { route = null }

    Scaffold(
        bottomBar = {
            if (route == null) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    Destination.entries.forEach { item ->
                        NavigationBarItem(
                            selected = destination == item,
                            onClick = { destination = item },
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
                modifier = Modifier.padding(padding),
                onCancel = { route = null },
                onSave = { draft ->
                    repository.save(draft)
                    route = null
                },
            )

            route?.startsWith("edit:") == true -> {
                val card = cards.firstOrNull { it.id == route?.removePrefix("edit:") }
                if (card == null) CardLoadStateScreen(cardsState, Modifier.padding(padding), { route = null }, { reload++ })
                else CardEditorScreen(
                    initial = card,
                    modifier = Modifier.padding(padding),
                    onCancel = { route = "card:${card.id}" },
                    onSave = { draft ->
                        repository.save(draft)
                        route = "card:${card.id}"
                    },
                )
            }

            route?.startsWith("card:") == true -> {
                val card = cards.firstOrNull { it.id == route?.removePrefix("card:") }
                if (card == null) CardLoadStateScreen(cardsState, Modifier.padding(padding), { route = null }, { reload++ })
                else CardDetailsScreen(
                    card = card,
                    modifier = Modifier.padding(padding),
                    onBack = { route = null },
                    onEdit = { route = "edit:${card.id}" },
                    onDelete = {
                        repository.delete(card.id)
                        route = null
                    },
                )
            }

            destination == Destination.Wallet -> WalletScreen(
                state = cardsState,
                cards = cards,
                modifier = Modifier.padding(padding),
                onAdd = { route = "add" },
                onOpen = { route = "card:${it.id}" },
                onRetry = { reload++ },
            )

            else -> SettingsScreen(vkusVillRepository, magnitRepository, x5Repository, lentaRepository, x5Result, modifier = Modifier.padding(padding))
        }
    }
}
