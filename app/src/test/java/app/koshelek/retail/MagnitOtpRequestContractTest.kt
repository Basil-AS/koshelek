package app.koshelek.retail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MagnitOtpRequestContractTest {
    @Test
    fun onlyCompleteEncryptedTokenPairCountsAsSession() {
        assertTrue(hasMagnitSessionTokens("access-sample", "refresh-sample"))
        assertFalse(hasMagnitSessionTokens(null, "refresh-sample"))
        assertFalse(hasMagnitSessionTokens("access-sample", ""))
        assertFalse(hasMagnitSessionTokens("null", "refresh-sample"))
        assertFalse(hasMagnitSessionTokens("access-sample", "null"))
    }

    @Test
    fun matchesOfficialOtpBodyFieldsAndValues() {
        val body = MagnitOtpRequestContract.body("loyalty-mobile", "+70000000000")

        assertEquals(setOf("aud", "phone", "captcha-token", "forceSMS"), body.keys)
        assertEquals("loyalty-mobile", body["aud"])
        assertEquals("+70000000000", body["phone"])
        assertEquals("captcha-token", body["captcha-token"])
        assertEquals(true, body["forceSMS"])
        assertTrue("clientName" !in body)
    }
}
