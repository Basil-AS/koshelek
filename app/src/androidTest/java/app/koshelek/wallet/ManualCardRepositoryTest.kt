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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ManualCardRepositoryTest {
    private lateinit var database: WalletDatabase
    private lateinit var repository: ManualCardRepository

    @Before
    fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, WalletDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ManualCardRepository(database, ManualCardCipher(AndroidCardKeyProvider()))
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun cardSurvivesRepositoryRecreationAndSupportsCrudWithoutPlaintextPayload() = runBlocking {
        val original = "0001200456AbC"
        val created = repository.save(ManualCardDraft(name = "Market", format = CardFormat.CODE_128, value = original))
        val row = database.manualCards().find(created.id)!!

        assertFalse(row.encryptedPayload.toString(Charsets.ISO_8859_1).contains(original))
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
        val created = timed.save(ManualCardDraft(name = "Card", format = CardFormat.UPC_A, value = "0012"))
        time = 20L
        val edited = timed.save(ManualCardDraft(created.id, "Card 2", CardFormat.UPC_A, "0012"))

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
}
