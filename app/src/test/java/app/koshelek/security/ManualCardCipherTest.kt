package app.koshelek.security

import app.koshelek.wallet.CardFormat
import app.koshelek.wallet.ManualCard
import app.koshelek.wallet.StorageProblem
import app.koshelek.wallet.WalletStorageException
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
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
        assertEquals("", restored.note)
    }

    @Test
    fun encryptsAndDecryptsUnicodeNoteInsideAeadEnvelope() {
        val secretNote = "ПИН: 4815, действует до 2028"
        val envelope = cipher.encrypt(card("00001234-AbC", note = secretNote), hasStoredRecords = false)
        val rawText = (envelope.iv + envelope.ciphertext).toString(Charsets.ISO_8859_1)
        assertEquals(false, rawText.contains("4815"))

        val restored = cipher.decryptPayload(cardId, 10L, 20L, envelope)
        assertEquals(secretNote, restored.note)
        assertEquals("00001234-AbC", restored.value)
    }

    @Test
    fun decryptsLegacyV1PayloadWithoutNote() {
        val key = provider.existingKey()!!
        val bytes = ByteArrayOutputStream().also { out ->
            DataOutputStream(out).use { d ->
                d.writeInt(1)
                d.writeUTF(CardFormat.CODE_128.name)
                val value = "000777"
                d.writeInt(value.length)
                value.forEach { d.writeChar(it.code) }
            }
        }.toByteArray()
        val iv = ByteArray(12) { (it + 3).toByte() }
        val jca = Cipher.getInstance("AES/GCM/NoPadding")
        jca.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        jca.updateAAD("koshelek:manual-card:v1:$cardId".toByteArray(Charsets.UTF_8))
        val envelope = EncryptedCardPayload(1, iv, jca.doFinal(bytes))

        val restored = cipher.decryptPayload(cardId, 1L, 2L, envelope, key)
        assertEquals("000777", restored.value)
        assertEquals(CardFormat.CODE_128, restored.format)
        assertEquals("", restored.note)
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

    private fun card(value: String, note: String = "") = ManualCard(
        id = cardId,
        name = "Test",
        format = CardFormat.QR_CODE,
        value = value,
        createdAt = 1L,
        updatedAt = 2L,
        note = note,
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
