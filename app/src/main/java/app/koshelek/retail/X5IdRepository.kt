package app.koshelek.retail

import android.content.Context
import android.net.Uri
import app.koshelek.security.EncryptedSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class X5LoyaltyData(
    val barcode: String,
    val points: Int,
    val rubles: Double,
    val barcodeTtlSeconds: Int,
)

data class PyaterochkaCardData(val number: String, val type: String?, val status: String?)

class X5IdRepository(private val context: Context, private val sessions: EncryptedSessionStore) {
    private val signedInState = MutableStateFlow(
        runCatching { JSONObject(sessions.read() ?: "{}").optString("access").isNotBlank() }.getOrDefault(false),
    )
    val signedIn: StateFlow<Boolean> = signedInState
    private val loyaltyState = MutableStateFlow<X5LoyaltyData?>(null)
    val loyalty: StateFlow<X5LoyaltyData?> = loyaltyState.asStateFlow()
    private val pyaterochkaCardState = MutableStateFlow<PyaterochkaCardData?>(null)
    val pyaterochkaCard: StateFlow<PyaterochkaCardData?> = pyaterochkaCardState.asStateFlow()

    fun authorizationUrl(): String {
        val verifier = base64Url(ByteArray(32).also(SecureRandom()::nextBytes))
        val challenge = base64Url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
        val state = base64Url(ByteArray(24).also(SecureRandom()::nextBytes))
        val saved = runCatching { JSONObject(sessions.read() ?: "{}") }.getOrDefault(JSONObject())
        sessions.write(saved.put("pending_state", state).put("verifier", verifier).toString())
        return Uri.parse(AUTH_ENDPOINT).buildUpon()
            .appendQueryParameter("client_id", CLIENT_ID)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("response_mode", "query")
            .appendQueryParameter("scope", "offline_access")
            .appendQueryParameter("device_id", deviceId())
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .build().toString()
    }

    suspend fun completeRedirect(uri: Uri): String = withContext(Dispatchers.IO) {
        val pending = JSONObject(sessions.read() ?: throw IllegalStateException("Состояние входа X5 потеряно"))
        val returnedState = uri.getQueryParameter("state")
        if (returnedState.isNullOrBlank() || returnedState != pending.optString("pending_state")) {
            throw IllegalStateException("Проверка state для X5 ID не прошла")
        }
        uri.getQueryParameter("error")?.let { throw IllegalStateException("X5 ID: $it") }
        val code = uri.getQueryParameter("code")?.takeIf(String::isNotBlank)
            ?: throw IllegalStateException("X5 ID не вернул authorization code")
        val tokens = postForm(mapOf(
            "grant_type" to "authorization_code", "client_id" to CLIENT_ID,
            "redirect_uri" to REDIRECT_URI, "code" to code,
            "code_verifier" to pending.getString("verifier"),
        ))
        val access = tokens.optString("access_token")
        val refresh = tokens.optString("refresh_token")
        if (access.isBlank() || refresh.isBlank()) throw IllegalStateException("X5 ID не вернул access/refresh tokens")
        sessions.write(JSONObject().put("access", access).put("refresh", refresh).toString())
        signedInState.value = true
        "Вход выполнен. Штрихкод ещё не загружен."
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        sessions.clear()
        loyaltyState.value = null
        pyaterochkaCardState.value = null
        signedInState.value = false
    }

    suspend fun refreshLoyaltyData(): X5LoyaltyData = withContext(Dispatchers.IO) {
        val saved = JSONObject(sessions.read() ?: throw IllegalStateException("Войдите в X5 ID"))
        val accessToken = saved.optString("access")
        if (accessToken.isBlank()) throw IllegalStateException("Войдите в X5 ID")

        // These are the remote barcode and balance paths called by the original X5 loyalty client.
        val barcodeData = getLoyaltyData(accessToken, "cards/public/v1/barcode")
        val balanceData = getLoyaltyData(accessToken, "points/public/v1/balance")
        val barcode = barcodeData.optString("barcode")
        if (barcode.isBlank()) throw IllegalStateException("X5 не вернул штрихкод карты")
        val result = X5LoyaltyData(
            barcode = barcode,
            points = balanceData.optInt("points", -1),
            rubles = balanceData.optDouble("rubles", Double.NaN),
            barcodeTtlSeconds = barcodeData.optInt("ttl", 0),
        )
        loyaltyState.value = result
        result
    }

    suspend fun refreshPyaterochkaCard(): PyaterochkaCardData = withContext(Dispatchers.IO) {
        val saved = JSONObject(sessions.read() ?: throw IllegalStateException("Войдите в X5 ID"))
        val accessToken = saved.optString("access")
        if (accessToken.isBlank()) throw IllegalStateException("Войдите в X5 ID")
        val cards = getPyaterochkaCards(accessToken)
        val selected = (0 until cards.length())
            .mapNotNull(cards::optJSONObject)
            .firstOrNull { it.optBoolean("master") } ?: cards.optJSONObject(0)
            ?: throw IllegalStateException("X5 не вернул карту Пятёрочки")
        val number = selected.optString("card_number")
        if (number.isBlank()) throw IllegalStateException("X5 не вернул номер карты Пятёрочки")
        PyaterochkaCardData(number, selected.optString("card_type").takeIf(String::isNotBlank),
            selected.optString("card_status").takeIf(String::isNotBlank)).also { pyaterochkaCardState.value = it }
    }

    suspend fun refreshSession() = withContext(Dispatchers.IO) {
        val saved = JSONObject(sessions.read() ?: throw IllegalStateException("Войдите в X5 ID"))
        val tokens = postForm(mapOf("grant_type" to "refresh_token", "client_id" to CLIENT_ID,
            "refresh_token" to saved.getString("refresh")))
        val access = tokens.optString("access_token")
        val refresh = tokens.optString("refresh_token").ifBlank { saved.getString("refresh") }
        if (access.isBlank()) throw IllegalStateException("X5 ID не обновил сессию")
        sessions.write(JSONObject().put("access", access).put("refresh", refresh).toString())
        signedInState.value = true
    }

    private fun postForm(fields: Map<String, String>): JSONObject {
        val connection = (URL(TOKEN_ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
        }
        try {
            val body = fields.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val text = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val detail = runCatching { JSONObject(text).let { body ->
                    sequenceOf("error_description", "error", "message", "detail")
                        .map { body.optString(it) }.firstOrNull { it.isNotBlank() && it != "null" }.orEmpty()
                } }.getOrNull().orEmpty().take(240)
                throw IllegalStateException("X5 ID HTTP $status${detail.takeIf(String::isNotBlank)?.let { ": $it" }.orEmpty()}")
            }
            return JSONObject(text)
        } finally { connection.disconnect() }
    }

    private fun getLoyaltyData(accessToken: String, path: String): JSONObject {
        return getJson(accessToken, "$LOYALTY_ENDPOINT$path")
    }

    private fun getPyaterochkaCards(accessToken: String): org.json.JSONArray {
        val response = getJson(accessToken, "$PYATEROCHKA_ENDPOINT$PYATEROCHKA_CARDS_PATH")
        return response.optJSONArray("cards") ?: throw IllegalStateException("X5 не вернул список карт Пятёрочки")
    }

    private fun getJson(accessToken: String, url: String): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("User-Agent", "Koshelek/0.1.0 (Android)")
        }
        try {
            val status = connection.responseCode
            val text = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val detail = runCatching { JSONObject(text).let { body ->
                    sequenceOf("message", "error_description", "error", "detail")
                        .map { body.optString(it) }.firstOrNull { it.isNotBlank() && it != "null" }.orEmpty()
                } }.getOrNull().orEmpty().take(240)
                throw IllegalStateException("X5 loyalty HTTP $status${detail.takeIf(String::isNotBlank)?.let { ": $it" }.orEmpty()}")
            }
            val envelope = JSONObject(text)
            return envelope.optJSONObject("data") ?: envelope
        } finally { connection.disconnect() }
    }

    private fun base64Url(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
    private fun deviceId(): String = context.getSharedPreferences("x5_client", Context.MODE_PRIVATE).let { prefs ->
        prefs.getString("device_id", null) ?: java.util.UUID.randomUUID().toString().also {
            check(prefs.edit().putString("device_id", it).commit())
        }
    }

    private companion object {
        const val CLIENT_ID = "tcx_mob"
        const val REDIRECT_URI = "x5id.tcx://oauth2redirect"
        const val AUTH_ENDPOINT = "https://id.x5.ru/auth/realms/ssox5id/protocol/openid-connect/auth"
        const val TOKEN_ENDPOINT = "https://id.x5.ru/auth/realms/ssox5id/protocol/openid-connect/token"
        const val LOYALTY_ENDPOINT = "https://x5m.x5.ru/phygital/api/"
        const val PYATEROCHKA_ENDPOINT = "https://x5m.x5.ru/common/api/"
        const val PYATEROCHKA_CARDS_PATH = "cards/public/v1/card-list"
    }
}
