package app.koshelek.security

import app.koshelek.wallet.CardFormat
import app.koshelek.wallet.ManualCard
import app.koshelek.wallet.StorageProblem
import app.koshelek.wallet.WalletStorageException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.GeneralSecurityException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface CardKeyProvider {
    fun existingKey(): SecretKey?
    fun createKey(): SecretKey
}

data class EncryptedCardPayload(
    val version: Int,
    val iv: ByteArray,
    val ciphertext: ByteArray,
)

class ManualCardCipher(
    private val keyProvider: CardKeyProvider,
) {
    fun encrypt(card: ManualCard, hasStoredRecords: Boolean): EncryptedCardPayload {
        val key = keyProvider.existingKey() ?: if (hasStoredRecords) {
            throw WalletStorageException(StorageProblem.KEY_UNAVAILABLE)
        } else {
            keyProvider.createKey()
        }

        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv ?: throw GeneralSecurityException("Missing GCM IV")
            if (iv.size != IV_BYTES) throw GeneralSecurityException("Unexpected GCM IV size")
            cipher.updateAAD(associatedData(card.id))
            return EncryptedCardPayload(VERSION, iv, cipher.doFinal(encode(card)))
        } catch (error: GeneralSecurityException) {
            throw WalletStorageException(StorageProblem.STORAGE_UNAVAILABLE, error)
        }
    }

    fun decrypt(id: String, createdAt: Long, updatedAt: Long, envelope: EncryptedCardPayload): ManualCard {
        return decrypt(id, createdAt, updatedAt, envelope, decryptionKey())
    }

    fun decryptionKey(): SecretKey {
        return try {
            keyProvider.existingKey() ?: throw WalletStorageException(StorageProblem.KEY_UNAVAILABLE)
        } catch (error: WalletStorageException) {
            throw error
        } catch (error: GeneralSecurityException) {
            throw WalletStorageException(StorageProblem.KEY_UNAVAILABLE, error)
        }
    }

    fun decrypt(
        id: String,
        createdAt: Long,
        updatedAt: Long,
        envelope: EncryptedCardPayload,
        key: SecretKey,
    ): ManualCard {
        if (envelope.version != VERSION || envelope.iv.size != IV_BYTES || envelope.ciphertext.size < TAG_BYTES) {
            throw WalletStorageException(StorageProblem.RECORD_UNREADABLE)
        }

        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, envelope.iv))
            cipher.updateAAD(associatedData(id))
            val (format, value) = decode(cipher.doFinal(envelope.ciphertext))
            return ManualCard(id, "", format, value, createdAt, updatedAt)
        } catch (error: WalletStorageException) {
            throw error
        } catch (error: AEADBadTagException) {
            throw WalletStorageException(StorageProblem.RECORD_UNREADABLE, error)
        } catch (error: GeneralSecurityException) {
            throw WalletStorageException(StorageProblem.KEY_UNAVAILABLE, error)
        } catch (error: Exception) {
            throw WalletStorageException(StorageProblem.RECORD_UNREADABLE, error)
        }
    }

    fun encryptPayload(id: String, format: CardFormat, value: String, hasStoredRecords: Boolean): EncryptedCardPayload {
        return encrypt(ManualCard(id = id, name = "", format = format, value = value, createdAt = 0, updatedAt = 0), hasStoredRecords)
    }

    fun decryptPayload(id: String, createdAt: Long, updatedAt: Long, envelope: EncryptedCardPayload): ManualCard =
        decrypt(id, createdAt, updatedAt, envelope)

    fun decryptPayload(
        id: String,
        createdAt: Long,
        updatedAt: Long,
        envelope: EncryptedCardPayload,
        key: SecretKey,
    ): ManualCard = decrypt(id, createdAt, updatedAt, envelope, key)

    private fun encode(card: ManualCard): ByteArray = ByteArrayOutputStream().use { bytes ->
        DataOutputStream(bytes).use { output ->
            output.writeInt(PAYLOAD_VERSION)
            output.writeUTF(card.format.name)
            output.writeInt(card.value.length)
            card.value.forEach { output.writeChar(it.code) }
        }
        bytes.toByteArray()
    }

    private fun decode(bytes: ByteArray): Pair<CardFormat, String> = DataInputStream(ByteArrayInputStream(bytes)).use { input ->
        if (input.readInt() != PAYLOAD_VERSION) throw IllegalArgumentException("Unsupported payload")
        val format = CardFormat.valueOf(input.readUTF())
        val length = input.readInt()
        if (length !in 1..MAX_VALUE_LENGTH || length * Char.SIZE_BYTES > input.available()) {
            throw IllegalArgumentException("Invalid payload length")
        }
        val value = buildString(length) { repeat(length) { append(input.readChar()) } }
        if (input.available() != 0) throw IllegalArgumentException("Trailing payload bytes")
        format to value
    }

    private fun associatedData(id: String): ByteArray = "koshelek:manual-card:v$VERSION:$id".toByteArray(Charsets.UTF_8)

    companion object {
        const val MAX_VALUE_LENGTH = 8_192
        private const val VERSION = 1
        private const val PAYLOAD_VERSION = 1
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private const val TAG_BYTES = 16
    }
}
