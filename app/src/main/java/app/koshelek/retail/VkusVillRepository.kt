package app.koshelek.retail

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import app.koshelek.security.EncryptedSessionStore
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class VkusVillBonusEntry(val title: String, val detail: String?, val value: String?)
data class VkusVillAccount(val phone: String, val number: String, val balance: String?, val history: List<VkusVillBonusEntry>)

class VkusVillRepository(private val context: Context, private val sessions: EncryptedSessionStore) {
    private val sessionMutex = Mutex()
    fun isSignedIn(): Boolean {
        val stored = sessions.read() ?: return false
        return runCatching { JSONObject(stored).optString("access").isNotBlank() }.getOrDefault(false)
    }

    suspend fun requestOtp(phone: String) = withContext(Dispatchers.IO) { sessionMutex.withLock {
        require(phone.filter(Char::isDigit).length >= 10) { "Введите номер телефона полностью" }
        ensureAnonymousCard()
        val payload = vkusVillOtpAuthPayload(phone, anonymousCardNumber())
        val body = JSONObject().put("phone", payload.phone).apply {
            payload.number?.let { put("number", it) }
        }
        request("POST", "v1/user/otp/auth", body)
        Unit
    } }

    suspend fun confirmOtp(phone: String, otp: String): VkusVillAccount = withContext(Dispatchers.IO) { sessionMutex.withLock {
        val confirm = vkusVillOtpConfirmPayload(phone, otp, anonymousCardNumber())
        val body = JSONObject().put("phone", confirm.phone).put("is_news", confirm.isNews).put("otp", confirm.otp).apply {
            confirm.number?.let { put("number", it) }
        }
        val result = request("POST", "v1/user/otp/confirm/auth", body)
        val payload = result.optJSONObject("data") ?: result
        val access = payload.optString("access_token").ifBlank { payload.optString("token") }
        val refresh = payload.optString("refresh_token")
        val existing = sessions.read()?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
        val legacyToken = payload.optString("token").ifBlank { existing.optString("anonymousToken") }
        val number = payload.optString("number")
        if (access.isBlank() || refresh.isBlank() || number.isBlank()) {
            throw IllegalStateException("VkusVill не вернул полный набор данных сессии")
        }
        existing.put("phone", phone).put("number", number).put("access", access)
            .put("refresh", refresh).put("token", legacyToken)
        sessions.write(existing.toString())
        fetchAccount(false)
    } }

    suspend fun refreshAccount(): VkusVillAccount = withContext(Dispatchers.IO) { sessionMutex.withLock { fetchAccount(true) } }

    suspend fun signOut() = withContext(Dispatchers.IO) { sessionMutex.withLock { sessions.clear() } }

    private fun fetchAccount(allowRefresh: Boolean): VkusVillAccount {
        val session = JSONObject(sessions.read() ?: throw IllegalStateException("Войдите в аккаунт VkusVill"))
        val number = session.getString("number")
        val from = LocalDate.now().minusMonths(3).toString()
        val to = LocalDate.now().toString()
        val url = "user/bonus/history?number=${enc(number)}&date_from=${enc(from)}&date_to=${enc(to)}"
        val response = try { request("GET", url, null, session.getString("access")) }
        catch (error: UnauthorizedException) {
            if (!allowRefresh) {
                clearExpiredAuthenticatedSession(session)
                throw error
            }
            val refreshed = try {
                request("POST", "user/v1/refreshToken", JSONObject().put("refresh_token", session.getString("refresh")))
            } catch (expired: UnauthorizedException) {
                clearExpiredAuthenticatedSession(session)
                throw expired
            }
            val tokens = refreshed.optJSONObject("data") ?: refreshed
            val access = tokens.optString("access_token")
            val refresh = tokens.optString("refresh_token").ifBlank { session.getString("refresh") }
            if (access.isBlank()) throw IllegalStateException("VkusVill не обновил сессию")
            session.put("access", access).put("refresh", refresh)
            sessions.write(session.toString())
            try {
                request("GET", url, null, access)
            } catch (expired: UnauthorizedException) {
                clearExpiredAuthenticatedSession(session)
                throw expired
            }
        }
        val payload = response.optJSONObject("data") ?: response
        val total = if (payload.has("total") && !payload.isNull("total")) vkusVillFiniteBalance(payload.optDouble("total")) else null
        val history = buildList {
            val rows = payload.optJSONArray("history") ?: return@buildList
            for (index in 0 until rows.length()) {
                val row = rows.optJSONObject(index) ?: continue
                add(VkusVillBonusEntry(
                    title = row.optString("header").takeUnless { it.isBlank() || it == "null" } ?: "Операция",
                    detail = row.optString("subheader").takeUnless { it.isBlank() || it == "null" },
                    value = row.optString("value").takeUnless { it.isBlank() || it == "null" },
                ))
            }
        }
        return VkusVillAccount(session.optString("phone"), number, total, history)
    }

    /** The official client creates a guest card at startup and sends its token on auth calls. */
    private fun ensureAnonymousCard() {
        val stored = sessions.read()?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
        if (stored.optString("anonymousToken").isNotBlank() && stored.optString("anonymousNumber").isNotBlank()) return
        val deviceId = context.getSharedPreferences("vkusvill_device", Context.MODE_PRIVATE).let { prefs ->
            prefs.getString("device_id", null) ?: UUID.randomUUID().toString().also {
                check(prefs.edit().putString("device_id", it).commit())
            }
        }
        val response = requestForm("guest/createAnonymousCard/", mapOf("device_id" to deviceId))
        val payload = response.optJSONObject("data") ?: response
        val number = payload.optString("number")
        val token = payload.optString("token")
        check(number.isNotBlank() && number != "null" && token.isNotBlank() && token != "null") {
            "VkusVill не вернул гостевую карту и токен"
        }
        stored.put("anonymousNumber", number).put("anonymousToken", token)
        sessions.write(stored.toString())
    }

    private fun anonymousCardNumber(): String? = sessions.read()?.let { raw ->
        runCatching { JSONObject(raw).optString("anonymousNumber").takeIf { it.isNotBlank() && it != "null" } }.getOrNull()
    }

    private fun clearExpiredAuthenticatedSession(session: JSONObject) {
        val guestSession = vkusVillSessionAfterAuthExpiry(mapOf(
            "anonymousNumber" to session.optString("anonymousNumber").takeIf { it.isNotBlank() && it != "null" },
            "anonymousToken" to session.optString("anonymousToken").takeIf { it.isNotBlank() && it != "null" },
        ))
        if (guestSession.isEmpty()) sessions.clear() else sessions.write(JSONObject(guestSession).toString())
    }

    private fun requestForm(path: String, fields: Map<String, String>): JSONObject {
        val formBody = encodeVkusVillForm(fields)
        return request("POST", path, null, formBody = formBody)
    }

    private fun request(method: String, path: String, body: JSONObject?, access: String? = null, formBody: String? = null): JSONObject {
        val connection = (URL(BASE + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = false
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "vkusvill/26.21.6 (Android; ${Build.VERSION.SDK_INT})")
            setRequestProperty("X-VKUSVILL-DEVICE", "rustore")
            setRequestProperty("X-VKUSVILL-SOURCE", "6")
            setRequestProperty("X-VKUSVILL-VERSION", "26.21.6 (2621006)")
            setRequestProperty("X-VKUSVILL-MODEL", "${Build.MANUFACTURER} ${Build.MODEL}")
            val vpnEnabled = runCatching {
                val manager = context.getSystemService(ConnectivityManager::class.java)
                manager?.getNetworkCapabilities(manager.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }.getOrDefault(false)
            setRequestProperty("X-VKUSVILL-VPN-ENABLED", if (vpnEnabled) "1" else "0")
            sessions.read()?.let { stored ->
                val token = runCatching { JSONObject(stored).let { it.optString("token").ifBlank { it.optString("anonymousToken") } } }.getOrNull().orEmpty()
                if (token.isNotBlank() && token != "null") setRequestProperty("X-VKUSVILL-TOKEN", token)
            }
            access?.let { setRequestProperty("X-VKUSVILL-TOKEN-ACCESS", it) }
            if (body != null || formBody != null) {
                doOutput = true
                setRequestProperty("Content-Type", if (formBody != null) "application/x-www-form-urlencoded" else "application/json; charset=utf-8")
            }
        }
        try {
            val requestBody = formBody ?: body?.toString()
            if (requestBody != null) connection.outputStream.use { it.write(requestBody.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code == 401) throw UnauthorizedException()
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { reader ->
                val result = StringBuilder()
                val buffer = CharArray(2048)
                while (result.length < MAX_RESPONSE_CHARS) {
                    val count = reader.read(buffer, 0, minOf(buffer.size, MAX_RESPONSE_CHARS - result.length))
                    if (count < 0) break
                    result.append(buffer, 0, count)
                }
                result.toString()
            }.orEmpty()
            if (code !in 200..299) {
                val structuredDetail = runCatching {
                    JSONObject(text).let { body ->
                        val topLevel = body.keys().asSequence().associateWith { key ->
                            diagnosticString(body, key).orEmpty()
                        }
                        extractVkusVillNestedErrorDetail(body.toVkusVillDiagnosticMap())
                            ?: body.optJSONArray("errors")?.let { errors ->
                                (0 until errors.length()).mapNotNull(errors::optJSONObject)
                                    .asSequence().map { item ->
                                        sequenceOf("message", "error", "detail", "reason", "code", "errorCode")
                                            .mapNotNull { diagnosticString(item, it) }
                                            .firstOrNull { it.isNotBlank() && it != "null" }.orEmpty()
                                    }
                                    .firstOrNull { it.isNotBlank() && it != "null" }
                            } ?: "fields=${topLevel.keys.sorted().take(12).joinToString(",")}"
                    }.orEmpty()
                }.getOrDefault("")
                val requestId = sequenceOf("X-Request-ID", "X-Correlation-ID", "X-Trace-ID")
                    .mapNotNull(connection::getHeaderField).firstOrNull()?.take(100)
                throw IllegalStateException(formatVkusVillHttpError(
                    code, text, connection.contentType, requestId, structuredDetail,
                    path,
                ))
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
        const val MAX_RESPONSE_CHARS = 16_384
        fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
    }
}

private fun diagnosticString(json: JSONObject, key: String): String? = when (val value = json.opt(key)) {
    is String, is Number, is Boolean -> value.toString()
    null -> null
    else -> null
}

internal fun encodeVkusVillForm(fields: Map<String, String>): String =
    fields.entries.joinToString("&") { "${URLEncoder.encode(it.key, "UTF-8")}=${URLEncoder.encode(it.value, "UTF-8")}" }

internal data class VkusVillOtpConfirmPayload(val phone: String, val otp: String, val number: String?, val isNews: Int)

internal fun vkusVillOtpConfirmPayload(phone: String, otp: String, storedCardNumber: String?): VkusVillOtpConfirmPayload =
    VkusVillOtpConfirmPayload(phone, otp, storedCardNumber?.takeIf(String::isNotBlank), isNews = 0)

internal fun firstVkusVillHttpErrorDetail(fields: Map<String, String>): String? =
    sequenceOf("message", "response_message", "errorMessage", "error_description", "error", "detail", "title", "reason", "description", "code", "errorCode")
        .mapNotNull { key -> fields[key]?.takeIf { it.isNotBlank() && it != "null" } }
        .firstOrNull()

/** Extract only known error fields from the API's nested error envelope; never surface arbitrary response data. */
internal fun extractVkusVillNestedErrorDetail(fields: Map<String, Any?>, depth: Int = 0): String? {
    require(depth <= 3)
    val scalarFields = fields.mapValues { (_, value) ->
        when (value) {
            is String, is Number, is Boolean -> value.toString()
            else -> ""
        }
    }
    firstVkusVillHttpErrorDetail(scalarFields)?.let { return it }
    if (depth == 3) return null
    for (key in listOf("response_message", "errors", "error")) {
        when (val nested = fields[key]) {
            is Map<*, *> -> {
                val nestedFields = nested.entries.mapNotNull { (name, value) ->
                    (name as? String)?.let { it to value }
                }.toMap()
                extractVkusVillNestedErrorDetail(nestedFields, depth + 1)?.let { return it }
            }
            is List<*> -> for (item in nested) {
                val nestedFields = (item as? Map<*, *>)?.entries?.mapNotNull { (name, value) ->
                    (name as? String)?.let { it to value }
                }?.toMap() ?: continue
                extractVkusVillNestedErrorDetail(nestedFields, depth + 1)?.let { return it }
            }
        }
    }
    return null
}

private fun JSONObject.toVkusVillDiagnosticMap(): Map<String, Any?> = keys().asSequence().associateWith { key ->
    when (val value = opt(key)) {
        null -> null
        is JSONObject -> value.toVkusVillDiagnosticMap()
        is org.json.JSONArray -> (0 until value.length()).map { index ->
            when (val item = value.opt(index)) {
                is JSONObject -> item.toVkusVillDiagnosticMap()
                is org.json.JSONArray -> emptyList<Any?>()
                else -> item
            }
        }
        else -> value
    }
}

internal fun formatVkusVillHttpError(
    status: Int,
    responseBody: String,
    contentType: String?,
    requestId: String?,
    structuredDetail: String = "",
    endpoint: String? = null,
): String {
    val bodyDetail = structuredDetail.ifBlank {
        if (contentType.orEmpty().contains("json", ignoreCase = true)) ""
        else if (contentType.orEmpty().contains("html", ignoreCase = true) || responseBody.contains('<')) {
            responseBody.replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
                .replace(Regex("(?s)<[^>]*>"), " ")
                .replace(Regex("\\s+"), " ").trim()
        } else responseBody.trim()
    }
    val safeDetail = bodyDetail
        .replace(Regex("(?<!\\d)\\+?\\d[\\d\\s().-]{6,}\\d(?!\\d)"), "[номер скрыт]")
        .replace(Regex("(?i)(access[_ -]?token|refresh[_ -]?token|authorization|captcha[_ -]?token)([=: ]+)\\S+"), "$1$2[секрет скрыт]")
        .take(180)
    val responseType = contentType?.substringBefore(';')?.take(60)
    val diagnostics = listOfNotNull(
        endpoint?.substringBefore('?')?.take(100)?.let { "at=$it" },
        safeDetail.takeIf(String::isNotBlank),
        responseType?.let { "type=$it" },
        requestId?.take(100)?.let { "request=$it" },
    ).joinToString("; ").take(320)
    return "VkusVill HTTP $status${diagnostics.takeIf(String::isNotBlank)?.let { ": $it" }.orEmpty()}"
}

/** Unknown or non-finite balance is not zero and must never render as NaN or Infinity. */
internal fun vkusVillFiniteBalance(amount: Double): String? = amount.takeIf(Double::isFinite)?.toString()
