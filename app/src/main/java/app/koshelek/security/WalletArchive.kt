package app.koshelek.security

import app.koshelek.wallet.CardFormat
import app.koshelek.wallet.ManualCard
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Password-encrypted, versioned transfer format for manual cards only. */
internal object WalletArchive {
    const val MAX_ARCHIVE_BYTES = 8 * 1024 * 1024
    const val CURRENT_VERSION = 4
    private const val ITERATIONS = 210_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val MAX_CARDS = 500
    private const val MAX_NAME_BYTES = 320
    private const val MAX_VALUE_BYTES = 32_768
    private const val MAX_NOTE_BYTES = 2_048
    private val MAGIC = "KOSHWLT1".toByteArray(Charsets.US_ASCII)

    fun encrypt(cards: List<ManualCard>, password: CharArray): ByteArray {
        require(password.size in 12..128) { "Пароль архива должен содержать от 12 до 128 символов" }
        require(cards.size <= MAX_CARDS) { "В архиве может быть не более $MAX_CARDS карт" }
        require(cards.map(ManualCard::id).toSet().size == cards.size) { "В кошельке есть повторяющиеся идентификаторы карт" }
        val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
        val iv = ByteArray(IV_BYTES).also(SecureRandom()::nextBytes)
        val plaintext = encodeCards(cards)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(header(salt, iv, CURRENT_VERSION))
            val ciphertext = cipher.doFinal(plaintext)
            return (header(salt, iv, CURRENT_VERSION) + ciphertext).also {
                require(it.size <= MAX_ARCHIVE_BYTES) { "Архив слишком большой" }
            }
        } finally {
            plaintext.fill(0)
        }
    }

    fun decrypt(archive: ByteArray, password: CharArray): List<ManualCard> {
        require(password.size in 12..128) { "Пароль архива должен содержать от 12 до 128 символов" }
        require(archive.size in (HEADER_BYTES + TAG_BYTES / 8)..MAX_ARCHIVE_BYTES) { "Размер архива недопустим" }
        val input = ByteBuffer.wrap(archive)
        val magic = ByteArray(MAGIC.size).also(input::get)
        require(magic.contentEquals(MAGIC)) { "Это не архив Koshelek" }
        val version = input.int
        require(version in 1..CURRENT_VERSION) { "Версия архива не поддерживается" }
        val iterations = input.int
        require(iterations == ITERATIONS) { "Параметры архива не поддерживаются" }
        val salt = ByteArray(SALT_BYTES).also(input::get)
        val iv = ByteArray(IV_BYTES).also(input::get)
        val ciphertext = ByteArray(input.remaining()).also(input::get)
        val plaintext = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(header(salt, iv, version))
            cipher.doFinal(ciphertext)
        } catch (error: AEADBadTagException) {
            throw IllegalArgumentException("Неверный пароль или архив повреждён", error)
        } catch (error: GeneralSecurityException) {
            throw IllegalArgumentException("Не удалось расшифровать архив", error)
        } finally {
            ciphertext.fill(0)
        }
        return try {
            decodeCards(plaintext, version)
        } finally {
            plaintext.fill(0)
        }
    }

    /** Fast header check before asking the user for a password on generic file pickers. */
    fun hasValidMagic(bytes: ByteArray): Boolean =
        bytes.size >= MAGIC.size && bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

    private fun deriveKey(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, ITERATIONS, KEY_BITS)
        return try {
            SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private fun header(salt: ByteArray, iv: ByteArray, version: Int): ByteArray = ByteBuffer.allocate(HEADER_BYTES)
        .put(MAGIC).putInt(version).putInt(ITERATIONS).put(salt).put(iv).array()

    private fun encodeCards(cards: List<ManualCard>): ByteArray = ByteArrayOutputStream().use { buffer ->
        DataOutputStream(buffer).use { output ->
            output.writeInt(cards.size)
            cards.forEach { card ->
                require(card.note.length <= ManualCardCipher.MAX_NOTE_LENGTH) { "Заметка слишком длинная" }
                require(card.useCount >= 0) { "Некорректный счётчик использований" }
                writeString(output, card.id, 128)
                writeString(output, card.name, MAX_NAME_BYTES)
                writeString(output, card.format.name, 32)
                writeString(output, card.value, MAX_VALUE_BYTES)
                output.writeLong(card.createdAt)
                output.writeLong(card.updatedAt)
                writeString(output, card.retailerId.orEmpty(), 64)
                output.writeBoolean(card.favorite)
                writeString(output, card.note, MAX_NOTE_BYTES)
                output.writeBoolean(card.colorArgb != null)
                card.colorArgb?.let { output.writeLong(it) }
                output.writeLong(card.lastUsedAt)
                output.writeInt(card.useCount)
            }
        }
        buffer.toByteArray().also {
            if (it.size > MAX_ARCHIVE_BYTES - HEADER_BYTES) {
                it.fill(0)
                throw IllegalArgumentException("Архив слишком большой")
            }
        }
    }

    private fun decodeCards(bytes: ByteArray, version: Int): List<ManualCard> = try {
        DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            val count = input.readInt()
            require(count in 0..MAX_CARDS) { "Количество карт в архиве недопустимо" }
            val cards = List(count) {
                val id = readString(input, 128)
                val name = readString(input, MAX_NAME_BYTES)
                val format = CardFormat.valueOf(readString(input, 32))
                val value = readString(input, MAX_VALUE_BYTES)
                val createdAt = input.readLong()
                val updatedAt = input.readLong()
                val retailerId = if (version >= 2) readString(input, 64).ifBlank { null } else null
                val favorite = if (version >= 3) readStrictBoolean(input, "Недопустимая отметка избранного") else false
                val note = if (version >= 4) readString(input, MAX_NOTE_BYTES) else ""
                val colorArgb = if (version >= 4) {
                    if (readStrictBoolean(input, "Недопустимый признак цвета")) input.readLong() else null
                } else {
                    null
                }
                val lastUsedAt = if (version >= 4) input.readLong() else 0L
                val useCount = if (version >= 4) input.readInt() else 0
                require(
                    id.isNotBlank() &&
                        name.isNotBlank() &&
                        name.length <= 80 &&
                        value.isNotEmpty() &&
                        note.length <= ManualCardCipher.MAX_NOTE_LENGTH &&
                        lastUsedAt >= 0L &&
                        useCount >= 0,
                ) {
                    "В архиве найдена некорректная карта"
                }
                ManualCard(
                    id = id,
                    name = name,
                    format = format,
                    value = value,
                    createdAt = createdAt,
                    updatedAt = updatedAt,
                    retailerId = retailerId,
                    favorite = favorite,
                    note = note,
                    colorArgb = colorArgb,
                    lastUsedAt = lastUsedAt,
                    useCount = useCount,
                )
            }
            require(cards.map(ManualCard::id).toSet().size == cards.size) { "В архиве есть повторяющиеся карты" }
            require(input.available() == 0) { "В архиве есть лишние данные" }
            cards
        }
    } catch (error: IllegalArgumentException) {
        throw error
    } catch (error: Exception) {
        throw IllegalArgumentException("Файл повреждён или имеет неверный формат", error)
    }

    private fun readStrictBoolean(input: DataInputStream, errorMessage: String): Boolean =
        when (input.readUnsignedByte()) {
            0 -> false
            1 -> true
            else -> throw IllegalArgumentException(errorMessage)
        }

    private fun writeString(output: DataOutputStream, value: String, maxBytes: Int) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        require(bytes.size <= maxBytes) { "Поле карты слишком длинное" }
        output.writeInt(bytes.size)
        output.write(bytes)
    }

    private fun readString(input: DataInputStream, maxBytes: Int): String {
        val size = input.readInt()
        require(size in 0..maxBytes && size <= input.available()) { "Длина поля архива недопустима" }
        val bytes = ByteArray(size)
        input.readFully(bytes)
        return Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString()
    }

    private const val HEADER_BYTES = 8 + 4 + 4 + SALT_BYTES + IV_BYTES
    private const val TAG_BYTES = 128
}
