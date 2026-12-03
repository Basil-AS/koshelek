package app.koshelek.retail

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VkusVillHttpDiagnosticsTest {
    @Test
    fun exposesHtmlGatewayMessageAndRequestIdWithoutLeakingPhoneNumbers() {
        val error = formatVkusVillHttpError(
            status = 406,
            responseBody = "<html><title>Request rejected</title><p>Phone +79123456789</p></html>",
            contentType = "text/html; charset=utf-8",
            requestId = "req-123",
        )

        assertTrue(error.contains("VkusVill HTTP 406"))
        assertTrue(error.contains("Request rejected"))
        assertTrue(error.contains("type=text/html"))
        assertTrue(error.contains("request=req-123"))
        assertTrue(error.contains("[номер скрыт]"))
        assertFalse(error.contains("+79123456789"))
        assertFalse(error.contains("<html>"))
    }

    @Test
    fun rejectsNonFiniteBalanceInsteadOfDisplayingNaNOrInfinity() {
        assertTrue(vkusVillFiniteBalance(Double.NaN) == null)
        assertTrue(vkusVillFiniteBalance(Double.POSITIVE_INFINITY) == null)
        assertTrue(vkusVillFiniteBalance(Double.NEGATIVE_INFINITY) == null)
        assertTrue(vkusVillFiniteBalance(12.5) == "12.5")
        assertTrue(vkusVillFiniteBalance(0.0) == "0.0")
    }

    @Test
    fun handlesEmptyErrorResponse() {
        assertTrue(formatVkusVillHttpError(406, "", null, null).contains("VkusVill HTTP 406"))
    }

    @Test
    fun showsEndpointPathWithoutQueryParameters() {
        val error = formatVkusVillHttpError(
            status = 400,
            responseBody = "",
            contentType = "application/json",
            requestId = null,
            endpoint = "v1/user/otp/auth?phone=private",
        )
        assertTrue(error.contains("at=v1/user/otp/auth"))
        assertFalse(error.contains("private"))
    }

    @Test
    fun redactsSecretsFromStructuredErrorDetails() {
        val error = formatVkusVillHttpError(
            status = 400,
            responseBody = "",
            contentType = "application/json",
            requestId = null,
            structuredDetail = "invalid token access_token=do-not-show",
        )
        assertTrue(error.contains("invalid token"))
        assertFalse(error.contains("do-not-show"))
    }

    @Test
    fun usesStructuredApiMessageInsteadOfExposingRawJson() {
        val error = formatVkusVillHttpError(
            status = 406,
            responseBody = """{"errors":[{"message":"hidden"}],"trace":"private"}""",
            contentType = "application/json",
            requestId = "req-456",
            structuredDetail = "Нет обязательных заголовков",
        )

        assertTrue(error.contains("Нет обязательных заголовков"))
        assertTrue(error.contains("request=req-456"))
        assertFalse(error.contains("private"))
        assertFalse(error.contains("hidden"))
    }

    @Test
    fun extractsAllowlistedMessageFromNestedResponseEnvelope() {
        val fields = mapOf(
            "response_code" to 400,
            "response_message" to mapOf("message" to "invalid request", "debug" to "private +79123456789"),
            "response_data" to mapOf("phone" to "+79123456789"),
        )

        val detail = extractVkusVillNestedErrorDetail(fields).orEmpty()
        val error = formatVkusVillHttpError(400, "", "application/json", null, detail)

        assertTrue(error.contains("invalid request"))
        assertFalse(error.contains("private"))
        assertFalse(error.contains("+79123456789"))
    }
}
