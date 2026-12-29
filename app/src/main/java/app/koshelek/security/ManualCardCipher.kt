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
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EncryptedCardPayload) return false
        return version == other.version &&
            iv.contentEquals(other.iv) &&
            ciphertext.contentEquals(other.ciphertext)
    }

    override fun hashCode(): Int {
        var result = version
        result = 31 * result + iv.contentHashCode()
        result = 31 * result + ciphertext.contentHashCode()
        return result
    }
}

class ManualCardCipher(
    private val keyProvider: CardKeyProvider,
) {
    fun resolveEncryptionKey(hasStoredRecords: Boolean): SecretKey = try {
        keyProvider.existingKey() ?: if (hasStoredRecords) {
            throw WalletStorageException(StorageProblem.KEY_UNAVAILABLE)
        } else {
            keyProvider.createKey()
        }
    } catch (error: WalletStorageException) {
        throw error
    } catch (error: GeneralSecurityException) {
        throw WalletStorageException(StorageProblem.KEY_UNAVAILABLE, error)
    }

    fun encrypt(card: ManualCard, hasStoredRecords: Boolean): EncryptedCardPayload {
        val key = resolveEncryptionKey(hasStoredRecords)
        return encryptWithKey(card.id, card.format, card.value, card.note, key)
    }

    fun encryptPayload(
        id: String,
        format: CardFormat,
        value: String,
        hasStoredRecords: Boolean,
        note: String = "",
    ): EncryptedCardPayload {
        val key = resolveEncryptionKey(hasStoredRecords)
        return encryptWithKey(id, format, value, note, key)
    }

    fun encryptPayload(
        id: String,
        format: CardFormat,
        value: String,
        note: String,
        key: SecretKey,
    ): EncryptedCardPayload = encryptWithKey(id, format, value, note, key)

    private fun encryptWithKey(
        id: String,
        format: CardFormat,
        value: String,
        note: String,
        key: SecretKey,
    ): EncryptedCardPayload {
        require(note.length <= MAX_NOTE_LENGTH) { "Заметка не должна превышать $MAX_NOTE_LENGTH символов" }
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv ?: throw GeneralSecurityException("Missing GCM IV")
            if (iv.size != IV_BYTES) throw GeneralSecurityException("Unexpected GCM IV size")
            cipher.updateAAD(associatedData(id))
            return EncryptedCardPayload(VERSION, iv, cipher.doFinal(encode(format, value, note)))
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
            val decoded = decode(cipher.doFinal(envelope.ciphertext))
            return ManualCard(
                id = id,
                name = "",
                format = decoded.format,
                value = decoded.value,
                createdAt = createdAt,
                updatedAt = updatedAt,
                note = decoded.note,
            )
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

    fun decryptPayload(id: String, createdAt: Long, updatedAt: Long, envelope: EncryptedCardPayload): ManualCard =
        decrypt(id, createdAt, updatedAt, envelope)

    fun decryptPayload(
        id: String,
        createdAt: Long,
        updatedAt: Long,
        envelope: EncryptedCardPayload,
        key: SecretKey,
    ): ManualCard = decrypt(id, createdAt, updatedAt, envelope, key)

    private data class DecodedPayload(val format: CardFormat, val value: String, val note: String)

    private fun encode(format: CardFormat, value: String, note: String): ByteArray = ByteArrayOutputStream().use { bytes ->
        DataOutputStream(bytes).use { output ->
            val payloadVersion = if (note.isEmpty()) PAYLOAD_VERSION_V1 else PAYLOAD_VERSION_V2
            output.writeInt(payloadVersion)
            output.writeUTF(format.name)
            output.writeInt(value.length)
            value.forEach { output.writeChar(it.code) }
            if (payloadVersion == PAYLOAD_VERSION_V2) {
                output.writeInt(note.length)
                note.forEach { output.writeChar(it.code) }
            }
        }
        bytes.toByteArray()
    }

    private fun decode(bytes: ByteArray): DecodedPayload = DataInputStream(ByteArrayInputStream(bytes)).use { input ->
        val payloadVersion = input.readInt()
        if (payloadVersion != PAYLOAD_VERSION_V1 && payloadVersion != PAYLOAD_VERSION_V2) {
            throw IllegalArgumentException("Unsupported payload version")
        }
        val format = CardFormat.valueOf(input.readUTF())
        val length = input.readInt()
        if (length !in 1..MAX_VALUE_LENGTH || length.toLong() * Char.SIZE_BYTES > input.available()) {
            throw IllegalArgumentException("Invalid payload length")
        }
        val value = buildString(length) { repeat(length) { append(input.readChar()) } }
        val note = if (payloadVersion == PAYLOAD_VERSION_V2) {
            val noteLength = input.readInt()
            if (noteLength !in 0..MAX_NOTE_LENGTH || noteLength.toLong() * Char.SIZE_BYTES > input.available()) {
                throw IllegalArgumentException("Invalid note length")
            }
            buildString(noteLength) { repeat(noteLength) { append(input.readChar()) } }
        } else {
            ""
        }
        if (input.available() != 0) throw IllegalArgumentException("Trailing payload bytes")
        DecodedPayload(format, value, note)
    }

    private fun associatedData(id: String): ByteArray = "koshelek:manual-card:v$VERSION:$id".toByteArray(Charsets.UTF_8)

    companion object {
        const val MAX_VALUE_LENGTH = 8_192
        const val MAX_NOTE_LENGTH = 500
        private const val VERSION = 1
        private const val PAYLOAD_VERSION_V1 = 1
        private const val PAYLOAD_VERSION_V2 = 2
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private const val TAG_BYTES = 16
    }
}
