package app.koshelek.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.security.KeyStore
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EncryptedSessionStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val retailer = "test-${UUID.randomUUID()}"
    private val alias = "koshelek.session.$retailer.aes-gcm.v1"
    private val sessions = EncryptedSessionStore(context, retailer)
    private val preferences = context.getSharedPreferences("retailer_sessions", Context.MODE_PRIVATE)

    @After
    fun cleanup() {
        sessions.clear()
        keyStore().deleteEntry(alias)
    }

    @Test
    fun missingKeyDoesNotCreateReplacementOrDeleteCiphertext() {
        sessions.write("test-session")
        val encrypted = preferences.getString("$retailer.data", null)
        keyStore().deleteEntry(alias)

        assertNull(sessions.read())
        assertFalse(keyStore().containsAlias(alias))
        assertEquals(encrypted, preferences.getString("$retailer.data", null))
    }

    @Test
    fun sessionSurvivesStoreRecreationAndCanBeReplacedAfterNewLogin() {
        sessions.write("first-session")
        assertEquals("first-session", EncryptedSessionStore(context, retailer).read())
        keyStore().deleteEntry(alias)
        assertNull(sessions.read())
        sessions.write("new-login-session")
        assertEquals("new-login-session", EncryptedSessionStore(context, retailer).read())
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
}
