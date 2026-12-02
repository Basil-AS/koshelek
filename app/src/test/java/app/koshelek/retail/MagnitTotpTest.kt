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
    }
}
