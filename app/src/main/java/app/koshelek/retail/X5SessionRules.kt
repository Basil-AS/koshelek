package app.koshelek.retail

import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest

internal const val X5_REDIRECT_URI = "x5id.tcx.kmp://oauth2redirect"
internal const val X5_LOYALTY_AUTH_HEADER = "X-Authorization"
internal const val X5_LOGIN_TIMEOUT_MILLIS = 10 * 60 * 1000L

internal data class X5Callback(val code: String?, val error: String?)

/** Validate before consuming the saved one-use PKCE state or sending a token request. */
internal fun validateX5Callback(
    rawUri: String,
    expectedState: String,
    startedAtMillis: Long,
    nowMillis: Long,
): X5Callback {
    val uri = URI(rawUri)
    require(uri.scheme == "x5id.tcx.kmp" && uri.rawAuthority == "oauth2redirect" &&
        uri.rawPath.isNullOrEmpty() && uri.rawFragment == null) {
        "X5 ID вернул неверный адрес возврата"
    }
    require(startedAtMillis > 0 && nowMillis >= startedAtMillis &&
        nowMillis - startedAtMillis < X5_LOGIN_TIMEOUT_MILLIS) {
        "Время входа X5 ID истекло. Начните вход заново."
    }
    val parameters = uri.rawQuery.orEmpty().split('&').filter(String::isNotEmpty).map {
        val pair = it.split('=', limit = 2)
        URLDecoder.decode(pair[0], "UTF-8") to URLDecoder.decode(pair.getOrElse(1) { "" }, "UTF-8")
    }
    require(listOf("state", "code", "error").all { name -> parameters.count { it.first == name } <= 1 }) {
        "X5 ID вернул неоднозначные параметры входа"
    }
    val returnedState = parameters.firstOrNull { it.first == "state" }?.second.orEmpty()
    require(expectedState.isNotBlank() && returnedState.isNotBlank() &&
        MessageDigest.isEqual(expectedState.toByteArray(Charsets.UTF_8), returnedState.toByteArray(Charsets.UTF_8))) {
        "Проверка state для X5 ID не прошла"
    }
    return X5Callback(
        code = parameters.firstOrNull { it.first == "code" }?.second?.takeIf(String::isNotBlank),
        error = parameters.firstOrNull { it.first == "error" }?.second?.takeIf(String::isNotBlank),
    )
}

/** Unknown lifetime never means a permanently valid cashier code. Uses a monotonic clock. */
internal fun remainingBarcodeSeconds(ttlSeconds: Int, requestedAtMillis: Long, nowMillis: Long): Long? {
    if (ttlSeconds <= 0) return null
    if (requestedAtMillis < 0 || nowMillis < requestedAtMillis) return 0
    val remaining = ttlSeconds.toLong() * 1000 - (nowMillis - requestedAtMillis)
    return if (remaining <= 0) 0 else (remaining + 999) / 1000
}
