package app.koshelek.wallet

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.koshelek.MainActivity
import app.koshelek.design.KoshelekTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FullscreenCardCodeTest {
    @Test
    fun landscapeWithLargeTextKeepsCodeAndCloseActionVisible() {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val card = ManualCard(name = "Тестовая карта", format = CardFormat.QR_CODE, value = "KOSHELEK-R1-000123", createdAt = 0, updatedAt = 0)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            awaitCondition("Activity did not rotate") {
                var landscape = false
                scenario.onActivity { landscape = it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
                landscape
            }
            val open = mutableStateOf(true)
            scenario.onActivity {
                it.setContent {
                    val density = LocalDensity.current.density
                    CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                        KoshelekTheme {
                            if (open.value) FullscreenCardCode(card) { open.value = false }
                        }
                    }
                }
            }
            awaitCondition("Barcode is not visible") {
                automation.rootInActiveWindow?.findVisibleNode("Штрихкод карты") != null
            }
            awaitCondition("Close button is not visible") {
                automation.rootInActiveWindow?.findVisibleNode("Закрыть") != null
            }
            val label = checkNotNull(automation.rootInActiveWindow?.findVisibleNode("Закрыть"))
            val button = generateSequence(label) { it.parent }.firstOrNull { it.isClickable }
            assertTrue("Close button has no click action", button?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
            awaitCondition("Close action did not dismiss the code") { !open.value }
        }
    }

    private fun AccessibilityNodeInfo.findVisibleNode(label: String): AccessibilityNodeInfo? {
        if (isVisibleToUser && (text?.toString() == label || contentDescription?.toString() == label)) {
            return this
        }
        for (index in 0 until childCount) {
            getChild(index)?.findVisibleNode(label)?.let { return it }
        }
        return null
    }

    private fun awaitCondition(message: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 8_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition()) return
            SystemClock.sleep(100)
        }
        assertTrue(message, condition())
    }
}
