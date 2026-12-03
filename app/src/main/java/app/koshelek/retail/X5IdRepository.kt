package app.koshelek.retail

import android.content.Context
import android.net.Uri
import app.koshelek.security.EncryptedSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Base64

class X5IdRepository(private val context: Context, private val sessions: EncryptedSessionStore) {
    private val sessionMutex = Mutex()
    private val signedInState = MutableStateFlow(
        runCatching { JSONObject(sessions.read() ?: "{}").optString("access").isNotBlank() }.getOrDefault(false),
    )
    val signedIn: StateFlow<Boolean> = signedInState

    suspend fun authorizationUrl(): String = withContext(Dispatchers.IO) { sessionMutex.withLock {
        val verifier = newX5PkceVerifier()
        val challenge = x5PkceS256Challenge(verifier)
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
        ))
        val access = tokens.optString("access_token")
        val refresh = tokens.optString("refresh_token")
        if (access.isBlank() || refresh.isBlank()) throw IllegalStateException("X5 ID не вернул access/refresh tokens")
        sessions.write(JSONObject().put("access", access).put("refresh", refresh).toString())
        signedInState.value = true
        "Вход выполнен. Откройте официальный кабинет X5 для карты и баллов."
    } }

    suspend fun signOut() = withContext(Dispatchers.IO) { sessionMutex.withLock {
        sessions.clear()
        signedInState.value = false
    } }

    suspend fun refreshSession() = withContext(Dispatchers.IO) { sessionMutex.withLock {
        refreshStoredSession()
        Unit
    } }

    private fun refreshStoredSession(): String {
        val saved = JSONObject(sessions.read() ?: throw IllegalStateException("Войдите в X5 ID"))
        val tokens = try {
            postForm(mapOf("grant_type" to "refresh_token", "client_id" to CLIENT_ID,
                "refresh_token" to saved.getString("refresh")), refreshRequest = true)
        } catch (expired: RetailerSessionExpiredException) {
            sessions.clear()
            signedInState.value = false
            throw expired
        }
        val access = tokens.optString("access_token")
        val refresh = tokens.optString("refresh_token").ifBlank { saved.getString("refresh") }
        if (access.isBlank()) throw IllegalStateException("X5 ID не обновил сессию")
        sessions.write(JSONObject().put("access", access).put("refresh", refresh).toString())
        signedInState.value = true
        return access
    }

    private fun postForm(fields: Map<String, String>, refreshRequest: Boolean = false): JSONObject {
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
            // A gateway can return large HTML/error bodies. Token responses are small by contract.
            val text = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { reader ->
                    val result = StringBuilder()
                    val buffer = CharArray(2048)
                    while (result.length < X5_MAX_RESPONSE_CHARS) {
                        val count = reader.read(buffer, 0, minOf(buffer.size, X5_MAX_RESPONSE_CHARS - result.length))
                        if (count < 0) break
                        result.append(buffer, 0, count)
                    }
                    result.toString()
                }.orEmpty()
            if (status == 401) throw x5UnauthorizedException(refreshRequest, text)
            if (status !in 200..299) throw IllegalStateException(x5SafeHttpError(status, text))
            return JSONObject(text)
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
        const val X5_MAX_RESPONSE_CHARS = 16_384
        const val CLIENT_ID = "tcx_mob"
        const val AUTH_ENDPOINT = "https://id.x5.ru/auth/realms/ssox5id/protocol/openid-connect/auth"
        const val TOKEN_ENDPOINT = "https://id.x5.ru/auth/realms/ssox5id/protocol/openid-connect/token"
    }
}

internal fun x5UnauthorizedException(refreshRequest: Boolean, responseBody: String): IllegalStateException =
    if (refreshRequest) RetailerSessionExpiredException("X5 ID")
    else IllegalStateException(x5SafeHttpError(401, responseBody))

/** Keep only allowlisted protocol codes. Never show arbitrary HTML, error_description, or headers in UI. */
internal fun x5SafeHttpError(status: Int, responseBody: String): String {
    val code = x5OAuthErrorCode(responseBody)
    return "X5 ID HTTP $status" + if (status == 401 || code != "unauthorized") ": $code" else ""
}

/** OAuth error values are protocol identifiers; descriptions can contain server data or credentials. */
internal fun x5OAuthErrorCode(responseBody: String): String {
    val error = Regex("\"error\"\\s*:\\s*\"([a-z_]+)\"")
        .find(responseBody)?.groupValues?.getOrNull(1).orEmpty()
    return error.takeIf { it in X5_OAUTH_ERROR_CODES } ?: "unauthorized"
}

private val X5_OAUTH_ERROR_CODES = setOf(
    "invalid_request", "invalid_client", "invalid_grant", "unauthorized_client",
    "unsupported_grant_type", "invalid_scope", "server_error", "temporarily_unavailable",
)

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
