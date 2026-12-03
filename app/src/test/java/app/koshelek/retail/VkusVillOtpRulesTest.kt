package app.koshelek.retail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VkusVillOtpRulesTest {
    @Test
    fun omitsOptionalCardNumberWhenUserHasNoStoredCardNumber() {
        val payload = vkusVillOtpAuthPayload("+79990000000", null)

        assertEquals("+79990000000", payload.phone)
        assertNull(payload.number)
    }

    @Test
    fun keepsOptionalCardNumberWhenPresent() {
        assertEquals("1234567890", vkusVillOtpAuthPayload("+79990000000", "1234567890").number)
    }

    @Test
    fun treatsBlankOptionalCardNumberAsAbsent() {
        assertNull(vkusVillOtpAuthPayload("+79990000000", " ").number)
    }

    @Test
    fun encodesOfficialAnonymousCardRequestAsFormData() {
        assertEquals("device_id=device%2Fwith+space", encodeVkusVillForm(mapOf("device_id" to "device/with space")))
    }

    @Test
    fun selectsStructuredErrorTextWithoutFallingBackToPrivateFields() {
        assertEquals("invalid payload", firstVkusVillHttpErrorDetail(mapOf(
            "trace" to "private trace", "message" to "invalid payload", "token" to "private token",
        )))
        assertNull(firstVkusVillHttpErrorDetail(mapOf("trace" to "private trace", "token" to "private token")))
    }

    @Test
    fun sendsStoredGuestCardNumberOnOtpConfirmationWithoutEnablingNews() {
        val payload = vkusVillOtpConfirmPayload("+79990000000", "123456", "9876543210")

        assertEquals("9876543210", payload.number)
        assertEquals(0, payload.isNews)
    }

    @Test
    fun omitsGuestCardNumberWhenItWasNotCreated() {
        assertNull(vkusVillOtpConfirmPayload("+79990000000", "123456", null).number)
    }

    @Test
    fun keepsOnlyGuestCardMaterialWhenTheAuthenticatedSessionExpires() {
        val retained = vkusVillSessionAfterAuthExpiry(mapOf(
            "anonymousNumber" to "guest-card",
            "anonymousToken" to "guest-token",
            "phone" to "private-phone",
            "number" to "account-card",
            "access" to "access-secret",
            "refresh" to "refresh-secret",
            "token" to "legacy-token",
        ))

        assertEquals(mapOf("anonymousNumber" to "guest-card", "anonymousToken" to "guest-token"), retained)
    }

    @Test
    fun clearsEverythingWhenThereIsNoGuestCardToPreserve() {
        assertEquals(emptyMap<String, String>(), vkusVillSessionAfterAuthExpiry(mapOf(
            "phone" to "private-phone", "access" to "access-secret", "refresh" to "refresh-secret",
        )))
    }
}
