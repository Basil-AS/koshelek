package app.koshelek.settings

import android.content.Context
import androidx.core.content.edit
import app.koshelek.wallet.CardSortOrder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) {
    SYSTEM("Системная"),
    LIGHT("Светлая"),
    DARK("Тёмная"),
}

enum class WalletLayout(val label: String) {
    GRID("Плитка"),
    LIST("Список"),
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val walletLayout: WalletLayout = WalletLayout.GRID,
    val sortOrder: CardSortOrder = CardSortOrder.FAVORITES_AND_NAME,
    val autoBrightness: Boolean = true,
    val secureScreen: Boolean = false,
    val appLockEnabled: Boolean = false,
)

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("koshelek_settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(readSettings())
    val settings: StateFlow<AppSettings> = state.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit { putString(KEY_THEME_MODE, mode.name) }
        state.value = state.value.copy(themeMode = mode)
    }

    fun setWalletLayout(layout: WalletLayout) {
        prefs.edit { putString(KEY_WALLET_LAYOUT, layout.name) }
        state.value = state.value.copy(walletLayout = layout)
    }

    fun setSortOrder(order: CardSortOrder) {
        prefs.edit { putString(KEY_SORT_ORDER, order.name) }
        state.value = state.value.copy(sortOrder = order)
    }

    fun setAutoBrightness(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_BRIGHTNESS, enabled) }
        state.value = state.value.copy(autoBrightness = enabled)
    }

    fun setSecureScreen(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SECURE_SCREEN, enabled) }
        state.value = state.value.copy(secureScreen = enabled)
    }

    fun setAppLockEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_APP_LOCK, enabled) }
        state.value = state.value.copy(appLockEnabled = enabled)
    }

    private fun readSettings(): AppSettings = AppSettings(
        themeMode = enumOrDefault(prefs.getString(KEY_THEME_MODE, null), ThemeMode.SYSTEM),
        walletLayout = enumOrDefault(prefs.getString(KEY_WALLET_LAYOUT, null), WalletLayout.GRID),
        sortOrder = enumOrDefault(prefs.getString(KEY_SORT_ORDER, null), CardSortOrder.FAVORITES_AND_NAME),
        autoBrightness = prefs.getBoolean(KEY_AUTO_BRIGHTNESS, true),
        secureScreen = prefs.getBoolean(KEY_SECURE_SCREEN, false),
        appLockEnabled = prefs.getBoolean(KEY_APP_LOCK, false),
    )

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, fallback: T): T =
        raw?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: fallback

    private companion object {
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_WALLET_LAYOUT = "wallet_layout"
        const val KEY_SORT_ORDER = "sort_order"
        const val KEY_AUTO_BRIGHTNESS = "auto_brightness"
        const val KEY_SECURE_SCREEN = "secure_screen"
        const val KEY_APP_LOCK = "app_lock_enabled"
    }
}
