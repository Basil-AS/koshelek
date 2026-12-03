package app.koshelek.retail

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import app.koshelek.BuildConfig
import app.koshelek.security.EncryptedSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import java.util.Base64

data class X5LoyaltyData(
    val barcode: String,
    val points: Int,
    val rubles: Double,
    val barcodeTtlSeconds: Int,
    val barcodeRequestedAtElapsedMillis: Long,
)

data class PyaterochkaCardData(val number: String, val type: String?, val status: String?)

class X5IdRepository(private val context: Context, private val sessions: EncryptedSessionStore) {
    private val sessionMutex = Mutex()
    private val signedInState = MutableStateFlow(
        runCatching { JSONObject(sessions.read() ?: "{}").optString("access").isNotBlank() }.getOrDefault(false),
    )
    val signedIn: StateFlow<Boolean> = signedInState
    private val loyaltyState = MutableStateFlow<X5LoyaltyData?>(null)
    val loyalty: StateFlow<X5LoyaltyData?> = loyaltyState.asStateFlow()
    private val pyaterochkaCardState = MutableStateFlow<PyaterochkaCardData?>(null)
    val pyaterochkaCard: StateFlow<PyaterochkaCardData?> = pyaterochkaCardState.asStateFlow()

    suspend fun authorizationUrl(): String = withContext(Dispatchers.IO) { sessionMutex.withLock {
        // Match the official X5 client: its AppAuth builder creates a 64-byte PKCE verifier.
        val verifier = base64Url(ByteArray(64).also(SecureRandom()::nextBytes))
        val challenge = base64Url(MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(Charsets.ISO_8859_1)))
        val state = base64Url(ByteArray(24).also(SecureRandom()::nextBytes))
        val saved = JSONObject(sessions.read() ?: "{}")
        sessions.write(saved.put("pending_state", state).put("verifier", verifier)
            .put("pending_started_at", System.currentTimeMillis()).toString())
        Uri.parse(AUTH_ENDPOINT).buildUpon()
            .appendQueryParameter("client_id", CLIENT_ID)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", X5_REDIRECT_URI)
            .appendQueryParameter("response_mode", "query")
            .appendQueryParameter("scope", "offline_access")
            .appendQueryParameter("device_id", X5DeviceIdEncoder.encode(deviceId()))
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .build().toString()
    } }

    suspend fun completeRedirect(uri: Uri): String = withContext(Dispatchers.IO) { sessionMutex.withLock {
        val pending = JSONObject(sessions.read() ?: throw IllegalStateException("Состояние входа X5 потеряно"))
        val callback = validateX5Callback(uri.toString(), pending.optString("pending_state"),
            pending.optLong("pending_started_at"), System.currentTimeMillis())
        val verifier = pending.getString("verifier")
        // Consume once even when the user cancels or the token exchange fails.
        pending.remove("pending_state")
        pending.remove("pending_started_at")
        pending.remove("verifier")
        sessions.write(pending.toString())
        callback.error?.let { throw IllegalStateException("X5 ID: ${it.take(100)}") }
        val code = callback.code
            ?: throw IllegalStateException("X5 ID не вернул authorization code")
        val tokens = postForm(mapOf(
            "grant_type" to "authorization_code", "client_id" to CLIENT_ID,
            "redirect_uri" to X5_REDIRECT_URI, "code" to code,
            "code_verifier" to verifier,
            "client_secret" to requireX5ClientSecret(),
        ))
        val access = tokens.optString("access_token")
        val refresh = tokens.optString("refresh_token")
        if (access.isBlank() || refresh.isBlank()) throw IllegalStateException("X5 ID не вернул access/refresh tokens")
        sessions.write(JSONObject().put("access", access).put("refresh", refresh).toString())
        loyaltyState.value = null
        pyaterochkaCardState.value = null
        signedInState.value = true
        "Вход выполнен. Штрихкод ещё не загружен."
    } }

    suspend fun signOut() = withContext(Dispatchers.IO) { sessionMutex.withLock {
        sessions.clear()
        loyaltyState.value = null
        pyaterochkaCardState.value = null
        signedInState.value = false
    } }

    suspend fun refreshLoyaltyData(): X5LoyaltyData = withContext(Dispatchers.IO) { sessionMutex.withLock {
        ensureTcxApiIdentity()
        // These are the remote barcode and balance paths called by the original X5 loyalty client.
        // Start before the request so network and balance latency cannot extend the code's lifetime.
        val requestedAt = SystemClock.elapsedRealtime()
        val barcodeData = authorizedGetJson("${LOYALTY_ENDPOINT}cards/public/v1/barcode")
        val balanceData = authorizedGetJson("${LOYALTY_ENDPOINT}points/public/v1/balance")
        val barcode = barcodeData.optString("barcode")
        if (barcode.isBlank()) throw IllegalStateException("X5 не вернул штрихкод карты")
        val result = X5LoyaltyData(
            barcode = barcode,
            points = balanceData.optInt("points", -1),
            rubles = balanceData.optDouble("rubles", Double.NaN),
            barcodeTtlSeconds = barcodeData.optInt("ttl", 0),
            barcodeRequestedAtElapsedMillis = requestedAt,
        )
        loyaltyState.value = result
        result
    } }

    suspend fun refreshPyaterochkaCard(): PyaterochkaCardData = withContext(Dispatchers.IO) { sessionMutex.withLock {
        ensureTcxApiIdentity()
        val cards = getPyaterochkaCards()
        val selected = (0 until cards.length())
            .mapNotNull(cards::optJSONObject)
            .firstOrNull { it.optBoolean("master") } ?: cards.optJSONObject(0)
            ?: throw IllegalStateException("X5 не вернул карту Пятёрочки")
        val number = selected.optString("card_number")
        if (number.isBlank()) throw IllegalStateException("X5 не вернул номер карты Пятёрочки")
        PyaterochkaCardData(number, selected.optString("card_type").takeIf(String::isNotBlank),
            selected.optString("card_status").takeIf(String::isNotBlank)).also { pyaterochkaCardState.value = it }
    } }

    suspend fun refreshSession() = withContext(Dispatchers.IO) { sessionMutex.withLock {
        refreshStoredSession()
        Unit
    } }

    private fun refreshStoredSession(): String {
        val saved = JSONObject(sessions.read() ?: throw IllegalStateException("Войдите в X5 ID"))
        val tokens = postForm(mapOf("grant_type" to "refresh_token", "client_id" to CLIENT_ID,
            "refresh_token" to saved.getString("refresh"), "client_secret" to requireX5ClientSecret()))
        val access = tokens.optString("access_token")
        val refresh = tokens.optString("refresh_token").ifBlank { saved.getString("refresh") }
        if (access.isBlank()) throw IllegalStateException("X5 ID не обновил сессию")
        sessions.write(JSONObject().put("access", access).put("refresh", refresh).toString())
        signedInState.value = true
        return access
    }

    private fun postForm(fields: Map<String, String>): JSONObject {
        val connection = (URL(TOKEN_ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            connectTimeout = 15000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        }
        try {
            val body = fields.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }
            val bodyBytes = body.toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(bodyBytes.size)
            connection.outputStream.use { it.write(bodyBytes) }
            val status = connection.responseCode
            val text = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val detail = runCatching { JSONObject(text).let { body ->
                    sequenceOf("error_description", "error", "message", "detail")
                        .map { body.optString(it) }.firstOrNull { it.isNotBlank() && it != "null" }.orEmpty()
                } }.getOrNull().orEmpty().take(240)
                val htmlDetail = if (detail.isBlank() && connection.contentType.orEmpty().contains("html", ignoreCase = true)) {
                    text.replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
                        .replace(Regex("(?s)<[^>]*>"), " ")
                        .replace(Regex("\\s+"), " ").trim().take(140)
                } else ""
                val responseType = connection.contentType?.substringBefore(';')?.take(60)
                val authChallenge = connection.getHeaderField("WWW-Authenticate")?.take(100)
                val requestId = sequenceOf("X-Request-ID", "X-Correlation-ID", "X-Trace-ID")
                    .mapNotNull(connection::getHeaderField).firstOrNull()?.take(100)
                val diagnostics = listOfNotNull(
                    detail.takeIf(String::isNotBlank) ?: htmlDetail.takeIf(String::isNotBlank),
                    responseType?.let { "type=$it" },
                    authChallenge?.let { "auth=$it" },
                    requestId?.let { "request=$it" },
                ).joinToString("; ").take(260)
                throw IllegalStateException("X5 ID HTTP $status${diagnostics.takeIf(String::isNotBlank)?.let { ": $it" }.orEmpty()}")
            }
            return JSONObject(text)
        } finally { connection.disconnect() }
    }

    private fun getPyaterochkaCards(): org.json.JSONArray {
        val response = authorizedGetJson("$PYATEROCHKA_ENDPOINT$PYATEROCHKA_CARDS_PATH")
        return response.optJSONArray("cards") ?: throw IllegalStateException("X5 не вернул список карт Пятёрочки")
    }

    /** The official TCX client registers this device, then links the X5 ID token before loyalty calls. */
    private fun ensureTcxApiIdentity() {
        val saved = JSONObject(sessions.read() ?: throw IllegalStateException("Войдите в X5 ID"))
        val device = deviceId()
        if (!saved.optBoolean("tcx_device_registered")) {
            postRetailJson("$TCX_API_ENDPOINT/public/auth/device/anonymous", JSONObject()
                .put("device", JSONObject()
                    .put("uuid", device)
                    .put("name", android.os.Build.MODEL)
                    .put("os", "Android/${android.os.Build.VERSION.RELEASE}")))
            saved.put("tcx_device_registered", true)
        }
        val access = saved.optString("access")
        if (access.isBlank()) throw IllegalStateException("Войдите в X5 ID")
        if (saved.optString("tcx_x5_access") != access) {
            postRetailJson("$TCX_API_ENDPOINT/public/user/v2/sign-in/x5id", JSONObject()
                .put("accessToken", access))
            saved.put("tcx_x5_access", access)
        }
        sessions.write(saved.toString())
    }

    private fun postRetailJson(url: String, payload: JSONObject): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            connectTimeout = 15000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("User-Agent", "Koshelek/${BuildConfig.VERSION_NAME} (Android)")
            val id = deviceId()
            setRequestProperty("X-DEVICE-ID", id)
            setRequestProperty("X-PLATFORM", "Android/${android.os.Build.VERSION.RELEASE}")
            setRequestProperty("X-APP-VERSION", BuildConfig.VERSION_NAME)
            setRequestProperty("X-PACKAGE-NAME", BuildConfig.APPLICATION_ID)
            setRequestProperty("Screen-density", context.resources.displayMetrics.density.toString())
            setRequestProperty("X-SIGN", signRequest(url, id, "POST"))
        }
        try {
            val body = payload.toString().toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }
            val status = connection.responseCode
            val text = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val detail = runCatching { JSONObject(text).let { body ->
                    sequenceOf("message", "error_description", "error", "detail", "description", "code")
                        .map { body.optString(it) }.firstOrNull { it.isNotBlank() && it != "null" }.orEmpty()
                } }.getOrNull().orEmpty().take(180)
                val responseType = connection.contentType?.substringBefore(';')?.take(50)
                val textDetail = if (detail.isBlank() && responseType != null &&
                    !responseType.contains("html", ignoreCase = true) && text.isNotBlank()
                ) {
                    text.replace(Regex("[\\p{Cntrl}&&[^\\r\\n\\t]]"), " ")
                        .replace(Regex("\\s+"), " ").trim().take(140)
                } else ""
                val requestId = sequenceOf("X-Request-ID", "X-Correlation-ID", "X-Trace-ID")
                    .mapNotNull(connection::getHeaderField).firstOrNull()?.take(80)
                val endpoint = URL(url).path.substringAfter("/api/customer/1.2.4142.0/").take(100)
                val diagnostics = listOfNotNull(
                    detail.takeIf(String::isNotBlank) ?: textDetail.takeIf(String::isNotBlank),
                    responseType?.let { "type=$it" },
                    requestId?.let { "request=$it" },
                ).joinToString("; ").take(240)
                throw IllegalStateException("X5 TCX API HTTP $status at $endpoint${diagnostics.takeIf(String::isNotBlank)?.let { ": $it" }.orEmpty()}")
            }
            return text.takeIf(String::isNotBlank)?.let(::JSONObject) ?: JSONObject()
        } finally { connection.disconnect() }
    }

    private fun authorizedGetJson(url: String): JSONObject {
        val saved = JSONObject(sessions.read() ?: throw IllegalStateException("Войдите в X5 ID"))
        var access = saved.optString("access").takeIf(String::isNotBlank)
            ?: throw IllegalStateException("Войдите в X5 ID")
        return readWithSessionRefresh(
            read = { getJson(access, url) },
            refresh = {
                loyaltyState.value = null
                pyaterochkaCardState.value = null
                access = refreshStoredSession()
            },
        )
    }

    private fun getJson(accessToken: String, url: String): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Accept", "application/json")
            setRequestProperty(X5_LOYALTY_AUTH_HEADER, "Bearer $accessToken")
            setRequestProperty("User-Agent", "Koshelek/${BuildConfig.VERSION_NAME} (Android)")
            setRequestProperty("X-DEVICE-ID", deviceId())
            setRequestProperty("X-PLATFORM", "Android/${android.os.Build.VERSION.RELEASE}")
            setRequestProperty("X-APP-VERSION", BuildConfig.VERSION_NAME)
            setRequestProperty("X-PACKAGE-NAME", BuildConfig.APPLICATION_ID)
            setRequestProperty("Screen-density", context.resources.displayMetrics.density.toString())
            setRequestProperty("X-SIGN", signRequest(url, deviceId(), "GET"))
        }
        try {
            val status = connection.responseCode
            if (status == 401) throw RetailerSessionExpiredException("X5 ID")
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
    private fun signRequest(url: String, deviceId: String, method: String): String {
        val key = BuildConfig.X5_REQUEST_SIGNING_SECRET.takeIf(String::isNotBlank)
            ?: throw IllegalStateException("X5 loyalty request signing is not configured in this build")
        val payload = JSONObject()
            .put("device_id", deviceId)
            .put("timestamp", System.currentTimeMillis() / 1000)
            .put("platform", "Android/${android.os.Build.VERSION.RELEASE}")
            .put("sdk_version", BuildConfig.VERSION_NAME)
            .put("request_url", url)
            .put("request_method", method)
            .toString()
        val input = "${base64Url("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".toByteArray(Charsets.UTF_8))}.${base64Url(payload.toByteArray(Charsets.UTF_8))}"
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return "$input.${base64Url(mac.doFinal(input.toByteArray(Charsets.US_ASCII)))}"
    }
    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
    private fun requireX5ClientSecret(): String = BuildConfig.X5_CLIENT_SECRET.takeIf(String::isNotBlank)
        ?: throw IllegalStateException("X5 client authentication is not configured in this build")
    private fun deviceId(): String = context.getSharedPreferences("x5_client", Context.MODE_PRIVATE).let { prefs ->
        prefs.getString("device_id", null) ?: java.util.UUID.randomUUID().toString().also {
            check(prefs.edit().putString("device_id", it).commit())
        }
    }

    private companion object {
        const val CLIENT_ID = "tcx_mob"
        const val AUTH_ENDPOINT = "https://id.x5.ru/auth/realms/ssox5id/protocol/openid-connect/auth"
        const val TOKEN_ENDPOINT = "https://id.x5.ru/auth/realms/ssox5id/protocol/openid-connect/token"
        const val LOYALTY_ENDPOINT = "https://x5m.x5.ru/phygital/api/"
        const val PYATEROCHKA_ENDPOINT = "https://x5m.x5.ru/common/api/"
        const val PYATEROCHKA_CARDS_PATH = "cards/public/v1/card-list"
        const val TCX_API_ENDPOINT = "https://api.perekrestok.ru/api/customer/1.2.4142.0"
    }
}

internal object X5DeviceIdEncoder {
    private const val ENCRYPTION_KEY = "SAyzP3MvtBs3XgnLCrOxHRLeGWol3IEy" // gitleaks:allow -- Public device-ID encoding constant from the distributed X5 client, not a service credential.

    fun encode(deviceId: String): String {
        require(deviceId.isNotBlank()) { "X5 device ID is empty" }
        val cipher = javax.crypto.Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            javax.crypto.Cipher.ENCRYPT_MODE,
            javax.crypto.spec.SecretKeySpec(ENCRYPTION_KEY.toByteArray(Charsets.UTF_8), "AES"),
        )
        val encrypted = cipher.doFinal(deviceId.toByteArray(Charsets.UTF_8))
        return (cipher.iv + encrypted).joinToString(separator = "") { byte ->
            "%02x".format(byte.toInt() and 0xff)
        }
    }
}
