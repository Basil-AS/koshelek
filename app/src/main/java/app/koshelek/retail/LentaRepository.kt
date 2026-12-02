package app.koshelek.retail

import android.os.Build
import app.koshelek.security.EncryptedSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.OffsetDateTime
import java.util.UUID

data class LentaLoyaltyCard(val number: String, val code: String, val type: String?, val status: String?)
data class LentaLoyaltyData(val cards: List<LentaLoyaltyCard>, val points: Double?, val pointsToExpire: Double?)

class LentaRepository(private val sessions: EncryptedSessionStore) {
    private val sessionMutex = Mutex()
    private val signedInState = MutableStateFlow(hasAccessToken())
    val signedIn: StateFlow<Boolean> = signedInState
    private val dataState = MutableStateFlow<LentaLoyaltyData?>(null)
    val loyaltyData: StateFlow<LentaLoyaltyData?> = dataState.asStateFlow()

    suspend fun sendCode(phone: String) = withContext(Dispatchers.IO) { sessionMutex.withLock {
        require(phone.matches(Regex("^\\+?[0-9]{10,15}$"))) { "Введите телефон в международном формате" }
        val response = requestJson("POST", "$GATEWAY/v2/auth/code/send", body = JSONObject().put("phone", phone))
        if (!response.optBoolean("sent")) throw IllegalStateException("Лента не подтвердила отправку кода")
        response
    } }

    suspend fun verifyCode(phone: String, code: String) = withContext(Dispatchers.IO) { sessionMutex.withLock {
        require(code.matches(Regex("^[0-9]{4,8}$"))) { "Проверьте код из SMS" }
        val response = requestJson("POST", "$GATEWAY/v2/auth/code/verify", body = JSONObject()
            .put("phone", phone).put("code", code))
        val jwt = response.optJSONObject("jwt") ?: throw IllegalStateException("Лента не вернула токены сессии")
        val access = jwt.optString("accessToken")
        val refresh = jwt.optString("refreshToken")
        val session = response.optString("sessionId")
        if (access.isBlank() || refresh.isBlank() || session.isBlank()) {
            throw IllegalStateException("Ответ Ленты не содержит access/refresh/session")
        }
        val saved = JSONObject(sessions.read() ?: "{}")
            .put("access", access).put("refresh", refresh).put("session", session)
            .put("passportId", response.optString("passportId"))
        sessions.write(saved.toString())
        signedInState.value = true
        dataState.value = null
    } }

    suspend fun refreshSession() = withContext(Dispatchers.IO) { sessionMutex.withLock {
        refreshStoredSession()
    } }

    private fun refreshStoredSession() {
        val saved = JSONObject(sessions.read() ?: throw IllegalStateException("Войдите в Ленту"))
        val refresh = saved.optString("refresh")
        if (refresh.isBlank()) throw IllegalStateException("Сессия Ленты не содержит refresh token")
        val response = requestJson("POST", "$GATEWAY/v1/auth/passport/token/refresh",
            body = JSONObject().put("refreshToken", refresh))
        val access = response.optString("accessToken")
        val newRefresh = response.optString("refreshToken")
        if (access.isBlank() || newRefresh.isBlank()) throw IllegalStateException("Лента не обновила сессию")
        saved.put("access", access).put("refresh", newRefresh)
        sessions.write(saved.toString())
        signedInState.value = true
    }

    suspend fun refreshLoyaltyData(): LentaLoyaltyData = withContext(Dispatchers.IO) { sessionMutex.withLock {
        val cardsResponse = authenticatedGet("$GATEWAY/v1/users/bonuscards")
        val balanceResponse = authenticatedGet("$GATEWAY/v1/users/loyalty/bonus/balance")
        val cards = cardsResponse.optJSONArray("cards") ?: JSONArray()
        val parsedCards = (0 until cards.length()).mapNotNull { index ->
            val card = cards.optJSONObject(index) ?: return@mapNotNull null
            val number = card.optString("cardNumber")
            val code = card.optString("cardCode")
            if (number.isBlank() || code.isBlank()) return@mapNotNull null
            LentaLoyaltyCard(
                number = number,
                code = code,
                type = card.optString("cardType").takeIf(String::isNotBlank),
                status = card.optString("cardStatus").takeIf(String::isNotBlank),
            )
        }
        if (parsedCards.isEmpty()) throw IllegalStateException("Лента не вернула карту с кодом")
        LentaLoyaltyData(
            cards = parsedCards,
            points = balanceResponse.takeIf { it.has("points") }?.optDouble("points"),
            pointsToExpire = balanceResponse.takeIf { it.has("pointsToExpire") }?.optDouble("pointsToExpire"),
        ).also { dataState.value = it }
    } }

    suspend fun signOut() = withContext(Dispatchers.IO) { sessionMutex.withLock {
        sessions.clear()
        signedInState.value = false
        dataState.value = null
    } }

    private fun authenticatedGet(url: String): JSONObject {
        check(hasAccessToken()) { "Войдите в Ленту" }
        return readWithSessionRefresh(
            read = { requestJson("GET", url) },
            refresh = {
                dataState.value = null
                refreshStoredSession()
            },
        )
    }

    private fun hasAccessToken() = runCatching {
        JSONObject(sessions.read() ?: "{}").optString("access").isNotBlank()
    }.getOrDefault(false)

    private fun requestJson(method: String, url: String, body: JSONObject? = null): JSONObject {
        val session = JSONObject(sessions.read() ?: "{}")
        val deviceId = session.optString("deviceId").ifBlank { UUID.randomUUID().toString() }
        if (session.optString("deviceId").isBlank()) {
            session.put("deviceId", deviceId)
            sessions.write(session.toString())
        }
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = false
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("X-Retail-Brand", "lo")
            setRequestProperty("X-Platform", "omniapp")
            setRequestProperty("Client", "Koshelek Android")
            setRequestProperty("User-Agent", "Koshelek/0.1.0 (Android ${Build.VERSION.SDK_INT})")
            setRequestProperty("LocalTime", OffsetDateTime.now().toString())
            setRequestProperty("DeviceId", deviceId)
            setRequestProperty("X-Device-ID", deviceId)
            setRequestProperty("X-Device-Brand", Build.BRAND)
            setRequestProperty("X-Device-Name", Build.MANUFACTURER)
            setRequestProperty("X-Device-OS", "Android")
            setRequestProperty("X-Device-OS-Version", Build.VERSION.SDK_INT.toString())
            if (session.optString("access").isNotBlank()) setRequestProperty("PassportAccessToken", session.getString("access"))
            if (session.optString("session").isNotBlank()) setRequestProperty("SessionToken", session.getString("session"))
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            body?.let { connection.outputStream.use { output -> output.write(it.toString().toByteArray(Charsets.UTF_8)) } }
            val status = connection.responseCode
            val text = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val detail = runCatching {
                    JSONObject(text).let { error ->
                        sequenceOf("message", "error_description", "error", "detail", "title")
                            .map { error.optString(it) }.firstOrNull { it.isNotBlank() && it != "null" }.orEmpty()
                    }
                }.getOrNull().orEmpty().take(240)
                if (status == 401) throw RetailerSessionExpiredException("Ленты")
                throw IllegalStateException("Лента HTTP $status${detail.takeIf(String::isNotBlank)?.let { ": $it" }.orEmpty()}")
            }
            val envelope = JSONObject(text)
            return envelope.optJSONObject("data") ?: envelope
        } finally { connection.disconnect() }
    }

    private companion object {
        const val GATEWAY = "https://api.lenta.com"
    }
}
