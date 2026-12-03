package app.koshelek.wallet

import androidx.room.withTransaction
import app.koshelek.security.EncryptedCardPayload
import app.koshelek.security.ManualCardCipher
import app.koshelek.security.WalletArchive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

class ManualCardRepository(
    private val database: WalletDatabase,
    private val cipher: ManualCardCipher,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val dao = database.manualCards()

    fun observeCards(): Flow<WalletCardsState> = dao.observeAll()
        .map { rows ->
            try {
                val key = if (rows.isEmpty()) null else cipher.decryptionKey()
                val cards = rows.map { row ->
                    val decoded = cipher.decryptPayload(row.id, row.createdAt, row.updatedAt, row.toEnvelope(), checkNotNull(key))
                    decoded.copy(name = row.name, retailerId = row.retailerId, favorite = row.favorite)
                }
                WalletCardsState.Ready(cards)
            } catch (error: WalletStorageException) {
                WalletCardsState.Unavailable(error.problem)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                WalletCardsState.Unavailable(StorageProblem.STORAGE_UNAVAILABLE)
            }
        }
        .catch { emit(WalletCardsState.Unavailable(StorageProblem.STORAGE_UNAVAILABLE)) }
        .flowOn(Dispatchers.IO)

    suspend fun save(draft: ManualCardDraft) = withContext(Dispatchers.IO) {
        val name = draft.name.trim()
        require(name.isNotEmpty() && name.length <= MAX_NAME_LENGTH) { "Введите название до $MAX_NAME_LENGTH символов" }
        require(draft.value.isNotEmpty() && draft.value.length <= ManualCardCipher.MAX_VALUE_LENGTH) {
            "Код карты должен содержать от 1 до ${ManualCardCipher.MAX_VALUE_LENGTH} символов"
        }
        validateBarcodeValue(draft.format, draft.value)
        require(RetailerBrand.isKnownId(draft.retailerId)) { "Неизвестный магазин" }

        try {
            database.withTransaction {
                val id = draft.id ?: UUID.randomUUID().toString()
                val previous = dao.find(id)
                val timestamp = now()
                val createdAt = previous?.createdAt ?: timestamp
                val favorite = previous?.favorite ?: false
                val card = ManualCard(id, name, draft.format, draft.value, createdAt, timestamp, draft.retailerId, favorite)
                val envelope = cipher.encryptPayload(id, draft.format, draft.value, dao.count() > 0)
                dao.put(
                    ManualCardEntity(
                        id = id,
                        name = name,
                        createdAt = createdAt,
                        updatedAt = timestamp,
                        encryptedPayload = envelope.toBytes(),
                        retailerId = draft.retailerId,
                        favorite = favorite,
                    ),
                )
                card
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: WalletStorageException) {
            throw error
        } catch (error: IllegalArgumentException) {
            throw error
        } catch (error: Exception) {
            throw WalletStorageException(StorageProblem.STORAGE_UNAVAILABLE, error)
        }
    }

    suspend fun setFavorite(id: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        try {
            if (dao.setFavorite(id, favorite) == 0) {
                throw IllegalArgumentException("Карта не найдена")
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: IllegalArgumentException) {
            throw error
        } catch (error: Exception) {
            throw WalletStorageException(StorageProblem.STORAGE_UNAVAILABLE, error)
        }
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        try {
            database.withTransaction { dao.delete(id) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw WalletStorageException(StorageProblem.STORAGE_UNAVAILABLE, error)
        }
    }

    suspend fun exportArchive(password: CharArray): ByteArray = withContext(Dispatchers.IO) {
        val rows = dao.getAll()
        val key = if (rows.isEmpty()) null else cipher.decryptionKey()
        val cards = rows.map { row ->
            val decoded = cipher.decryptPayload(row.id, row.createdAt, row.updatedAt, row.toEnvelope(), checkNotNull(key))
            decoded.copy(name = row.name, retailerId = row.retailerId, favorite = row.favorite)
        }
        WalletArchive.encrypt(cards, password)
    }

    suspend fun importArchive(archive: ByteArray, password: CharArray): WalletImportResult = withContext(Dispatchers.IO) {
        val cards = WalletArchive.decrypt(archive, password)
        cards.forEach { card ->
            require(card.name.isNotBlank() && card.name.length <= MAX_NAME_LENGTH) { "В архиве есть неверное название карты" }
            require(card.value.isNotEmpty() && card.value.length <= ManualCardCipher.MAX_VALUE_LENGTH) { "В архиве есть неверный код карты" }
            validateBarcodeValue(card.format, card.value)
            require(RetailerBrand.isKnownId(card.retailerId)) { "Архив содержит неизвестный магазин" }
        }
        try {
            database.withTransaction {
                var imported = 0
                var skipped = 0
                cards.forEach { card ->
                    val payload = cipher.encryptPayload(card.id, card.format, card.value, dao.count() > 0)
                    val result = dao.insertIfAbsent(
                        ManualCardEntity(
                            id = card.id,
                            name = card.name,
                            createdAt = card.createdAt,
                            updatedAt = card.updatedAt,
                            encryptedPayload = payload.toBytes(),
                            retailerId = card.retailerId,
                            favorite = card.favorite,
                        ),
                    )
                    if (result == -1L) skipped++ else imported++
                }
                WalletImportResult(imported, skipped)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: WalletStorageException) {
            throw error
        } catch (error: IllegalArgumentException) {
            throw error
        } catch (error: Exception) {
            throw WalletStorageException(StorageProblem.STORAGE_UNAVAILABLE, error)
        }
    }

    private fun ManualCardEntity.toEnvelope(): EncryptedCardPayload {
        if (encryptedPayload.size < ENVELOPE_HEADER_BYTES) {
            throw WalletStorageException(StorageProblem.RECORD_UNREADABLE)
        }
        val version = encryptedPayload[0].toInt() and 0xff
        val ivLength = encryptedPayload[1].toInt() and 0xff
        if (ivLength != GCM_IV_BYTES || encryptedPayload.size <= ENVELOPE_HEADER_BYTES + ivLength) {
            throw WalletStorageException(StorageProblem.RECORD_UNREADABLE)
        }
        return EncryptedCardPayload(
            version = version,
            iv = encryptedPayload.copyOfRange(ENVELOPE_HEADER_BYTES, ENVELOPE_HEADER_BYTES + ivLength),
            ciphertext = encryptedPayload.copyOfRange(ENVELOPE_HEADER_BYTES + ivLength, encryptedPayload.size),
        )
    }

    private fun EncryptedCardPayload.toBytes(): ByteArray = byteArrayOf(version.toByte(), iv.size.toByte()) + iv + ciphertext

    data class WalletImportResult(val imported: Int, val skippedExisting: Int)

    companion object {
        const val MAX_NAME_LENGTH = 80
        private const val ENVELOPE_HEADER_BYTES = 2
        private const val GCM_IV_BYTES = 12
    }
}
