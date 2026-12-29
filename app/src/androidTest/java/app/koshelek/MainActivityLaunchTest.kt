package app.koshelek

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.koshelek.wallet.CardEditorViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class MainActivityLaunchTest {
    @Test
    fun localWalletStartsAndSurvivesActivityRecreationWithoutNetwork() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            scenario.recreate()
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
        }
    }

    @Test
    fun editorBarcodeSurvivesActivityRecreationInMemory() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var editor: CardEditorViewModel
            scenario.onActivity { activity ->
                editor = activity.cardEditor
                editor.barcode = "0001200456AbC"
            }
            scenario.recreate()
            scenario.onActivity { activity ->
                assertSame(editor, activity.cardEditor)
                assertEquals("0001200456AbC", activity.cardEditor.barcode)
            }
        }
    }

    @Test
    fun pendingExportRemainsWritableAfterActivityRecreation() {
        val expected = "synthetic encrypted archive".encodeToByteArray()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var destination: File
            scenario.onActivity { activity ->
                destination = File.createTempFile("wallet-export", ".kwallet", activity.cacheDir)
                activity.walletExport.prepare(expected.copyOf())
            }
            try {
                scenario.recreate()
                scenario.onActivity { activity ->
                    activity.walletExport.finish(activity.contentResolver, Uri.fromFile(destination))
                }
                awaitUi("The pending export was not written after recreation") {
                    destination.readBytes().contentEquals(expected)
                }
            } finally {
                destination.delete()
            }
        }
    }

    @Test
    fun bottomTabsExposeTheirNamesAndClickActionsTogether() {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        ActivityScenario.launch(MainActivity::class.java).use {
            awaitUi("Wallet tab is missing its accessible name") {
                automation.rootInActiveWindow?.findAccessibleNode { node ->
                    node.isSelected && node.contentDescription?.toString() == "Карты"
                } != null
            }
            awaitUi("Settings tab is missing its accessible name") {
                automation.rootInActiveWindow?.findAccessibleNode { node ->
                    node.isClickable && node.contentDescription?.toString() == "Настройки"
                } != null
            }
            val settingsTab = checkNotNull(automation.rootInActiveWindow?.findAccessibleNode { node ->
                node.isClickable && node.contentDescription?.toString() == "Настройки"
            })
            assertTrue(settingsTab.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            awaitUi("Named settings tab did not open settings") {
                automation.rootInActiveWindow?.findAccessibleNode { node ->
                    node.text?.toString() == "Настройки" && !node.isClickable
                } != null
            }
        }
    }

    @Test
    fun openCardShortcutIntentLaunchesCleanlyForMissingCard() {
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_CARD_ID, "nonexistent-card-id")
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
        }
    }

    private fun AccessibilityNodeInfo.findAccessibleNode(matches: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (isVisibleToUser && matches(this)) return this
        for (index in 0 until childCount) {
            getChild(index)?.findAccessibleNode(matches)?.let { return it }
        }
        return null
    }

    private fun awaitUi(message: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 8_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition()) return
            SystemClock.sleep(100)
        }
        assertTrue(message, condition())
    }
}
