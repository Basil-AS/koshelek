package app.koshelek.retail

import android.content.Context
import android.os.Build
import app.koshelek.security.EncryptedSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.OffsetDateTime
import java.time.ZoneOffset

data class MagnitIdProfile(val phone: String, val name: String?)
data class MagnitLoyaltyData(
    val cardNumber: String,
    val qrPayload: String,
    val status: String?,
    val points: Int?,
    val expiringPoints: Int?,
    val qrSecondsRemaining: Int,
    val totpKey: String?,
    val totpStepSeconds: Int,
    val totpDigits: Int,
)

class MagnitIdRepository(private val context: Context, private val sessions: EncryptedSessionStore) {
    private val loyaltyState = MutableStateFlow<MagnitLoyaltyData?>(null)
    val loyalty = loyaltyState.asStateFlow()
    suspend fun requestOtp(phone: String): String = withContext(Dispatchers.IO) {
        require(phone.filter(Char::isDigit).length >= 10) { "Введите номер телефона полностью" }
        val normalized = phone.filter { it.isDigit() || it == '+' }
        val result = call("POST", "v1/auth/otp", JSONObject(buildMagnitOtpRequestFields(AUDIENCE, normalized)),
            extraHeaders = mapOf("auth-phone-number" to normalized))
        result.optString("attemptId").takeIf(String::isNotBlank)
            ?: throw IllegalStateException("Magnit не вернул идентификатор OTP-запроса")
    }

    suspend fun confirmOtp(phone: String, attemptId: String, code: String): MagnitIdProfile = withContext(Dispatchers.IO) {
        val normalized = phone.filter { it.isDigit() || it == '+' }
        val checked = call("POST", "v1/auth/otp/check", JSONObject()
            .put("attemptId", attemptId).put("aud", AUDIENCE).put("code", code).put("phone", normalized))
        val magnitIdCode = checked.optString("magnitIDCode")
        if (magnitIdCode.isBlank()) throw IllegalStateException("Magnit не подтвердил OTP")
        val tokenResult = call("POST", "v1/auth/token", JSONObject().put("aud", AUDIENCE).put("magnitIdCode", magnitIdCode))
        val access = tokenResult.optString("accessToken")
        val refresh = tokenResult.optString("refreshToken")
        if (access.isBlank() || refresh.isBlank()) throw IllegalStateException("Magnit не вернул токены сессии")
        sessions.write(JSONObject().put("phone", normalized).put("access", access).put("refresh", refresh).toString())
        getProfile(false)
    }

    fun isSignedIn(): Boolean = sessions.read() != null

    suspend fun refreshProfile(): MagnitIdProfile = withContext(Dispatchers.IO) { getProfile(true) }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        sessions.clear()
        loyaltyState.value = null
    }

    private fun getProfile(allowRefresh: Boolean): MagnitIdProfile {
        val session = JSONObject(sessions.read() ?: throw IllegalStateException("Войдите в Magnit ID"))
        val result = sessionRequest("GET", "v1/profile", null, allowRefresh)
        return MagnitIdProfile(
            phone = result.optString("phone").ifBlank { session.optString("phone") },
            name = listOf(result.optString("firstName"), result.optString("lastName"))
                .filter { it.isNotBlank() && it != "null" }.joinToString(" ").ifBlank { null },
        )
    }

    suspend fun refreshLoyaltyData(): MagnitLoyaltyData = withContext(Dispatchers.IO) {
        val cardsResponse = sessionRequest("GET", "v2/user/cards", null, refreshIfUnauthorized = true, gateway = true)
        val cardsBody = cardsResponse.optJSONObject("data") ?: cardsResponse
        val identifiers = cardsBody.optJSONArray("identifiers") ?: cardsBody.optJSONArray("cards")
            ?: throw IllegalStateException("Magnit не вернул список карт")
        val card = (0 until identifiers.length()).mapNotNull(identifiers::optJSONObject)
            .firstOrNull { it.optString("identifierNo").isNotBlank() }
            ?: throw IllegalStateException("Magnit не вернул активную карту")
        val number = card.optString("identifierNo")
        val totp = card.optJSONObject("totp")
        val key = totp?.optString("key")?.takeIf(String::isNotBlank)
        val step = (totp?.optInt("step", 30) ?: 30).coerceIn(1, 300)
        val digits = (totp?.optInt("length", 6) ?: 6).coerceIn(4, 10)
        val clock = readServerTimeDiff()
        val balanceResponse = sessionRequest("GET", "v2/user/balance?includeExpiringBalances=true", null, refreshIfUnauthorized = true, gateway = true)
        val balance = balanceResponse.optJSONObject("data") ?: balanceResponse
        val points = balance.optInt("totalPointBalance", Int.MIN_VALUE).takeUnless { it == Int.MIN_VALUE }
        val expiring = balance.optInt("totalExpressPoints", Int.MIN_VALUE).takeUnless { it == Int.MIN_VALUE }
        buildLoyaltyData(number, card.optString("statusName").takeIf(String::isNotBlank), points, expiring, key, step, digits, clock)
            .also { loyaltyState.value = it }
    }

    fun refreshQrCode() {
        val current = loyaltyState.value ?: return
        val session = runCatching { JSONObject(sessions.read() ?: return) }.getOrNull() ?: return
        loyaltyState.value = buildLoyaltyData(
            current.cardNumber, current.status, current.points, current.expiringPoints,
            current.totpKey, current.totpStepSeconds, current.totpDigits, session.optLong("timeDiffMs"),
        )
    }

    private fun buildLoyaltyData(
        number: String, status: String?, points: Int?, expiring: Int?, key: String?, step: Int, digits: Int, timeDiffMs: Long,
    ): MagnitLoyaltyData {
        val adjustedTime = System.currentTimeMillis() + timeDiffMs
        val code = key?.let { MagnitTotp.generate(it, adjustedTime, step, digits) }
        val secondsRemaining = (step - ((adjustedTime / 1000L) % step).toInt()).coerceAtLeast(1)
        // The Magnit APK formats the QR payload as "E" + identifier + "T" + TOTP,
        // and falls back to "E" + identifier when the card has no TOTP fields.
        val payload = if (code == null) "E$number" else "E${number}T$code"
        return MagnitLoyaltyData(number, payload, status, points, expiring, secondsRemaining, key, step, digits)
    }

    private fun readServerTimeDiff(): Long {
        val userTime = OffsetDateTime.now(ZoneOffset.UTC).toString()
        val response = sessionRequest("POST", "v1/user/serverTime", JSONObject().put("userTime", userTime), refreshIfUnauthorized = true, gateway = true)
        val diff = response.optLong("timeDiff", Long.MIN_VALUE)
        if (diff == Long.MIN_VALUE) throw IllegalStateException("Magnit не вернул смещение времени для QR")
        val session = JSONObject(sessions.read() ?: "{}").put("timeDiffMs", diff)
        sessions.write(session.toString())
        return diff
    }

    private fun sessionRequest(method: String, path: String, body: JSONObject?, refreshIfUnauthorized: Boolean, gateway: Boolean = false): JSONObject {
        val session = JSONObject(sessions.read() ?: throw IllegalStateException("Войдите в Magnit ID"))
        val access = session.optString("access")
        val base = if (gateway) GATEWAY_BASE else ID_BASE
        try {
            return call(method, path, body, access, baseUrl = base)
        } catch (_: UnauthorizedException) {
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

internal object MagnitTotp {
    fun generate(hexKey: String, timeMillis: Long, stepSeconds: Int, digits: Int): String? = runCatching {
        require(hexKey.isNotEmpty() && hexKey.length % 2 == 0 && hexKey.all { it.digitToIntOrNull(16) != null })
        require(stepSeconds > 0 && digits in 1..10)
        val key = ByteArray(hexKey.length / 2) { index -> hexKey.substring(index * 2, index * 2 + 2).toInt(16).toByte() }
        val counter = (timeMillis / 1000L) / stepSeconds
        val message = ByteArray(8) { index -> (counter ushr (56 - index * 8)).toByte() }
        val mac = javax.crypto.Mac.getInstance("HmacSHA1")
        mac.init(javax.crypto.spec.SecretKeySpec(key, "HmacSHA1"))
        val hash = mac.doFinal(message)
        val offset = hash.last().toInt() and 0x0f
        val binary = ((hash[offset].toInt() and 0x7f) shl 24) or
            ((hash[offset + 1].toInt() and 0xff) shl 16) or
            ((hash[offset + 2].toInt() and 0xff) shl 8) or
            (hash[offset + 3].toInt() and 0xff)
        val modulus = (0 until digits).fold(1L) { value, _ -> value * 10L }
        (binary.toLong() % modulus).toString().padStart(digits, '0')
    }.getOrNull()
}

internal fun buildMagnitOtpRequestFields(audience: String, phone: String): Map<String, Any> = mapOf(
    "aud" to audience,
    "phone" to phone,
    "forceSMS" to true,
)
