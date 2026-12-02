package app.koshelek.retail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MagnitOtpRequestTest {
    @Test
    fun sendsOnlyRealOtpFieldsAndDoesNotInventChallengeData() {
        val request = buildMagnitOtpRequestFields("loyalty-mobile", "+79990000000")

        assertEquals("loyalty-mobile", request["aud"])
        assertEquals("+79990000000", request["phone"])
        assertEquals(true, request["forceSMS"])
        assertFalse(request.containsKey("captcha-token"))
    }
}
