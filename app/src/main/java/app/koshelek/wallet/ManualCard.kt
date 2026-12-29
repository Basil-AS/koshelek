package app.koshelek.wallet

import java.util.UUID

enum class CardFormat(val label: String, val isTwoDimensional: Boolean) {
    QR_CODE("QR Code", isTwoDimensional = true),
    CODE_128("Code 128", isTwoDimensional = false),
    EAN_13("EAN-13", isTwoDimensional = false),
    EAN_8("EAN-8", isTwoDimensional = false),
    UPC_A("UPC-A", isTwoDimensional = false),
    CODE_39("Code 39", isTwoDimensional = false),
    ITF("ITF", isTwoDimensional = false),
    PDF_417("PDF417", isTwoDimensional = false),
    DATA_MATRIX("Data Matrix", isTwoDimensional = true),
    AZTEC("Aztec", isTwoDimensional = true),
    CODABAR("Codabar", isTwoDimensional = false),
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
    val note: String = "",
    val colorArgb: Long? = null,
    val lastUsedAt: Long = 0L,
    val useCount: Int = 0,
)

data class ManualCardDraft(
    val id: String? = null,
    val name: String,
    val format: CardFormat,
    val value: String,
    val retailerId: String? = null,
    val note: String = "",
    val colorArgb: Long? = null,
)

data class UnreadableCardRecord(
    val id: String,
    val name: String,
    val retailerId: String?,
)

sealed interface WalletCardsState {
    data object Loading : WalletCardsState
    data class Ready(
        val cards: List<ManualCard>,
        val unreadable: List<UnreadableCardRecord> = emptyList(),
    ) : WalletCardsState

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
