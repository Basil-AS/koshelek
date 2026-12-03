package app.koshelek.retail

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class X5SessionRulesTest {
    @Test
    fun pkceMatchesOfficialVerifierSizeAndRfc7636S256Encoding() {
        val verifier = newX5PkceVerifier()
        assertEquals(86, verifier.length)
        assertTrue(verifier.all { it.isLetterOrDigit() || it == '-' || it == '_' })
        assertEquals(43, x5PkceS256Challenge(verifier).length)

        val rfcVerifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", x5PkceS256Challenge(rfcVerifier))
    }

    @Test
    fun usesOfficialX5RedirectUri() {
        assertEquals("x5id.tcx.kmp://oauth2redirect", X5_REDIRECT_URI)
    }

    @Test
    fun usesOfficialX5LoyaltyAuthorizationHeader() {
        assertEquals("X-Authorization", X5_LOYALTY_AUTH_HEADER)
    }

    @Test
    fun exposesOnlyAllowlistedOAuthErrorCode() {
        val exchangeFailure = x5UnauthorizedException(
            refreshRequest = false,
            responseBody = """{"error":"invalid_client","error_description":"secret access token"}""",
        )
        assertEquals("X5 ID HTTP 401: invalid_client", exchangeFailure.message)
        assertTrue("secret access token" !in exchangeFailure.message.orEmpty())
        assertFailsWith<RetailerSessionExpiredException> {
            throw x5UnauthorizedException(refreshRequest = true, responseBody = "")
        }
        assertEquals("unauthorized", x5OAuthErrorCode(
            """{"error":"token=private-value","error_description":"private data"}""",
        ))
        assertEquals("unauthorized", x5OAuthErrorCode("not-json"))
    }

    @Test
    fun redactsArbitraryHttpErrorPayloads() {
        val secret = "secret_access_token=do-not-show"
        assertEquals("X5 ID HTTP 400: invalid_grant", x5SafeHttpError(
            400, """{"error":"invalid_grant","error_description":"$secret"}""",
        ))
        assertEquals("X5 ID HTTP 403", x5SafeHttpError(
            403, "<html><body>$secret</body></html>",
        ))
        assertEquals("X5 ID HTTP 429", x5SafeHttpError(
            429, """{"message":"$secret","request_id":"private"}""",
        ))
        assertEquals("X5 ID HTTP 401: unauthorized", x5SafeHttpError(401, "not json"))
    }

    private val started = 1_000L

    @Test
    fun acceptsExactCallbackAndDecodesAuthorizationCode() {
        val callback = validate("$X5_REDIRECT_URI?state=expected&code=a%2Bb%3Dc")
        assertEquals("a+b=c", callback.code)
        assertNull(callback.error)
    }

    @Test
    fun rejectsForeignOriginPathFragmentAndDuplicateState() {
        listOf(
            "https://oauth2redirect?state=expected&code=secret",
            "x5id.tcx://oauth2redirect?state=expected&code=secret",
            "x5id.tcx://other?state=expected&code=secret",
            "$X5_REDIRECT_URI/extra?state=expected&code=secret",
            "$X5_REDIRECT_URI?state=expected&code=secret#fragment",
            "$X5_REDIRECT_URI?state=wrong&state=expected&code=secret",
            "$X5_REDIRECT_URI?state=expected&code=one&code=two",
        ).forEach { uri -> assertFailsWith<IllegalArgumentException>(uri) { validate(uri) } }
    }

    @Test
    fun rejectsWrongMissingExpiredAndConsumedState() {
        assertFailsWith<IllegalArgumentException> { validate("$X5_REDIRECT_URI?state=other&code=code") }
        assertFailsWith<IllegalArgumentException> { validate("$X5_REDIRECT_URI?code=code") }
        assertFailsWith<IllegalArgumentException> {
            validateX5Callback("$X5_REDIRECT_URI?state=expected&code=code", "expected", started,
                started + X5_LOGIN_TIMEOUT_MILLIS)
        }
        assertFailsWith<IllegalArgumentException> {
            validateX5Callback("$X5_REDIRECT_URI?state=expected&code=code", "", 0, started)
        }
        assertFailsWith<IllegalArgumentException> {
            validateX5Callback("$X5_REDIRECT_URI?state=expected&code=code", "expected", started, started - 1)
        }
    }

    @Test
    fun providerCancellationStillRequiresValidState() {
        val callback = validate("$X5_REDIRECT_URI?state=expected&error=access_denied")
        assertNull(callback.code)
        assertEquals("access_denied", callback.error)
        assertFailsWith<IllegalArgumentException> { validate("$X5_REDIRECT_URI?error=access_denied") }
    }

    @Test
    fun expiresCodeAtBoundaryWithoutExtendingForNetworkTime() {
        assertEquals(30, remainingBarcodeSeconds(30, 1_000, 1_000)?.toInt())
        assertEquals(25, remainingBarcodeSeconds(30, 1_000, 6_000)?.toInt())
        assertEquals(1, remainingBarcodeSeconds(30, 1_000, 30_999)?.toInt())
        assertEquals(0, remainingBarcodeSeconds(30, 1_000, 31_000)?.toInt())
        assertEquals(0, remainingBarcodeSeconds(30, 1_000, 60_000)?.toInt())
    }

    @Test
    fun unknownLifetimeAndClockResetCannotCreateUsableCode() {
        assertNull(remainingBarcodeSeconds(0, 1_000, 1_000))
        assertNull(remainingBarcodeSeconds(-1, 1_000, 1_000))
        assertEquals(0, remainingBarcodeSeconds(30, 1_000, 0)?.toInt())
    }

    private fun validate(uri: String) = validateX5Callback(uri, "expected", started, started + 1)
}
