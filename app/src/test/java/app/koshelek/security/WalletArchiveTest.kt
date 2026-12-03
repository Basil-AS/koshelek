package app.koshelek.security

import app.koshelek.wallet.CardFormat
import app.koshelek.wallet.ManualCard
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class WalletArchiveTest {
    private val password = "correct horse battery".toCharArray()

    @Test
    fun roundTripsAllCardFieldsAndUsesFreshSaltAndIv() {
        val source = listOf(
            card("QR-карта 東京", CardFormat.QR_CODE, "Карта № 000123"),
            card("Barcode", CardFormat.CODE_128, "000001AbC").copy(retailerId = "magnit", favorite = true),
        )

        val first = WalletArchive.encrypt(source, password)
        val second = WalletArchive.encrypt(source, password)

        assertEquals(source, WalletArchive.decrypt(first, password))
        assertNotEquals(first.toList(), second.toList())
        assertEquals(false, first.toString(Charsets.ISO_8859_1).contains("000001AbC"))
    }

    @Test
    fun rejectsWrongPasswordAndTampering() {
        val archive = WalletArchive.encrypt(listOf(card("Sensitive", CardFormat.QR_CODE, "account-123")), password)
        assertFailsWith<IllegalArgumentException> { WalletArchive.decrypt(archive, "different password".toCharArray()) }

        archive[archive.lastIndex] = (archive.last().toInt() xor 1).toByte()
        assertFailsWith<IllegalArgumentException> { WalletArchive.decrypt(archive, password) }
    }

    @Test
    fun rejectsInvalidPasswordSizeAndMalformedEnvelope() {
        assertFailsWith<IllegalArgumentException> { WalletArchive.encrypt(emptyList(), "short".toCharArray()) }
        assertFailsWith<IllegalArgumentException> { WalletArchive.decrypt(byteArrayOf(1, 2, 3), password) }
    }

    @Test
    fun supportsAnEmptyWallet() {
        val archive = WalletArchive.encrypt(emptyList(), password)
        assertEquals(emptyList(), WalletArchive.decrypt(archive, password))
    }

    private fun card(name: String, format: CardFormat, value: String) = ManualCard(
        id = UUID.randomUUID().toString(),
        name = name,
        format = format,
        value = value,
        createdAt = 123L,
        updatedAt = 456L,
    )
}
