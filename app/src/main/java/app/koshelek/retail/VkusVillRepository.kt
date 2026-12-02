package app.koshelek.retail

import app.koshelek.security.EncryptedSessionStore
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class VkusVillAccount(val phone: String, val number: String, val balance: String?)

class VkusVillRepository(private val sessions: EncryptedSessionStore) {
    fun isSignedIn(): Boolean = sessions.read() != null

    suspend fun requestOtp(phone: String) = withContext(Dispatchers.IO) {
        require(phone.filter(Char::isDigit).length >= 10) { "Введите номер телефона полностью" }
        request("POST", "v1/user/otp/auth", JSONObject().put("phone", phone))
        Unit
    }

    suspend fun confirmOtp(phone: String, otp: String): VkusVillAccount = withContext(Dispatchers.IO) {
        val result = request("POST", "v1/user/otp/confirm/auth", JSONObject()
            .put("phone", phone).put("is_news", 0).put("otp", otp))
        val payload = result.optJSONObject("data") ?: result
        val access = payload.optString("access_token").ifBlank { payload.optString("token") }
        val refresh = payload.optString("refresh_token")
        val number = payload.optString("number")
        if (access.isBlank() || refresh.isBlank() || number.isBlank()) {
            throw IllegalStateException("VkusVill не вернул полный набор данных сессии")
        }
        sessions.write(JSONObject().put("phone", phone).put("number", number).put("access", access).put("refresh", refresh).toString())
        fetchAccount(false)
    }

    suspend fun refreshAccount(): VkusVillAccount = withContext(Dispatchers.IO) { fetchAccount(true) }

    suspend fun signOut() = withContext(Dispatchers.IO) { sessions.clear() }

    private fun fetchAccount(allowRefresh: Boolean): VkusVillAccount {
        val session = JSONObject(sessions.read() ?: throw IllegalStateException("Войдите в аккаунт VkusVill"))
        val number = session.getString("number")
        val from = LocalDate.now().minusMonths(3).toString()
        val to = LocalDate.now().toString()
        val url = "user/bonus/history?number=${enc(number)}&date_from=${enc(from)}&date_to=${enc(to)}"
        val response = try { request("GET", url, null, session.getString("access")) }
        catch (error: UnauthorizedException) {
            if (!allowRefresh) throw error
            val refreshed = request("POST", "user/v1/refreshToken", JSONObject().put("refresh_token", session.getString("refresh")))
            val tokens = refreshed.optJSONObject("data") ?: refreshed
            val access = tokens.optString("access_token")
            val refresh = tokens.optString("refresh_token").ifBlank { session.getString("refresh") }
            if (access.isBlank()) throw IllegalStateException("VkusVill не обновил сессию")
            session.put("access", access).put("refresh", refresh)
            sessions.write(session.toString())
            request("GET", url, null, access)
        }
        val payload = response.optJSONObject("data") ?: response
        val total = if (payload.has("total") && !payload.isNull("total")) payload.optDouble("total").toString() else null
        return VkusVillAccount(session.optString("phone"), number, total)
    }

    private fun request(method: String, path: String, body: JSONObject?, access: String? = null): JSONObject {
        val connection = (URL(BASE + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Accept", "application/json")
            access?.let { setRequestProperty("X-VKUSVILL-TOKEN-ACCESS", it) }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code == 401) throw UnauthorizedException()
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = runCatching { JSONObject(text).optString("message") }.getOrNull().orEmpty()
                throw IllegalStateException("VkusVill HTTP $code${detail.takeIf(String::isNotBlank)?.let { ": $it" }.orEmpty()}")
            }
            val json = JSONObject(text)
            if (json.has("success") && json.optBoolean("success") == false) {
                throw IllegalStateException(json.optString("message").ifBlank { "VkusVill отклонил запрос" })
            }
            return json
        } finally { connection.disconnect() }
    }

    private class UnauthorizedException : IllegalStateException("Сессия истекла")
    private companion object {
        const val BASE = "https://mobile.vkusvill.ru/api/"
        fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
    }
}
