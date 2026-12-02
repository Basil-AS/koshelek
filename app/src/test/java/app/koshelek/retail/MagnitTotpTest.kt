package app.koshelek.retail

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MagnitTotpTest {
    @Test
    fun matchesRfc6238Sha1VectorsUsedByCardTotp() {
        val secretHex = "3132333435363738393031323334353637383930"

        assertEquals("94287082", MagnitTotp.generate(secretHex, 59_000, 30, 8))
        assertEquals("07081804", MagnitTotp.generate(secretHex, 1_111_111_109_000, 30, 8))
        assertEquals("14050471", MagnitTotp.generate(secretHex, 1_111_111_111_000, 30, 8))
        assertEquals("89005924", MagnitTotp.generate(secretHex, 1_234_567_890_000, 30, 8))
    }

    @Test
    fun rejectsMalformedKeysAndInvalidParameters() {
        assertNull(MagnitTotp.generate("not-hex", 59_000, 30, 6))
        assertNull(MagnitTotp.generate("ab", 59_000, 0, 6))
        assertNull(MagnitTotp.generate("ab", 59_000, 30, 11))
        assertNull(MagnitTotp.generate("ab", -1, 30, 6))
    }

    @Test
    fun invalidDynamicKeyNeverBecomesStaticCardQr() {
        assertNull(buildMagnitQr("000123", "not-hex", 30, 6, 59_000))
        assertNull(buildMagnitQr("000123", "abc", 30, 6, 59_000))
        assertNull(buildMagnitQr("000123", null, 30, 6, 59_000))
    }

    @Test
    fun missingClockOrTotpParametersNeverUseInventedDefaults() {
        val key = "3132333435363738393031323334353637383930"
        assertNull(buildMagnitQr("000123", key, null, 6, 59_000))
        assertNull(buildMagnitQr("000123", key, 30, null, 59_000))
        assertNull(buildMagnitQr("000123", key, 30, 6, null))
    }

    @Test
    fun unsupportedTotpParametersAreRejectedInsteadOfClamped() {
        val key = "3132333435363738393031323334353637383930"
        assertNull(buildMagnitQr("000123", key, 0, 6, 59_000))
        assertNull(buildMagnitQr("000123", key, 301, 6, 59_000))
        assertNull(buildMagnitQr("000123", key, 30, 3, 59_000))
        assertNull(buildMagnitQr("000123", key, 30, 11, 59_000))
        assertNull(buildMagnitQr("000123", key, 30, 6, -1))
    }

    @Test
    fun dynamicPayloadPreservesCardNumberAndKnownTotpVector() {
        val key = "3132333435363738393031323334353637383930"
        val qr = buildMagnitQr("000123", key, 30, 8, 59_000)
        assertEquals("E000123T94287082", qr?.payload)
        assertEquals(1, qr?.secondsRemaining)
        assertEquals(30, buildMagnitQr("000123", key, 30, 8, 60_000)?.secondsRemaining)
    }
}
