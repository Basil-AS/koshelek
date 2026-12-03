package app.koshelek.wallet

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.koshelek.security.AndroidCardKeyProvider
import app.koshelek.security.CardKeyProvider
import app.koshelek.security.ManualCardCipher
import app.koshelek.security.WalletArchive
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
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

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

    @Test
    fun retailerIdentitySurvivesEditsRestartAndEncryptedArchive() = runBlocking {
        val created = repository.save(ManualCardDraft(
            name = "Карта для магазина", format = CardFormat.QR_CODE,
            value = "000123456", retailerId = RetailerBrand.MAGNIT.id,
        ))
        assertEquals("magnit", (repository.observeCards().first() as WalletCardsState.Ready).cards.single().retailerId)
        database.close()
        database = openDatabase()
        val reopened = ManualCardRepository(database, ManualCardCipher(AndroidCardKeyProvider()))
        assertEquals("magnit", (reopened.observeCards().first() as WalletCardsState.Ready).cards.single().retailerId)
        val edited = reopened.save(ManualCardDraft(
            id = created.id, name = "Переименованная карта", format = CardFormat.QR_CODE,
            value = "000123456", retailerId = RetailerBrand.MAGNIT.id,
        ))
        assertEquals("magnit", edited.retailerId)
        val password = "correct horse battery".toCharArray()
        val archive = reopened.exportArchive(password)
        val cards = WalletArchive.decrypt(archive, password)
        assertEquals("magnit", cards.single().retailerId)
        archive.fill(0)
        password.fill('\\u0000')
    }

    @Test
    fun migratesLegacyDatabaseWithoutDeletingOldCardRows() = runBlocking {
        val legacyName = "wallet-v1-${UUID.randomUUID()}.db"
        val payload = byteArrayOf(1, 2, 3, 4)
        val db = context.openOrCreateDatabase(legacyName, Context.MODE_PRIVATE, null)
        db.execSQL("CREATE TABLE IF NOT EXISTS manual_cards (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, encryptedPayload BLOB NOT NULL)")
        db.execSQL("INSERT INTO manual_cards (id, name, createdAt, updatedAt, encryptedPayload) VALUES (?, ?, ?, ?, ?)",
            arrayOf("legacy", "Карта", 1L, 2L, payload))
        db.version = 1
        db.close()
        val upgraded = Room.databaseBuilder(context, WalletDatabase::class.java, legacyName)
            .addMigrations(WalletDatabase.MIGRATION_1_2).build()
        try {
            val row = upgraded.manualCards().find("legacy")!!
            assertEquals("Карта", row.name)
            assertEquals(null, row.retailerId)
            assertTrue(row.encryptedPayload.contentEquals(payload))
        } finally {
            upgraded.close()
            context.deleteDatabase(legacyName)
        }
    }

    @Test
    fun encryptedArchiveTransfersExactCardsAcrossDeviceKeysAndSkipsExistingIds() = runBlocking {
        val source = repository.save(ManualCardDraft(name = "Archive card", format = CardFormat.QR_CODE, value = "Карта 0000123"))
        val password = "correct horse battery".toCharArray()
        val archive = repository.exportArchive(password)

        val targetName = "wallet-import-${UUID.randomUUID()}.db"
        val targetDatabase = Room.databaseBuilder(context, WalletDatabase::class.java, targetName)
            .addMigrations(WalletDatabase.MIGRATION_1_2).build()
        try {
            val targetCipher = ManualCardCipher(TestKeyProvider())
            val target = ManualCardRepository(targetDatabase, targetCipher)
            val imported = target.importArchive(archive, password)
            assertEquals(1, imported.imported)
            assertEquals(0, imported.skippedExisting)
            assertEquals(source, (target.observeCards().first() as WalletCardsState.Ready).cards.single())

            val repeated = target.importArchive(archive, password)
            assertEquals(0, repeated.imported)
            assertEquals(1, repeated.skippedExisting)
            assertEquals(source, (target.observeCards().first() as WalletCardsState.Ready).cards.single())

            target.save(ManualCardDraft(source.id, "Keep this edit", CardFormat.CODE_128, "different-code"))
            val afterExistingIdCollision = target.importArchive(archive, password)
            assertEquals(0, afterExistingIdCollision.imported)
            assertEquals(1, afterExistingIdCollision.skippedExisting)
            val kept = (target.observeCards().first() as WalletCardsState.Ready).cards.single()
            assertEquals("Keep this edit", kept.name)
            assertEquals("different-code", kept.value)
        } finally {
            targetDatabase.close()
            context.deleteDatabase(targetName)
            archive.fill(0)
            password.fill('\u0000')
        }
    }

    @Test
    fun invalidArchiveCardDoesNotPartiallyImport() = runBlocking {
        val archive = WalletArchive.encrypt(
            listOf(
                ManualCard(UUID.randomUUID().toString(), "Valid", CardFormat.QR_CODE, "ok", 1, 2),
                ManualCard(UUID.randomUUID().toString(), "Invalid", CardFormat.CODE_128, "кириллица", 1, 2),
            ),
            "correct horse battery".toCharArray(),
        )

        assertTrue(runCatching { repository.importArchive(archive, "correct horse battery".toCharArray()) }.isFailure)
        assertEquals(0, database.manualCards().count())
        archive.fill(0)
    }

    private class TestKeyProvider : CardKeyProvider {
        private val key: SecretKey = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")
        override fun existingKey(): SecretKey = key
        override fun createKey(): SecretKey = key
    }

    private fun openDatabase(): WalletDatabase = Room.databaseBuilder(context, WalletDatabase::class.java, databaseName)
        .addMigrations(WalletDatabase.MIGRATION_1_2).build()
}
