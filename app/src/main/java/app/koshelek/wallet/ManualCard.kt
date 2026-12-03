package app.koshelek.wallet

import java.util.UUID

enum class CardFormat(val label: String) {
    QR_CODE("QR Code"),
    CODE_128("Code 128"),
    EAN_13("EAN-13"),
    UPC_A("UPC-A"),
    PDF_417("PDF417"),
    DATA_MATRIX("Data Matrix"),
}

data class ManualCard(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val format: CardFormat,
    val value: String,
    val createdAt: Long,
    val updatedAt: Long,
    val retailerId: String? = null,
    val favorite: Boolean = false,
)

data class ManualCardDraft(
    val id: String? = null,
    val name: String,
    val format: CardFormat,
    val value: String,
    val retailerId: String? = null,
)

sealed interface WalletCardsState {
    data object Loading : WalletCardsState
    data class Ready(val cards: List<ManualCard>) : WalletCardsState
    data class Unavailable(val reason: StorageProblem) : WalletCardsState
}

enum class StorageProblem {
    KEY_UNAVAILABLE,
    RECORD_UNREADABLE,
    STORAGE_UNAVAILABLE,
}

class WalletStorageException(
    val problem: StorageProblem,
    cause: Throwable? = null,
) : Exception(problem.name, cause)
