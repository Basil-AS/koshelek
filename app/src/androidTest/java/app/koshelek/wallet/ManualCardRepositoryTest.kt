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
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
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
        password.fill('\u0000')
    }

    @Test
    fun favoriteMovesCardFirstAndSurvivesEditsAndReopen() = runBlocking {
        val first = repository.save(ManualCardDraft(name = "Alpha", format = CardFormat.QR_CODE, value = "000123"))
        val chosen = repository.save(ManualCardDraft(name = "Zulu", format = CardFormat.CODE_128, value = "000456"))
        val encryptedBefore = database.manualCards().find(chosen.id)!!.encryptedPayload
        repository.setFavorite(chosen.id, true)
        val marked = (repository.observeCards().first() as WalletCardsState.Ready).cards
        assertEquals(listOf(chosen.id, first.id), marked.map(ManualCard::id))
        assertEquals(chosen.copy(favorite = true), marked.first())
        assertTrue(encryptedBefore.contentEquals(database.manualCards().find(chosen.id)!!.encryptedPayload))

        repository.save(ManualCardDraft(chosen.id, "Zulu renamed", chosen.format, chosen.value))
        database.close()
        database = openDatabase()
        val reopened = ManualCardRepository(database, ManualCardCipher(AndroidCardKeyProvider()))
        val restored = (reopened.observeCards().first() as WalletCardsState.Ready).cards.first()
        assertTrue(restored.favorite)
        assertEquals("Zulu renamed", restored.name)
        assertEquals("000456", restored.value)
        reopened.setFavorite(chosen.id, false)
        val normalOrder = (reopened.observeCards().first() as WalletCardsState.Ready).cards
        assertEquals(listOf(first.id, chosen.id), normalOrder.map(ManualCard::id))
        assertFalse(normalOrder.last().favorite)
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
            .addMigrations(WalletDatabase.MIGRATION_1_2, WalletDatabase.MIGRATION_2_3).build()
        try {
            val row = upgraded.manualCards().find("legacy")!!
            assertEquals("Карта", row.name)
            assertEquals(null, row.retailerId)
            assertFalse(row.favorite)
            assertTrue(row.encryptedPayload.contentEquals(payload))
        } finally {
            upgraded.close()
            context.deleteDatabase(legacyName)
        }
    }

    @Test
    fun encryptedArchiveTransfersExactCardsAcrossDeviceKeysAndSkipsExistingIds() = runBlocking {
        val source = repository.save(ManualCardDraft(name = "Archive card", format = CardFormat.QR_CODE, value = "Карта 0000123")).copy(favorite = true)
        repository.setFavorite(source.id, true)
        val password = "correct horse battery".toCharArray()
        val archive = repository.exportArchive(password)

        val targetName = "wallet-import-${UUID.randomUUID()}.db"
        val targetDatabase = Room.databaseBuilder(context, WalletDatabase::class.java, targetName)
            .addMigrations(WalletDatabase.MIGRATION_1_2, WalletDatabase.MIGRATION_2_3).build()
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
            target.setFavorite(source.id, false)
            val afterExistingIdCollision = target.importArchive(archive, password)
            assertEquals(0, afterExistingIdCollision.imported)
            assertEquals(1, afterExistingIdCollision.skippedExisting)
            val kept = (target.observeCards().first() as WalletCardsState.Ready).cards.single()
            assertEquals("Keep this edit", kept.name)
            assertEquals("different-code", kept.value)
            assertFalse(kept.favorite)
        } finally {
            targetDatabase.close()
            context.deleteDatabase(targetName)
            archive.fill(0)
            password.fill('\u0000')
        }
    }

    @Test
    fun legacyV1AndV2EncryptedArchivesStillImport() {
        assertLegacyArchive(1, null)
        assertLegacyArchive(2, RetailerBrand.MAGNIT.id)
    }

    private fun assertLegacyArchive(version: Int, retailerId: String?) {
        val password = "correct horse battery".toCharArray()
        val salt = ByteArray(16) { (it + 1).toByte() }
        val iv = ByteArray(12) { (it + 20).toByte() }
        val header = ByteBuffer.allocate(44)
            .put("KOSHWLT1".toByteArray(Charsets.US_ASCII))
            .putInt(version).putInt(210_000).put(salt).put(iv).array()
        val plaintext = ByteArrayOutputStream().also { raw ->
            DataOutputStream(raw).use { output ->
                fun field(value: String) {
                    val bytes = value.toByteArray(Charsets.UTF_8)
                    output.writeInt(bytes.size)
                    output.write(bytes)
                }
                output.writeInt(1)
                field("legacy-id")
                field("Моя старая карта")
                field("QR_CODE")
                field("000123")
                output.writeLong(11)
                output.writeLong(12)
                if (version >= 2) field(retailerId.orEmpty())
            }
        }.toByteArray()
        val spec = PBEKeySpec(password, salt, 210_000, 256)
        val secret = try {
            SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
        } finally { spec.clearPassword() }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secret, GCMParameterSpec(128, iv))
        cipher.updateAAD(header)
        val legacyArchive = header + cipher.doFinal(plaintext)
        try {
            val card = WalletArchive.decrypt(legacyArchive, password).single()
            assertEquals("legacy-id", card.id)
            assertEquals("000123", card.value)
            assertEquals(retailerId, card.retailerId)
            assertFalse(card.favorite)
        } finally {
            legacyArchive.fill(0)
            plaintext.fill(0)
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
        .addMigrations(WalletDatabase.MIGRATION_1_2, WalletDatabase.MIGRATION_2_3).build()
}
