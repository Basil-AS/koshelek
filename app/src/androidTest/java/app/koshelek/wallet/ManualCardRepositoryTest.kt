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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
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
        val secretNote = "ПИН 9021"
        val created = repository.save(
            ManualCardDraft(
                name = "Market",
                format = CardFormat.CODE_128,
                value = original,
                note = secretNote,
                colorArgb = 0xFF005C3B,
            ),
        )
        val row = database.manualCards().find(created.id)!!

        val rawCipher = row.encryptedPayload.toString(Charsets.ISO_8859_1)
        assertFalse(rawCipher.contains(original))
        assertFalse(rawCipher.contains(secretNote))
        database.close()
        database = openDatabase()
        val reopened = ManualCardRepository(database, ManualCardCipher(AndroidCardKeyProvider()))
        val readBack = (reopened.observeCards().first() as WalletCardsState.Ready).cards.single()
        assertEquals(original, readBack.value)
        assertEquals(CardFormat.CODE_128, readBack.format)
        assertEquals("Market", readBack.name)
        assertEquals(secretNote, readBack.note)
        assertEquals(0xFF005C3B, readBack.colorArgb)

        reopened.save(ManualCardDraft(created.id, "Updated", CardFormat.QR_CODE, original, note = "Новая"))
        val edited = (reopened.observeCards().first() as WalletCardsState.Ready).cards.single()
        assertEquals("Updated", edited.name)
        assertEquals(CardFormat.QR_CODE, edited.format)
        assertEquals(original, edited.value)
        assertEquals("Новая", edited.note)

        reopened.delete(created.id)
        assertEquals(emptyList<ManualCard>(), (reopened.observeCards().first() as WalletCardsState.Ready).cards)
    }

    @Test
    fun corruptedCardRecordDoesNotHideHealthyCards() = runBlocking {
        val healthy = repository.save(ManualCardDraft(name = "Healthy", format = CardFormat.QR_CODE, value = "OK-0001"))
        val brokenId = UUID.randomUUID().toString()
        database.manualCards().put(
            ManualCardEntity(
                id = brokenId,
                name = "Broken",
                createdAt = 1L,
                updatedAt = 2L,
                encryptedPayload = byteArrayOf(1, 12, 0, 1, 2, 3, 4, 5),
                retailerId = null,
                favorite = false,
            ),
        )

        val state = repository.observeCards().first() as WalletCardsState.Ready
        assertEquals(listOf(healthy.id), state.cards.map(ManualCard::id))
        assertEquals(listOf(brokenId), state.unreadable.map(UnreadableCardRecord::id))
        assertEquals("Broken", state.unreadable.single().name)

        // Exporting still backs up healthy cards without crashing.
        val password = "correct horse battery".toCharArray()
        val archive = repository.exportArchive(password)
        val exported = WalletArchive.decrypt(archive, password)
        assertEquals(listOf(healthy.id), exported.map(ManualCard::id))
        archive.fill(0)
        password.fill('\u0000')
    }

    @Test
    fun recordUsageUpdatesCountersWithoutReencryptingPayload() = runBlocking {
        var now = 100L
        val timed = ManualCardRepository(database, ManualCardCipher(AndroidCardKeyProvider())) { now }
        val card = timed.save(ManualCardDraft(name = "Frequent", format = CardFormat.EAN_8, value = "96385074"))
        val payloadBefore = database.manualCards().find(card.id)!!.encryptedPayload

        now = 500L
        timed.recordUsage(card.id)
        now = 900L
        timed.recordUsage(card.id)

        val updatedRow = database.manualCards().find(card.id)!!
        assertEquals(900L, updatedRow.lastUsedAt)
        assertEquals(2, updatedRow.useCount)
        assertTrue(payloadBefore.contentEquals(updatedRow.encryptedPayload))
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
        val created = repository.save(
            ManualCardDraft(
                name = "Карта для магазина",
                format = CardFormat.QR_CODE,
                value = "000123456",
                retailerId = RetailerBrand.MAGNIT.id,
            ),
        )
        assertEquals("magnit", (repository.observeCards().first() as WalletCardsState.Ready).cards.single().retailerId)
        database.close()
        database = openDatabase()
        val reopened = ManualCardRepository(database, ManualCardCipher(AndroidCardKeyProvider()))
        assertEquals("magnit", (reopened.observeCards().first() as WalletCardsState.Ready).cards.single().retailerId)
        val edited = reopened.save(
            ManualCardDraft(
                id = created.id,
                name = "Переименованная карта",
                format = CardFormat.QR_CODE,
                value = "000123456",
                retailerId = RetailerBrand.MAGNIT.id,
            ),
        )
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
    fun migratesLegacyV1AndV3DatabasesWithoutDeletingOldCardRows() = runBlocking {
        val legacyV1Name = "wallet-v1-${UUID.randomUUID()}.db"
        val payload = byteArrayOf(1, 2, 3, 4)
        val db1 = context.openOrCreateDatabase(legacyV1Name, Context.MODE_PRIVATE, null)
        db1.execSQL("CREATE TABLE IF NOT EXISTS manual_cards (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, encryptedPayload BLOB NOT NULL)")
        db1.execSQL(
            "INSERT INTO manual_cards (id, name, createdAt, updatedAt, encryptedPayload) VALUES (?, ?, ?, ?, ?)",
            arrayOf("legacy-1", "Карта v1", 1L, 2L, payload),
        )
        db1.version = 1
        db1.close()
        val upgraded1 = Room.databaseBuilder(context, WalletDatabase::class.java, legacyV1Name)
            .addMigrations(*WalletDatabase.ALL_MIGRATIONS).build()
        try {
            val row = upgraded1.manualCards().find("legacy-1")!!
            assertEquals("Карта v1", row.name)
            assertNull(row.retailerId)
            assertFalse(row.favorite)
            assertNull(row.colorArgb)
            assertEquals(0L, row.lastUsedAt)
            assertEquals(0, row.useCount)
            assertTrue(row.encryptedPayload.contentEquals(payload))
        } finally {
            upgraded1.close()
            context.deleteDatabase(legacyV1Name)
        }

        val legacyV3Name = "wallet-v3-${UUID.randomUUID()}.db"
        val db3 = context.openOrCreateDatabase(legacyV3Name, Context.MODE_PRIVATE, null)
        db3.execSQL("CREATE TABLE IF NOT EXISTS manual_cards (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, encryptedPayload BLOB NOT NULL, retailerId TEXT, favorite INTEGER NOT NULL DEFAULT 0)")
        db3.execSQL(
            "INSERT INTO manual_cards (id, name, createdAt, updatedAt, encryptedPayload, retailerId, favorite) VALUES (?, ?, ?, ?, ?, ?, ?)",
            arrayOf("legacy-3", "Карта v3", 3L, 4L, payload, "magnit", 1),
        )
        db3.version = 3
        db3.close()
        val upgraded3 = Room.databaseBuilder(context, WalletDatabase::class.java, legacyV3Name)
            .addMigrations(*WalletDatabase.ALL_MIGRATIONS).build()
        try {
            val row = upgraded3.manualCards().find("legacy-3")!!
            assertEquals("magnit", row.retailerId)
            assertTrue(row.favorite)
            assertNull(row.colorArgb)
            assertEquals(0L, row.lastUsedAt)
            assertEquals(0, row.useCount)
        } finally {
            upgraded3.close()
            context.deleteDatabase(legacyV3Name)
        }
    }

    @Test
    fun encryptedArchiveTransfersExactCardsAndSupportsOverwriteOption() = runBlocking {
        val source = repository.save(
            ManualCardDraft(
                name = "Archive card",
                format = CardFormat.QR_CODE,
                value = "Карта 0000123",
                note = "Секрет",
                colorArgb = 0xFF6B1E3B,
            ),
        ).copy(favorite = true, useCount = 1, lastUsedAt = 123L)
        repository.setFavorite(source.id, true)
        database.manualCards().recordUsage(source.id, 123L)
        val password = "correct horse battery".toCharArray()
        val archive = repository.exportArchive(password)

        val targetName = "wallet-import-${UUID.randomUUID()}.db"
        val targetDatabase = Room.databaseBuilder(context, WalletDatabase::class.java, targetName)
            .addMigrations(*WalletDatabase.ALL_MIGRATIONS).build()
        try {
            val target = ManualCardRepository(targetDatabase, ManualCardCipher(TestKeyProvider()))
            val imported = target.importArchive(archive, password)
            assertEquals(1, imported.imported)
            assertEquals(0, imported.skippedExisting)
            assertEquals(0, imported.updated)
            assertEquals(source, (target.observeCards().first() as WalletCardsState.Ready).cards.single())

            val repeated = target.importArchive(archive, password)
            assertEquals(0, repeated.imported)
            assertEquals(1, repeated.skippedExisting)
            assertEquals(0, repeated.updated)

            target.save(ManualCardDraft(source.id, "Keep this edit", CardFormat.CODE_128, "different-code"))
            target.setFavorite(source.id, false)
            val skipped = target.importArchive(archive, password, overwriteExisting = false)
            assertEquals(1, skipped.skippedExisting)
            assertEquals("Keep this edit", (target.observeCards().first() as WalletCardsState.Ready).cards.single().name)

            val overwritten = target.importArchive(archive, password, overwriteExisting = true)
            assertEquals(0, overwritten.imported)
            assertEquals(0, overwritten.skippedExisting)
            assertEquals(1, overwritten.updated)
            val restored = (target.observeCards().first() as WalletCardsState.Ready).cards.single()
            assertEquals("Archive card", restored.name)
            assertEquals("Секрет", restored.note)
            assertTrue(restored.favorite)
        } finally {
            targetDatabase.close()
            context.deleteDatabase(targetName)
            archive.fill(0)
            password.fill('\u0000')
        }
    }

    @Test
    fun legacyV1V2AndV3EncryptedArchivesStillImport() {
        assertLegacyArchive(1, null, false)
        assertLegacyArchive(2, RetailerBrand.MAGNIT.id, false)
        assertLegacyArchive(3, RetailerBrand.DIXY.id, true)
    }

    private fun assertLegacyArchive(version: Int, retailerId: String?, favorite: Boolean) {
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
                if (version >= 3) output.writeBoolean(favorite)
            }
        }.toByteArray()
        val spec = PBEKeySpec(password, salt, 210_000, 256)
        val secret = try {
            SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secret, GCMParameterSpec(128, iv))
        cipher.updateAAD(header)
        val legacyArchive = header + cipher.doFinal(plaintext)
        try {
            val card = WalletArchive.decrypt(legacyArchive, password).single()
            assertEquals("legacy-id", card.id)
            assertEquals("000123", card.value)
            assertEquals(retailerId, card.retailerId)
            assertEquals(favorite, card.favorite)
            assertEquals("", card.note)
            assertNull(card.colorArgb)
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
        .addMigrations(*WalletDatabase.ALL_MIGRATIONS).build()
}
