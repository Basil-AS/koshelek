package app.koshelek.retail

import android.content.Context
import android.os.Build
import app.koshelek.security.EncryptedSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.OffsetDateTime
import java.time.ZoneOffset

data class MagnitIdProfile(val phone: String, val name: String?)
data class MagnitLoyaltyData(
    val cardNumber: String,
    val qrPayload: String?,
    val status: String?,
    val points: Int?,
    val expiringPoints: Int?,
    val qrSecondsRemaining: Int?,
    val totpKey: String?,
    val totpStepSeconds: Int?,
    val totpDigits: Int?,
    val qrUnavailableReason: String?,
)

class MagnitIdRepository(private val context: Context, private val sessions: EncryptedSessionStore) {
    private val sessionMutex = Mutex()
    private val loyaltyState = MutableStateFlow<MagnitLoyaltyData?>(null)
    val loyalty = loyaltyState.asStateFlow()
    private var serverTimeDiffMillis: Long? = null

    suspend fun requestOtp(phone: String): String = withContext(Dispatchers.IO) { sessionMutex.withLock {
        val normalized = normalizePhone(phone)
        val result = call("POST", "v1/auth/otp", JSONObject().apply {
            MagnitOtpRequestContract.body(AUDIENCE, normalized).forEach { (key, value) -> put(key, value) }
        },
            extraHeaders = mapOf("auth-phone-number" to normalized))
        result.optString("attemptId").takeIf(String::isNotBlank)
            ?: throw IllegalStateException("Magnit не вернул идентификатор OTP-запроса")
    } }

    suspend fun confirmOtp(phone: String, attemptId: String, code: String): MagnitIdProfile = withContext(Dispatchers.IO) { sessionMutex.withLock {
        val normalized = normalizePhone(phone)
        require(attemptId.isNotBlank() && code.matches(Regex("^[0-9]{4,8}$"))) { "Проверьте код из SMS" }
        val checked = call("POST", "v1/auth/otp/check", JSONObject()
            .put("attemptId", attemptId).put("aud", AUDIENCE).put("code", code).put("phone", normalized))
        val magnitIdCode = checked.optString("magnitIDCode")
        if (magnitIdCode.isBlank()) throw IllegalStateException("Magnit не подтвердил OTP")
        val tokenResult = call("POST", "v1/auth/token", JSONObject().put("aud", AUDIENCE).put("magnitIdCode", magnitIdCode))
        val access = tokenResult.optString("accessToken")
        val refresh = tokenResult.optString("refreshToken")
        if (access.isBlank() || refresh.isBlank()) throw IllegalStateException("Magnit не вернул токены сессии")
        sessions.write(JSONObject().put("phone", normalized).put("access", access).put("refresh", refresh).toString())
        loyaltyState.value = null
        serverTimeDiffMillis = null
        getProfile(false)
    } }

    fun isSignedIn(): Boolean = runCatching {
        JSONObject(sessions.read() ?: "{}").let { session ->
            hasMagnitSessionTokens(session.optString("access"), session.optString("refresh"))
        }
    }.getOrDefault(false)

    suspend fun refreshProfile(): MagnitIdProfile = withContext(Dispatchers.IO) { sessionMutex.withLock { getProfile(true) } }

    suspend fun signOut() = withContext(Dispatchers.IO) { sessionMutex.withLock {
        sessions.clear()
        loyaltyState.value = null
        serverTimeDiffMillis = null
    } }

    private fun getProfile(allowRefresh: Boolean): MagnitIdProfile {
        val session = JSONObject(sessions.read() ?: throw IllegalStateException("Войдите в Magnit ID"))
        val result = sessionRequest("GET", "v1/profile", null, allowRefresh)
        return MagnitIdProfile(
            phone = result.optString("phone").ifBlank { session.optString("phone") },
            name = listOf(result.optString("firstName"), result.optString("lastName"))
                .filter { it.isNotBlank() && it != "null" }.joinToString(" ").ifBlank { null },
        )
    }

    suspend fun refreshLoyaltyData(): MagnitLoyaltyData = withContext(Dispatchers.IO) { sessionMutex.withLock {
        val cardsResponse = sessionRequest("GET", "v2/user/cards", null, refreshIfUnauthorized = true, gateway = true)
        val cardsBody = cardsResponse.optJSONObject("data") ?: cardsResponse
        val identifiers = cardsBody.optJSONArray("identifiers") ?: cardsBody.optJSONArray("cards")
            ?: throw IllegalStateException("Magnit не вернул список карт")
        val card = (0 until identifiers.length()).mapNotNull(identifiers::optJSONObject)
            .firstOrNull { it.optString("identifierNo").let { number -> number.isNotBlank() && number != "null" } }
            ?: throw IllegalStateException("Magnit не вернул карту с номером")
        val number = card.optString("identifierNo")
        val totp = card.optJSONObject("totp")
        val key = totp?.optString("key")?.takeIf { it.isNotBlank() && it != "null" }
        val step = totp?.opt("step")?.toString()?.toIntOrNull()
        val digits = totp?.opt("length")?.toString()?.toIntOrNull()
        val status = card.optString("statusName").takeIf { it.isNotBlank() && it != "null" }
        // Keep the returned account metadata even when the clock or QR parameters are unavailable.
        loyaltyState.value = buildLoyaltyData(number, status, null, null, key, step, digits, null)
        val clock = try { readServerTimeDiff() }
        catch (error: CancellationException) { throw error }
        catch (_: Exception) { null }
        val balanceResponse = sessionRequest("GET", "v2/user/balance?includeExpiringBalances=true", null, refreshIfUnauthorized = true, gateway = true)
        val balance = balanceResponse.optJSONObject("data") ?: balanceResponse
        val points = balance.optInt("totalPointBalance", Int.MIN_VALUE).takeUnless { it == Int.MIN_VALUE }
        val expiring = balance.optInt("totalExpressPoints", Int.MIN_VALUE).takeUnless { it == Int.MIN_VALUE }
        serverTimeDiffMillis = clock
        buildLoyaltyData(number, status, points, expiring, key, step, digits, clock)
            .also { loyaltyState.value = it }
    } }

    suspend fun refreshQrCode() = withContext(Dispatchers.IO) { sessionMutex.withLock {
        val current = loyaltyState.value ?: return@withLock
        loyaltyState.value = buildLoyaltyData(
            current.cardNumber, current.status, current.points, current.expiringPoints,
            current.totpKey, current.totpStepSeconds, current.totpDigits, serverTimeDiffMillis,
        )
    } }

    private fun buildLoyaltyData(
        number: String, status: String?, points: Int?, expiring: Int?, key: String?, step: Int?, digits: Int?, timeDiffMs: Long?,
    ): MagnitLoyaltyData {
        val adjustedTime = timeDiffMs?.let { runCatching { Math.addExact(System.currentTimeMillis(), it) }.getOrNull() }
        val qr = buildMagnitQr(number, key, step, digits, adjustedTime)
        return MagnitLoyaltyData(number, qr?.payload, status, points, expiring, qr?.secondsRemaining, key, step, digits,
            if (qr == null) "Кассовый код недоступен: параметры карты или времени не подтверждены." else null)
    }

    private fun readServerTimeDiff(): Long? {
        val userTime = OffsetDateTime.now(ZoneOffset.UTC).toString()
        val response = sessionRequest("POST", "v1/user/serverTime", JSONObject().put("userTime", userTime), refreshIfUnauthorized = true, gateway = true)
        val diff = response.optLong("timeDiff", Long.MIN_VALUE)
        return diff.takeUnless { it == Long.MIN_VALUE }
    }

    private fun sessionRequest(method: String, path: String, body: JSONObject?, refreshIfUnauthorized: Boolean, gateway: Boolean = false): JSONObject {
        val session = JSONObject(sessions.read() ?: throw IllegalStateException("Войдите в Magnit ID"))
        val access = session.optString("access")
        val base = if (gateway) GATEWAY_BASE else ID_BASE
        try {
            return call(method, path, body, access, baseUrl = base)
        } catch (_: UnauthorizedException) {
            serverTimeDiffMillis = null
            loyaltyState.value = loyaltyState.value?.copy(qrPayload = null, qrSecondsRemaining = null,
                qrUnavailableReason = "Сессия истекла. Обновите данные карты.")
            if (!refreshIfUnauthorized) throw IllegalStateException("Сессия Magnit ID истекла")
            val refreshed = call("POST", "v1/auth/token", JSONObject()
                .put("aud", AUDIENCE).put("refreshToken", session.getString("refresh")))
            val newAccess = refreshed.optString("accessToken")
            val newRefresh = refreshed.optString("refreshToken").ifBlank { session.getString("refresh") }
            if (newAccess.isBlank()) throw IllegalStateException("Magnit не обновил сессию")
            session.put("access", newAccess).put("refresh", newRefresh)
            sessions.write(session.toString())
            return call(method, path, body, newAccess, baseUrl = base)
        }
    }

    private fun call(method: String, path: String, body: JSONObject?, access: String? = null, extraHeaders: Map<String, String> = emptyMap(), baseUrl: String = ID_BASE): JSONObject {
        val connection = (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = false
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("x-app-version", "8.132.0")
            setRequestProperty("x-device-id", deviceId())
            setRequestProperty("x-device-platform", "Android")
            setRequestProperty("x-platform-version", Build.VERSION.SDK_INT.toString())
            extraHeaders.forEach { (key, value) -> setRequestProperty(key, value) }
            access?.let { setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code == 401) throw UnauthorizedException()
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = runCatching { JSONObject(text).let { body ->
                    sequenceOf("message", "error_description", "error", "detail", "title")
                        .map { body.optString(it) }.firstOrNull { it.isNotBlank() && it != "null" }.orEmpty()
                } }.getOrNull().orEmpty().take(240)
                throw IllegalStateException("Magnit ID HTTP $code${detail.takeIf(String::isNotBlank)?.let { ": $it" }.orEmpty()}")
            }
            return JSONObject(text)
        } finally { connection.disconnect() }
    }

    private class UnauthorizedException : IllegalStateException()
    private fun normalizePhone(phone: String): String {
        val normalized = phone.filter { it in '0'..'9' || it == '+' }
        require(normalized.matches(Regex("^\\+?[0-9]{10,15}$"))) { "Введите номер телефона полностью" }
        return normalized
    }
    private fun deviceId(): String = context.getSharedPreferences("magnit_client", Context.MODE_PRIVATE).let { prefs ->
        prefs.getString("device_id", null) ?: java.util.UUID.randomUUID().toString().also {
            check(prefs.edit().putString("device_id", it).commit())
        }
    }
    private companion object {
        const val ID_BASE = "https://id.magnit.ru/"
        const val GATEWAY_BASE = "https://middle-api.magnit.ru/"
        const val AUDIENCE = "loyalty-mobile"
    }
}

internal object MagnitOtpRequestContract {
    const val CAPTCHA_TOKEN = "captcha-token"

    fun body(audience: String, phone: String): Map<String, Any> = linkedMapOf(
        "aud" to audience,
        "phone" to phone,
        "captcha-token" to CAPTCHA_TOKEN,
        "forceSMS" to true,
    )
}

/** A persisted JSON object, guest state, or an expired placeholder is not proof of an auth session. */
internal fun hasMagnitSessionTokens(access: String?, refresh: String?): Boolean =
    !access.isNullOrBlank() && access != "null" && !refresh.isNullOrBlank() && refresh != "null"
