package app.koshelek.retail

import android.content.Context
import android.os.Build
import app.koshelek.security.EncryptedSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class MagnitIdProfile(val phone: String, val name: String?)

class MagnitIdRepository(private val context: Context, private val sessions: EncryptedSessionStore) {
    private val sessionMutex = Mutex()

    suspend fun requestOtp(phone: String): String = withContext(Dispatchers.IO) { sessionMutex.withLock {
        val normalized = normalizePhone(phone)
        val result = call("POST", "v1/auth/otp", JSONObject()
            .put("aud", AUDIENCE).put("phone", normalized).put("forceSMS", true),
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
        getProfile(false)
    } }

    fun isSignedIn(): Boolean = sessions.read() != null

    suspend fun refreshProfile(): MagnitIdProfile = withContext(Dispatchers.IO) { sessionMutex.withLock { getProfile(true) } }

    suspend fun signOut() = withContext(Dispatchers.IO) { sessionMutex.withLock { sessions.clear() } }

    private fun getProfile(allowRefresh: Boolean): MagnitIdProfile {
        val session = JSONObject(sessions.read() ?: throw IllegalStateException("Войдите в Magnit ID"))
        val result = try { call("GET", "v1/profile", null, session.optString("access")) }
        catch (_: UnauthorizedException) {
            if (!allowRefresh) throw IllegalStateException("Сессия Magnit ID истекла")
            val refreshed = call("POST", "v1/auth/token", JSONObject()
                .put("aud", AUDIENCE).put("refreshToken", session.getString("refresh")))
            val access = refreshed.optString("accessToken")
            val refresh = refreshed.optString("refreshToken").ifBlank { session.getString("refresh") }
            if (access.isBlank()) throw IllegalStateException("Magnit не обновил сессию")
            session.put("access", access).put("refresh", refresh)
            sessions.write(session.toString())
            call("GET", "v1/profile", null, access)
        }
        return MagnitIdProfile(
            phone = result.optString("phone").ifBlank { session.optString("phone") },
            name = listOf(result.optString("firstName"), result.optString("lastName"))
                .filter { it.isNotBlank() && it != "null" }.joinToString(" ").ifBlank { null },
        )
    }

    private fun call(method: String, path: String, body: JSONObject?, access: String? = null, extraHeaders: Map<String, String> = emptyMap()): JSONObject {
        val connection = (URL(BASE + path).openConnection() as HttpURLConnection).apply {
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
                val detail = runCatching { JSONObject(text).optString("message") }.getOrNull().orEmpty()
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
        const val BASE = "https://id.magnit.ru/"
        const val AUDIENCE = "loyalty-mobile"
    }
}
