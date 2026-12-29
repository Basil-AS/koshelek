package app.koshelek.security

import app.koshelek.wallet.CardFormat
import app.koshelek.wallet.ManualCard
import app.koshelek.wallet.RetailerBrand
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WalletArchiveTest {
    private val password = "correct horse battery".toCharArray()

    @Test
    fun roundTripsV4CardsWithNoteColorAndUsage() {
        val original = listOf(
            ManualCard(
                id = UUID.randomUUID().toString(),
                name = "Карта с заметкой",
                format = CardFormat.AZTEC,
                value = "AZTEC-00042",
                createdAt = 100L,
                updatedAt = 200L,
                retailerId = RetailerBrand.MAGNIT.id,
                favorite = true,
                note = "Корпоративная скидка 10%",
                colorArgb = 0xFF005C3B,
                lastUsedAt = 300L,
                useCount = 7,
            ),
            card("Обычная", CardFormat.EAN_8, "96385074"),
        )
        val archive = WalletArchive.encrypt(original, password)
        assertTrue(WalletArchive.hasValidMagic(archive))
        assertEquals(original, WalletArchive.decrypt(archive, password))
    }

    @Test
    fun readsLegacyV1V2AndV3Archives() {
        listOf(1, 2, 3).forEach { version ->
            val archive = buildLegacyArchive(version, if (version >= 2) RetailerBrand.DIXY.id else null, favorite = version >= 3)
            val card = WalletArchive.decrypt(archive, password).single()
            assertEquals("legacy-$version", card.id)
            assertEquals(if (version >= 2) RetailerBrand.DIXY.id else null, card.retailerId)
            assertEquals(version >= 3, card.favorite)
            assertEquals("", card.note)
            assertEquals(null, card.colorArgb)
            assertEquals(0L, card.lastUsedAt)
            assertEquals(0, card.useCount)
        }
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
        assertFalse(WalletArchive.hasValidMagic(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun supportsAnEmptyWallet() {
        val archive = WalletArchive.encrypt(emptyList(), password)
        assertEquals(emptyList(), WalletArchive.decrypt(archive, password))
    }

    private fun buildLegacyArchive(version: Int, retailerId: String?, favorite: Boolean): ByteArray {
        val salt = ByteArray(16) { (it + 1).toByte() }
        val iv = ByteArray(12) { (it + 10).toByte() }
        val header = ByteBuffer.allocate(44)
            .put("KOSHWLT1".toByteArray(Charsets.US_ASCII))
            .putInt(version).putInt(210_000).put(salt).put(iv).array()
        val plaintext = ByteArrayOutputStream().also { raw ->
            DataOutputStream(raw).use { out ->
                fun writeStr(s: String) {
                    val b = s.toByteArray(Charsets.UTF_8)
                    out.writeInt(b.size)
                    out.write(b)
                }
                out.writeInt(1)
                writeStr("legacy-$version")
                writeStr("Старая карта")
                writeStr(CardFormat.CODE_128.name)
                writeStr("000123")
                out.writeLong(1L)
                out.writeLong(2L)
                if (version >= 2) writeStr(retailerId.orEmpty())
                if (version >= 3) out.writeBoolean(favorite)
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
        return header + cipher.doFinal(plaintext)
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
