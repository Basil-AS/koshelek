package app.koshelek

import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.koshelek.wallet.CardEditorViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityLaunchTest {
    @Test
    fun localWalletStartsAndSurvivesActivityRecreationWithoutRetailerLogin() {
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
    fun settingsCanOpenAfterAnUnsuccessfulBrowserLogin() {
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_X5_RESULT, "Тест: вход отменён")
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
        }
    }
}
