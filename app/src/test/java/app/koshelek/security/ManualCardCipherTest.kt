package app.koshelek.security

import app.koshelek.wallet.CardFormat
import app.koshelek.wallet.ManualCard
import app.koshelek.wallet.StorageProblem
import app.koshelek.wallet.WalletStorageException
import java.util.UUID
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class ManualCardCipherTest {
    private val provider = InMemoryKeyProvider()
    private val cipher = ManualCardCipher(provider)

    @Test
    fun preservesExactPayloadAndUsesFreshIv() {
        val first = cipher.encrypt(card("00001234-AbC"), hasStoredRecords = false)
        val second = cipher.encrypt(card("00001234-AbC"), hasStoredRecords = true)

        assertNotEquals(first.iv.toList(), second.iv.toList())
        val restored = cipher.decryptPayload(cardId, 10L, 20L, first)
        assertEquals("00001234-AbC", restored.value)
        assertEquals(CardFormat.QR_CODE, restored.format)
    }

    @Test
    fun rejectsCiphertextTamperingAndRecordSwaps() {
        val envelope = cipher.encrypt(card("004200"), hasStoredRecords = false)
        val tampered = envelope.copy(ciphertext = envelope.ciphertext.clone().also { it[it.lastIndex] = (it.last() + 1).toByte() })

        val tamperFailure = assertFailsWith<WalletStorageException> {
            cipher.decryptPayload(cardId, 1L, 2L, tampered)
        }
        assertEquals(StorageProblem.RECORD_UNREADABLE, tamperFailure.problem)
        val swapFailure = assertFailsWith<WalletStorageException> {
            cipher.decryptPayload(UUID.randomUUID().toString(), 1L, 2L, envelope)
        }
        assertEquals(StorageProblem.RECORD_UNREADABLE, swapFailure.problem)
    }

    @Test
    fun doesNotCreateAReplacementKeyWhenRecordsAlreadyExist() {
        val missingProvider = InMemoryKeyProvider().apply { key = null }
        val missingCipher = ManualCardCipher(missingProvider)
        val failure = assertFailsWith<WalletStorageException> {
            missingCipher.encrypt(card("0011"), hasStoredRecords = true)
        }

        assertEquals(StorageProblem.KEY_UNAVAILABLE, failure.problem)
        assertEquals(0, missingProvider.createCalls)
    }

    @Test
    fun encryptedBytesDoNotContainTheEnteredCode() {
        val value = "0099887766"
        val encrypted = cipher.encrypt(card(value), hasStoredRecords = false)
        val stored = encrypted.iv + encrypted.ciphertext
        val storedText = stored.toString(Charsets.ISO_8859_1)

        assertEquals(false, storedText.contains(value))
    }

    private fun card(value: String) = ManualCard(
        id = cardId,
        name = "Test",
        format = CardFormat.QR_CODE,
        value = value,
        createdAt = 1L,
        updatedAt = 2L,
    )

    private class InMemoryKeyProvider : CardKeyProvider {
        var key: SecretKey? = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")
        var createCalls = 0

        override fun existingKey(): SecretKey? = key

        override fun createKey(): SecretKey {
            createCalls++
            return SecretKeySpec(ByteArray(32) { (it + createCalls).toByte() }, "AES").also { key = it }
        }
    }

    private companion object {
        const val cardId = "00000000-0000-0000-0000-000000000001"
    }
}
