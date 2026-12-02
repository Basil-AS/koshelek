package app.koshelek.retail

internal class RetailerSessionExpiredException(retailer: String) :
    IllegalStateException("Сессия $retailer истекла. Войдите заново.")

/** Use only for read-only requests. A second 401 or any refresh failure is returned to the caller. */
internal inline fun <T> readWithSessionRefresh(read: () -> T, refresh: () -> Unit): T =
    try { read() }
    catch (_: RetailerSessionExpiredException) {
        refresh()
        read()
    }
