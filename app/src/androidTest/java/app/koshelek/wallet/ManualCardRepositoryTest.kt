package app.koshelek.wallet

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.koshelek.security.AndroidCardKeyProvider
import app.koshelek.security.ManualCardCipher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ManualCardRepositoryTest {
    private lateinit var database: WalletDatabase
    private lateinit var repository: ManualCardRepository
    private lateinit var context: Context
    private lateinit var databaseName: String

    @Before
    fun createDatabase() {
        context = ApplicationProvider.getApplicationContext()
        databaseName = "wallet-test-${UUID.randomUUID()}.db"
        database = openDatabase()
        repository = ManualCardRepository(database, ManualCardCipher(AndroidCardKeyProvider()))
    }

    @After
    fun closeDatabase() {
        database.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun cardSurvivesDatabaseCloseAndReopenAndSupportsCrudWithoutPlaintextPayload() = runBlocking {
        val original = "0001200456AbC"
        val created = repository.save(ManualCardDraft(name = "Market", format = CardFormat.CODE_128, value = original))
        val row = database.manualCards().find(created.id)!!

        assertFalse(row.encryptedPayload.toString(Charsets.ISO_8859_1).contains(original))
        database.close()
        database = openDatabase()
        val reopened = ManualCardRepository(database, ManualCardCipher(AndroidCardKeyProvider()))
        val readBack = (reopened.observeCards().first() as WalletCardsState.Ready).cards.single()
        assertEquals(original, readBack.value)
        assertEquals(CardFormat.CODE_128, readBack.format)
        assertEquals("Market", readBack.name)

        reopened.save(ManualCardDraft(created.id, "Updated", CardFormat.QR_CODE, original))
        val edited = (reopened.observeCards().first() as WalletCardsState.Ready).cards.single()
        assertEquals("Updated", edited.name)
        assertEquals(CardFormat.QR_CODE, edited.format)
        assertEquals(original, edited.value)

        reopened.delete(created.id)
        assertEquals(emptyList<ManualCard>(), (reopened.observeCards().first() as WalletCardsState.Ready).cards)
    }

    @Test
    fun editDoesNotChangeOriginalCreationTime() = runBlocking {
        var time = 10L
        val timed = ManualCardRepository(database, ManualCardCipher(AndroidCardKeyProvider())) { time }
        val created = timed.save(ManualCardDraft(name = "Card", format = CardFormat.UPC_A, value = "036000291452"))
        time = 20L
        val edited = timed.save(ManualCardDraft(created.id, "Card 2", CardFormat.UPC_A, "036000291452"))

        assertEquals(10L, edited.createdAt)
        assertNotEquals(edited.createdAt, edited.updatedAt)
    }

    @Test
    fun preservesWhitespaceOnlyQrPayloadExactly() = runBlocking {
        val payload = " \t\n"
        val created = repository.save(ManualCardDraft(name = "Whitespace QR", format = CardFormat.QR_CODE, value = payload))
        val restored = (repository.observeCards().first() as WalletCardsState.Ready).cards.single()

        assertEquals(created.id, restored.id)
        assertEquals(payload, restored.value)
    }

    @Test
    fun invalidBarcodeDoesNotCreateACardOrOverwriteAnExistingOne() = runBlocking {
        val rejectedCreate = runCatching {
            repository.save(ManualCardDraft(name = "Invalid UPC", format = CardFormat.UPC_A, value = "0012"))
        }
        assertTrue(rejectedCreate.exceptionOrNull() is IllegalArgumentException)
        assertEquals(0, database.manualCards().count())

        val created = repository.save(ManualCardDraft(name = "Valid", format = CardFormat.CODE_128, value = "000123"))
        val rejectedEdit = runCatching {
            repository.save(ManualCardDraft(created.id, "Invalid EAN", CardFormat.EAN_13, "4006381333932"))
        }
        assertTrue(rejectedEdit.exceptionOrNull() is IllegalArgumentException)
        val restored = (repository.observeCards().first() as WalletCardsState.Ready).cards.single()
        assertEquals(created, restored)
    }

    private fun openDatabase(): WalletDatabase = Room.databaseBuilder(context, WalletDatabase::class.java, databaseName).build()
}
